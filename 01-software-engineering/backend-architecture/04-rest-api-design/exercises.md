# ARCH-04 · Bài tập — REST API design

> Làm theo thứ tự. **Đừng mở [`solutions.md`](./solutions.md) trước khi tự làm xong.**
> Mỗi bài ghi rõ: Mục tiêu · Đầu vào · Yêu cầu · Tiêu chí đạt.

---

## Level 1 — Hiểu khái niệm

### E1. Sửa thiết kế URL
- **Mục tiêu:** mô hình hóa tài nguyên đúng.
- **Đầu vào:** API hiện tại của một hệ thống đặt sân thể thao:
  ```text
  POST /api/getBookings            (lấy danh sách)
  POST /api/createBooking
  POST /api/updateBookingTime
  GET  /api/deleteBooking?id=42
  POST /api/booking/42/doCancel
  GET  /api/customers/7/bookings/42/payments/3/refund   (thực hiện hoàn tiền)
  ```
- **Yêu cầu:** viết lại từng endpoint (method + URL + status code thành công). Chỉ ra endpoint nào nguy hiểm nhất và vì sao (gợi ý: crawler, prefetch của trình duyệt).
- **Tiêu chí đạt:** không còn động từ trong URL (trừ sub-resource hành động có lý do); không `GET` thay đổi trạng thái.

### E2. Status code
- **Mục tiêu:** chọn đúng code.
- **Đầu vào:** tình huống:
  1. Tạo đơn thành công.
  2. Body JSON sai cú pháp.
  3. `quantity: -2`.
  4. Đặt hàng sản phẩm đã ngừng bán (dữ liệu hợp lệ về định dạng).
  5. Token hết hạn.
  6. User A xem đơn của user B.
  7. Hủy đơn đã giao.
  8. Client gửi quá 100 req/phút.
  9. DB đang failover, thử lại sau 30 giây.
  10. Xuất báo cáo mất 5 phút.
  11. Sửa đơn với `If-Match: "3"` nhưng phiên bản hiện tại là 4.
- **Yêu cầu:** code + header kèm theo (nếu có).
- **Tiêu chí đạt:** ≥ 10/11; (6) có lập luận về 403 vs 404.

### E3. PUT, PATCH hay POST?
- **Mục tiêu:** chọn method theo ngữ nghĩa.
- **Đầu vào:**
  1. Cập nhật toàn bộ giờ mở cửa của cửa hàng (7 ngày).
  2. Đổi số điện thoại của khách.
  3. Tạo hóa đơn — server sinh số hóa đơn.
  4. Ghi nhận thiết bị IoT `dev-17` với cấu hình đầy đủ (id do thiết bị tự có).
  5. Duyệt (approve) một yêu cầu nghỉ phép.
  6. Thêm một tag vào mảng `tags` của sản phẩm (đã có 30 tag).
- **Yêu cầu:** method + URL + định dạng body; method nào idempotent?
- **Tiêu chí đạt:** đúng 6/6; (6) chỉ ra giới hạn của JSON Merge Patch với mảng.

### E4. Kịch bản retry
- **Mục tiêu:** hiểu idempotency key qua dòng thời gian.
- **Đầu vào:** client gửi `POST /orders` với `Idempotency-Key: K` lúc t=0; server mất 400ms để xử lý; client timeout ở 300ms và retry ngay lúc t=300ms với cùng key; rồi lần nữa lúc t=900ms.
- **Yêu cầu:** server trả gì cho mỗi request (lần đầu, t=300, t=900)? Nếu lần retry t=900 đổi `amount` thì sao? Nếu client sinh key **mới** cho mỗi lần retry thì sao?
- **Tiêu chí đạt:** chỉ ra 409 ở t=300, phát lại 201 ở t=900, 422 nếu đổi body, đơn trùng nếu đổi key.

---

## Level 2 — Áp dụng

