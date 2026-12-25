# SEC-01 · Bài tập — OWASP Top 10

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Gắn nhãn
(a) `/actuator/env` mở công khai. (b) Mật khẩu lưu `SHA-1(password)`. (c) `PUT /users/me` nhận `{"role":"ADMIN"}`. (d) Tính năng "nhập ảnh từ URL" gọi được `http://169.254.169.254/`. (e) commons-collections 3.2.1. (f) Không ai biết có 40.000 lần đăng nhập sai đêm qua.

### E2. Tìm IDOR
Đoạn nào có lỗi, vì sao?
```java
@GetMapping("/users/{uid}/orders/{oid}")
Order a(@PathVariable long uid, @PathVariable long oid, Principal p) { check(p, uid); return orders.findById(oid).orElseThrow(); }

@PostMapping("/orders/cancel")
void b(@RequestBody List<Long> ids, Principal p) { check(p, orders.findById(ids.get(0)).orElseThrow()); ids.forEach(orders::cancel); }

@GetMapping("/me/orders")
List<Order> c(@RequestParam(required = false) Long customerId, Principal p) { return orders.findByCustomer(customerId != null ? customerId : idOf(p)); }
```

### E3. 401, 403, 404
Chọn mã và lý do: chưa đăng nhập; đăng nhập rồi nhưng không phải admin gọi `/admin`; xem đơn của người khác; đơn không tồn tại.

### E4. Mặc định
Nêu năm cấu hình phải kiểm tra trước khi một app Spring Boot ra internet.

## 🟡 L2 — Apply
### E5. App lỗ hổng
Làm [lab/](./lab/README.md).
- [ ] Danh sách lỗ hổng, cách khai thác, bản vá, test.

### E6. Test tự động cho mọi endpoint
Viết test liệt kê endpoint có biến đường dẫn, gọi bằng người dùng B với id của A.
- [ ] Endpoint mới chưa khai báo dữ liệu mẫu làm test đỏ.

### E7. Row-level security
Bật RLS cho bảng `orders` theo `current_setting('app.customer_id')`; đặt biến đầu mỗi transaction bằng `SET LOCAL`.
- [ ] Chứng minh một query quên `WHERE` vẫn không lộ. Nêu bẫy với connection pool và với chủ sở hữu bảng.

## 🔴 L3 — Deep
### E8. Điều tra rò rỉ
```text
Khách báo: đối tác có danh sách đơn hàng của họ.
Log 7 ngày: user 88213 gọi GET /api/v1/shipments/{trackingId}/label 214.000 lần, 200 OK 96%, đều đặn 2 req/s
trackingId = "SP" + 9 chữ số tăng dần. Nhãn PDF có tên, địa chỉ, số điện thoại
Endpoint viết 2 năm trước cho app đối tác vận chuyển; yêu cầu đăng nhập. Rate limit 10 req/s
Không alert nào kêu
```
1. Phân loại theo Top 10 (nhiều nhóm). 2. Việc phải làm trong giờ đầu, kèm bảo toàn chứng cứ. 3. Vì sao rate limit và đăng nhập không giúp? 4. Bản vá đúng và bản vá "trông có vẻ đúng". 5. Phát hiện sớm bằng tín hiệu nào? 6. Ngoài kỹ thuật, cần ai?
- [ ] Có ước lượng số khách bị ảnh hưởng và cách tính.

## 🏆 Challenge
Làm 5 lab "Access control vulnerabilities" của PortSwigger Academy, mỗi lab viết 3 dòng: lỗi, khai thác, cách vá trong Spring.

---
➡️ Đáp án: [solutions.md](./solutions.md)
