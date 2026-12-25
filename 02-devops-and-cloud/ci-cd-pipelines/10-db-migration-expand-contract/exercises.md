# CICD-10 · Bài tập — Migration an toàn

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. An toàn một bước?
(a) `ADD COLUMN note text`; (b) `DROP COLUMN fax`; (c) `ADD COLUMN created timestamptz DEFAULT now()`; (d) `ALTER COLUMN qty TYPE bigint`; (e) `CREATE INDEX`; (f) `ADD FOREIGN KEY`. Với mỗi câu: mã cũ sống không, khóa bao lâu trên 50 triệu dòng?

### E2. Sắp thứ tự
Đổi kiểu `orders.id` int → bigint. Liệt kê các bước ở mức ý.

### E3. Đọc hiện trạng
```text
pid  age     blocked_by  query
101  00:14   {}          SELECT ... FROM orders (báo cáo)
205  00:03   {101}       ALTER TABLE orders ADD COLUMN x int
311  00:03   {205}       SELECT * FROM orders WHERE id=1
...  (240 dòng giống 311)
```
Chuyện gì đang xảy ra? Kết thúc pid nào, vì sao?

### E4. Vì sao sai
"Chúng tôi viết undo script cho mọi migration nên rollback an toàn."

## 🟡 L2 — Apply
### E5. Hàng đợi khóa
Làm [lab phần A](./lab/README.md).
- [ ] Bảng thời gian chờ có và không có `lock_timeout`.

### E6. Đổi tên cột
Làm lab phần B.
- [ ] Bộ tạo tải chạy suốt; 0 lỗi; số dòng lệch = 0 trước khi đọc cột mới.

### E7. NOT NULL
Thêm `NOT NULL` cho một cột trên bảng 5 triệu dòng, so `SET NOT NULL` thẳng với cách ba bước.
- [ ] Đo thời gian giữ `ACCESS EXCLUSIVE` ở cả hai.

## 🔴 L3 — Deep
### E8. Tổng tiền sai ở 214 đơn
```text
10:00 V8 thêm total_amount · 10:02 job backfill chạy (xong 10:20) · 10:05 bắt đầu rolling v2 (ghi hai)
10:31 rolling xong (một node chậm) · 11:00 deploy v3 (đọc total_amount)
11:20 khách báo tổng tiền trống hoặc cũ: 214 đơn
```
1. 214 đơn này được ghi khi nào, bởi ai? 2. Hai kiểu sai ("trống" và "cũ") sinh ra thế nào? 3. Sửa dữ liệu bằng một câu SQL; điều kiện nào phải đúng trước khi chạy? 4. Bước kiểm nào đã chặn được v3?
- [ ] Có dòng thời gian và câu SQL.

## 🏆 Challenge
Đưa squawk (hoặc script tự viết) vào CI: chặn `RENAME`, `CREATE INDEX` thiếu `CONCURRENTLY`, DDL thiếu `lock_timeout`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
