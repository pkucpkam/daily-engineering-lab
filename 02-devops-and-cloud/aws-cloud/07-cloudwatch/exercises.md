# AWS-07 · Bài tập — CloudWatch

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chọn thống kê
CPU; độ trễ; số lỗi 5XX; đĩa trống; tuổi tin cũ nhất trong hàng đợi; số máy khỏe.

### E2. Alarm có kêu không?
Ngưỡng > 1 giây, 3 trong 5. Các điểm mỗi phút: `0.5 1.2 0.9 1.4 – 1.6 0.7` (– là thiếu). Kêu ở phút mấy, với `notBreaching`? Với `breaching`?

### E3. Tính tiền log
300 req/s, mỗi request 8 dòng × 350 byte. Tiền nạp mỗi tháng? Còn một dòng 700 byte?

### E4. Đếm metric
Metric `orders` với dimension `region` (3), `status` (5), `customerId` (20.000). Bao nhiêu metric, bao nhiêu tiền? Sửa thế nào mà vẫn tra được theo khách?

## 🟡 L2 — Apply
### E5. Alarm p99
Làm [lab/](./lab/README.md).
- [ ] Thời gian từ lúc app chậm tới lúc nhận email.

### E6. Năm câu Insights
Viết: top 10 endpoint chậm nhất theo p99; tỉ lệ lỗi theo 5 phút; mọi dòng của một traceId; exception mới xuất hiện hôm nay; log group nào nạp nhiều nhất (metric).
- [ ] Mỗi câu kèm dung lượng quét.

### E7. Bộ alarm tối thiểu
Cho hệ ALB + ASG + RDS: tối đa 8 alarm, chia "gọi điện" và "xem trong giờ làm".
- [ ] Mỗi cái: triệu chứng, ngưỡng, missing data, bước đầu tiên của runbook.

## 🔴 L3 — Deep
### E8. Chết trong im lặng
```text
02:10 Khách báo không đặt được hàng. Không alarm nào kêu
Alarm 5XX: metric HTTPCode_Target_5XX_Count, Sum > 10, missing = missing → trạng thái INSUFFICIENT_DATA từ 01:32
Alarm latency: p99 > 2 s, missing = ignore → OK (giữ từ 01:31)
ALB: UnHealthyHostCount = 4/4, HTTPCode_ELB_503_Count = 6.200/phút từ 01:33
Email SNS của người trực: PendingConfirmation
```
1. Vì sao từng alarm im lặng? 2. Vì sao 503 không nằm trong 5XX của họ? 3. Sửa từng alarm. 4. Thêm alarm nào ngoài AWS? 5. Quy trình để biết đường báo động còn sống?
- [ ] Có alarm kêu được khi *mọi* metric của app biến mất.

## 🏆 Challenge
Dựng dashboard + alarm bằng Terraform cho mọi target group, sinh từ một danh sách.

---
➡️ Đáp án: [solutions.md](./solutions.md)
