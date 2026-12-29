# ARCH-16 · Bài tập — Multi-tenancy: một hệ thống, nhiều khách hàng

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Chọn mô hình
(a) Ứng dụng quản lý quán ăn, 20.000 quán, gói rẻ. (b) Phần mềm lõi cho 6 ngân hàng, mỗi bên đòi kiểm toán riêng. (c) Hệ nhân sự 150 công ty, mỗi công ty muốn thêm vài cột riêng. (d) Công cụ nội bộ, một công ty, 12 chi nhánh.

### E2. Tin được không?
Nguồn nào đủ để quyết định tenant: (a) header `X-Tenant-Id`; (b) subdomain; (c) claim `org_id` trong JWT đã kiểm chữ ký; (d) `tenantId` trong body; (e) bảng thành viên tra theo user id đã xác thực?

### E3. Tìm chỗ rò
```java
@Cacheable("dashboard") public Dashboard load(long userDashboardId) { … }
@Async public void exportReport() { repository.findAll(); }
```
Mỗi hàm có thể sai thế nào trong hệ multi-tenant?

### E4. Thiết kế khóa
Bảng `invoice(id, tenant_id, invoice_no, customer_id)`. Viết khóa chính, unique cho số hóa đơn, khóa ngoại tới `customer`. Mỗi cái chặn được lỗi gì?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán số dòng cho sáu test trước khi chạy.
- [ ] Bỏ `NULLIF` trong policy: test nào đỏ, và vì sao test đếm *đầu tiên* trên connection mới vẫn xanh?

### E6. Chủ bảng
Thêm test: tạo role `migrator` sở hữu bảng, ứng dụng nối bằng chính role đó. Đếm trước và sau `FORCE ROW LEVEL SECURITY`.
- [ ] Hai con số khác nhau và bạn giải thích được vì sao superuser thì không đổi.

<details><summary>💡 Hint</summary>`ALTER TABLE invoice OWNER TO migrator`. Chưa đặt tenant thì sau `FORCE` phải thấy mấy dòng?</details>

### E7. Hàng đợi công bằng
Viết hàm chọn việc tiếp theo từ hàng gồm nhiều tenant sao cho không ai chờ quá lâu khi một khách đẩy 10.000 việc.
- [ ] Test: khách A có 10.000 việc, B thêm 1 việc sau cùng; B được làm trong 2 lượt.
- [ ] Nêu được nhược điểm khi mọi khách chỉ có một việc.

<details><summary>💡 Hint</summary>Một hàng cho mỗi tenant, và một vòng xoay các tenant đang có việc.</details>

## 🔴 L3 — Deep

### E8. "Thỉnh thoảng tôi thấy hóa đơn của công ty khác"
```text
4 khách báo trong 2 tuần. Tải lại trang thì hết. Không tái hiện được ở staging (1 instance, pool 5).
Production: 6 instance, HikariCP 20, PgBouncer transaction pooling, deploy cách đây 16 ngày.
Commit trong đợt deploy: "perf: set tenant once per connection instead of every query"
  connection.createStatement().execute("SET app.tenant_id = '" + tenant + "'");
RLS bật trên 71/83 bảng. App nối bằng user app_owner (chủ bảng, FORCE chưa bật).
Code vẫn có WHERE tenant_id = ? ở "hầu hết" truy vấn.
```
1. Giải thích cơ chế, gồm vai trò của PgBouncer. Vì sao staging không thấy?
2. Với cấu hình này, RLS có đang chặn gì không? Vậy truy vấn nào thực sự lộ?
3. Việc đầu tiên bạn làm là gì, trước cả khi sửa code?
4. Sửa: liệt kê thay đổi ở code, DB, test. Thứ tự triển khai để không làm hệ ngừng.
5. Làm sao xác định *ai đã thấy dữ liệu của ai* trong 16 ngày qua?
- [ ] Câu 4 có bước kiểm chứng rằng RLS thật sự hoạt động với user của ứng dụng.

## 🏆 Challenge
**Gắn với:** Project 1. Biến hệ đặt hàng thành nền tảng cho nhiều người bán. Thêm tenant, RLS, rate limit theo người bán, và một test chạy 4 luồng xen kẽ hai tenant trên pool 2 connection mà không lẫn dòng nào.

---
➡️ Đáp án: [solutions.md](./solutions.md)
