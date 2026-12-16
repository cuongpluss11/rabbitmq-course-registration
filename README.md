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

Mỗi thông báo chỉ được giao cho một trong ba chương trình, hai chương trình còn lại sẽ không nhận được sự kiện đó. Nguyên nhân là cả ba cùng đọc chung hàng đợi `registration.shared` nên hoạt động theo cơ chế cạnh tranh (competing consumers): exchange chỉ đưa một bản sao của mỗi thông báo vào hàng đợi này, và sau khi một consumer nhận rồi xác nhận (`ack`), RabbitMQ xóa tin đó khỏi hàng đợi thay vì nhân bản cho các consumer khác. Trong lần chạy, Email xử lý `CS201`, Học phí xử lý `CS202` và Thời khóa biểu xử lý `CS203`.

![Câu 2. Hàng đợi chung có ba consumer và mỗi thông báo chỉ được một dịch vụ xử lý trong lần chạy](minh_chung/cau-2-hang-doi-chung.png)

![Câu 2. Giao diện RabbitMQ hiển thị hàng đợi chung có 3 consumer đang hoạt động](minh_chung/cau-2-web-ui.png)

### Câu 3. Học phí có nhận đủ năm thông báo sau khi bật lại? Xử lý thế nào nếu mất tin?

Có. Khi Học phí dừng, hàng đợi `registration.tuition` vẫn tồn tại, giữ nguyên binding với exchange và lưu đủ 5 tin chờ với 0 consumer. Sau khi bật lại, Học phí nhận đủ `CS301` đến `CS305` của `SV103`, tổng học phí lên 7.500.000 đồng và hàng đợi về 0 tin chờ với 1 consumer. Nếu bị mất tin, cần xử lý theo từng nguyên nhân: khai báo hàng đợi có tên cố định, `durable`, không bật `auto-delete` hay `exclusive` để hàng đợi không bị xóa khi consumer tắt; gửi thông báo ở chế độ `persistent` (`deliveryMode = 2`) kèm volume dữ liệu RabbitMQ để giữ tin khi broker khởi động lại; dùng `ack` thủ công sau khi xử lý xong để tránh mất tin nếu consumer dừng giữa chừng; nếu mất vì chưa có binding lúc phát thì tạo binding trước rồi gửi lại thông báo đã lưu.

![Câu 3a. Khi Học phí dừng, hàng đợi có 5 tin chờ và 0 consumer](minh_chung/cau-3a-hoc-phi-dang-tat.png)

![Câu 3a. Giao diện RabbitMQ hiển thị hàng đợi registration.tuition đang giữ 5 tin chờ ở trạng thái durable](minh_chung/cau-3a-web-ui.png)

![Câu 3b. Sau khi bật lại, Học phí xử lý đủ năm môn và hàng đợi còn 0 tin chờ](minh_chung/cau-3b-hoc-phi-nhan-du.png)

### Câu 4. Thêm Thống kê sĩ số có phải sửa chương trình Đăng ký?

Chương trình Đăng ký giữ nguyên. Dịch vụ `Stats` tạo hàng đợi `registration.stats` rồi gắn vào exchange `registration.events`. Từ lúc binding có hiệu lực, dịch vụ nhận các thông báo đăng ký mới song song với ba dịch vụ cũ. Trong lần chạy, khi `SV104` đăng ký `CS401`, cả bốn dịch vụ Email, Học phí, Thời khóa biểu và Thống kê đều nhận cùng một `message_id`, và Thống kê in sĩ số của môn là 1.

![Câu 4. Cả bốn dịch vụ cùng nhận thông báo đăng ký CS401 với cùng message_id và Thống kê ghi nhận sĩ số là 1](minh_chung/cau-4-bon-subscriber.png)

### Câu 5. Gửi lại cùng một thông báo có làm học phí tăng hai lần? Xử lý thế nào?

Học phí của `SV105` vẫn là 1.500.000 đồng. Lần nhận đầu ghi khoản thu cho `CS501`. Lần gửi lại giữ nguyên `message_id` và log báo `Bỏ qua thông báo trùng`. Nếu cộng tiền theo mỗi lần nhận, một lần gửi lại sẽ tạo thêm khoản thu. Lớp `Tuition` dùng `message_id` làm khóa chính của bảng `charges` trong SQLite, bỏ qua bản ghi trùng và tính tổng từ các khoản đã lưu. Consumer chỉ xác nhận thông báo với RabbitMQ sau khi giao dịch hoàn tất.

![Câu 5. Hai lần nhận cùng message_id chỉ tạo một khoản thu, tổng vẫn là 1.500.000 VND](minh_chung/cau-5-bo-qua-thong-bao-trung.png)

## Tài liệu tham khảo

- Trần Mạnh Cường, *Bonus: Publisher-Subscriber*, slide môn Kiến trúc phần mềm, trang 8 đến 11.
- [RabbitMQ Publish/Subscribe với Java](https://www.rabbitmq.com/tutorials/tutorial-three-java)
- [RabbitMQ Work Queues với Java](https://www.rabbitmq.com/tutorials/tutorial-two-java)
