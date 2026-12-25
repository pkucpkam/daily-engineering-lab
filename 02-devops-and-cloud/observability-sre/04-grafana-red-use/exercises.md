# OBS-04 · Bài tập — RED, USE và dashboard

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. RED hay USE?
Pool Redis; API `/orders`; consumer Kafka; ổ đĩa của PostgreSQL; cổng thanh toán đối tác; executor nội bộ.

### E2. U hay S?
CPU 95%; load average 20 trên 4 core; 10/10 kết nối đang dùng; 14 thread chờ kết nối; đĩa đầy 80%; lag 40.000.

### E3. Loại ô
Trong 8 ô, giữ 4 cho sự cố: tổng request từ đầu năm; tỉ lệ thành công 5 phút; số class đã nạp; p99 có đường SLO; phiên bản đang chạy theo thời gian; CPU trung bình cluster; pending của pool; số dòng log.

### E4. Đọc
p50 giảm từ 80 xuống 6 ms, rps không đổi, sau deploy. Tin tốt?

## 🟡 L2 — Apply
### E5. RED as code
Làm [lab/](./lab/README.md).
- [ ] Xóa container Grafana, chạy lại, dashboard còn nguyên.

### E6. USE
Vẽ bảng USE cho JVM + Hikari + Tomcat của service bạn; tìm metric Micrometer cho từng ô.
- [ ] Không ô saturation nào trống.

### E7. Dọn
Liệt kê dashboard không có lượt xem 90 ngày (hoặc theo cảm nhận) và quyết định cho 10 cái.
- [ ] Mỗi cái: giữ/gộp/xóa và lý do.

## 🔴 L3 — Deep
### E8. 25 phút trên dashboard sai
```text
02:00 cảnh báo p99 orders 8 s
02:00–02:25 người trực nhìn "Orders overview": CPU 30% xanh, heap 45% xanh, rps bình thường, DB CPU 20% xanh
02:25 người thứ hai mở metric thô: hikaricp_connections_active=10/10, pending=63; http_client p99 (fraud-check) = 7,9 s
Mã: gọi fraud-check BÊN TRONG @Transactional
```
1. Hai ô nào, nếu có, rút 25 phút thành 1? 2. Dựng chuỗi nhân quả. 3. Vẽ lại bố cục hàng đầu tiên (6 ô). 4. Vì sao "mọi thứ xanh" lại là *thông tin*?
- [ ] Mỗi ô trong bố cục mới gắn với một trong năm câu §3.3.

## 🏆 Challenge
Sinh dashboard cho 10 service từ một file YAML danh sách, bằng Grafonnet hoặc Foundation SDK.

---
➡️ Đáp án: [solutions.md](./solutions.md)
