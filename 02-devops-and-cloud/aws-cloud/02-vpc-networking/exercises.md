# AWS-02 · Bài tập — VPC

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. CIDR
(a) `/20` có bao nhiêu IP dùng được trong AWS? (b) Chia `10.1.0.0/16` thành 3 tầng × 3 AZ, tầng app cần ≥ 4.000 IP mỗi AZ. (c) `10.0.0.0/16` và `10.0.128.0/17` peering được không?

### E2. Public hay private?
(a) route tới IGW, instance không có IP công khai; (b) có IP công khai, route `0.0.0.0/0` tới NAT; (c) có cả hai, SG chặn mọi thứ vào. Mỗi trường hợp: máy ra internet được không? Internet vào được không?

### E3. Triệu chứng
Chỉ ra lớp đáng nghi: (a) `Connection refused` tới app; (b) timeout tới RDS; (c) `curl` ra ngoài treo từ private subnet; (d) vào được, response không bao giờ về, NACL mới đổi.

### E4. Viết luật
SG cho: ALB công khai, app 8080, PostgreSQL, Redis, và app gọi API đối tác ở `203.0.113.10:443`.

## 🟡 L2 — Apply
### E5. Dựng và vẽ
Làm [lab/](./lab/README.md).
- [ ] Sơ đồ tự vẽ có route table từng subnet; bảng 5 phép thử kết nối.

### E6. Bốn cách làm hỏng
Lần lượt: gỡ route NAT; NACL chặn cổng tạm; SG sai nguồn; app nghe `127.0.0.1`. Ghi triệu chứng và công cụ tìm ra nhanh nhất.
- [ ] Bảng 4 dòng để dùng lại khi trực.

### E7. Tính tiền NAT
App ở 2 AZ, mỗi tháng 3 TB đọc S3, 500 GB kéo image từ ECR, 200 GB gọi API ngoài. Tính chi phí NAT trước và sau khi thêm endpoint.
- [ ] Ghi rõ đơn giá và ngày tra.

## 🔴 L3 — Deep
### E8. Chết một AZ
```text
VPC 3 AZ. App ở 3 AZ. RDS Multi-AZ. NAT gateway: 1 cái, ở AZ-a
14:00 AZ-a gặp sự cố
14:01 RDS failover sang AZ-b thành công. ALB loại target ở AZ-a
14:02 App ở AZ-b, AZ-c: health check xanh, nhưng 100% thanh toán lỗi timeout 30 s
14:06 Pool request đầy, trang chủ cũng chậm
14:20 AZ-a hồi phục, mọi thứ tự hết
```
1. Vì sao thanh toán chết ở AZ khỏe? 2. Vì sao trang chủ chậm theo? 3. Vì sao health check xanh? Có nên đổi không? 4. Sửa hạ tầng, tính thêm tiền. 5. Việc gì làm được trong 5 phút lúc 14:03? 6. Diễn tập thế nào?
- [ ] Nối với [ARCH-09](../../../01-software-engineering/backend-architecture/09-circuit-breaker-bulkhead/README.md).

## 🏆 Challenge
Dựng cụm app trong subnet *không có* đường internet nào, chỉ bằng endpoint: ECR, S3, Logs, Secrets Manager, SSM.

---
➡️ Đáp án: [solutions.md](./solutions.md)
