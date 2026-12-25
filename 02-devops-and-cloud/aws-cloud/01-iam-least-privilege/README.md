---
id: AWS-01
title: "IAM & least privilege"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-01 · IAM & least privilege

> **TL;DR** — IAM trả lời một câu: *ai* được làm *việc gì* trên *tài nguyên nào*, với *điều kiện nào*.
> - Mặc định là **từ chối**. Một `Allow` mở ra; một `Deny` tường minh đóng lại và **luôn thắng**.
> - App chạy trên AWS dùng **role** (khóa tạm, tự xoay). Access key dài hạn là thứ hay bị lộ nhất.
> - Quyền tối thiểu là *quá trình*: bắt đầu hẹp, đọc lỗi `AccessDenied`, mở đúng chỗ thiếu.
> - Root: bật MFA, cất đi, không dùng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |

**Phạm vi bắt buộc**
- user, group, role, policy
- policy evaluation logic
- assume role
- instance profile
- MFA
- không dùng root

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Explicit deny thắng allow thế nào? → §3.2
- Vì sao app trên EC2 nên dùng role thay access key? → §3.4

**Ý tưởng lab / demo**
- Viết policy tối thiểu cho app đọc 1 bucket S3, kiểm chứng bằng IAM Policy Simulator

**Tài liệu gốc gợi ý**
- AWS Well-Architected Framework
- AWS docs
- AWS Skill Builder
- Adrian Cantrill courses

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2, [lab](./lab/README.md) phần 1 (khóa root) | đọc một policy và nói đúng "được/không" |
| 2 (60') | §3.4–§4 | E3, E4 | giải thích được role khác user ở đâu |
| 3 | §5–§8 | lab phần 2–4, E5–E8 | tự viết policy đọc một bucket, kiểm chứng cả phần *bị cấm* |

**Hướng tiếp cận:** đừng học thuộc danh sách action. Hãy luyện *thuật toán đánh giá* ở §3.2 tới khi áp được cho policy lạ. Mọi bài AWS sau đều quay lại đây khi gặp `AccessDenied`.

## 1. Vấn đề: tại sao phải biết cái này?

Một access key có `AdministratorAccess` nằm trong `application.yml`, repo lỡ để public 10 phút. Bot quét GitHub tìm khóa AWS gần như tức thì. Sáng hôm sau: hàng trăm máy GPU ở vùng chưa ai từng dùng, hóa đơn hàng chục nghìn đô. Nếu khóa đó chỉ đọc được một bucket ảnh sản phẩm, đây là chuyện nhỏ. IAM quyết định *kích thước của tai nạn*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tòa nhà văn phòng. **User** là thẻ nhân viên. **Group** là phòng ban. **Role** là thẻ khách ở quầy lễ tân: ai được phép thì mượn, dùng vài giờ, hết hạn. **Policy** là danh sách cửa thẻ đó mở được.

```mermaid
flowchart LR
    P["Principal<br/>user / role / service"] --> R["Request:<br/>action + resource + context"]
    R --> D{"Có Deny<br/>khớp?"}
    D -->|có| X[❌ Từ chối]
    D -->|không| A{"Có Allow<br/>khớp?"}
    A -->|không| X
    A -->|có| O[✅ Cho phép]
```
**Chỗ ẩn dụ không còn đúng:** cửa trong tòa nhà chỉ xem thẻ. AWS còn xem *điều kiện* (IP, MFA, vùng, giờ) và danh sách riêng *của chính căn phòng* (resource policy).

## 3. Cơ chế bên trong

### 3.1 Giải phẫu một policy
```json
{ "Version": "2012-10-17",
  "Statement": [{
    "Sid": "ReadProductImages",
    "Effect": "Allow",
    "Action": ["s3:GetObject"],
    "Resource": "arn:aws:s3:::shop-images/products/*",
    "Condition": {"Bool": {"aws:SecureTransport": "true"}} }]}
```
ARN: `arn:aws:dịch_vụ:vùng:tài_khoản:tài_nguyên`. Bẫy kinh điển của S3: `ListBucket` áp cho *bucket* (`arn:aws:s3:::shop-images`), `GetObject` áp cho *object* (`…/*`). Gộp chung một Resource là sai một trong hai.

### 3.2 Explicit deny thắng allow thế nào?
Thuật toán, rút gọn cho cùng một account:
1. Gom mọi policy áp vào request: identity, resource, permission boundary, session policy, và SCP/RCP của Organization.
2. Có *bất kỳ* `Deny` khớp → **từ chối**, dừng. Bao nhiêu `Allow` cũng vô ích.
3. SCP, boundary, session policy là *trần*: nếu có mặt thì chúng cũng phải cho phép.
4. Có `Allow` từ identity policy *hoặc* resource policy → cho phép.
5. Không có gì khớp → **từ chối ngầm định**.

Khác nhau: *implicit deny* là "chưa ai cho", thêm `Allow` là xong. *Explicit deny* là "đã cấm", phải gỡ câu cấm.
**Khác account:** cần cho phép ở *cả hai* phía.

Dùng `Deny` cho lan can: cấm mọi vùng ngoài `ap-southeast-1`, cấm xóa log kiểm toán.

### 3.3 User, group, role
| | User | Role |
| :--- | :--- | :--- |
| Khóa | dài hạn (mật khẩu, access key) | **tạm thời**, 15 phút–12 giờ |
| Cho ai | gần như không ai nữa | app, CI, người (qua SSO), dịch vụ AWS |
| Có *trust policy* | không | có: ai được mượn |

Role có **hai** tài liệu: *trust policy* (ai được nhận vai) và *permission policy* (vai đó làm được gì). Quên một trong hai là lỗi phổ biến nhất.

Con người: dùng **IAM Identity Center** (SSO), không tạo IAM user cho từng người.

### 3.4 Vì sao app trên EC2 nên dùng role thay access key?
Gắn role vào máy qua **instance profile**. SDK hỏi dịch vụ metadata ở `169.254.169.254` và nhận khóa tạm, tự làm mới trước khi hết hạn.
1. Không có gì để lộ trong repo, image, biến môi trường.
2. Khóa sống vài giờ: lộ thì cũng hết hạn.
3. Không ai phải xoay khóa.
4. CloudTrail ghi rõ *instance nào* đã gọi.
5. Đổi quyền không cần deploy.

Rủi ro còn lại: SSRF đọc được metadata. Bắt buộc **IMDSv2** (cần token qua `PUT`), giới hạn hop = 1 ([SEC-01](../../../01-software-engineering/security/01-owasp-top10-backend/README.md)). Tương đương: ECS task role; EKS Pod Identity/IRSA; GitHub Actions dùng OIDC ([CICD-04](../../ci-cd-pipelines/04-oidc-to-aws/README.md)).

### 3.5 Đi tới quyền tối thiểu
1. Viết app làm *gì*: "đọc ảnh dưới `products/`".
2. Cấp đúng thế, chạy test, đọc `AccessDenied` (nó ghi rõ action và resource).
3. Sau vài tuần: **IAM Access Analyzer** sinh policy từ CloudTrail; *last accessed* cho biết quyền nào chưa từng dùng.
4. Ba quyền phải soi kỹ vì *leo thang được*: `iam:PassRole` với `*`, `iam:CreatePolicyVersion`/`AttachRolePolicy`, `sts:AssumeRole` với `*`. Ai có `PassRole: *` cùng `ec2:RunInstances` thì tự gắn role admin cho máy của mình.

## 4. Code minh họa

### 4.1 Sai
```java
S3Client.builder().credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("AKIA…", "…")))
```
```json
{"Effect": "Allow", "Action": "s3:*", "Resource": "*"}
```

### 4.2 Đúng
```java
S3Client client = S3Client.builder().region(Region.AP_SOUTHEAST_1).build();
// Chuỗi mặc định: biến môi trường → profile → container → instance profile.
// Máy dev dùng SSO profile, production dùng role: cùng một dòng code.
```
```json
{ "Version": "2012-10-17", "Statement": [
  {"Sid": "ListProducts", "Effect": "Allow", "Action": "s3:ListBucket", "Resource": "arn:aws:s3:::shop-images",
   "Condition": {"StringLike": {"s3:prefix": "products/*"}}},
  {"Sid": "ReadProducts", "Effect": "Allow", "Action": "s3:GetObject", "Resource": "arn:aws:s3:::shop-images/products/*"} ]}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Role riêng cho mỗi service | service bị chiếm không kéo theo cả hệ | log và quyền tách bạch |
| Giới hạn tới prefix | không lộ hóa đơn khách cùng bucket | ARN hỗ trợ sẵn |
| Không khóa trong code | nhân viên nghỉ không cần đổi khóa | chuỗi credential mặc định |

### 4.3 Legacy corner
App chạy ở trung tâm dữ liệu, cần gọi S3: **IAM Roles Anywhere** (chứng chỉ X.509 đổi lấy khóa tạm). Chưa làm được: user riêng, một policy, điều kiện `aws:SourceIp`, xoay 90 ngày. SDK v1 cho Java đã hết hỗ trợ: lên v2.

## 5. Quan sát & đo đạc
- `aws sts get-caller-identity`: *tôi đang là ai?* Lệnh đầu tiên khi gặp `AccessDenied`.
- **IAM Policy Simulator** hoặc `aws iam simulate-custom-policy`: thử policy không cần gọi thật.
- **CloudTrail:** ai làm gì, 90 ngày sự kiện quản lý miễn phí.
- Credential report: khóa nào quá 90 ngày, user nào thiếu MFA.
- Alert: đăng nhập root; tạo access key mới; thay đổi policy.

## 6. Trade-offs & khi nào KHÔNG dùng
Chia quyền quá vụn: hàng trăm policy không ai đọc nổi. Bắt đầu theo *service × tài nguyên*, đừng tới từng endpoint. Managed policy của AWS (`ReadOnlyAccess`) tiện cho người, quá rộng cho app. Tách **account** cho dev/prod là ranh giới mạnh hơn mọi policy.

## 7. Cạm bẫy production
1. **`"Resource": "*"` "tạm thời"** rồi ở lại ba năm.
2. **Quên trust policy** khi tạo role → `not authorized to perform: sts:AssumeRole`.
3. **Trust policy OIDC không kiểm tra `sub`** → repo bất kỳ trên GitHub mượn được role.
4. **Tự khóa mình** bằng `Deny` quá rộng trên bucket policy; khi đó cần root để gỡ.
5. **IAM có độ trễ lan truyền** vài giây: tạo role xong dùng ngay có thể lỗi.

## 8. Liên hệ thực tế công việc
- Tìm trong mọi repo: `grep -rnE 'AKIA[0-9A-Z]{16}'`. Có kết quả thì khóa đó coi như đã lộ: thu hồi, không chỉ xóa dòng.

## 9. Self-check — Explain-back
1. Kể thuật toán đánh giá trong năm bước.
2. Implicit deny và explicit deny khác nhau thế nào khi *sửa lỗi*?
3. Trust policy và permission policy?
4. Vì sao `iam:PassRole: *` nguy hiểm?
5. App lấy khóa tạm từ đâu khi chạy trên EC2?

## 10. Cheatsheet 1 trang
- Deny > Allow > mặc định từ chối. Khác account: cả hai phía.
- Role cho máy, SSO cho người, root trong két.
- `sts get-caller-identity` trước tiên.
- S3: List → bucket, Get → `bucket/*`.
- IMDSv2 bắt buộc.

## 11. Tài liệu tham khảo
- [Policy evaluation logic](https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_policies_evaluation-logic.html).
- [Security best practices in IAM](https://docs.aws.amazon.com/IAM/latest/UserGuide/best-practices.html).
- [IAM Policy Simulator](https://docs.aws.amazon.com/IAM/latest/UserGuide/access_policies_testing-policies.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