### E5. Chạy lab
- **Mục tiêu:** thấy idempotency và pagination hoạt động.
- **Đầu vào:** [lab/](./lab/README.md) bước 1–3.
- **Yêu cầu:**
  1. Chạy `OrdersApiTest`, đọc từng test; ghi lại `charges` trong hai kịch bản có/không có key.
  2. Chạy `PaginationDemo`. Giải thích vì sao offset trùng đúng `ord_000004`.
  3. Khởi động API thật và tự gọi bằng `curl`: tạo đơn có key, gửi lại, đổi body, xem header `Idempotent-Replayed`.
- **Tiêu chí đạt:** bảng kết quả + giải thích (2) bằng vị trí phần tử.

### E6. Cursor pagination có bộ lọc
- **Mục tiêu:** mở rộng cursor cho bộ lọc.
- **Đầu vào:** `GET /orders?limit=&cursor=` trong lab.
- **Yêu cầu:** thêm `status` filter. Cursor phải gắn với bộ lọc: dùng cursor của `status=PLACED` cho `status=CANCELLED` → 400. Viết SQL PostgreSQL tương ứng và index cần có. Viết test.
- **Tiêu chí đạt:** test xanh; SQL dùng row-value comparison; index `(status, created_at DESC, id DESC)` có giải thích.

### E7. Chống lost update bằng ETag
- **Mục tiêu:** optimistic concurrency qua HTTP.
- **Đầu vào:** hai nhân viên CSKH cùng mở đơn, cùng sửa `note`.
- **Yêu cầu:** cài `GET /orders/{id}` trả `ETag` (version); `PATCH` bắt buộc `If-Match`: thiếu → 428, sai version → 412, đúng → 200 + `ETag` mới. Viết test tái hiện hai người sửa đồng thời: người thứ hai nhận 412.
- **Tiêu chí đạt:** test xanh cho cả 3 nhánh.

---

## Level 3 — Tình huống thực tế

### E8. Thiết kế API thanh toán chịu lỗi mạng
- **Mục tiêu:** thiết kế end-to-end một luồng có tiền, chịu retry ở mọi tầng.
- **Đầu vào:**
  - App mobile → API Gateway (timeout 10s, **tự retry 1 lần với lỗi 502/503/504**) → `checkout-service` → cổng thanh toán đối tác (hỗ trợ header `Idempotency-Key`, p99 3s, đôi khi timeout).
  - Yêu cầu nghiệp vụ: không bao giờ trừ tiền 2 lần; khách luôn thấy trạng thái cuối cùng của đơn; đối soát cuối ngày với đối tác.
- **Yêu cầu:**
  1. Thiết kế endpoint(s) cho app: method, URL, header, status code cho các nhánh (thành công, thẻ bị từ chối, đối tác timeout, request trùng đang xử lý).
  2. Mô tả dòng thời gian khi gateway retry vì `checkout-service` trả 504 sau 10s (trong khi thanh toán ở đối tác **đã** thành công).
  3. Key nào truyền xuống đối tác? Lưu idempotency ở đâu, cùng transaction với gì?
  4. Khi đối tác timeout: trả gì cho app, app làm gì tiếp theo, hệ thống làm gì để biết kết quả thật?
- **Tiêu chí đạt:** thiết kế có idempotency ở cả hai chặng, trạng thái `PENDING` + endpoint truy vấn trạng thái (hoặc 202 + polling), cơ chế đối soát; không có điểm nào trừ tiền 2 lần.

---

## 🏆 Challenge (tùy chọn)

- Chuyển `IdempotencyStore` sang bảng PostgreSQL `idempotency_keys(key, client_id, request_hash, state, status, body jsonb, created_at)` với `INSERT … ON CONFLICT DO NOTHING RETURNING`, ghi cùng transaction với `orders`. Viết test chứng minh khi transaction tạo đơn rollback, key cũng biến mất.
- Viết tài liệu OpenAPI 3.1 cho API orders (header `Idempotency-Key`, response 409/422 dạng `application/problem+json`, cursor pagination) — chuẩn bị cho [ARCH-05](../05-error-model-versioning/README.md).

---
➡️ Đáp án: [solutions.md](./solutions.md)
