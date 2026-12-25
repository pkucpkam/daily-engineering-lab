# OBS-11 · Bài tập — Chaos engineering

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Giả thuyết hay không?
(a) "Xem Redis chết thì sao"; (b) "Redis chết → p99 `/products` < 800 ms, không có 5xx"; (c) "Hệ thống sẽ ổn". Sửa cái chưa đạt.

### E2. Đọc sơ đồ
`gateway → orders → {DB, inventory, payment}`. Với mỗi mũi tên, đoán: chậm 5 giây thì ai cạn tài nguyên trước?

### E3. Dừng
Viết điều kiện dừng cho thí nghiệm giết pod ở production có SLO 99,9%, còn 40% ngân sách, 100 rps.

### E4. Có nên làm?
(a) không có circuit breaker, muốn thử phụ thuộc chết; (b) chiều thứ Sáu trước Tết; (c) staging, không có metric; (d) DB chưa từng khôi phục từ backup.

## 🟡 L2 — Apply
### E5. Game day
Làm [lab/](./lab/README.md).
- [ ] 3 phiếu đầy đủ, ít nhất một giả thuyết sai, có hành động.

### E6. Toxiproxy trong CI
Test: phụ thuộc HTTP chậm 10 giây → service trả lời trong 2 giây bằng giá trị dự phòng.
- [ ] Có khẳng định về hồi phục.

### E7. Hồi phục
Chọn một phụ thuộc; ngắt 60 giây, nối lại. Đo thời gian tới khi SLI về bình thường.
- [ ] Giải thích phần dài hơn dự kiến.

## 🔴 L3 — Deep
### E8. Thí nghiệm thành sự cố
```text
Giả thuyết: mất 1/3 AZ, dịch vụ vẫn 99,9%. Staging: đạt (tải 5% production)
Production 14:00: chặn mạng AZ-a. 14:01 tải dồn sang b, c: CPU 58% → 87%; HPA cần node mới; AZ-b hết loại máy đó
14:04 p99 9 s, lỗi 12%. "Dừng!" → lệnh gỡ chạy từ bastion… nằm ở AZ-a
14:19 gỡ bằng console. 14:31 hồi phục
```
1. Vì sao staging không báo trước được? Tính CPU sau khi mất 1/3. 2. Ba lỗi của thiết kế thí nghiệm. 3. Kết quả thí nghiệm có *giá trị* không, và nói với sếp thế nào? 4. Viết lại phiếu cho lần hai.
- [ ] Có con số headroom cần để chịu mất một AZ.

## 🏆 Challenge
Thí nghiệm chạy tự động hằng tuần ở staging, đỏ pipeline khi steady state bị vi phạm.

---
➡️ Đáp án: [solutions.md](./solutions.md)
