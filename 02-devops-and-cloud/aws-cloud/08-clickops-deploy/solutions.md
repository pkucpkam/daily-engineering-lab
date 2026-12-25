# AWS-08 · Đáp án — ClickOps

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Dựng: VPC → subnet → IGW → SG → RDS → launch template → target group → ALB → ASG. Xóa ngược lại; ASG trước tiên, nếu không nó tạo lại máy.
</details>

### E2
<details><summary>Xem đáp án</summary>

Tự tra; so tỉ trọng với README §3.3. Nếu tổng của bạn dưới $50 mà có NAT, ALB và RDS, bạn đã sót một dòng.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Không có target khỏe: đường dẫn, cổng, SG. (b) SG của DB hoặc sai VPC. (c) Thiếu instance profile. (d) Sai vùng.
</details>

### E4
<details><summary>Xem đáp án</summary>

Theo mẫu §4.1: loại máy, đĩa, subnet group, SG và nguồn, public = No, nơi lấy mật khẩu (tên secret, không phải giá trị), lệnh kiểm tra, cách xóa.
</details>

### E5
<details><summary>Xem đáp án</summary>

Tự chấm: đưa runbook cho người khác đọc; họ hỏi lại quá ba câu thì chưa đủ.
</details>

### E6
<details><summary>Xem đáp án</summary>

Chỗ hay thiếu: giá trị mặc định bạn không nhận ra là mình đã chọn, thời gian chờ, và thứ tự gắn SG.
</details>

### E7
<details><summary>Xem đáp án</summary>

Ví dụ: không lặp lại được → code; quên xóa → `destroy`; không biết ai sửa → PR; ID chép tay → tham chiếu giữa tài nguyên. Terraform không giải quyết: chọn sai kiến trúc, app cấu hình sai, thiếu kiểm thử khôi phục.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Loại máy, AMI, phiên bản app, user data, idle timeout ALB, deregistration delay, health check, luật SG, route/NAT, parameter group RDS, phiên bản PostgreSQL, Multi-AZ, biến môi trường, role.
2. `aws elbv2 describe-load-balancer-attributes`, `aws rds describe-db-parameters --source user`, `describe-security-groups`… xuất JSON, bỏ ID và ARN bằng `jq`, rồi `diff`.
3. 502: keep-alive của app ngắn hơn idle timeout ([AWS-06](../06-alb-route53/README.md)). Mất kết nối sau khoảng 5 phút rảnh: có thiết bị giữ trạng thái kết nối ở giữa bỏ kết nối rảnh (NAT gateway: 350 giây) → app prod có thể tới DB bằng đường khác staging; kiểm tra route và VPC, đặt keepalive và `maxLifetime` ngắn hơn. Đây là *giả thuyết*, phải kiểm chứng bằng bản diff.
4. Cùng một module, hai bộ giá trị; khóa quyền sửa tay ở prod; kiểm tra drift định kỳ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Bước sau mới là nơi đầu tiên dùng tới kết quả bước trước.
2. NAT gateway, EC2/RDS, ALB.
3. Mục đích, giá trị, ID, kiểm tra, xóa.
4. Để tìm chỗ runbook dựa vào trí nhớ.
5. Tùy bạn; giữ lại để đọc khi học IAC-01.
</details>
