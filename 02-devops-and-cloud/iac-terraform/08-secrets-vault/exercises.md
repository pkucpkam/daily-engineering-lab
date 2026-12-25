# IAC-08 · Bài tập — Secrets

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Có vào state không?
(a) `variable` sensitive gán vào `password`; (b) `random_password` dạng resource; (c) `ephemeral "random_password"` gán vào `secret_string_wo`; (d) `data "aws_secretsmanager_secret_version"`; (e) `manage_master_user_password`.

### E2. Chọn loại
Static có rotation, dynamic, hay danh tính nền tảng: app EC2 đọc S3; app Java 7 vào Oracle; job batch 10 phút vào PostgreSQL; khóa API của đối tác thanh toán.

### E3. Thứ tự
Phát hiện mật khẩu DB prod trong state. Sắp xếp: xóa version cũ; xoay mật khẩu; thu hẹp quyền đọc; tìm ai đã đọc; sửa code.

### E4. Tính TTL
Vault bảo trì tối đa 30 phút. App gia hạn khi còn 1/3 thời gian. `default_ttl` tối thiểu bao nhiêu để không app nào chết?

## 🟡 L2 — Apply
### E5. Dynamic credentials
Làm [lab](./lab/README.md).
- [ ] Thấy user xuất hiện trong `pg_roles`, rồi biến mất khi thu hồi.

### E6. Phiên còn sống
Trong lab: mở `psql` bằng user động, thu hồi lease, chạy tiếp câu lệnh.
- [ ] Giải thích kết quả; sửa để phiên bị cắt.

### E7. Kiểm thử `RotatingCredentials`
Viết unit test với `Clock` giả: chưa tới hạn; quá hạn; kho lỗi; `invalidate`.
- [ ] 4 test qua, không `Thread.sleep`.

## 🔴 L3 — Deep
### E8. 02:00, mọi app mất DB
```text
01:00 Vault sealed sau khi node khởi động lại (vá OS)
02:00 8/8 service: FATAL: role "v-orders-…" does not exist
02:04 on-call restart app → "Vault is sealed", app không khởi động
Cấu hình: default_ttl=1h, max_ttl=24h
```
1. Vì sao đúng một giờ sau mới hỏng? 2. Vì sao restart làm tệ hơn? 3. Khôi phục nhanh nhất? 4. Ba thay đổi để lần sau Vault chết 2 giờ mà đơn hàng vẫn chạy.
- [ ] Câu 4 có con số TTL và lý do.

<details><summary>Hint</summary>User đã biến mất trong khi Vault đang sealed: ai xóa? Xem lại dữ kiện: có thể role không bị xóa mà bị *hết hạn đăng nhập*, thông báo lỗi khi đó khác.</details>

## 🏆 Challenge
Cấu hình Hikari đổi credential không khởi động lại: dùng `HikariConfigMXBean.setUsername/setPassword` (hoặc `setCredentials`) và `softEvictConnections`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
