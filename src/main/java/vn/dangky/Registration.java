package vn.dangky;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public record Registration(
        @SerializedName("message_id") String messageId,
        @SerializedName("student_id") String studentId,
        @SerializedName("course_id") String courseId,
        int credits) {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Set<String> FIELDS = Set.of("message_id", "student_id", "course_id", "credits");

    public Registration {
        if (isBlank(messageId) || isBlank(studentId) || isBlank(courseId)) {
            throw new IllegalArgumentException("Mã thông báo, sinh viên và môn học phải có giá trị.");
        }
        if (credits < 1) {
            throw new IllegalArgumentException("Số tín chỉ phải là số nguyên dương.");
        }
    }

    public byte[] encode() {
        return GSON.toJson(this).getBytes(StandardCharsets.UTF_8);
    }

    public static Registration decode(byte[] body) {
        try {
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body)).toString();
            var fields = JsonParser.parseString(text).getAsJsonObject();
            if (!fields.keySet().equals(FIELDS)) {
                throw new IllegalArgumentException("Thông báo phải có đúng bốn trường đăng ký.");
            }

            var credits = fields.get("credits");
            if (!credits.isJsonPrimitive() || !credits.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Số tín chỉ phải là số nguyên dương.");
            }
            return new Registration(readIdentifier(fields.get("message_id")),
                    readIdentifier(fields.get("student_id")), readIdentifier(fields.get("course_id")),
                    Integer.parseInt(credits.getAsString()));
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Số tín chỉ phải là số nguyên dương.", error);
        } catch (CharacterCodingException | JsonParseException | IllegalStateException error) {
            throw new IllegalArgumentException("Thông báo đăng ký phải là đối tượng JSON UTF-8 hợp lệ.", error);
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
