# SEC-08 · Bài tập — Audit log và bảo vệ dữ liệu cá nhân

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Log hay audit?
Ghi vào log ứng dụng, audit log, cả hai, hay không ghi: (a) query mất 3 giây; (b) nhân viên xem hồ sơ khách; (c) đổi email nhận sao kê; (d) đăng nhập sai mật khẩu; (e) mật khẩu mà người dùng vừa gõ sai; (f) job đêm đóng 40 tài khoản.

### E2. Sửa dòng audit
`2027-01-31 | system | UPDATE account | {"id":77,"limit":500000000,"ownerName":"…","phone":"…", … 40 trường}`. Kể bốn vấn đề và viết lại.

### E3. Chọn biện pháp
Chọn biện pháp trong §3.4 cho: (a) số thẻ thanh toán; (b) ngày sinh, chỉ dùng để chặn người dưới 18; (c) số căn cước, cần cho xác minh, 5 nhân viên được xem; (d) báo cáo số khách theo tỉnh.

### E4. Chuỗi nói gì?
Chuỗi 1.000 dòng, job kiểm báo "hỏng tại dòng 412". Kết luận nào đúng: (a) dòng 412 bị sửa; (b) dòng 411 bị sửa; (c) một dòng bị xóa giữa 411 và 412; (d) mọi dòng sau 412 đều bị sửa?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán năm tình huống ở §3.3 trước khi chạy.
- [ ] Bỏ phần ghi độ dài trong `mac(…)` rồi viết test chứng minh hai dòng khác nội dung có cùng mã.

<details><summary>💡 Hint</summary>`actor="ab", action="c"` và `actor="a", action="bc"`.</details>

### E6. Mốc neo
Viết `Anchor(sequence, mac)` và hàm kiểm: chuỗi hợp lệ *và* chứa đúng mốc.
- [ ] Test: cắt đuôi trước mốc thì bị bắt; ghi thêm sau mốc thì không báo nhầm.
- [ ] Nói được kẻ gian còn xóa được những dòng nào mà không lộ.

### E7. Bản đồ dữ liệu
Lấy Project 1 (hoặc một hệ bạn biết). Lập bảng mọi nơi chứa số điện thoại khách: nơi, mục đích, thời hạn, cách xóa.
- [ ] Ít nhất 8 nơi, gồm backup, log và một bên thứ ba.
- [ ] Đánh dấu nơi nào hiện *không có cách xóa*.

## 🔴 L3 — Deep

### E8. Kiểm toán gõ cửa
```text
Kiểm toán: tài khoản a-77 có hạn mức 500 triệu, hồ sơ duyệt chỉ 50 triệu.
audit_event: không có dòng ACCOUNT_LIMIT_CHANGED nào cho a-77.
Chuỗi HMAC: hợp lệ toàn bộ.  Mốc neo: có từ tuần trước, trước đó không có.
account.updated_at = 2027-01-31 22:14:03, updated_by = 'app_user'
WAL archive: còn đủ 60 ngày.  Log PostgreSQL: log_statement = 'none'.
VPN: 22:05–22:40 có hai quản trị viên đăng nhập. Mật khẩu app_user nằm trong wiki nội bộ.
```
1. Chuỗi HMAC hợp lệ. Vậy có loại trừ được việc log bị xóa không? Còn giả thuyết nào khác?
2. Bằng chứng còn lại nằm ở đâu, lấy ra thế nào mà không làm hỏng?
3. Vì sao không thể kết luận là người nào trong hai quản trị viên?
4. Đề xuất ba thay đổi để lần sau trả lời được trong 10 phút. Mỗi cái nói rõ nó chặn hay phát hiện.
5. Trong báo cáo, bạn viết gì về phần không biết?
- [ ] Không câu nào khẳng định điều dữ liệu trên không chứng minh được.

## 🏆 Challenge
**Gắn với:** Project 1. Thêm bảng audit cho hủy đơn và hoàn tiền, chuỗi niêm phong theo lô mỗi 5 giây, job kiểm hằng đêm. Đo thông lượng ghi đơn trước và sau.

---
➡️ Đáp án: [solutions.md](./solutions.md)
