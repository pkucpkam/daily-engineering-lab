# AWS-02 · Lab — VPC 2 tầng

> **Mục tiêu:** tự tay tạo từng mảnh, vẽ sơ đồ, rồi phá và sửa.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo; Singapore cao hơn): VPC/subnet/route/SG/gateway endpoint miễn phí. 2 × t3.micro ≈ $0,02/giờ. NAT gateway ≈ $0,045/giờ + IP công khai $0,005/giờ. Hai giờ: **dưới $0,30**. Quên xóa NAT một tháng: **khoảng $33–40**.

## 1. Dự đoán
Vẽ sơ đồ trên giấy: 2 AZ, public + private, đường đi của: internet → public, private → internet, private → S3.

## 2. Dựng
Dùng Console lần đầu (VPC → *VPC only*, **không** dùng "VPC and more"), rồi làm lại bằng CLI ở [README §4](../README.md). Thứ tự: VPC → 4 subnet → IGW → route table public → route table private → SG.

Một máy ở public, một máy ở private: Amazon Linux 2023, `t3.micro`, role có `AmazonSSMManagedInstanceCore`, bắt buộc IMDSv2.

## 3. Thử
| Từ | Tới | Dự đoán | Kết quả | Vì sao |
| :--- | :--- | :--- | :--- | :--- |
| public | `curl https://example.com` | | | |
| private, chưa có NAT | như trên | | | |
| private, chưa có NAT | mở phiên SSM | | | |
| private, sau khi thêm NAT | cả hai | | | |
| private, bỏ NAT, thêm gateway endpoint S3 | `aws s3 ls`, `curl example.com` | | | |

## 4. Phá
Làm bốn lỗi ở E6. Bấm giờ: tìm ra trong bao lâu? Bật Flow Logs trước.

## 🧹 Teardown — theo đúng thứ tự
1. Terminate EC2.
2. **Xóa NAT gateway**, đợi `deleted`, rồi **release Elastic IP** (EIP không gắn vào đâu vẫn tính tiền).
3. Xóa endpoint, gỡ và xóa IGW, subnet, route table, SG, VPC.
4. Kiểm tra:
```bash
aws ec2 describe-nat-gateways --filter Name=state,Values=available,pending --query 'NatGateways[].NatGatewayId'
aws ec2 describe-addresses --query 'Addresses[].PublicIp'
aws ec2 describe-instances --filters Name=instance-state-name,Values=running,stopped --query 'Reservations[].Instances[].InstanceId'
```
Cả ba phải rỗng. Làm ở *đúng vùng* đã tạo.

## Khi gặp lỗi
- `DependencyViolation` khi xóa: còn card mạng (ENI) của NAT/endpoint; đợi vài phút.
- SSM không thấy máy: thiếu role, hoặc không có đường ra.
