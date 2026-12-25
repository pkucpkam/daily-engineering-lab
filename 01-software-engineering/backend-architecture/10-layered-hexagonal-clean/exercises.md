# ARCH-10 · Bài tập — Layered, Hexagonal, Clean Architecture

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đọc import
Class nào vi phạm dependency rule, vì sao?
1. `order.domain.Order` import `java.time.Instant`.
2. `order.domain.Order` import `jakarta.persistence.Entity`.
3. `order.application.PlaceOrder` import `order.adapter.postgres.PostgresOrders`.
4. `order.adapter.web.OrderController` import `order.application.PlaceOrder`.
5. `order.domain.Orders` (interface) import `org.springframework.data.domain.Page`.
6. `order.application.PlaceOrder` import `org.springframework.transaction.annotation.Transactional`.

### E2. Đặt code vào đúng chỗ
Xếp vào domain / application / adapter web / adapter khác: (a) "đơn đã giao không hủy được"; (b) đổi JSON thành command; (c) mở transaction, lấy đơn, gọi `cancel()`, lưu; (d) câu `INSERT`; (e) làm tròn thuế; (f) map `OrderAlreadyShipped` → 409; (g) gửi email sau khi hủy.

### E3. Đúng hay sai, giải thích
1. Hexagonal cho phép đổi PostgreSQL sang MongoDB mà không ảnh hưởng gì.
2. Mọi interface đều là port.
3. Domain object không được ném exception.
4. Layered không thể test nghiệp vụ nếu không có DB.

### E4. Chọn kiến trúc
Cho từng module, chọn và nêu hai lý do: (a) quản lý danh mục tỉnh/thành; (b) tính lãi và phí trả chậm, quy định đổi mỗi quý; (c) dashboard chỉ đọc; (d) nhận đơn từ web, file Excel và API đối tác; (e) công cụ nội bộ chạy một lần để chuyển dữ liệu.

## 🟡 L2 — Apply
### E5. Tách lõi
Lấy đoạn code layered ở README §4.1. **Từng bước:** (1) tô ba màu; (2) viết test cho quy tắc giảm giá *trước*: VIP trên/dưới/đúng bằng ngưỡng, khách thường; (3) tách `DiscountPolicy`; (4) định nghĩa port; (5) viết adapter in-memory; (6) viết test cho `PlaceOrder`.
- [ ] Test chạy không cần Spring, tổng dưới 1 giây.
- [ ] Trường hợp *đúng bằng* 2 triệu có test, và bạn ghi lại đã hỏi/giả định gì về nghiệp vụ.

### E6. Contract test
Viết lớp trừu tượng `OrdersContract` có `abstract Orders create()`, ≥ 4 test: lưu rồi tìm; tìm không có; lưu đè; sửa object sau khi lưu mà không gọi `save` thì bản lưu không đổi. Chạy cho `InMemoryOrders`.
- [ ] Test cuối cùng đỏ ở bản HashMap ngây thơ; bạn sửa được và giải thích vì sao điều đó quan trọng.

### E7. Khóa ranh giới bằng máy
Viết ba quy tắc ArchUnit: domain không phụ thuộc adapter/framework; adapter web không gọi adapter postgres; không có vòng phụ thuộc giữa các package con.
- [ ] Cố ý vi phạm từng quy tắc, chụp lại thông báo lỗi.

## 🔴 L3 — Deep
### E8. Kiến trúc nghi lễ
Một đội 4 người, 6 tháng tuổi, 38 API, 34 trong đó là CRUD. Họ áp dụng Clean Architecture đầy đủ: thêm một trường `note` cho khách hàng phải sửa 9 file; 61 interface có đúng một cài đặt; test chủ yếu là mock kiểm tra mapping; tốc độ giao việc giảm một nửa. 4 API còn lại là tính giá và khuyến mãi, có 23 bug trong quý. Trưởng nhóm muốn "bỏ hết, quay về layered".
1. Chẩn đoán: vấn đề là kiến trúc hay cách áp dụng? 2. Đề xuất cho 34 API và 4 API, kèm tiêu chí. 3. Kế hoạch chuyển đổi không dừng giao tính năng. 4. Viết một ADR ≤ 1 trang.
- [ ] Đề xuất có cách đo thành công sau 2 tháng.

## 🏆 Challenge
Áp dụng cho use case đặt đơn của Project 1, thêm ArchUnit vào CI.

---
➡️ Đáp án: [solutions.md](./solutions.md)
