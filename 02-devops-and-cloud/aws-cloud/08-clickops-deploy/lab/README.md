# AWS-08 · Lab — Dựng bằng tay, ghi lại tất cả

> **Mục tiêu:** app chạy sau ALB, có RDS; một runbook làm lại được; tài khoản sạch khi kết thúc.
> **Thời lượng:** 5 giờ, chia hai buổi · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo): khoảng $0,17/giờ → 3 giờ **≈ $0,50**. Quên một tháng: **≈ $121** (bảng ở [README §3.3](../README.md)).

## 0. Trước khi bấm gì
Budget alert đã bật; chọn một vùng, ghi lên đầu runbook; tag `project=lab`; đặt báo thức sau 3 giờ: "teardown".

## 1. Dựng, mỗi bước theo mẫu §4.1
1. VPC, 2 public + 2 private subnet, route ([AWS-02](../../02-vpc-networking/lab/README.md)).
2. SG: alb ← internet 443/80; app ← sg-alb 8080; db ← sg-app 5432.
3. RDS PostgreSQL private.
4. Secret cho mật khẩu DB; role cho EC2 đọc đúng secret đó + SSM.
5. Launch template: AMI, user data chạy jar của bạn.
6. Target group + ALB. 7. ASG min 2. 8. HTTPS ([AWS-06](../../06-alb-route53/lab/README.md)). 9. Alarm p99.

## 2. Nghiệm thu
| Phép thử | Mong đợi | Thực tế |
| :--- | :--- | :--- |
| `curl https://<alb>/orders` | 200 | |
| ghi rồi đọc một đơn | thấy lại | |
| từ laptop, `nc -zv <rds> 5432` | **timeout** | |
| từ laptop, gọi thẳng máy app :8080 | **timeout** | |
| terminate một máy | tự hồi phục | |

## 3. Bảng tài nguyên
| # | Loại | ID | Tag? | $/giờ | Đã xóa? |
| ---: | :--- | :--- | :---: | ---: | :---: |
| 1 | | | | | |

## 4. Teardown rồi dựng lại
Lần hai chỉ được nhìn runbook. Ghi mọi chỗ phải đoán.

| | Lần 1 | Lần 2 |
| :--- | ---: | ---: |
| Thời gian | | |
| Số lỗi | | |

## 🧹 Teardown
ASG → ALB → target group → launch template → RDS (và snapshot) → secret → NAT → EIP → SG → subnet → IGW → VPC → log group → alarm.
```bash
aws ec2 describe-nat-gateways --filter Name=state,Values=available --query 'NatGateways[].NatGatewayId'
aws elbv2 describe-load-balancers --query 'LoadBalancers[].LoadBalancerName'
aws rds describe-db-instances --query 'DBInstances[].DBInstanceIdentifier'
aws ec2 describe-addresses --query 'Addresses[].PublicIp'
aws ec2 describe-volumes --query 'Volumes[].VolumeId'
```
Cả năm rỗng. Hôm sau mở Cost Explorer xác nhận chi phí về 0.

## Khi gặp lỗi
Dùng bảng §3.2: tìm triệu chứng, quay lại đúng bước gây ra.
