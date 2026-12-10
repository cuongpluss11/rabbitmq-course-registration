package vn.dangky;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.ShutdownSignalException;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

public final class Register {
    private static final String USAGE = "Cách dùng: register <mã sinh viên> <mã môn> <số tín chỉ> | resend <message_id>";

    private Register() {
    }

    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    private static int run(String[] args) {
        if (args.length == 1 && (args[0].equals("--help") || args[0].equals("-h"))) {
            System.out.println(USAGE);
            return 0;
        }
        boolean registering = args.length == 4 && args[0].equals("register");
        if (!registering && !(args.length == 2 && args[0].equals("resend"))) {
            System.err.println(USAGE);
            return 2;
        }

        Registration event;
        try (var db = Common.openDb("publisher")) {
            try (var statement = db.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS history (message_id TEXT PRIMARY KEY, body BLOB NOT NULL)");
            }
            event = registering ? saveRegistration(db, args) : loadRegistration(db, args[1]);
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
            return 2;
        } catch (IOException | SQLException error) {
            System.err.println("Lỗi đọc hoặc ghi lịch sử đăng ký: " + error.getMessage());
            return 1;
        }

        try {
            publish(event);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return publishFailed(event, error);
        } catch (IOException | TimeoutException | ShutdownSignalException error) {
            return publishFailed(event, error);
        }

        System.out.printf("%s SV=%s môn=%s tín_chỉ=%d message_id=%s%n",
                registering ? "Đã đăng ký" : "Đã gửi lại",
                event.studentId(), event.courseId(), event.credits(), event.messageId());
        return 0;
    }

    private static Registration saveRegistration(Connection db, String[] args) throws SQLException {
        int credits;
        try {
            credits = Integer.parseInt(args[3].strip());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Số tín chỉ phải là số nguyên dương.", error);
        }
        String id = UUID.randomUUID().toString().replace("-", "");
        var event = new Registration(id, args[1].strip(), args[2].strip(), credits);
        try (var insert = db.prepareStatement("INSERT INTO history (message_id, body) VALUES (?, ?)")) {
            insert.setString(1, event.messageId());
            insert.setBytes(2, event.encode());
            insert.executeUpdate();
        }
        return event;
    }

    private static Registration loadRegistration(Connection db, String id) throws SQLException {
        try (var select = db.prepareStatement("SELECT body FROM history WHERE message_id = ?")) {
            select.setString(1, id);
            try (var row = select.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("Không tìm thấy thông báo " + id);
                }
                return Registration.decode(row.getBytes("body"));
            }
        }
    }

    private static void publish(Registration event) throws IOException, TimeoutException, InterruptedException {
        try (var connection = Common.connect(); var channel = connection.createChannel()) {
            Common.declareExchange(channel);
            channel.confirmSelect();
            var replyText = new AtomicReference<String>();
            channel.addReturnListener(returned -> replyText.set(returned.getReplyText()));

            var properties = new AMQP.BasicProperties.Builder()
                    .contentType("application/json")
                    .contentEncoding("utf-8")
                    .deliveryMode(2)
                    .messageId(event.messageId())
                    .build();
            channel.basicPublish(Common.EXCHANGE, "", true, properties, event.encode());
            channel.waitForConfirmsOrDie(30_000);

            // RabbitMQ sends a mandatory return before its corresponding publisher confirm.
            String returned = replyText.get();
            if (returned != null) {
                throw new IOException(returned);
            }
        }
    }

    private static int publishFailed(Registration event, Exception error) {
        System.err.printf("Chưa xác nhận gửi message_id=%s (%s). Dùng resend để thử lại.%n",
                event.messageId(), error.getMessage());
        return 1;
    }
}
