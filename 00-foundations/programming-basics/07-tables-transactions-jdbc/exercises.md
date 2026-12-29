# BASE-07 · Bài tập — Thiết kế bảng, transaction và JDBC

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Tách bảng
`enrollment(student_name, student_email, course_name, teacher_name, grade)`. Chỉ ra ba vấn đề, rồi tách thành các bảng có khóa.

### E2. Chọn ràng buộc
(a) Mỗi đơn phải thuộc một khách có thật. (b) Mã giảm giá không trùng. (c) Số lượng lớn hơn 0. (d) Ngày kết thúc không trước ngày bắt đầu. (e) Mỗi khách đánh giá mỗi sản phẩm một lần.

### E3. Lặp có lý do?
Lưu tên khách trong hóa đơn đã phát hành. Lặp sai hay lặp đúng?

### E4. Kết quả là gì?
An có 100. Chạy `transfer("An", "Bình", 30)`; tiến trình bị tắt ngay sau câu `UPDATE` đầu. Bật lại, An còn bao nhiêu: (a) có transaction, (b) không có?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán số dư ở năm test trước khi chạy.
- [ ] Bỏ `connection.rollback()`: test có đỏ không? Giải thích.

<details><summary>💡 Hint</summary>Connection bị đóng khi chưa commit thì sao? Đọc tài liệu của `Connection.close()`.</details>

### E6. Thêm lịch sử
Thêm bảng `transfer_log(id, from_owner, to_owner, amount, at)`. Mỗi lần chuyển thành công ghi một dòng.
- [ ] Chuyển hỏng thì không có dòng nào. Có test.

<details><summary>💡 Hint</summary>Cùng `connection`, trước `commit`.</details>

### E7. Không trùng email
Viết `register(email)` trả về "đã có tài khoản" thay vì ném lỗi khi trùng, *kể cả khi hai người bấm cùng lúc*.
- [ ] Test với hai thread cùng đăng ký một email: đúng một người thành công.

<details><summary>💡 Hint</summary>`INSERT … ON CONFLICT DO NOTHING` và số dòng trả về.</details>

## 🔴 L3 — Deep

### E8. Tổng ví không khớp
```java
void pay(long orderId, String owner, long amount) throws SQLException {
    Connection c = dataSource.getConnection();
    c.setAutoCommit(false);
    long balance = balanceOf(owner);                       // dùng connection KHÁC
    if (balance < amount) return;
    update(c, "UPDATE wallet SET balance = " + (balance - amount) + " WHERE owner = '" + owner + "'");
    update(c, "UPDATE orders SET status = 'PAID' WHERE id = " + orderId);
    c.commit();
    c.close();
}
```
Triệu chứng: thỉnh thoảng khách trả hai đơn mà chỉ bị trừ một. Sau vài giờ ứng dụng treo.
1. Giải thích triệu chứng thứ nhất bằng một dòng thời gian hai request.
2. Hai con đường nào làm connection không được trả lại?
3. Kể thêm hai lỗi khác.
4. Viết lại.
- [ ] Bản mới không cần đọc số dư trước.

## 🏆 Challenge
Thiết kế bảng cho phòng khám: bác sĩ, bệnh nhân, lịch hẹn. Luật: một bác sĩ không có hai lịch chồng nhau. Tìm hiểu `EXCLUDE USING gist` để **DB** giữ luật này.

---
➡️ Đáp án: [solutions.md](./solutions.md)
