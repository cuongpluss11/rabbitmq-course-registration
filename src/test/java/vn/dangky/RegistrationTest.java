package vn.dangky;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class RegistrationTest {
    @Test
    void preservesIdentifiersAndCredits() {
        var event = new Registration("id", "SV01", "Kiến trúc phần mềm", 3);
        assertEquals(event, Registration.decode(event.encode()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "2147483648", "\"3\"", "null", "3,'extra':1",
            "3,\"extra\":1", "3,\"message_id\":\"other\"", "3 /*comment*/"})
    void rejectsInvalidPayload(String suffix) {
        String json = """
                {"message_id":"id","student_id":"SV01","course_id":"CS01","credits":%s}
                """.formatted(suffix);
        assertThrows(IllegalArgumentException.class, () -> Registration.decode(json.getBytes(UTF_8)));
    }

    @Test
    void rejectsBlankIdentifiersAndMalformedUtf8() {
        assertThrows(IllegalArgumentException.class, () -> new Registration("id", " ", "CS01", 3));
        assertThrows(IllegalArgumentException.class, () -> Registration.decode(new byte[]{(byte) 0xff}));
    }
}
