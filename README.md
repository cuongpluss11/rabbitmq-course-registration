# Đăng ký môn học với RabbitMQ

Bài thực hành Publisher–Subscriber ở trang 9–11 của slide, viết bằng Java 25. Chương trình Đăng ký phát sự kiện vào exchange fanout `registration.events`. Mỗi subscriber có một hàng đợi riêng để nhận bản sao sự kiện. Thông báo gồm `student_id`, `course_id`, `credits` và `message_id` duy nhất.

| Chương trình | Chức năng |
| --- | --- |
| Đăng ký | Phát sự kiện đăng ký môn mới hoặc gửi lại sự kiện cũ với cùng `message_id`. |
| Email | In thông báo giả lập đã gửi email cho sinh viên. |
| Học phí | Cộng số tín chỉ × 500.000 đồng vào tổng của sinh viên. |
| Thời khóa biểu | Thêm môn và in danh sách môn của sinh viên. |

## Khởi động

Mở Docker Desktop, rồi chạy trong PowerShell tại thư mục repo. Docker dùng Maven để biên dịch mã Java trong `src/main/java/`. Câu 2 dùng Docker Compose 2.24.4 trở lên.

```powershell
docker compose up -d --build --wait rabbitmq email tuition timetable
docker compose exec rabbitmq rabbitmqctl list_queues name consumers
```

