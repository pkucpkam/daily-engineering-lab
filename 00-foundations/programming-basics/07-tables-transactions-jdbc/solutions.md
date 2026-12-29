# BASE-07 · Đáp án — Thiết kế bảng, transaction và JDBC

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Đổi email phải sửa nhiều dòng; hai sinh viên trùng tên không phân biệt được; khóa học chưa ai đăng ký thì không ghi được. Tách: `student(id, name, email UNIQUE)`, `teacher(id, name)`, `course(id, name, teacher_id)`, `enrollment(student_id, course_id, grade, PRIMARY KEY (student_id, course_id))`.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) `REFERENCES` + `NOT NULL` (thiếu `NOT NULL` thì đơn không có khách vẫn qua). (b) `UNIQUE`. (c) `CHECK (quantity > 0)`. (d) `CHECK (ends_on >= starts_on)`. (e) `UNIQUE (customer_id, product_id)`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Lặp đúng: hóa đơn là chứng từ, phải giữ tên *lúc phát hành* dù khách đổi tên sau này. Bảng khách giữ tên hiện tại. Hai sự thật khác nhau.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) 100: chưa commit nên DB bỏ. (b) 70, Bình vẫn 0: câu đầu đã tự commit.
</details>

### E5
<details><summary>Xem đáp án</summary>

70/30 · 100 · 70 và 0 · 100 · rỗng và 2.

Bỏ `rollback()`: đặc tả JDBC nói đóng connection khi transaction còn mở thì kết quả *tùy bản cài đặt*. Với PostgreSQL, đóng đường dây thì server bỏ transaction, nên test thường vẫn xanh. Đừng dựa vào điều đó: có driver commit khi đóng, và với pool thì connection không đóng thật. Luôn rollback tường minh.
</details>

### E6
<details><summary>Xem đáp án</summary>

Chèn `INSERT INTO transfer_log …` bằng cùng `connection`, giữa câu cộng tiền và `commit()`. Dùng connection khác là một transaction khác: lịch sử có thể ghi mà tiền không chuyển.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
int added = insert("INSERT INTO account (email) VALUES (?) ON CONFLICT (email) DO NOTHING", email);
return added == 1 ? CREATED : ALREADY_EXISTS;
```
`SELECT` trước rồi `INSERT` thì hai người cùng thấy "chưa có". Chuẩn hóa email (chữ thường, bỏ khoảng trắng) trước khi ghi, nếu không `An@x.vn` và `an@x.vn` là hai tài khoản.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Số dư 100. Request 1 đọc 100, request 2 đọc 100. Request 1 ghi `100 − 60 = 40`. Request 2 ghi `100 − 50 = 50`, đè lên. Trả 110 mà chỉ bị trừ 50. Gọi là *lost update*.

**2.** `return` khi không đủ tiền, và bất kỳ exception nào: `c.close()` nằm ở cuối nên bị bỏ qua. Pool cạn dần rồi treo.

**3.** Nối chuỗi `owner` vào SQL; `balanceOf` mượn connection thứ hai trong khi đang giữ cái thứ nhất (đủ nhiều request cùng lúc là khóa lẫn nhau); không có `rollback`; không kiểm đơn đã trả chưa nên trả hai lần được; không kiểm số dòng bị đổi.

**4.**
```java
try (Connection c = dataSource.getConnection()) {
    c.setAutoCommit(false);
    try {
        int orders = update(c, "UPDATE orders SET status = 'PAID' WHERE id = ? AND status = 'NEW'", orderId);
        if (orders != 1) throw new IllegalStateException("Đơn không ở trạng thái chờ trả");
        int wallets = update(c, "UPDATE wallet SET balance = balance - ? WHERE owner = ? AND balance >= ?", amount, owner, amount);
        if (wallets != 1) throw new IllegalStateException("Không đủ tiền hoặc không có ví");
        c.commit();
    } catch (SQLException | RuntimeException e) {
        c.rollback();
        throw e;
    }
}
```
DB vừa kiểm vừa trừ trong *một* câu lệnh, trên giá trị mới nhất. Hai request thì cái sau phải chờ cái trước.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Số điện thoại là sự thật về khách, lặp ra thì sẽ lệch nhau. Giá lúc mua là sự thật về lần mua đó, khác với giá hiện tại.
2. Hai request cùng lúc đều thấy chưa có; script và ứng dụng khác không đi qua code của bạn. Chỉ DB thấy hết.
3. Mỗi câu lệnh tự commit. Câu trừ đã commit, câu cộng hỏng thì không gì hoàn lại.
4. Câu lệnh được phân tích trước, giá trị gửi riêng, nên nội dung người dùng gõ không thể đổi cấu trúc câu lệnh.
5. Không báo lỗi, chỉ trả về 0 dòng. Code phải kiểm số dòng và coi 0 là thất bại khi mong đợi 1.
</details>
