package vn.dangky;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class Stats {
    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS enrollments (
                course_id TEXT NOT NULL,
                student_id TEXT NOT NULL,
                PRIMARY KEY (course_id, student_id)
            )
            """;

    public static void main(String[] args) throws Exception {
        Subscriber.run("stats", SCHEMA, Stats::countStudents);
    }

    private static String countStudents(Connection db, Registration event) throws SQLException {
        try (PreparedStatement insert = db.prepareStatement("""
                INSERT INTO enrollments (course_id, student_id) VALUES (?, ?)
                ON CONFLICT (course_id, student_id) DO NOTHING
                """)) {
            insert.setString(1, event.courseId());
            insert.setString(2, event.studentId());
            insert.executeUpdate();
        }

        long count;
        try (PreparedStatement select = db.prepareStatement(
                "SELECT COUNT(*) FROM enrollments WHERE course_id = ?")) {
            select.setString(1, event.courseId());
            try (ResultSet rows = select.executeQuery()) {
                rows.next();
                count = rows.getLong(1);
            }
        }

        return "Sĩ số môn %s: %d SV (vừa nhận SV %s)"
                .formatted(event.courseId(), count, event.studentId());
    }
}
