# AWS-09 · Bài tập — Cost awareness

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đồng hồ nào quay?
Không có request nào trong một tháng. Khoản nào vẫn mất tiền: ALB, S3 (100 GB), Lambda, NAT gateway, EC2 đã *stop*, EBS của máy đó, gateway endpoint, Elastic IP chưa gắn?

### E2. Tính NAT
20 TB/tháng từ S3 về private subnet, 2 NAT. Tính tiền NAT trước và sau khi thêm gateway endpoint.

### E3. Đọc usage type
Ghép: `NatGateway-Bytes`, `DataTransfer-Regional-Bytes`, `DataTransfer-Out-Bytes`, `EBS:VolumeUsage.gp3` với: chéo AZ; ra internet; đĩa; xử lý qua NAT.

### E4. Hòa vốn
Interface endpoint cho ECR ở 3 AZ. Bao nhiêu GB/tháng thì rẻ hơn đi qua NAT?

## 🟡 L2 — Apply
### E5. Ước tính Project 2
Làm lại bảng §3.6 cho *vùng của bạn* với ba kịch bản.
- [ ] Mỗi dòng có công thức; có mục giả định; có tổng theo tháng và theo buổi lab 3 giờ.

### E6. Rightsizing
```text
Máy   Loại        vCPU/GB   CPU p95   RAM p95   Giờ/tháng
api   m5.xlarge   4/16      12%       71%       730
batch m5.2xlarge  8/32      85%       40%       60
db    db.r5.large 2/16      35%       78%       730
```
Đề xuất cho từng máy.
- [ ] Có lý do dùng *cả hai* metric; có cách lùi lại nếu sai.

### E7. Budget
Làm [lab/](./lab/README.md).
- [ ] Đã nhận email xác nhận và một email cảnh báo thử.

## 🔴 L3 — Deep
### E8. Hóa đơn tăng 7 lần
```text
Ngày    EC2-Other  EC2   RDS   CloudWatch
01/12      6        14    9       2
02/12      7        14    9       2
03/12     71        14    9      38
04/12     73        14    9      39
Deploy 02/12 17:40: "enable request/response body logging", "move worker to private subnet"
```
1. Hai khoản nào tăng, giả thuyết cho từng khoản? 2. Kiểm chứng bằng usage type và metric nào? 3. Sửa ngay hôm nay thế nào mà không rollback cả hai? 4. Cơ chế nào đã phải báo cho bạn từ ngày 03?
- [ ] Mỗi giả thuyết có một phép thử có thể *bác bỏ* nó.

<details><summary>Hint</summary>Worker trước đây ở public subnet thì đi ra bằng đường nào?</details>

## 🏆 Challenge
Viết truy vấn (Athena trên Cost and Usage Report, hoặc CSV tải về) in ra 10 usage type tăng nhiều nhất so với tuần trước.

---
➡️ Đáp án: [solutions.md](./solutions.md)
