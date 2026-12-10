package vn.dangky;

public final class EmailSubscriber {
    public static void main(String[] args) throws Exception {
        Subscriber.run("email", null, (db, event) ->
                "Đã gửi email cho SV %s về môn %s (%d tín chỉ)"
                        .formatted(event.studentId(), event.courseId(), event.credits()));
    }
}
