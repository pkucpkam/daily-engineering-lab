# AWS-06 · Lab — HTTPS, rule, canary

> **Mục tiêu:** ALB trước hai target group, chia trọng số đo được, deploy không 502.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo): ALB $0,0225/giờ + 2 × t3.micro $0,021/giờ + 4 IPv4 $0,02/giờ → 2 giờ **≈ $0,13**. Hosted zone $0,50/tháng (xóa trong 12 giờ đầu thì không tính). Tên miền: không bắt buộc, xem dưới. Quên ALB một tháng: **≈ $16 + IP**.

## 1. Dựng
Dùng app và VPC của [AWS-03 lab](../../03-ec2-autoscaling/lab/README.md). Hai máy, hai target group: `v1`, `v2` (đổi chữ trả về).

## 2. HTTPS
- **Có tên miền:** ACM xin chứng chỉ, xác thực DNS, alias về ALB.
- **Không có:** tạo chứng chỉ tự ký và *import* vào ACM; gọi bằng `curl -k`. Đủ để học listener và rule.
```bash
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -keyout k.pem -out c.pem -subj "/CN=lab.local"
aws acm import-certificate --certificate fileb://c.pem --private-key fileb://k.pem
```
Listener 80: redirect 301.

## 3. Canary
Trọng số 90/10, rồi:
```bash
for i in $(seq 1000); do curl -sk https://$ALB_DNS/; done | sort | uniq -c
```
| Trọng số v2 | Dự đoán số lần | Thực tế |
| ---: | ---: | ---: |
| 10 | | |
| 50 | | |
| 0 | | |

## 4. 502 khi deploy
Chạy `curl` liên tục ghi mã HTTP. (a) `systemctl stop`/kill app trên một máy trước. (b) Deregister trước, chờ, rồi mới tắt. Đếm lỗi mỗi cách.

## 🧹 Teardown
Listener → ALB → target group → EC2 → chứng chỉ ACM → hosted zone (xóa record trước) → SG. Kiểm tra:
```bash
aws elbv2 describe-load-balancers --query 'LoadBalancers[].LoadBalancerName'
```

## Khi gặp lỗi
- Target `unhealthy`, lý do `Target.Timeout`: SG của app chưa cho SG của ALB. `Target.ResponseCodeMismatch`: đường dẫn trả 404/302.
- Chứng chỉ `Pending validation` quá 30 phút: record CNAME sai, hoặc tên miền đang dùng name server khác.