Chờ đến khi thấy `registration.email`, `registration.tuition` và `registration.timetable` đều có một consumer. RabbitMQ Management dùng tài khoản thực hành `guest` / `guest`. [Mở RabbitMQ Management](http://localhost:15672/#/queues)

## Câu hỏi và ảnh minh chứng

Tự chạy từng thí nghiệm và dùng `Win + Shift + S` để chụp kết quả. Lưu ảnh theo tên ở mỗi câu trong thư mục `docs/evidence/`, rồi mở dòng Markdown chèn ảnh bằng cách bỏ `<!--` và `-->`. Nếu chạy lại, đổi mã sinh viên để dễ nhận ra kết quả mới.

```powershell
New-Item -ItemType Directory -Path docs/evidence -Force | Out-Null
```

### Câu 1. Đăng ký 1 môn: Email, Học phí, Thời khóa biểu có đều nhận được thông báo không?

**Trả lời.** Có. Exchange fanout chuyển một bản sao đến từng hàng đợi đã gắn với exchange lúc phát tin. Ba chương trình nhận cùng một `message_id` qua ba hàng đợi riêng.

```powershell
docker compose run --rm publisher register SV001 CS101 3
docker compose logs --tail 20 email tuition timetable
```

Chụp log của cả ba dịch vụ với cùng `message_id`. Với sinh viên mới, học phí sau khi đăng ký là 1.500.000 đồng. Lưu ảnh thành `docs/evidence/cau-1.png`.

<!-- ![Câu 1. Cả ba subscriber xử lý cùng một lần đăng ký](docs/evidence/cau-1.png) -->

### Câu 2. Nếu cả 3 chương trình cùng đọc một hàng đợi thì chuyện gì xảy ra? Vì sao?

**Trả lời.** Ba chương trình cạnh tranh lấy tin từ một hàng đợi. Trong lần chạy bình thường, mỗi thông báo được giao cho một consumer để xử lý. Exchange chỉ đưa một bản sao vào hàng đợi chung.

Chạy một Docker Compose project riêng cho thí nghiệm này. Giữ biến `$shared` trong cùng cửa sổ PowerShell.

```powershell
$shared = @('-p', 'dangky-shared', '-f', 'compose.yaml', '-f', 'compose.shared.yaml')
docker compose @shared up -d --build --wait rabbitmq email tuition timetable
docker compose @shared exec rabbitmq rabbitmqctl list_queues name consumers
```

Chờ `registration.shared` có ba consumer, rồi chạy tiếp.

```powershell
docker compose @shared run --rm publisher register SV002 CS201 2
docker compose @shared run --rm publisher register SV002 CS202 2
docker compose @shared run --rm publisher register SV002 CS203 2
docker compose @shared logs --tail 30 email tuition timetable
docker compose @shared exec rabbitmq rabbitmqctl list_queues name consumers
```

Chụp dòng báo hàng đợi chung có ba consumer và log cho thấy mỗi mã môn của thí nghiệm chỉ xuất hiện ở một dịch vụ xử lý. Nếu cần xem số consumer trên giao diện, RabbitMQ Management của project này dùng cổng `15673`. Lưu ảnh thành `docs/evidence/cau-2.png`. [Mở RabbitMQ Management của thí nghiệm](http://localhost:15673/#/queues)

<!-- ![Câu 2. Ba consumer chia sẻ một hàng đợi](docs/evidence/cau-2.png) -->

Sau khi chụp, dừng project riêng bằng `docker compose @shared down`.

### Câu 3. Tắt Học phí, đăng ký 5 môn rồi bật lại: Học phí có nhận đủ 5 không? Nếu mất thì sửa thế nào?

**Trả lời.** Có, khi hàng đợi Học phí đã được tạo và gắn vào exchange trước lúc phát tin. RabbitMQ giữ thông báo trong hàng đợi khi Học phí dừng. Để giữ tin qua lần khởi động lại broker, dùng hàng đợi durable, thông báo persistent và lưu dữ liệu broker trên volume. Consumer xác nhận thủ công sau khi xử lý. Nếu hàng đợi chưa được gắn lúc phát tin, hãy tạo binding rồi gửi lại thông báo đã lưu.

Ở project chính, xác nhận `registration.tuition` đã có một consumer và `messages_ready` bằng 0 trước khi dừng Học phí.

```powershell
docker compose exec rabbitmq rabbitmqctl list_queues name messages_ready consumers
```

```powershell
docker compose stop tuition
1..5 | ForEach-Object {
    docker compose run --rm publisher register SV003 ("CS30{0}" -f $_) 3
}
docker compose exec rabbitmq rabbitmqctl list_queues name messages_ready consumers
```

Chụp màn hình hàng đợi `registration.tuition` với `5` tin chờ và `0` consumer. Cũng có thể chụp cột **Ready** và số **Consumers** trên RabbitMQ Management. Lưu ảnh thành `docs/evidence/cau-3-cho.png`.

```powershell
docker compose start tuition
docker compose logs --tail 30 tuition
docker compose exec rabbitmq rabbitmqctl list_queues name messages_ready consumers
```

Nếu Học phí còn đang xử lý, chạy lại lệnh xem log và hàng đợi. Chụp khi log có đủ `CS301` đến `CS305` và hàng đợi về `0` tin chờ. Với sinh viên mới, tổng học phí của 15 tín chỉ là 7.500.000 đồng. Lưu ảnh thành `docs/evidence/cau-3-nhan.png`.

<!-- ![Câu 3. Hàng đợi Học phí giữ năm thông báo khi consumer dừng](docs/evidence/cau-3-cho.png) -->
<!-- ![Câu 3. Học phí xử lý đủ năm môn sau khi bật lại](docs/evidence/cau-3-nhan.png) -->

### Câu 4. Muốn thêm chương trình Thống kê sĩ số từng môn, có phải sửa chương trình Đăng ký không?

**Trả lời.** Không. Thống kê tạo hàng đợi riêng và gắn vào exchange hiện có. Chương trình Đăng ký tiếp tục phát cùng kiểu thông báo. Hàng đợi Thống kê nhận các sự kiện phát từ lúc binding được tạo.

```powershell
docker compose --profile stats up -d --wait stats
docker compose exec rabbitmq rabbitmqctl list_queues name consumers
```

Chờ `registration.stats` có một consumer, rồi đăng ký một môn.

```powershell
docker compose run --rm publisher register SV004 CS401 3
docker compose --profile stats logs --tail 20 stats
```

Chụp lệnh đăng ký được dùng như trước và log Thống kê ghi nhận sĩ số của `CS401`. Lưu ảnh thành `docs/evidence/cau-4.png`.

<!-- ![Câu 4. Subscriber Thống kê nhận thông báo từ publisher hiện có](docs/evidence/cau-4.png) -->

### Câu 5. Một thông báo bị gửi 2 lần: học phí có bị cộng 2 lần không? Sửa thế nào?

**Trả lời.** Nếu cộng tiền mỗi lần nhận tin thì có. Trong bài này, Học phí lưu `message_id` đã xử lý trong cùng giao dịch SQLite với cập nhật học phí, rồi mới xác nhận tin. Khi nhận lại cùng ID, tổng học phí giữ nguyên.

```powershell
docker compose run --rm publisher register SV005 CS501 3
$messageId = Read-Host 'Nhap message_id vua in o lenh register'
docker compose run --rm publisher resend $messageId
docker compose logs --tail 30 tuition
```

Chụp log có hai lần nhận cùng `message_id`, một dòng cộng tiền và một dòng `Bỏ qua thông báo trùng`. Với sinh viên mới, tổng học phí giữ ở 1.500.000 đồng. Lưu ảnh thành `docs/evidence/cau-5.png`.

<!-- ![Câu 5. Gửi lại cùng message ID và học phí giữ nguyên](docs/evidence/cau-5.png) -->

## Cập nhật bài nộp trên GitHub

Sau khi đặt ảnh vào `docs/evidence/` và mở các dòng chèn ảnh ở trên, chạy các lệnh sau từ repo đã kết nối GitHub.

```powershell
git add README.md docs/evidence/
git commit -m "Add assignment screenshots"
git push
```

Mở README trên GitHub để kiểm tra ảnh của cả năm câu hiển thị. Khi đã chụp xong, có thể dừng project chính bằng `docker compose --profile stats down`.

## Tài liệu tham khảo

- [RabbitMQ Publish/Subscribe với Java](https://www.rabbitmq.com/tutorials/tutorial-three-java)
- [RabbitMQ Work Queues với Java](https://www.rabbitmq.com/tutorials/tutorial-two-java)
