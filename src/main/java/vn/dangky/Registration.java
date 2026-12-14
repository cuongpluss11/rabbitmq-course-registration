package vn.dangky;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

public record Registration(
        @SerializedName("message_id") String messageId,
        @SerializedName("student_id") String studentId,
        @SerializedName("course_id") String courseId,
        int credits) {
    private static final Gson GSON = new GsonBuilder()
            .setStrictness(Strictness.STRICT)
            .disableHtmlEscaping()
            .create();
    // Map deserialization rejects duplicate keys before they can overwrite an identifier.
    private static final TypeToken<Map<String, JsonElement>> PAYLOAD = new TypeToken<>() {};
    private static final String INVALID_CREDITS = "Số tín chỉ phải là số nguyên dương.";
    private static final Set<String> FIELDS = Set.of("message_id", "student_id", "course_id", "credits");

    public Registration {
        if (isBlank(messageId) || isBlank(studentId) || isBlank(courseId)) {
            throw new IllegalArgumentException("Mã thông báo, sinh viên và môn học phải có giá trị.");
        }
        if (credits < 1) {
            throw new IllegalArgumentException(INVALID_CREDITS);
        }
    }

    public byte[] encode() {
        return GSON.toJson(this).getBytes(StandardCharsets.UTF_8);
    }

    public static Registration decode(byte[] body) {
        try {
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body)).toString();
            if (!text.stripLeading().startsWith("{")) {
                throw new IllegalArgumentException("Thông báo đăng ký phải là đối tượng JSON.");
            }
            var fields = GSON.fromJson(text, PAYLOAD);
            if (!fields.keySet().equals(FIELDS)) {
                throw new IllegalArgumentException("Thông báo phải có đúng bốn trường đăng ký.");
            }

            var credits = fields.get("credits");
            if (!credits.isJsonPrimitive() || !credits.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException(INVALID_CREDITS);
            }
            return new Registration(readIdentifier(fields.get("message_id")),
                    readIdentifier(fields.get("student_id")), readIdentifier(fields.get("course_id")),
                    parseCredits(credits.getAsString()));
        } catch (CharacterCodingException | JsonParseException | IllegalStateException error) {
            throw new IllegalArgumentException("Thông báo đăng ký phải là đối tượng JSON UTF-8 hợp lệ.", error);
        }
    }

    static int parseCredits(String value) {
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(INVALID_CREDITS, error);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String readIdentifier(JsonElement field) {
        if (!field.isJsonPrimitive() || !field.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Mã thông báo, sinh viên và môn học phải là chuỗi.");
        }
        return field.getAsString();
    }
}
