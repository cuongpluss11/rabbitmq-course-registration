package vn.dangky;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;

public final class Tuition {
    private static final long RATE_PER_CREDIT = 500_000L;
    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS charges (
                message_id TEXT PRIMARY KEY,
                student_id TEXT NOT NULL,
                amount INTEGER NOT NULL
            )
            """;

    public static void main(String[] args) throws Exception {
        Subscriber.run("tuition", SCHEMA, Tuition::charge);
    }

    private static String charge(Connection db, Registration event) throws SQLException {
        long amount = event.credits() * RATE_PER_CREDIT;
        int inserted;
        try (PreparedStatement insert = db.prepareStatement("""
                INSERT INTO charges (message_id, student_id, amount) VALUES (?, ?, ?)
                ON CONFLICT (message_id) DO NOTHING
                """)) {
            insert.setString(1, event.messageId());
            insert.setString(2, event.studentId());
            insert.setLong(3, amount);
            inserted = insert.executeUpdate();
        }

        long total;
        try (PreparedStatement select = db.prepareStatement(
                "SELECT COALESCE(SUM(amount), 0) FROM charges WHERE student_id = ?")) {
            select.setString(1, event.studentId());
            try (ResultSet rows = select.executeQuery()) {
                rows.next();
                total = rows.getLong(1);
            }
        }

        if (inserted == 0) {
            return "Bỏ qua thông báo trùng của SV %s, tổng học phí vẫn %s"
                    .formatted(event.studentId(), vnd(total));
        }
        return "SV %s đăng ký %s, cộng %s, tổng học phí %s"
                .formatted(event.studentId(), event.courseId(), vnd(amount), vnd(total));
    }

    private static String vnd(long amount) {
        return String.format(Locale.US, "%,d VND", amount).replace(',', '.');
    }
}
