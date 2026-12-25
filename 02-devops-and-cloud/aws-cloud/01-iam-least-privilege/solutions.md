# AWS-01 · Đáp án — IAM

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Được. (b) Không, explicit deny. (c) Được. (d) Không, implicit deny. (e) Không: khác account cần bucket policy bên kia cho phép.
</details>

### E2
<details><summary>Xem đáp án</summary>

`ListBucket` áp cho bucket, không phải object. Tách hai statement: List trên `arn:aws:s3:::shop-images`, Get trên `…/*`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Execution role; Identity Center + permission set; role qua OIDC, khóa `sub` theo repo và nhánh; role cho account đối tác kèm `ExternalId`, hoặc bucket policy; Roles Anywhere, tạm thời là user với một policy hẹp + điều kiện IP.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) `{"Effect":"Allow","Principal":{"Service":"ec2.amazonaws.com"},"Action":"sts:AssumeRole"}`
(b) `{"Effect":"Allow","Principal":{"AWS":"arn:aws:iam::111122223333:root"},"Action":"sts:AssumeRole","Condition":{"Bool":{"aws:MultiFactorAuthPresent":"true"}}}`. `:root` ở đây nghĩa là "account đó", account kia tự quyết ai được dùng.
</details>

### E5
<details><summary>Xem đáp án</summary>

Được: list `products/`, get `products/a.jpg`. Bị từ chối: list gốc bucket, get `invoices/1.pdf`, put, delete. Phép thử *phải thất bại* mới là phần chứng minh quyền tối thiểu.
</details>

### E6
<details><summary>Xem đáp án</summary>

```json
{"Effect":"Deny","NotAction":["iam:*","sts:*","route53:*","cloudfront:*","support:*","organizations:*"],"Resource":"*",
 "Condition":{"StringNotEquals":{"aws:RequestedRegion":"ap-southeast-1"}}}
```
`Deny` + `NotAction` = cấm tất cả *trừ* danh sách. ACM cho CloudFront nằm ở `us-east-1`: thêm ngoại lệ nếu dùng.
</details>

### E7
<details><summary>Xem đáp án</summary>

(1) Bật data events của CloudTrail cho các bucket liên quan (có phí). (2) Thu 2–4 tuần, gồm cả job cuối tháng. (3) Sinh policy bằng Access Analyzer, đọc và sửa. (4) Gắn policy mới cho *một* instance/role thử, theo dõi `AccessDenied`. (5) Mở rộng, giữ policy cũ gỡ ra nhưng chưa xóa trong 1 tháng.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. `aws iam update-access-key --status Inactive` cho khóa lộ. Vô hiệu khóa và gắn deny-all cho `support-aws`. Liệt kê user/role/khóa/policy tạo sau 02:00. Dừng instance ở *mọi* vùng. Chụp lại bằng chứng. Mở ca với AWS Support.
2. Họ đã có danh tính khác. Token tạm đã phát từ khóa đó còn sống tới khi hết hạn: gắn policy Deny với điều kiện `aws:TokenIssueTime` trước thời điểm này.
3. Có: `PassRole *` + `RunInstances` với một role admin sẵn có → đọc khóa role từ metadata của máy đó. Kiểm tra 40 máy được gắn role nào.
4. Coi 1.204 file là **đã lộ**: xác định khách bị ảnh hưởng, báo bộ phận pháp lý/bảo vệ dữ liệu ngay; có thời hạn thông báo theo luật.
5. OIDC thay khóa dài hạn; role deploy chỉ được cập nhật đúng service; `PassRole` giới hạn ARN; không `iam:Create*`; SCP cấm vùng lạ và loại máy GPU; bucket khách hàng ở account khác; budget alert và GuardDuty.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Gom policy; deny; trần; allow; mặc định từ chối.
2. Thiếu allow thì thêm; bị deny thì phải tìm và gỡ câu cấm.
3. Ai được mượn; mượn rồi làm được gì.
4. Gắn role mạnh hơn mình cho tài nguyên mình điều khiển.
5. Instance metadata, qua instance profile.
</details>
