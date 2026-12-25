# IAC-09 · Lab — Dựng, phá, xóa kiến trúc Multi-AZ

> **Mục tiêu:** Project 2 Milestone 1 bản thu gọn; RTO đo được cho hai kiểu hỏng.
> **Thời lượng:** 3–4 giờ · **Cấp:** L2 → L3
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo): ≈ $0,29/giờ với hai NAT và RDS Multi-AZ → 3 giờ **≈ $0,90**. Quên một tháng: **≈ $211**. Singapore cao hơn khoảng 10–30%.

## 0. Trước khi bắt đầu
Budget alert bật ([AWS-09](../../../aws-cloud/09-cost-awareness/lab/README.md)); báo thức "destroy" sau 4 giờ; state trên S3 ([IAC-02](../../02-state-backend-locking/lab/README.md)); module `network` và `service` từ [IAC-03](../../03-modules-design/lab/README.md).

## 1. Viết theo lớp, `plan` sau mỗi lớp
1. `network`: thêm NAT và route theo AZ (README §4.2).
2. SG: alb → app → db, bằng tham chiếu SG.
3. RDS: module `database` với `tier = "dev"` nhưng `multiAz = true`. **Không** bật `deletion_protection` trong lab.
4. Launch template + ASG + ALB (README §4.3).
5. Alarm: `HealthyHostCount < 2`, `HTTPCode_ELB_5XX_Count > 10`.

App: dùng app của bạn, hoặc bất cứ thứ gì có `/actuator/health/readiness` và một endpoint đọc DB trả kèm AZ của máy (lấy từ IMDSv2: `placement/availability-zone`).

**Ước lượng trước:** số resource ____, thời gian apply ____ phút, thứ chậm nhất ____.

## 2. Apply
```bash
terraform plan -out=tfplan && terraform show tfplan | grep -E '^Plan|must be replaced'
time terraform apply tfplan
```

## 3. Nghiệm thu
| Phép thử | Mong đợi | Thực tế |
| :--- | :--- | :--- |
| `curl` ALB 10 lần | thấy cả hai AZ | |
| `plan` lần nữa | No changes | |
| từ laptop tới RDS:5432 | timeout | |
| từ máy app (SSM): `curl https://checkip.amazonaws.com` ở mỗi AZ | hai IP khác nhau | |

## 4. Phá
Terminal riêng, giữ chạy:
```bash
while true; do
  printf '%s %s\n' "$(date +%T)" "$(curl -s -m 3 -o /dev/null -w '%{http_code}' http://$ALB/orders)"
  sleep 0.5
done | tee probe.log
```
**Dự đoán** cột một trước khi chạy:

| Kịch bản | Lệnh | Dự đoán (giây lỗi) | Đo |
| :--- | :--- | ---: | ---: |
| Mất một máy | `aws ec2 terminate-instances --instance-ids i-…` | | |
| Failover DB | `aws rds reboot-db-instance --db-instance-identifier … --force-failover` | | |
| Mất đường ra AZ a | xóa route `0.0.0.0/0` của route table app-a | | |

Kịch bản ba: endpoint có gọi ra ngoài không? Health check có phát hiện không? Sau đó chạy `terraform plan`: nó chữa được.

Thời gian lỗi: `grep -v ' 200$' probe.log | sed -n '1p;$p'`.

Failover lần hai *sau khi* thêm `socketTimeout`, `networkaddress.cache.ttl=5`. Chênh bao nhiêu?

## 5. Viết một trang
Sơ đồ, bảng SPOF của bạn, RTO đo được, chi phí ước tính. Đây là đầu ra của Milestone 1.

## Kỳ vọng
Mất máy: vài giây lỗi. Failover DB: 1–2 phút cộng phần của app; phần cộng thêm giảm rõ sau khi đặt timeout.

## 🧹 Teardown
```bash
terraform destroy
aws ec2 describe-nat-gateways --filter Name=state,Values=available --query 'NatGateways[].NatGatewayId'
aws rds describe-db-instances --query 'DBInstances[].DBInstanceIdentifier'
aws rds describe-db-snapshots --snapshot-type manual --query 'DBSnapshots[].DBSnapshotIdentifier'
aws ec2 describe-addresses --query 'Addresses[].PublicIp'
```
Tất cả phải rỗng. Mở Cost Explorer hôm sau.

## Khi gặp lỗi
- ASG launch rồi terminate liên tục: xem `/var/log/cloud-init-output.log` qua SSM; tăng `health_check_grace_period`.
- 503 từ ALB: chưa có target healthy; kiểm tra SG app cho phép SG alb cổng 8080.
- `destroy` kẹt ở subnet: còn card mạng của ALB/RDS đang xóa; chờ rồi chạy lại.
- `AddressLimitExceeded`: mặc định 5 Elastic IP mỗi vùng.
