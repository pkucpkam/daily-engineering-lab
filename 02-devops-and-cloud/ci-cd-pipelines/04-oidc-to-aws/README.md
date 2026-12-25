---
id: CICD-04
title: "OIDC từ CI tới AWS"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-04 · OIDC từ CI tới AWS

> **TL;DR** — Thay chìa khóa vĩnh viễn trong CI bằng giấy tờ tùy thân có hạn vài phút. GitHub ký một token nói "tôi là job này, repo này, nhánh này"; AWS kiểm chữ ký rồi phát khóa tạm.
> - Không còn bí mật để lộ, để xoay, để quên.
> - An toàn hay không nằm ở **điều kiện `sub`** của trust policy. `repo:acme/*` nghĩa là *mọi* repo, mọi nhánh, mọi PR.
> - Deploy prod: ràng buộc theo `environment:production`, và environment chỉ cho nhánh `main`.
> - Tách role: PR chỉ đọc, main mới được ghi.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-03](../03-gha-advanced/README.md) |

**Phạm vi bắt buộc**
- vì sao không dùng access key dài hạn
- OIDC trust
- giới hạn theo repo/branch

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Rủi ro của access key trong secrets CI? → §3.1
- Giới hạn chỉ branch main được deploy prod thế nào? → §3.4

**Ý tưởng lab / demo**
- GitHub Actions assume role AWS bằng OIDC

