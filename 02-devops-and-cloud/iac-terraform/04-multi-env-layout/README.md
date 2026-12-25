---
id: IAC-04
title: "Tổ chức multi-environment"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-04 · Tổ chức multi-environment

> **TL;DR** — Bố cục thư mục quyết định *một lệnh nhầm phá được bao nhiêu*. Tách state theo blast radius, không theo loại tài nguyên.
> - Mặc định: mỗi môi trường một thư mục, một state, một account AWS. Workspace chỉ hợp cho bản sao tạm giống hệt nhau.
> - Tách tiếp theo **tầng**: thứ hiếm đổi và nguy hiểm (mạng, DB) nằm riêng với thứ đổi hằng ngày (app).
> - Promote là *cùng một phiên bản* đi qua từng môi trường, không phải chép tay thay đổi.
> - Plan phải được duyệt ở **từng** môi trường: cùng code, dữ liệu khác nhau, plan khác nhau.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-03](../03-modules-design/README.md) |

**Phạm vi bắt buộc**
- directory-per-env vs workspace
- Terragrunt (biết)
- promote thay đổi dev → prod
- tách state theo blast radius

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Tách state theo tiêu chí nào? → §3.3
- Promote thay đổi giữa môi trường an toàn ra sao? → §3.4

**Ý tưởng lab / demo**
- Layout dev/staging/prod cho Project 2

