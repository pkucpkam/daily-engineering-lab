# Design doc: Chuyển hệ thống thông báo sang Kafka

**Tác giả:** Minh · **Người duyệt:** cả team · **Trạng thái:** đang review (code đã xong 70%)

## 1. Giới thiệu
Kafka là nền tảng streaming phân tán được hơn 80% công ty Fortune 100 sử dụng. Kafka có throughput cao, độ trễ thấp và khả năng mở rộng tuyệt vời. Tài liệu này mô tả việc áp dụng Kafka cho hệ thống thông báo.

## 2. Mục tiêu
- Hệ thống thông báo nhanh, ổn định và dễ mở rộng.
- Giảm tải cho hệ thống hiện tại.
- Áp dụng công nghệ hiện đại.

## 3. Hiện trạng
Hiện nay, sau khi lưu đơn, `OrderService` gọi trực tiếp nhà cung cấp SMS và email trong cùng transaction. Mỗi ngày có khoảng 20.000 đơn, mỗi đơn 2 thông báo. Thỉnh thoảng đặt hàng bị chậm.

## 4. Thiết kế
Sau khi lưu đơn, `OrderService` gửi event `OrderPlaced` vào Kafka. Event chứa toàn bộ object `Order` và `Customer` (tên, số điện thoại, địa chỉ, email, ngày sinh) để consumer không phải gọi lại. `NotificationService` đọc event và gọi nhà cung cấp SMS, email.

Tải ước tính: 20.000 đơn × 2 = 40.000 thông báo/ngày ≈ 460 thông báo/giây. Vì vậy cần cụm Kafka 5 broker, topic 50 partition.

Topic giữ dữ liệu vĩnh viễn để tiện tra cứu.

Kafka bảo đảm exactly-once nên khách hàng sẽ không nhận trùng tin.

## 5. Phương án khác
- **RabbitMQ:** cũ, không mở rộng được như Kafka.
- **Giữ nguyên:** không đáp ứng được nhu cầu tương lai.

## 6. Triển khai
Deploy vào tối thứ Sáu để ít ảnh hưởng người dùng. Chuyển toàn bộ sang hệ mới và xóa code cũ trong cùng bản phát hành.

## 7. Chi phí
Kafka là mã nguồn mở nên miễn phí.

## 8. Giám sát
Sẽ bổ sung sau.
