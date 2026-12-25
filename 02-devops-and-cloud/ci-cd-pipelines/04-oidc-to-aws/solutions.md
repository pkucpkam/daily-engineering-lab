# CICD-04 · Đáp án — OIDC

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) `repo:acme/pay:ref:refs/heads/main` (b) `repo:acme/pay:pull_request` (c) `repo:acme/pay:environment:staging`, không thấy nhánh (d) `repo:acme/pay:ref:refs/tags/v2.0`.
</details>

### E2
<details><summary>Xem đáp án</summary>

P1: chỉ a. P2: cả bốn, kể cả PR. P3: không cái nào trong bốn, nhưng *mọi repo* trong tổ chức tạo environment tên `production` đều vào được.
</details>

### E3
<details><summary>Xem đáp án</summary>

Khóa dài hạn: dùng mọi lúc, mọi nơi, tới khi có người tắt. Khóa tạm: tối đa một giờ, cùng quyền của role. Vẫn đủ để phá trong một giờ: OIDC không thay cho quyền tối thiểu.
</details>

### E4
<details><summary>Xem đáp án</summary>

Cho xin token danh tính từ GitHub. Không cho ghi vào repo, không tự cho quyền AWS nào. Các quyền không nhắc tới thành `none`, vì vậy quên `contents: read` là `checkout` lỗi ở repo private.
</details>

### E5
<details><summary>Xem đáp án</summary>

Thông báo: `Not authorized to perform sts:AssumeRoleWithWebIdentity`. STS không nói điều kiện nào sai; so `sub` thật với policy.
</details>

### E6
<details><summary>Xem đáp án</summary>

Vẫn đọc được: Terraform state (chứa bí mật dạng rõ), tên tài nguyên, cấu hình mạng. `ReadOnlyAccess` có sẵn của AWS còn đọc được *dữ liệu* trong S3: quá rộng.
</details>

### E7
<details><summary>Xem đáp án</summary>

`aws cloudtrail lookup-events --lookup-attributes AttributeKey=EventName,AttributeValue=AssumeRoleWithWebIdentity`, lấy `roleSessionName` → run id → `gh run view 9912 --json url,headSha,headBranch`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. `sub` theo environment không chứa nhánh. Environment không giới hạn nhánh nên ai có quyền write tự viết workflow ở nhánh riêng và nhận token hợp lệ. Bảo vệ `main` không liên quan vì họ không đụng `main`.
2. GitHub: *Deployment branches* = `main`; người duyệt bắt buộc, không cho tự duyệt.
3. Có, bằng cách tùy biến định dạng `sub` trên GitHub để gồm cả `ref` hoặc `job_workflow_ref`, rồi khớp trong trust policy. AWS chỉ đánh giá được một số claim; kiểm tra tài liệu IAM hiện hành trước khi dùng claim khác `sub`/`aud`.
4. Sự cố: thu hồi phiên đang sống của role (deny theo `aws:TokenIssueTime`), xem CloudTrail theo session `orders-9912` để biết đã đổi gì, deploy lại bản đúng từ `main`, hỏi người chạy (có thể chỉ là thử nghiệm). Cấu hình: câu 2, và rà mọi repo khác cùng mẫu.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Xin JWT → gửi STS → kiểm tra → khóa tạm.
2. Thành `…:environment:<tên>`, mất phần nhánh.
3. Trust theo environment; environment chỉ cho `main`; `main` được bảo vệ.
4. Mã độc chạy trong chính job được phép; role quá nhiều quyền.
5. Người mở PR sửa được workflow, tức là điều khiển được role đó.
</details>
