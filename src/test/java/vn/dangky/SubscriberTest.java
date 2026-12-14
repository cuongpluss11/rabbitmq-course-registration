package vn.dangky;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class SubscriberTest {
    private final Connection db;
    private final Registration first = new Registration("1", "SV01", "CS02", 3);
    private final Registration second = new Registration("2", "SV01", "CS01", 2);
    private final Registration other = new Registration("3", "SV02", "CS02", 3);

    SubscriberTest() throws SQLException {
        db = DriverManager.getConnection("jdbc:sqlite::memory:");
        try (var statement = db.createStatement()) {
            statement.execute(Tuition.SCHEMA);
            statement.execute(Timetable.SCHEMA);
            statement.execute(Stats.SCHEMA);
        }
    }

    @AfterEach
    void closeDatabase() throws SQLException {
        db.close();
    }

    @Test
    void chargesEachMessageOncePerStudent() throws SQLException {
        Tuition.charge(db, first);
        Tuition.charge(db, other);
        assertEquals("Bỏ qua thông báo trùng của SV SV01, tổng học phí vẫn 1.500.000 VND",
                Tuition.charge(db, first));
        assertTrue(Tuition.charge(db, second).endsWith("2.500.000 VND"));
    }

    @Test
    void listsDistinctCoursesInOrder() throws SQLException {
        Timetable.addCourse(db, first);
        Timetable.addCourse(db, first);
        assertTrue(Timetable.addCourse(db, second).endsWith(": CS01, CS02"));
    }

    @Test
    void countsDistinctStudentsByCourse() throws SQLException {
        Stats.countStudents(db, first);
        Stats.countStudents(db, second);
        Stats.countStudents(db, new Registration("4", "SV01", "CS02", 3));
        assertTrue(Stats.countStudents(db, other).startsWith("Sĩ số môn CS02: 2 SV"));
    }
}
