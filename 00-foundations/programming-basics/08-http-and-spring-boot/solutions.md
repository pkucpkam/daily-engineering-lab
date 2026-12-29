# BASE-08 · Đáp án — HTTP và ứng dụng Spring Boot đầu tiên

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) 404. (b) 400. (c) 409. (d) 403, hoặc 404 nếu không muốn lộ là đơn đó tồn tại. (e) 500 hoặc 503. (f) 204. (g) 401.
</details>

### E2
<details><summary>Xem đáp án</summary>

`GET /orders/5` · `GET /customers/7/orders` · `POST /orders` · `POST /orders/5/cancel` (hủy là một việc nghiệp vụ có luật, rõ hơn `DELETE`) · `PATCH /customers/7`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Không hàm nào trong bốn class. Spring đổi JSON thành `NewBook` (constructor của record chạy), kiểm `@NotBlank`, thấy sai và ném `MethodArgumentNotValidException`; Spring dịch nó thành 400. Đây là điểm mạnh của việc kiểm ở cửa: code bên trong không bao giờ thấy dữ liệu sai.
</details>

### E4
<details><summary>Xem đáp án</summary>

Spring chỉ tạo một `CartService` cho mọi người, nên mọi người cộng vào cùng một tổng. Thêm nữa, `total += price` từ nhiều thread có thể mất lần cộng ([CONC-01](../../../01-software-engineering/concurrency/01-jmm-happens-before/README.md)). Lưu giỏ hàng theo người dùng, trong DB.
</details>

### E5
<details><summary>Xem đáp án</summary>

Repository: `update` trả `boolean`. Service: false thì ném `BookNotFoundException`. Controller không cần viết gì cho 404, vì bộ xử lý lỗi đã có. Đó là lợi ích của §3.6.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
String pattern = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
jdbc.sql("SELECT id, title, price FROM book WHERE lower(title) LIKE lower(?) ESCAPE '\\' ORDER BY id LIMIT 20").param(pattern)
```
Dấu `?` chặn injection nhưng không chặn ý nghĩa của `%` trong `LIKE`: hai chuyện khác nhau.
</details>

### E7
<details><summary>Xem đáp án</summary>

Thêm `UNIQUE` vào `title`. Service bắt `DuplicateKeyException`, ném `BookAlreadyExistsException`. Controller có thêm một `@ExceptionHandler` trả 409. Kiểm bằng `SELECT` trước rồi mới `INSERT` thì hai người cùng lúc vẫn lọt.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** *Bảo mật:* SQL injection qua giá trị; SQL injection qua **tên cột** `k`; sửa được mọi cột; không kiểm người gọi có quyền sửa id đó; trả về `SELECT *` gồm cả mật khẩu đã băm, và trả cả exception. *Đúng đắn:* trường `user` dùng chung mọi request; nhiều `UPDATE` không chung transaction; lỗi vẫn là 200; trả dữ liệu *cũ* kèm chữ OK. *Bảo trì:* mọi thứ trong một hàm; `Map` không kiểu, không validation; tiêm vào trường nên khó test; đường dẫn chứa động từ.

**2.** `{"id": 7, "role": "ADMIN"}`. Không cần kỹ thuật gì.

**3.** `PATCH /users/{id}` nhận `record ProfileChange(@NotBlank String name, @Pattern(regexp = "0\\d{9}") String phone)`; service kiểm `currentUser.id() == id` hoặc có quyền; repository chạy một câu `UPDATE users SET name = ?, phone = ? WHERE id = ?`; trả 200 kèm object không có mật khẩu, hoặc 404.

**4.** Ví dụ: "Vòng lặp này cho phép client đổi *bất kỳ* cột nào: gửi `{"id":7,"role":"ADMIN"}` là thành quản trị viên. Bạn thử nhận một record chỉ có `name` và `phone` nhé, mình có ví dụ ở `NewBook`." Nêu ba vấn đề nặng nhất trước, hẹn phần còn lại sau khi sửa xong: mười lăm nhận xét một lúc thì không ai đọc.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Request: động từ, đường dẫn, header, body. Response: mã trạng thái, header, body.
2. 400 dữ liệu sai; 401 chưa xác thực; 403 không có quyền; 404 không có; 409 xung đột trạng thái; 500 bug ở server. Trả 200 kèm lỗi làm client và công cụ giám sát tưởng là thành công.
3. Object nhận thứ nó cần từ ngoài thay vì tự tạo. Spring nhìn kiểu của tham số constructor và đưa bean tương ứng vào.
4. Chỉ có một object cho mọi request chạy đồng thời, nên dữ liệu người này lẫn sang người kia.
5. Service: đó là luật nghiệp vụ, phải đúng dù yêu cầu đến từ HTTP, từ file hay từ job.
</details>
