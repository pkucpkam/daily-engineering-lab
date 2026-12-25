# AWS-04 · Bài tập — RDS

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính năng nào cứu?
(a) AZ mất điện; (b) `DROP TABLE orders` lúc 14:32; (c) báo cáo làm chậm trang chủ; (d) tài khoản AWS bị chiếm; (e) nâng PostgreSQL 14 → 16; (f) đĩa còn 3%.

### E2. Đếm connection
DB 4 GB. App 4 instance, HPA/ASG tới 10, pool 20, rolling deploy thêm 25%. Đủ không? Pool nên là bao nhiêu?

### E3. Dòng thời gian failover
DB failover mất 70 giây. App không có `socketTimeout`, 20 kết nối đều đang chờ kết quả lúc máy cũ chết. Kể chuyện gì xảy ra ở giây 0, 70, 100, 900. Thêm `socketTimeout=30` thì sao?

### E4. RPO/RTO
Với Multi-AZ, replica khác vùng (lag 5 giây), PITR (khôi phục 90 phút): ghi RPO, RTO của từng cái cho "mất cả vùng" và "xóa nhầm".

## 🟡 L2 — Apply
### E5. Failover thật
Làm [lab/](./lab/README.md).
- [ ] Số giây lỗi với cấu hình mặc định và cấu hình đã chỉnh.

### E6. Khôi phục thật
Ghi 1 dòng mỗi 5 giây; "lỡ tay" xóa bảng lúc T; PITR về T − 10 giây.
- [ ] Thời gian khôi phục; các bước để app chuyển sang; dữ liệu sau T làm thế nào.

### E7. Đọc wait event
Tạo tranh chấp khóa bằng hai phiên; tìm nó trong Performance Insights hoặc `pg_stat_activity`.
- [ ] Từ biểu đồ tới đúng câu SQL giữ khóa.

## 🔴 L3 — Deep
### E8. Đĩa đầy lúc 3 giờ sáng
```text
gp3 200 GB, không autoscaling. Còn 0 GB lúc 03:12, trạng thái: storage-full
Dữ liệu bảng: 61 GB. pg_wal: 118 GB
pg_replication_slots: slot "debezium_shop" active=false, restart_lsn cách hiện tại 118 GB
Debezium bị gỡ 9 ngày trước. Alert FreeStorageSpace < 5% gửi vào kênh không ai đọc
```
1. Vì sao WAL không được dọn? 2. Cứu hệ trong 15 phút: các bước. 3. Vì sao "tăng đĩa" trước, và giá dài hạn của nó? 4. Phòng ngừa ở ba tầng: DB, giám sát, quy trình. 5. Alert nào sẽ báo từ *ngày đầu tiên*?
- [ ] Có `max_slot_wal_keep_size` và đánh đổi của nó.

## 🏆 Challenge
Nâng bản lớn bằng Blue/Green: viết runbook, tiêu chí chuyển, tiêu chí quay lại.

---
➡️ Đáp án: [solutions.md](./solutions.md)
