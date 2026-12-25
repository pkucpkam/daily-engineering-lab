# SEC-01 · Đáp án — OWASP Top 10

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) A05. (b) A02: hash nhanh, không salt. (c) A01, mass assignment. (d) A10 SSRF, tới metadata của cloud, lấy credential. (e) A06, là đường dẫn tới A08. (f) A09.
</details>

### E2
<details><summary>Xem đáp án</summary>

a: kiểm tra `uid` nhưng `oid` có thể của người khác: dùng `findByIdAndCustomerId(oid, uid)`. b: chỉ kiểm tra phần tử đầu; kiểm tra tất cả hoặc `UPDATE … WHERE id = ANY(?) AND customer_id = ?` rồi so số dòng. c: tham số ghi đè danh tính: bỏ hẳn tham số.
</details>

### E3
<details><summary>Xem đáp án</summary>

401; 403 (chức năng admin không phải bí mật); 404; 404. Hai cái cuối phải giống hệt nhau, kể cả body và thời gian.
</details>

### E4
<details><summary>Xem đáp án</summary>

Actuator chỉ `health` và cổng quản trị riêng; tắt stack trace; CORS theo danh sách; Swagger/H2 console tắt; secret không nằm trong file đóng gói; profile đúng, không `ddl-auto=update`; cookie `Secure`, `HttpOnly`; header HSTS.
</details>

### E5
<details><summary>Xem đáp án</summary>

Xem danh sách trong `<details>` cuối [lab/README.md](./lab/README.md).
</details>

### E6
<details><summary>Xem đáp án</summary>

Lấy `handlerMapping.getHandlerMethods()`, lọc pattern có `{`, tra trong `Map<String, Supplier<Object[]>>` mẫu dữ liệu; thiếu → `fail("Thêm mẫu cho " + pattern)`. Danh sách miễn trừ phải kèm lý do trong code.
</details>

### E7
<details><summary>Xem đáp án</summary>

```sql
ALTER TABLE orders ENABLE ROW LEVEL SECURITY;
CREATE POLICY own ON orders USING (customer_id = nullif(current_setting('app.customer_id', true), '')::bigint);
```
Bẫy: `SET` (không LOCAL) còn lại trên connection trong pool → người sau thấy dữ liệu người trước. Chủ sở hữu bảng và superuser *bỏ qua* RLS: app phải dùng role khác, hoặc `FORCE ROW LEVEL SECURITY`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. A01 (IDOR), A09 (không phát hiện), A04 (mã đoán được, nhãn chứa quá nhiều dữ liệu).
2. Khóa tài khoản/thu hồi token; chặn endpoint cho người ngoài đối tác vận chuyển; **sao chép log** ra nơi không sửa được, giữ nguyên; xác định thời điểm bắt đầu; báo quản lý và bộ phận pháp chế. Không xóa tài khoản, không tự liên hệ người đó.
3. Họ đăng nhập hợp lệ và đi chậm. Rate limit chống quá tải, không chống dò kiên nhẫn.
4. Đúng: query theo quyền (`shipment.carrier_id = :carrier` hoặc `customer_id`). Trông có vẻ đúng: đổi trackingId thành ngẫu nhiên, hạ rate limit, CAPTCHA, ẩn nút.
5. Số *đối tượng khác nhau* mỗi tài khoản mỗi ngày; id tuần tự; truy cập đơn không thuộc mình (sau khi vá: 404 tăng). Người thật xem vài chục đơn.
6. Pháp chế/bảo vệ dữ liệu (thời hạn thông báo), truyền thông, chăm sóc khách, đối tác. Ước lượng: 214.000 × 96% ≈ 205.000 lần thành công; số khách = `count(distinct customer_id)` khi nối trackingId trong log với bảng shipment. Đừng dùng số lần gọi làm số khách.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Dùng định danh từ client mà không kiểm tra quyền trên đối tượng. Body, id lồng, theo lô, mass assignment, export.
2. Nó không biết quy tắc sở hữu của nghiệp vụ.
3. Lộ qua link, log, API khác; khó đoán khác với không được phép.
4. Chứa mọi thứ trong heap: token, mật khẩu, dữ liệu khách.
5. 403 xác nhận đối tượng tồn tại.
</details>