**Tài liệu gốc gợi ý**
- Terraform: Up & Running
- developer.hashicorp.com/terraform
- Ansible docs
- HashiCorp Vault docs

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | vẽ được sơ đồ state của Project 2 và giải thích mỗi đường cắt |
| 2 (60') | §3.4–§6 | E4, E5 | mô tả được hành trình của một thay đổi từ dev tới prod |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | promote được một phiên bản, và lùi lại được |

**Hướng tiếp cận:** với mỗi file state, hỏi: "nếu lỡ `destroy` ở đây thì mất gì, ai bị gọi dậy?" Câu trả lời quá dài nghĩa là state quá to.

Bài này nói về *cách tổ chức*. Riêng việc chọn workspace hay thư mục: xem [CD-09](../../../01-software-engineering/concept-decisions/terraform-workspace-vs-directory.md).

## 1. Vấn đề: tại sao phải biết cái này?

Một state 900 tài nguyên cho cả dev lẫn prod. `plan` mất 9 phút. Muốn đổi một tag ở dev phải có quyền ghi vào prod. Một hôm ai đó refactor SG ở dev, plan dài 300 dòng, không ai nhìn thấy ba dòng cuối thuộc về prod.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** khoang kín của tàu. Một khoang thủng, tàu vẫn nổi. Nhưng quá nhiều khoang thì đi từ đầu tàu tới cuối tàu phải mở 20 cánh cửa.

```mermaid
flowchart TB
    subgraph prod["Account prod"]
      PN["network<br/>vài lần/năm"] --> PD["data<br/>vài lần/quý"] --> PA["app<br/>nhiều lần/tuần"]
    end
    subgraph dev["Account dev"]
      DN[network] --> DD[data] --> DA[app]
    end
    M["modules @ v1.5"] -.-> DA
    M2["modules @ v1.4"] -.-> PA
    DA ==>|"promote: nâng v1.4 → v1.5"| PA
```
**Chỗ ẩn dụ không còn đúng:** khoang tàu độc lập. Các state phụ thuộc nhau một chiều: đổi ở `network` có thể làm `app` gãy mà plan của `network` không nói gì.

## 3. Cơ chế bên trong

### 3.1 Bố cục tham khảo
```text
infra/
├── modules/                 # không có backend, không có giá trị môi trường
│   ├── network/  database/  service/
└── envs/
    ├── dev/
    │   ├── network/   main.tf  backend.tf
    │   ├── data/
    │   └── app/
    ├── staging/ …
    └── prod/    …
```
Trong `envs/prod/app` chỉ có: backend, provider, lời gọi module, và giá trị. Thấy khối `resource` nằm trực tiếp ở đây là dấu hiệu module còn thiếu.

### 3.2 Account riêng cho mỗi môi trường
Thư mục riêng ngăn *nhầm lẫn*; account riêng ngăn *hậu quả*. Khóa của dev không thể đụng prod, hạn mức không tranh nhau, hóa đơn tách sẵn. AWS Organizations miễn phí. Provider chặn nhầm account:
```hcl
provider "aws" {
  region              = "ap-southeast-1"
  allowed_account_ids = ["222222222222"]     # đang đăng nhập nhầm account → lỗi ngay, chưa gọi gì
}
```
Một dòng này đáng giá hơn mọi quy ước đặt tên.

### 3.3 Tách state theo tiêu chí nào?
Xét bốn câu, câu nào "khác nhau" là có lý do để cắt:

| Tiêu chí | Ví dụ |
| :--- | :--- |
| **Blast radius:** hỏng thì mất gì | DB và app |
| **Nhịp thay đổi** | VPC mỗi năm, app mỗi ngày |
| **Ai sở hữu / quyền gì** | đội mạng, đội sản phẩm |
| **Vòng đời** | môi trường PR sống 2 giờ, DB sống 5 năm |

Tiêu chí *sai*: tách theo loại dịch vụ ("mọi SG một chỗ, mọi IAM một chỗ"). Mọi thay đổi khi đó phải đi qua ba state.

**Cái giá của việc tách:**
- Không còn tham chiếu trực tiếp; phải truyền giá trị qua SSM hoặc remote state ([IAC-02 §4.3](../02-state-backend-locking/README.md)).
- Thứ tự apply là việc của bạn, không phải của đồ thị Terraform.
- Plan không thấy ảnh hưởng xuyên state. Xóa một subnet ở `network` trong khi `app` còn dùng: plan sạch, apply treo rồi lỗi `DependencyViolation`.

Điểm bắt đầu hợp lý: **3 môi trường × 3 tầng = 9 state**, mỗi cái dưới ~200 resource. Người học một mình: 2 × 2 là đủ.

### 3.4 Promote thay đổi giữa môi trường an toàn ra sao?
1. **Đơn vị promote là phiên bản**: module `v1.5.0`, hoặc commit SHA. Không phải "nhớ sửa giống dev".
2. PR 1: sửa module → gắn tag. PR 2: dev nâng lên → plan → duyệt → apply. Chờ và *kiểm chứng* (health check, dashboard).
3. PR 3: staging. PR 4: prod. Mỗi PR một dòng khác biệt: `ref=v1.4.2` → `ref=v1.5.0`.
4. **Đọc plan từng nơi.** Dev có DB rỗng nên thay DB trông vô hại; cùng code đó ở prod là mất dữ liệu.
5. Lùi: PR trả về phiên bản cũ. Chỉ đúng khi thay đổi *đảo ngược được*. Xóa DB thì không.

Trong pipeline: plan khi mở PR (đăng lên comment), lưu file plan làm artifact, apply đúng file đó sau khi merge, `environment: production` cần người duyệt, `concurrency` để mỗi state chỉ có một job ([CICD-03](../../ci-cd-pipelines/03-gha-advanced/README.md)). Role plan chỉ đọc; role apply chỉ dùng được từ nhánh `main` ([CICD-04](../../ci-cd-pipelines/04-oidc-to-aws/README.md)).

File plan chứa giá trị bí mật ở dạng rõ, giống state: artifact phải được hạn chế quyền đọc.

### 3.5 Khác biệt giữa môi trường
Khác về **kích thước và số lượng**: chấp nhận được, đưa vào biến. Khác về **cấu trúc** (staging không có ALB, prod có): staging không còn kiểm được điều gì về ALB. Ghi mọi khác biệt cấu trúc vào một bảng trong README, kèm lý do.

### 3.6 Terragrunt (biết để đọc)
Công cụ bọc Terraform để bớt lặp: sinh `backend` từ đường dẫn, kế thừa cấu hình, khai báo `dependency` giữa các state, chạy nhiều thư mục theo thứ tự (`run --all apply`). Đáng dùng khi có hàng chục thư mục. Dưới mười, nó thêm một ngôn ngữ và một lớp phải gỡ lỗi. Terraform Stacks (HCP) nhắm cùng bài toán nhưng gắn với dịch vụ của họ.

## 4. Code minh họa

### 4.1 Sai
```hcl
resource "aws_db_instance" "main" {
  instance_class      = terraform.workspace == "prod" ? "db.r6g.large" : "db.t4g.micro"
  deletion_protection = terraform.workspace == "prod"      # gõ nhầm workspace "Prod" → false
}
```

### 4.2 Đúng: `envs/prod/app/main.tf`
```hcl
data "aws_ssm_parameter" "network" { name = "/platform/network" }

locals { network = jsondecode(data.aws_ssm_parameter.network.value) }

module "orders" {
  source  = "git::https://git.example.com/infra/modules.git//service?ref=v1.4.2"
  name    = "orders"
  tier    = "prod"
  image   = "123456789012.dkr.ecr.ap-southeast-1.amazonaws.com/orders@sha256:4f2a…"
  network = local.network
}
```
Tầng `network` ghi ra:
```hcl
resource "aws_ssm_parameter" "network" {
  name  = "/platform/network"
  type  = "String"
  value = jsonencode({ vpcId = module.network.vpcId, appSubnetIds = module.network.subnetIds["app"] })
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Tầng data riêng | deploy app hằng ngày không thể chạm DB | role CI của app không có quyền RDS |
| Ghim `ref` mỗi môi trường | prod không đổi khi dev thử | mỗi nơi một phiên bản |
| Truyền qua SSM | đội app không đọc state mạng | một giá trị, quyền riêng |

### 4.3 Legacy corner
Công ty có "môi trường UAT đặc biệt" sửa tay nhiều năm. Đừng ép vào cùng module ngay. Import nguyên trạng thành thư mục riêng, viết ra danh sách khác biệt, xóa dần từng khác biệt bằng từng PR.

## 5. Quan sát & đo đạc
- Thời gian `plan` mỗi thư mục (mục tiêu dưới 60 giây).
- Độ trễ promote: từ dev tới prod mấy ngày? Càng lâu, bản promote càng to và càng rủi ro.
- Số khác biệt cấu trúc giữa staging và prod.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Ít state | Nhiều state |
| :--- | :--- | :--- |
| Một lệnh dựng tất cả | có | cần script/Terragrunt |
| Lỗi lan | rộng | hẹp |
| Ảnh hưởng chéo | plan thấy | plan **không** thấy |
| Tranh khóa | nhiều | ít |

Dự án một người, hạ tầng tạm: một state mỗi môi trường là đủ. Tách tầng khi có dữ liệu cần giữ.

## 7. Cạm bẫy production
1. **Đổi tầng dưới trước khi tầng trên thôi dùng.** Xóa theo hai bước, như [expand–contract](../../ci-cd-pipelines/10-db-migration-expand-contract/README.md).
2. **Thư mục prod và dev cùng một role admin** → cắt state mà không cắt quyền.
3. **Chép thư mục, quên đổi `key` của backend** → môi trường mới ghi đè state của môi trường cũ. Kiểm tra bằng CI: `key` phải khớp đường dẫn.
4. **Staging "tạm" khác prod** rồi thành mãi mãi.
5. **`run --all apply`** không đọc plan từng cái.

## 8. Liên hệ thực tế công việc
- Thay đổi hạ tầng gần nhất lên prod ở chỗ bạn: có chắc nó *giống hệt* thứ đã thử ở staging không? Chứng minh bằng gì?

## 9. Self-check — Explain-back
1. Bốn tiêu chí tách state?
2. Cái giá của việc tách?
3. Vì sao phải duyệt plan ở từng môi trường dù code giống nhau?
4. `allowed_account_ids` ngăn được sự cố nào?
5. Khi nào Terragrunt đáng dùng?

## 10. Cheatsheet 1 trang
- `envs/<env>/<tầng>`; account riêng; `allowed_account_ids`.
- network → data → app.
- Promote phiên bản, mỗi PR một môi trường.
- Khác kích thước: được. Khác cấu trúc: ghi lý do.
- `key` backend = đường dẫn thư mục.

## 11. Tài liệu tham khảo
- [Terraform recommended practices](https://developer.hashicorp.com/terraform/cloud-docs/recommended-practices) · [Workspaces: when not to use](https://developer.hashicorp.com/terraform/cli/workspaces).
- [AWS multi-account strategy](https://docs.aws.amazon.com/whitepapers/latest/organizing-your-aws-environment/organizing-your-aws-environment.html) · [Terragrunt docs](https://terragrunt.gruntwork.io/docs/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-05](../05-drift-import-refactor/README.md)
