package vn.dangky;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.StringJoiner;

public final class Timetable {
    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS timetable (
                student_id TEXT NOT NULL,
                course_id TEXT NOT NULL,
                PRIMARY KEY (student_id, course_id)
            )
            """;

    public static void main(String[] args) throws Exception {
        Subscriber.run("timetable", SCHEMA, Timetable::addCourse);
    }

    private static String addCourse(Connection db, Registration event) throws SQLException {
        try (PreparedStatement insert = db.prepareStatement("""
                INSERT INTO timetable (student_id, course_id) VALUES (?, ?)
                ON CONFLICT (student_id, course_id) DO NOTHING
                """)) {
            insert.setString(1, event.studentId());
            insert.setString(2, event.courseId());
            insert.executeUpdate();
        }

        StringJoiner courses = new StringJoiner(", ");
        try (PreparedStatement select = db.prepareStatement(
                "SELECT course_id FROM timetable WHERE student_id = ? ORDER BY course_id")) {
            select.setString(1, event.studentId());
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    courses.add(rows.getString(1));
                }
            }
        }

        return "Thời khóa biểu SV %s sau khi nhận môn %s: %s"
                .formatted(event.studentId(), event.courseId(), courses);
    }
}