**Tài liệu gốc gợi ý**
- Continuous Delivery (Humble, Farley)
- GitHub Actions docs
- Jenkins docs
- Argo CD docs
- DORA research (dora.dev)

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | vẽ được 4 bước trao đổi token không nhìn tài liệu |
| 2 (45') | §3.4–§6 | E4, E5 | đọc một trust policy và chỉ ra ai vào được |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | job ở nhánh khác bị từ chối, bạn đọc được vì sao |

**Hướng tiếp cận:** học bằng cách *thử vào trái phép*. Cấu hình xong mà chưa thấy nó từ chối ai thì chưa biết nó có đúng không.

## 1. Vấn đề: tại sao phải biết cái này?

`AWS_ACCESS_KEY_ID` nằm trong secrets của repo từ ba năm trước, thuộc user `ci-deploy` có quyền `AdministratorAccess`. Một action bên thứ ba bị chèn mã, in biến môi trường ra log. Khóa đó còn dùng được mãi cho tới khi có người tắt, từ bất cứ máy nào trên thế giới.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** vào tòa nhà bằng thẻ sao chép được, so với xuất trình căn cước mỗi lần để nhận thẻ khách một giờ. Lễ tân không cất gì của bạn cả; họ chỉ tin nơi *cấp* căn cước và đọc các dòng ghi trên đó.

```mermaid
sequenceDiagram
    participant J as Job (GitHub runner)
    participant G as GitHub OIDC
    participant S as AWS STS
    participant A as AWS API
    J->>G: xin token, audience = sts.amazonaws.com
    G-->>J: JWT ký bằng khóa của GitHub<br/>sub = repo:acme/orders:environment:production
    J->>S: AssumeRoleWithWebIdentity(role, JWT)
    S->>S: kiểm chữ ký, hạn, aud, sub theo trust policy
    S-->>J: khóa tạm, 1 giờ
    J->>A: gọi API bằng khóa tạm
```
**Chỗ ẩn dụ không còn đúng:** lễ tân nhìn mặt bạn. STS chỉ đọc chữ trên giấy: trust policy viết lỏng thì *giấy thật của người lạ* cũng qua.

## 3. Cơ chế bên trong

### 3.1 Rủi ro của access key trong secrets CI?
1. **Sống vĩnh viễn.** Lộ hôm nay, bị dùng ba tháng sau vẫn được.
2. **Dùng được từ bất cứ đâu,** không gắn với job.
3. **Nhiều đường lộ:** action bên thứ ba, `echo` nhầm, artifact, file cấu hình trong image, máy self-hosted. Che `***` trong log chỉ khớp chuỗi nguyên văn; mã hóa base64 là lọt.
4. **Phình quyền:** một khóa dùng cho mọi việc nên quyền chỉ tăng.
5. **Không truy được:** CloudTrail ghi `user/ci-deploy`, không biết job nào, PR nào.
6. **Không ai xoay,** vì không biết hỏng gì.

OIDC xử lý 1, 2, 5, 6 trọn vẹn; 4 vẫn tùy bạn. Điều 3 còn một phần: mã độc *trong* job vẫn dùng được khóa tạm trong thời gian job chạy. OIDC thu hẹp thiệt hại, không chữa chuỗi cung ứng ([CICD-06](../06-supply-chain-security/README.md)).

### 3.2 Token chứa gì
```json
{
  "iss": "https://token.actions.githubusercontent.com",
  "aud": "sts.amazonaws.com",
  "sub": "repo:acme/orders:environment:production",
  "repository": "acme/orders", "ref": "refs/heads/main",
  "workflow_ref": "acme/orders/.github/workflows/deploy.yml@refs/heads/main",
  "event_name": "push", "exp": 1766620000
}
```
`sub` đổi *theo ngữ cảnh* của job:

| Job | `sub` |
| :--- | :--- |
| push nhánh main, không environment | `repo:acme/orders:ref:refs/heads/main` |
| push tag | `repo:acme/orders:ref:refs/tags/v1.2.0` |
| pull request | `repo:acme/orders:pull_request` |
| có `environment: production` | `repo:acme/orders:environment:production` |

Dòng cuối: có environment thì `sub` **không còn chứa nhánh**. Bỏ sót điểm này là lỗ hổng phổ biến. GitHub cho phép tùy biến định dạng `sub`; tổ chức có thể đã đổi, nên hãy in ra xem token thật của mình.

### 3.3 Cấu hình phía AWS
Một *identity provider* cho mỗi account, trỏ tới `iss`. Một *role* với trust policy: ai được đóng vai. Và *permission policy*: vào rồi được làm gì. Hai policy này trả lời hai câu khác nhau ([AWS-01](../../aws-cloud/01-iam-least-privilege/README.md)).

### 3.4 Giới hạn chỉ branch main được deploy prod thế nào?
Hai cách, chọn theo việc có cần người duyệt không:

**Cách 1, theo nhánh:** `sub` = `repo:acme/orders:ref:refs/heads/main`. Job *không* khai báo environment.

**Cách 2, theo environment (nên dùng cho prod):**
1. Trust policy: `sub` = `repo:acme/orders:environment:production`.
2. Trên GitHub, environment `production` đặt *Deployment branches* = chỉ `main`, và người duyệt.
3. Nhánh `main` được bảo vệ: phải qua PR có review.

Ba lớp nối nhau, thiếu lớp 2 thì hỏng: ai có quyền ghi vào repo tạo nhánh `x`, thêm job có `environment: production`, và nhận token hợp lệ.

**Sai hay gặp:**

| Điều kiện | Ai vào được |
| :--- | :--- |
| `repo:acme/orders:*` | mọi nhánh, và cả job `pull_request` |
| `repo:acme/*` | mọi repo của tổ chức, kể cả repo thử nghiệm |
| `StringLike` với `repo:acme*` | cả tổ chức tên `acme-evil` |
| thiếu điều kiện `sub` | **mọi repo trên GitHub**. AWS hiện từ chối tạo role kiểu này với GitHub, nhưng role cũ cần kiểm tra lại |

### 3.5 Tách role
| Role | Trust | Quyền |
| :--- | :--- | :--- |
| `ci-plan` | `pull_request` và `main` | chỉ đọc; đọc state |
| `ci-deploy-staging` | environment staging | ghi vào account staging |
| `ci-deploy-prod` | environment production | ghi, *đúng* các dịch vụ cần, có permissions boundary |

Role cho PR: nhớ rằng người mở PR sửa được cả workflow, nên coi như *họ* đang cầm quyền đó. `terraform plan` đọc được state thì đọc được bí mật trong state.

## 4. Code minh họa

### 4.1 Sai
```yaml
env:
  AWS_ACCESS_KEY_ID: ${{ secrets.AWS_ACCESS_KEY_ID }}           # mọi step, mọi action đều thấy
  AWS_SECRET_ACCESS_KEY: ${{ secrets.AWS_SECRET_ACCESS_KEY }}
```

### 4.2 Đúng: phía AWS bằng Terraform
```hcl
resource "aws_iam_openid_connect_provider" "github" {
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"]
}

data "aws_iam_policy_document" "trustProd" {
  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]
    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"                                   # không dùng StringLike khi không cần
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["repo:acme/orders:environment:production"]
    }
  }
}

resource "aws_iam_role" "deployProd" {
  name                 = "ci-deploy-prod"
  assume_role_policy   = data.aws_iam_policy_document.trustProd.json
  max_session_duration = 3600
}
```

### 4.3 Phía workflow
```yaml
jobs:
  deploy:
    runs-on: ubuntu-24.04
    environment: production
    permissions:
      id-token: write            # được XIN token OIDC; không phải quyền ghi vào repo
      contents: read
    steps:
      - uses: actions/checkout@v4
      - uses: aws-actions/configure-aws-credentials@v4     # thật: ghim SHA
        with:
          role-to-assume: arn:aws:iam::222222222222:role/ci-deploy-prod
          role-session-name: orders-${{ github.run_id }}   # truy từ CloudTrail về đúng lượt chạy
          aws-region: ap-southeast-1
      - run: aws sts get-caller-identity
      - run: ./deploy.sh
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `StringEquals` trên `sub` | chỉ đúng một con đường tới production | không có ký tự đại diện để đoán sai |
| `role-session-name` có run id | sự cố hỏi "ai làm", trả lời trong một phút | hiện trong CloudTrail |
| `id-token: write` ở cấp job | job test không xin được danh tính | quyền tối thiểu |

### 4.4 Legacy corner
Jenkins on-premise không có OIDC sẵn: chạy agent trên EC2 với instance role, hoặc dùng IAM Roles Anywhere (chứng chỉ X.509) cho máy ngoài AWS. Nếu buộc phải dùng access key: user riêng cho từng pipeline, quyền tối thiểu, điều kiện IP nguồn, xoay hằng tháng tự động.

Cùng mẫu này dùng được cho GCP, Azure, Vault, và Kubernetes (IRSA cũng là OIDC).

## 5. Quan sát & đo đạc
- CloudTrail `AssumeRoleWithWebIdentity`: ai, `sub` nào, thành công hay `AccessDenied`. Cảnh báo khi có `sub` lạ.
- Số access key còn sống trong account; mục tiêu 0 cho CI. IAM credential report cho ngày dùng cuối.
- IAM Access Analyzer: role tin bên ngoài quá rộng.

## 6. Trade-offs & khi nào KHÔNG dùng
Phụ thuộc vào GitHub: GitHub ngừng thì không deploy được. Cần đường khẩn cấp: người có quyền, MFA, runbook. Vẫn tốt hơn một khóa vĩnh viễn "phòng khi cần".

GitOps ([CICD-11](../11-gitops-argocd/README.md)) đi xa hơn: CI không cần quyền vào cluster nào cả, cluster tự kéo về.

## 7. Cạm bẫy production
1. **Environment không giới hạn nhánh** (§3.4).
2. **Đại diện `*`** trong `sub`.
3. **Role CI có `iam:*`** → tự nâng quyền. Dùng permissions boundary.
4. **Chuyển sang OIDC nhưng quên xóa khóa cũ.** Rủi ro còn nguyên.
5. **Job dài hơn hạn khóa** → lỗi `ExpiredToken` giữa apply. Tăng thời hạn hoặc tách job.
6. **`pull_request_target` + `id-token: write` + checkout mã của PR** → người lạ nhận danh tính của bạn.

## 8. Liên hệ thực tế công việc
- Liệt kê mọi khóa dài hạn trong CI ở chỗ bạn. Cái nào có quyền lớn nhất, tạo từ khi nào?

## 9. Self-check — Explain-back
1. Bốn bước trao đổi token?
2. `sub` thay đổi thế nào khi thêm `environment`?
3. Ba lớp để chỉ `main` deploy được prod?
4. OIDC không bảo vệ khỏi điều gì?
5. Vì sao role cho PR phải chỉ đọc?

## 10. Cheatsheet 1 trang
- `permissions: id-token: write` ở job cần.
- Trust: `StringEquals` cả `aud` và `sub`.
- Prod: `environment` + giới hạn nhánh + người duyệt.
- Thử từ nhánh khác: phải bị từ chối.
- Xóa khóa cũ. Kiểm tra CloudTrail.

## 11. Tài liệu tham khảo
- GitHub: [OIDC concepts](https://docs.github.com/en/actions/concepts/security/openid-connect) · [Configuring OIDC in AWS](https://docs.github.com/en/actions/how-tos/secure-your-work/security-harden-deployments/oidc-in-aws).
- AWS: [Create an OIDC provider](https://docs.aws.amazon.com/IAM/latest/UserGuide/id_roles_providers_create_oidc.html) · [IAM Roles Anywhere](https://docs.aws.amazon.com/rolesanywhere/latest/userguide/introduction.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-05](../05-quality-gates/README.md)
