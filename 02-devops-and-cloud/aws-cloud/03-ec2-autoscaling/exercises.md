# AWS-03 · Bài tập — EC2 & ASG

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chọn máy
(a) API Java heap 3 GB, chủ yếu chờ DB; (b) mã hóa video; (c) Redis 24 GB; (d) trang nội bộ 20 lượt/giờ; (e) runner CI.

### E2. Credit
`t3.micro`: 2 vCPU, mức nền 10% mỗi vCPU, tích 12 credit/giờ (1 credit = 1 vCPU chạy 100% trong 1 phút), tối đa 288. Đầy credit rồi chạy 100% cả hai vCPU: bao lâu thì hết?

### E3. Thời gian hồi phục
Health check 15 giây × 3 lần, máy boot 45 giây, user data 100 giây, Spring Boot 35 giây, cần 2 lần check xanh. Tổng? Ba cách giảm mạnh nhất?

### E4. Tìm lỗi
`min=1 max=10`, một subnet, `health-check-type EC2`, grace 30 giây, user data có `export DB_PASSWORD=…`, log ghi `/var/log/app`, scale theo CPU 90%.

## 🟡 L2 — Apply
### E5. Giết một máy
Làm [lab/](./lab/README.md).
- [ ] Dòng thời gian có mốc giây; số request lỗi trong lúc đó.

### E6. Hai cách chết
So: `systemctl stop app`, `kill -STOP <pid java>`, terminate instance. ASG và systemd phản ứng ra sao?
- [ ] Bảng 3 × 2 và cấu hình nào bắt được cả ba.

### E7. Nướng AMI
Dùng Packer (hoặc tạo image từ máy đã cài) để bỏ phần cài đặt khỏi user data.
- [ ] So thời gian launch → InService trước/sau.

## 🔴 L3 — Deep
### E8. Co giãn làm mọi thứ tệ hơn
```text
20:00 flash sale. CPU trung bình 85% → ASG 4 → 8 → 12 máy
20:04 p95: 300 ms → 2,5 s, càng thêm máy càng chậm
20:06 PostgreSQL: "FATAL: sorry, too many clients already". max_connections=200, pool mỗi app = 30
20:08 Máy mới không qua health check (health check truy vấn DB) → bị terminate → thêm máy khác
20:10 ASG activity: 31 lần launch trong 10 phút
```
1. Vẽ vòng phản hồi. 2. Tính connection theo số máy. 3. Hai lỗi thiết kế độc lập. 4. Lúc 20:06 làm gì, theo thứ tự? 5. Cấu hình lại: metric scale, pool, health check, max. 6. Load test nào đã phát hiện được?
- [ ] Có con số `max` suy ra từ DB, không đoán.

## 🏆 Challenge
Mixed instances: 2 On-Demand nền, còn lại Spot với 6 loại máy; xử lý cảnh báo 2 phút bằng lifecycle hook.

---
➡️ Đáp án: [solutions.md](./solutions.md)
