# IAC-09 · Bài tập — Kiến trúc Multi-AZ

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Vẽ
Vẽ sơ đồ §2 từ trí nhớ, thêm: route table, SG, S3 endpoint, Secrets Manager.

### E2. Mất thì sao?
NAT a; một EC2; RDS primary; node ALB ở AZ b; internet gateway; Secrets Manager trong 10 phút. Với mỗi cái: người dùng thấy gì, bao lâu?

### E3. Sức chứa
Đỉnh 900 req/s, mỗi máy chịu 200 req/s ở mức an toàn. Cần mấy máy với 2 AZ? 3 AZ? Máy nào rẻ hơn tổng thể?

### E4. Readiness
Vì sao readiness gọi `SELECT 1` là nguy hiểm? Có khi nào nên không?

## 🟡 L2 — Apply
### E5. Dựng
Làm [lab bước 1–3](./lab/README.md).
- [ ] `plan` lần hai rỗng; app trả lời qua ALB từ hai AZ.

### E6. Phá
Làm lab bước 4: terminate máy, failover RDS.
- [ ] Bảng RTO đo được, so với dự đoán.

### E7. Bảng SPOF của bạn
Lập bảng §3.5 cho Project 2: xác suất, tác hại, chi phí khắc phục, *quyết định*.
- [ ] Ít nhất hai dòng "chấp nhận" kèm lý do nghiệp vụ.

## 🔴 L3 — Deep
### E8. "Failover 80 giây, ngừng 14 phút"
```text
10:00:00 RDS bắt đầu failover        10:01:20 RDS available
10:00:20 readiness DOWN 4/4 target, ALB 503
10:00:50 ASG: "instance unhealthy (ELB)" → terminate 4 máy, launch 4 máy
10:06:30 máy mới healthy 2/4 → nhận toàn bộ tải → CPU 100% → unhealthy
10:14:00 ổn định
JVM: networkaddress.cache.ttl không đặt. Hikari: socketTimeout không đặt
```
1. Dựng chuỗi nhân quả. 2. Nếu readiness không kiểm tra DB thì timeline ra sao? Còn hỏng gì? 3. Vì sao tới 10:06 vẫn chưa xong? 4. Ba sửa đổi theo thứ tự lợi ích.
- [ ] Ước tính thời gian ngừng sau mỗi sửa đổi.

## 🏆 Challenge
Dùng AWS FIS giả lập mất kết nối một AZ (đọc trang giá trước). So với kết quả lab.

---
➡️ Đáp án: [solutions.md](./solutions.md)
