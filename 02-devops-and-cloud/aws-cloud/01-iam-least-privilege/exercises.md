# AWS-01 · Bài tập — IAM

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Được hay không?
Identity policy: Allow `s3:*` trên `*`. Bucket policy của `logs`: Deny `s3:DeleteObject` cho mọi người. (a) đọc `logs/a`; (b) xóa `logs/a`; (c) xóa `images/a`; (d) `ec2:RunInstances`; (e) đọc bucket `x` ở *account khác*, bucket đó không có policy.

### E2. Sửa policy
```json
{"Effect":"Allow","Action":["s3:ListBucket","s3:GetObject"],"Resource":"arn:aws:s3:::shop-images/*"}
```
App báo `AccessDenied` khi liệt kê. Vì sao, sửa?

### E3. Chọn danh tính
Lambda ghi DynamoDB; lập trình viên mới; GitHub Actions deploy; đối tác đọc một bucket của bạn; script cron ở máy chủ công ty.

### E4. Trust policy
Viết trust policy cho: (a) EC2; (b) account 111122223333, bắt buộc MFA.

## 🟡 L2 — Apply
### E5. Quyền tối thiểu cho một bucket
Làm [lab/](./lab/README.md).
- [ ] Bảng 6 phép thử, gồm 4 phép *phải bị từ chối*.

### E6. Lan can
Viết policy cấm mọi hành động ngoài `ap-southeast-1`, trừ các dịch vụ toàn cầu (IAM, Route 53, CloudFront, STS, Support).
- [ ] Kiểm chứng bằng simulator hai vùng.

### E7. Thu hẹp dần
Một role đang có `AmazonS3FullAccess`. Viết quy trình thu hẹp mà không làm chết production.
- [ ] Có bước quan sát, bước thử song song, bước quay lại.

## 🔴 L3 — Deep
### E8. Khóa bị lộ lúc 02:00
```text
02:04  Email AWS: "exposed access key" của user ci-deploy
02:05  ci-deploy có: ec2:*, iam:PassRole trên *, iam:CreateUser, s3:*
02:10  CloudTrail: RunInstances ×40 p4d ở sa-east-1; CreateUser "support-aws"; CreateAccessKey cho "support-aws"
02:12  GetObject trên customer-exports: 1.204 lần
Pipeline deploy production đang dùng chính khóa này
```
1. Mười phút đầu, đúng thứ tự, có lệnh. 2. Vì sao vô hiệu hóa khóa của `ci-deploy` chưa đủ? 3. Kẻ tấn công leo lên admin được không, bằng cách nào? 4. Phần dữ liệu khách hàng xử lý ra sao? 5. Thiết kế lại để chuyện này không lặp lại, kể cả khi token CI bị lộ.
- [ ] Phân biệt "vô hiệu hóa" với "xóa" (vì điều tra).

## 🏆 Challenge
Dựng permission boundary cho phép đội dev tự tạo role cho Lambda mà không thể tự nâng quyền.

---
➡️ Đáp án: [solutions.md](./solutions.md)
