# AWS-09 · Lab — Budget alert và bảng ước tính

> **Mục tiêu:** có cảnh báo hoạt động thật, đọc được hóa đơn theo usage type, và bảng ước tính Project 2.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính:** gần $0. Budget không có action là miễn phí; lệnh `aws ce` mất $0,01 mỗi lần gọi (lab gọi 2 lần).

## 0. Dự đoán trước khi chạy
Tháng vừa rồi bạn đã tốn bao nhiêu? Usage type nào lớn nhất? Ghi lại: ______ / ______

## 1. Tạo budget
Tạo `budget.json`:
```json
{
  "BudgetName": "lab-monthly",
  "BudgetLimit": {"Amount": "20", "Unit": "USD"},
  "TimeUnit": "MONTHLY",
  "BudgetType": "COST"
}
```
Tạo `notify.json` (thay địa chỉ email):
```json
[
  {"Notification": {"NotificationType": "FORECASTED", "ComparisonOperator": "GREATER_THAN", "Threshold": 80, "ThresholdType": "PERCENTAGE"},
   "Subscribers": [{"SubscriptionType": "EMAIL", "Address": "you@example.com"}]},
  {"Notification": {"NotificationType": "ACTUAL", "ComparisonOperator": "GREATER_THAN", "Threshold": 50, "ThresholdType": "PERCENTAGE"},
   "Subscribers": [{"SubscriptionType": "EMAIL", "Address": "you@example.com"}]}
]
```
```bash
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
aws budgets create-budget --account-id $ACCOUNT --budget file://budget.json --notifications-with-subscribers file://notify.json
```

**Thử thật:** nếu tháng này đã có chi phí, tạo thêm budget thứ hai với `Amount` *thấp hơn* số đã tiêu. Cảnh báo ACTUAL sẽ bắn ở lần cập nhật dữ liệu kế tiếp (có thể mất vài giờ).

## 2. Đọc theo usage type
Đổi ngày cho đúng tháng của bạn:
```bash
aws ce get-cost-and-usage --time-period Start=2026-12-01,End=2026-12-25 --granularity MONTHLY \
  --metrics UnblendedCost --group-by Type=DIMENSION,Key=USAGE_TYPE \
  --query 'ResultsByTime[0].Groups[].[Keys[0],Metrics.UnblendedCost.Amount]' --output text | sort -k2 -gr | head
```

| Usage type | $ | Tài nguyên nào gây ra? | Còn cần không? |
| :--- | ---: | :--- | :---: |
| | | | |

## 3. Tìm thứ bị bỏ quên
```bash
aws ec2 describe-volumes --filters Name=status,Values=available --query 'Volumes[].[VolumeId,Size]' --output table
aws ec2 describe-addresses --query 'Addresses[?AssociationId==null].PublicIp'
aws logs describe-log-groups --query 'logGroups[?!retentionInDays].logGroupName'
```
Nhớ lặp lại ở các vùng khác bằng `--region`.

## 4. Ước tính Project 2
Chép bảng §3.6 vào file của bạn, thay giá vùng bạn dùng, thêm cột *giả định* và ba kịch bản. Sau khi làm xong [IAC-09](../../../iac-terraform/09-aws-multi-az-architecture/README.md), quay lại so ước tính với hóa đơn thật.

## Kỳ vọng
Budget hiện trong Console. Bước 2 thường cho thấy *không phải* máy app đứng đầu.

## 🧹 Teardown
Giữ budget chính. Xóa budget thử: `aws budgets delete-budget --account-id $ACCOUNT --budget-name <tên>`.

## Khi gặp lỗi
- `AccessDenied` với billing: tài khoản root phải bật "IAM user and role access to Billing information".
- `ce` báo chưa có dữ liệu: Cost Explorer cần bật lần đầu và chờ khoảng 24 giờ.
- Lệnh `ce`/`budgets` lỗi endpoint: thêm `--region us-east-1`.
