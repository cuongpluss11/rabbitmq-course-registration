package vn.dangky;

import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.TimeoutException;

final class Common {
    static final String EXCHANGE = "registration.events";

    private Common() {
    }

    static Connection connect() throws IOException, TimeoutException, InterruptedException {
        var factory = new ConnectionFactory();
        factory.setHost(System.getenv().getOrDefault("RABBITMQ_HOST", "localhost"));
        factory.setAutomaticRecoveryEnabled(false);

        for (int attempt = 1; ; attempt++) {
            try {
                return factory.newConnection();
            } catch (IOException | TimeoutException error) {
                if (attempt == 5) {
                    throw error;
                }
                Thread.sleep(2_000);
            }
        }
    }

    static void declareExchange(Channel channel) throws IOException {
        channel.exchangeDeclare(EXCHANGE, BuiltinExchangeType.FANOUT, true);
    }

    static java.sql.Connection openDb(String name) throws IOException, SQLException {
        var dataDir = Path.of(System.getenv().getOrDefault("DATA_DIR", "data"));
        Files.createDirectories(dataDir);
        var config = new SQLiteConfig();
        config.setBusyTimeout(10_000);
        return DriverManager.getConnection("jdbc:sqlite:" + dataDir.resolve(name + ".sqlite3"),
                config.toProperties());
    }
}
