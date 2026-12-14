package vn.dangky;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.Delivery;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

final class Subscriber {
    private Subscriber() {
    }

    @FunctionalInterface
    interface Handler {
        String handle(java.sql.Connection db, Registration event) throws SQLException;
    }

    private record SubscriptionEvent(Delivery delivery, Exception failure) {
    }

    static void run(String name, String schema, Handler handler) throws Exception {
        Path ready = Path.of("/tmp/subscriber-ready");
        Files.deleteIfExists(ready);
        String queue = System.getenv().getOrDefault("REGISTRATION_QUEUE", "registration." + name);
        BlockingQueue<SubscriptionEvent> events = new LinkedBlockingQueue<>();
        CountDownLatch stopped = new CountDownLatch(1);
        Thread shutdown = new Thread(() -> {
            events.add(new SubscriptionEvent(null, null));
            try {
                stopped.await(8, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }, "subscriber-shutdown");
        Runtime runtime = Runtime.getRuntime();
        runtime.addShutdownHook(shutdown);

        try (java.sql.Connection db = Common.openDb(name);
             Connection connection = Common.connect();
             Channel channel = connection.createChannel()) {
            if (schema != null) {
                try (var statement = db.createStatement()) {
                    statement.executeUpdate(schema);
                }
            }
            db.setAutoCommit(false);

            subscribe(channel, queue, events);
            System.out.println("Đang nghe " + queue);
            Files.createFile(ready);
            while (true) {
                SubscriptionEvent next = events.take();
                if (next.failure() != null) {
                    throw next.failure();
                }
                if (next.delivery() == null) {
                    break;
                }
                handleDelivery(channel, db, next.delivery(), handler);
            }
        } finally {
            try {
                Files.deleteIfExists(ready);
            } finally {
                stopped.countDown();
                try {
                    runtime.removeShutdownHook(shutdown);
                } catch (IllegalStateException shuttingDown) {
                    // The JVM is already running its shutdown hooks.
                }
            }
        }
    }

    private static void subscribe(Channel channel, String queue,
                                  BlockingQueue<SubscriptionEvent> events) throws IOException {
        Common.declareExchange(channel);
        channel.queueDeclare(queue, true, false, false, null);
        channel.queueBind(queue, Common.EXCHANGE, "");
        channel.basicQos(1);
        channel.addShutdownListener(cause -> {
            if (!cause.isInitiatedByApplication()) {
                events.add(new SubscriptionEvent(null, cause));
            }
        });
        channel.basicConsume(queue, false,
                (tag, delivery) -> events.add(new SubscriptionEvent(delivery, null)),
                tag -> events.add(new SubscriptionEvent(null, new IOException(
                        "RabbitMQ đã hủy consumer trên " + queue))));
    }

    private static void handleDelivery(Channel channel, java.sql.Connection db,
                                       Delivery delivery, Handler handler) throws IOException, SQLException {
        long tag = delivery.getEnvelope().getDeliveryTag();
        Registration event;
        try {
            event = Registration.decode(delivery.getBody());
        } catch (IllegalArgumentException invalid) {
            System.out.printf("Bỏ thông báo sai định dạng (%s)%n", invalid.getMessage());
            channel.basicReject(tag, false);
            return;
        }

        String output;
        try {
            output = handler.handle(db, event);
            db.commit();
        } catch (SQLException | RuntimeException failure) {
            try {
                db.rollback();
            } catch (SQLException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            // Closing the connection on failure makes RabbitMQ redeliver unacked messages.
            throw failure;
        }
        System.out.printf("%s | message_id=%s%n", output, event.messageId());
        channel.basicAck(tag, false);
    }
}
