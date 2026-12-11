# Báo cáo thực hành Publisher-Subscriber với RabbitMQ

Bài thực hành môn Kiến trúc phần mềm về thông báo đăng ký môn học. Chương trình viết bằng Java 25, dùng thư viện `amqp-client` để kết nối với RabbitMQ. Khi sinh viên đăng ký môn, chương trình Đăng ký phát một thông báo JSON lên exchange `registration.events` kiểu `fanout`. Thông báo có bốn trường `student_id`, `course_id`, `credits` và `message_id`.

| Chương trình | Lớp Java | Chức năng |
| --- | --- | --- |
| Đăng ký | `Register` | Phát thông báo đăng ký hoặc gửi lại thông báo cũ với cùng `message_id`. |
| Email | `EmailSubscriber` | In thông báo giả lập gửi email từ hàng đợi `registration.email`. |
| Học phí | `Tuition` | Đọc `registration.tuition`, tính 500.000 đồng mỗi tín chỉ và in tổng học phí của sinh viên. |
| Thời khóa biểu | `Timetable` | Đọc `registration.timetable`, thêm môn và in danh sách môn đã đăng ký. |

## Kết quả thực nghiệm

### Câu 1. Cả ba chương trình có nhận được thông báo khi đăng ký một môn?

Có. Khi `SV101` đăng ký `CS101` (3 tín chỉ), Email ghi nhận đã gửi thông báo, Thời khóa biểu thêm `CS101` và Học phí cộng 1.500.000 đồng. Cả ba dòng log có cùng `message_id` vì exchange `fanout` chuyển một bản sao của sự kiện vào mỗi hàng đợi đã gắn với nó.

![Câu 1. Ba dịch vụ nhận cùng một message_id của lần đăng ký CS101](minh_chung/cau-1-ba-subscriber.png)

### Câu 2. Điều gì xảy ra khi ba chương trình đọc chung một hàng đợi?

Ba consumer cạnh tranh để lấy tin từ `registration.shared`. Exchange đưa một bản sao của mỗi thông báo vào hàng đợi chung. Trong lần chạy này, Email xử lý `CS201`, Học phí xử lý `CS202` và Thời khóa biểu xử lý `CS203`. Việc dịch vụ nào nhận môn nào phụ thuộc vào consumer có thể nhận tin tại thời điểm RabbitMQ phân phối.

![Câu 2. Hàng đợi chung có ba consumer và mỗi thông báo chỉ được một dịch vụ xử lý trong lần chạy](minh_chung/cau-2-hang-doi-chung.png)

### Câu 3. Học phí có nhận đủ năm thông báo sau khi bật lại? Xử lý thế nào nếu mất tin?

Có. Khi Học phí dừng, `registration.tuition` vẫn gắn với exchange và giữ 5 tin chờ với 0 consumer. Sau khi bật lại, Học phí xử lý đủ `CS301` đến `CS305` của `SV103`. Hàng đợi còn 0 tin chờ, có 1 consumer và tổng học phí là 7.500.000 đồng. Để giữ tin qua lần khởi động lại broker, chương trình dùng hàng đợi durable, thông báo persistent và volume lưu dữ liệu RabbitMQ. Consumer gửi xác nhận thủ công sau khi xử lý. Nếu mất tin vì chưa có binding khi phát, cần tạo binding rồi gửi lại thông báo đã lưu.

![Câu 3a. Khi Học phí dừng, hàng đợi có 5 tin chờ và 0 consumer](minh_chung/cau-3a-hoc-phi-dang-tat.png)

![Câu 3b. Sau khi bật lại, Học phí xử lý đủ năm môn và hàng đợi còn 0 tin chờ](minh_chung/cau-3b-hoc-phi-nhan-du.png)

### Câu 4. Thêm Thống kê sĩ số có phải sửa chương trình Đăng ký?

Chương trình Đăng ký giữ nguyên. Dịch vụ `Stats` tạo hàng đợi `registration.stats` rồi gắn vào exchange `registration.events`. Từ lúc binding có hiệu lực, dịch vụ nhận các thông báo đăng ký mới. Trong lần chạy, `SV104` đăng ký `CS401` và Thống kê in sĩ số của môn là 1 với cùng `message_id` mà Đăng ký vừa phát.

![Câu 4. Thống kê ghi nhận sĩ số CS401 là 1 khi SV104 đăng ký](minh_chung/cau-4-thong-ke-si-so.png)

### Câu 5. Gửi lại cùng một thông báo có làm học phí tăng hai lần? Xử lý thế nào?

Học phí của `SV105` vẫn là 1.500.000 đồng. Lần nhận đầu ghi khoản thu cho `CS501`. Lần gửi lại giữ nguyên `message_id` và log báo `Bỏ qua thông báo trùng`. Nếu cộng tiền theo mỗi lần nhận, một lần gửi lại sẽ tạo thêm khoản thu. Lớp `Tuition` dùng `message_id` làm khóa chính của bảng `charges` trong SQLite, bỏ qua bản ghi trùng và tính tổng từ các khoản đã lưu. Consumer chỉ xác nhận thông báo với RabbitMQ sau khi giao dịch hoàn tất.

![Câu 5. Hai lần nhận cùng message_id chỉ tạo một khoản thu, tổng vẫn là 1.500.000 VND](minh_chung/cau-5-bo-qua-thong-bao-trung.png)

## Tài liệu tham khảo

- Trần Mạnh Cường, *Bonus: Publisher-Subscriber*, slide môn Kiến trúc phần mềm, trang 8 đến 11.
- [RabbitMQ Publish/Subscribe với Java](https://www.rabbitmq.com/tutorials/tutorial-three-java)
- [RabbitMQ Work Queues với Java](https://www.rabbitmq.com/tutorials/tutorial-two-java)
