---
id: IAC-03
title: "Thiết kế module"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-03 · Thiết kế module

> **TL;DR** — Module là một *hàm*: input có kiểu, output rõ ràng, bên trong tự do thay đổi. Mọi nguyên tắc thiết kế API đều áp dụng.
> - Interface tốt: ít biến, có kiểu, có `validation`, mặc định **an toàn**; người dùng diễn đạt *ý định* ("prod"), không phải chi tiết AWS.
> - Module bọc đúng một resource và chuyển tiếp 40 biến là gánh nặng, không phải trừu tượng.
> - Ghép module ở root (composition), đừng lồng module trong module nhiều tầng.
> - Ghim phiên bản. Đổi tên resource bên trong là **breaking change** nếu không có khối `moved`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-02](../02-state-backend-locking/README.md) |

**Phạm vi bắt buộc**
- input/output
- versioning module
- composition
- module registry
- đừng over-abstract

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Module tốt có interface thế nào? → §3.2
- Khi nào không nên tạo module? → §3.5

**Ý tưởng lab / demo**
- Module VPC + module app tái sử dụng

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | chê được một module dở bằng lý do cụ thể |
| 2 (60') | §3.5–§6 | E4, E5 | nói được khi nào *không* tách |
| 3 (2 giờ) | §7–§10 | [lab/](./lab/README.md), E6–E8 | gọi cùng module hai lần với cấu hình khác nhau |

**Hướng tiếp cận:** viết *lời gọi* trước, module sau. Nếu lời gọi đọc lên không thành câu, interface sai.

## 1. Vấn đề: tại sao phải biết cái này?

Ba thư mục môi trường, mỗi cái 600 dòng chép nhau. Lỗ hổng SG sửa ở dev và staging, quên prod. Phản ứng ngược lại cũng tệ: một "siêu module" 180 biến, muốn thêm một tag phải đọc 2.000 dòng và chờ đội nền tảng phát hành bản mới.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** ổ cắm điện. Hai lỗ, một chuẩn. Bên trong tường là dây gì không cần biết, thợ thay dây không ảnh hưởng người cắm.

```mermaid
flowchart TB
    subgraph R["root: envs/prod — chỉ ghép nối"]
      N["module network"] -->|"vpcId, privateSubnetIds"| D["module database"]
      N -->|"vpcId, subnetIds"| A["module service"]
      D -->|"endpoint, clientSgId"| A
    end
    A --> O["output: url"]
```
**Chỗ ẩn dụ không còn đúng:** ổ cắm không có trạng thái. Module sửa bên trong có thể khiến *ngôi nhà đang có người ở* bị phá đi xây lại; interface không đổi mà plan vẫn báo `replace`.

## 3. Cơ chế bên trong

### 3.1 Module là gì với Terraform
Bất kỳ thư mục có file `.tf` nào. Thư mục bạn đứng chạy lệnh là *root module*. Gọi module chỉ thêm tiền tố vào địa chỉ: `module.database.aws_db_instance.main`. Vì địa chỉ là danh tính ([IAC-01 §3.5](../01-terraform-core/README.md)), chuyển resource vào module = đổi danh tính = xóa và tạo, trừ khi có `moved`.

Cấu trúc: `variables.tf`, `main.tf`, `outputs.tf`, `versions.tf`, `README.md`, `examples/`. Module con **không** khai báo khối `provider` cấu hình, chỉ `required_providers`: provider cấu hình bên trong làm module không xóa sạch được và không dùng được với `for_each`.

### 3.2 Module tốt có interface thế nào?
1. **Input theo ý định.** `highAvailability = true` thay vì `multiAz`, `natCount`, `replicaCount` rời rạc phải khớp nhau.
2. **Ít và có kiểu.** `object({...})` với `optional(…, mặc định)`; không dùng `any`.
3. **Từ chối sớm.** `validation` báo lỗi lúc plan bằng câu người hiểu, thay vì lỗi API sau 8 phút.
4. **Mặc định an toàn.** Quên khai báo thì được mã hóa, private, có bảo vệ xóa. Muốn kém an toàn phải *viết ra*, reviewer nhìn thấy.
5. **Output đủ để ghép.** ID, ARN, endpoint, SG. Thiếu output là người dùng phải sửa module. Đừng xuất nguyên resource: mọi thuộc tính thành hợp đồng, và có thể kèm bí mật.
6. **Nhận phụ thuộc, không tự đi tìm.** Nhận `vpcId` làm input; đừng `data "aws_vpc"` theo tag ở bên trong: thử nghiệm khó, và một ngày có hai VPC trùng tag.

Phép thử: người chưa đọc bên trong có viết được lời gọi đúng chỉ từ `variables.tf` không?

### 3.3 Ghép (composition)
Root gọi các module ngang hàng và nối output với input. Lồng sâu (module gọi module gọi module) buộc mỗi biến phải chuyển qua từng tầng: thêm một tham số là sửa bốn file. Tối đa hai tầng là mốc hợp lý.

### 3.4 Phiên bản
```hcl
source = "git::https://git.example.com/infra/modules.git//database?ref=v1.4.2"
```
SemVer áp dụng với định nghĩa *theo hậu quả của plan*:

| Thay đổi trong module | Bản |
| :--- | :---: |
| Thêm biến có mặc định, plan của người cũ rỗng | minor |
| Sửa lỗi, plan `~` vô hại | patch |
| Bỏ/đổi tên biến, đổi mặc định | major |
| Khiến resource bị thay | **major**, dù biến không đổi |

`version = "~> 1.4"` chỉ dùng được với registry; nguồn git ghim bằng `ref`. Đừng trỏ `ref=main`: prod đổi mà không có commit nào ở repo của bạn.

Registry công khai có module tốt (`terraform-aws-modules/vpc/aws`). Trước khi dùng: đọc mã, ghim phiên bản chính xác, hiểu rằng `.terraform.lock.hcl` chỉ khóa *provider*, không khóa module.

### 3.5 Khi nào không nên tạo module?
- **Mới dùng một lần.** Chưa biết phần nào sẽ thay đổi. Chờ lần thứ hai, thường là thứ ba.
- **Chỉ bọc một resource** và chuyển tiếp thuộc tính: `module "bucket"` với 40 biến giống hệt `aws_s3_bucket`. Bạn thêm một lớp phải bảo trì mà không thêm quyết định nào. Ngoại lệ: khi nó *ép chính sách* (luôn mã hóa, luôn chặn public).
- **Hai chỗ giống nhau tình cờ.** Hôm nay cùng hình dạng, mai đi hai hướng; module sẽ đầy `var.isTypeB ? … : …`.
- **Đội chưa vững Terraform.** Thư mục phẳng 300 dòng dễ sửa lúc 3 giờ sáng hơn.

Dấu hiệu đã trừu tượng quá tay: số biến tăng mỗi tháng; biến kiểu `extraArguments`; người dùng phải đọc mã module mới biết truyền gì.

Lặp vài dòng rẻ hơn một trừu tượng sai.

### 3.6 Kiểm thử
`terraform validate` + `tflint` → `terraform test` (từ 1.6) với `command = plan` để kiểm logic nhanh → `command = apply` trong account thử, tự dọn. Quan trọng nhất và rẻ nhất: chạy `plan` của *một môi trường thật đang dùng* với bản module mới, xem có `replace` không.

## 4. Code minh họa

### 4.1 Sai
```hcl
module "db" {
  source   = "git::https://git.example.com/infra/modules.git//db"   # không ghim
  multiAz  = true
  backup   = 0                 # prod không có backup, module im lặng chấp nhận
  public   = true
  settings = { any = "thing" } # kiểu any: gõ sai khóa không ai báo
}
```

### 4.2 Đúng: interface theo ý định
```hcl
# modules/database/variables.tf
variable "name" {
  type = string
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,40}$", var.name))
    error_message = "name: chữ thường, số, gạch ngang, 3–41 ký tự, bắt đầu bằng chữ."
  }
}

variable "tier" {
  type        = string
  description = "dev: rẻ, xóa được. prod: Multi-AZ, backup 14 ngày, chống xóa."
  validation {
    condition     = contains(["dev", "prod"], var.tier)
    error_message = "tier phải là dev hoặc prod."
  }
}

variable "network" {
  type = object({ vpcId = string, subnetIds = list(string) })
  validation {
    condition     = length(var.network.subnetIds) >= 2
    error_message = "RDS cần subnet ở ít nhất 2 AZ."
  }
}

variable "storageGb" {
  type    = number
  default = 20
}
```
```hcl
# modules/database/main.tf
locals {
  profile = {
    dev  = { instanceClass = "db.t4g.micro", multiAz = false, backupDays = 1, protect = false }
    prod = { instanceClass = "db.t4g.small", multiAz = true, backupDays = 14, protect = true }
  }[var.tier]
}

resource "aws_security_group" "client" {
  name_prefix = "${var.name}-client-"
  vpc_id      = var.network.vpcId
}

resource "aws_security_group" "db" {
  name_prefix = "${var.name}-db-"
  vpc_id      = var.network.vpcId
}

resource "aws_vpc_security_group_ingress_rule" "fromClients" {
  security_group_id            = aws_security_group.db.id
  referenced_security_group_id = aws_security_group.client.id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

resource "aws_db_subnet_group" "main" {
  name_prefix = "${var.name}-"
  subnet_ids  = var.network.subnetIds
}

resource "aws_db_instance" "main" {
  identifier                  = var.name
  engine                      = "postgres"
  engine_version              = "17"
  instance_class              = local.profile.instanceClass
  allocated_storage           = var.storageGb
  username                    = "app"
  manage_master_user_password = true          # AWS sinh và giữ mật khẩu, không vào state
  multi_az                    = local.profile.multiAz
  backup_retention_period     = local.profile.backupDays
  deletion_protection         = local.profile.protect
  skip_final_snapshot         = !local.profile.protect
  final_snapshot_identifier   = "${var.name}-final"
  storage_encrypted           = true          # không có biến để tắt
  publicly_accessible         = false
  db_subnet_group_name        = aws_db_subnet_group.main.name
  vpc_security_group_ids      = [aws_security_group.db.id]
}
```
```hcl
# modules/database/outputs.tf
output "endpoint"        { value = aws_db_instance.main.address }
output "secretArn"       { value = aws_db_instance.main.master_user_secret[0].secret_arn }
output "clientSecurityGroupId" {
  value       = aws_security_group.client.id
  description = "Gắn SG này vào app thì app nói chuyện được với DB."
}
```
Lời gọi đọc thành câu:
```hcl
module "ordersDb" {
  source  = "../../modules/database"
  name    = "orders"
  tier    = "prod"
  network = { vpcId = module.network.vpcId, subnetIds = module.network.dataSubnetIds }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `tier` thay vì 5 biến | không thể có "prod không backup" | tổ hợp sai không diễn đạt được |
| Không có biến tắt mã hóa | kiểm toán hỏi, trả lời trong một câu | chính sách nằm trong mã |
| Xuất SG client | đội app tự cấp quyền, không sửa module DB | đảo chiều phụ thuộc |

### 4.3 Đổi tên bên trong mà không phá người dùng
```hcl
moved {
  from = aws_db_instance.db
  to   = aws_db_instance.main
}
```
Đặt trong *module*, mọi người dùng nâng phiên bản đều được chuyển êm.

### 4.4 Legacy corner
Hệ cũ có "script tạo môi trường" 1.500 dòng bash với 30 tham số vị trí. Đừng dịch từng dòng sang module. Bắt đầu từ câu hỏi: hôm nay người ta gọi nó với *những bộ tham số nào*? Thường chỉ 3–4 bộ; đó chính là các `tier`.

## 5. Quan sát & đo đạc
- Số biến mỗi module (trên 20 là tín hiệu xem lại), tỉ lệ biến chưa ai đổi khỏi mặc định (có thể xóa).
- Số phiên bản module khác nhau đang chạy: quá 3 là nợ nâng cấp.
- Thời gian từ "cần một service mới" tới "chạy ở dev".

## 6. Trade-offs & khi nào KHÔNG dùng
| | Module cục bộ (`../../modules`) | Repo riêng + tag | Registry riêng |
| :--- | :--- | :--- | :--- |
| Sửa và thử | nhanh, một PR | hai PR | hai PR |
| Dev và prod khác phiên bản | không | **có** | có |
| Hợp với | một đội, một repo | nhiều đội | nhiều đội, cần tìm kiếm |

Bắt đầu với cục bộ. Tách repo khi có đội thứ hai dùng.

## 7. Cạm bẫy production
1. **`ref=main`** → thay đổi vào prod không qua PR nào của bạn.
2. **Đổi tên resource trong module** không kèm `moved` → mọi người dùng mất DB khi nâng bản.
3. **Biến mật khẩu có mặc định.**
4. **`count = var.create ? 1 : 0` rải khắp module** → output phải `[0]`, lỗi khi tắt. Dùng `count` ở *lời gọi module*.
5. **Module tự tạo VPC riêng** vì "tiện" → 12 VPC, 12 NAT gateway.

## 8. Liên hệ thực tế công việc
- Đếm số thư mục cấu hình chép nhau ở chỗ bạn. Lấy lần sửa bảo mật gần nhất: có chỗ nào bị sót?

## 9. Self-check — Explain-back
1. Vì sao chuyển resource vào module có thể xóa nó?
2. Bốn đặc điểm của interface tốt?
3. Ba trường hợp không nên tách module?
4. Đổi mặc định của một biến là minor hay major? Vì sao?
5. Vì sao module nên nhận `vpcId` thay vì tự tìm?

## 10. Cheatsheet 1 trang
- Viết lời gọi trước.
- Ý định > chi tiết. Mặc định an toàn. Validation sớm.
- Ghép ở root, tối đa hai tầng.
- Ghim `ref`/`version`. Replace = major.
- Chờ lần dùng thứ hai rồi hãy tách.

## 11. Tài liệu tham khảo
- [Module creation: recommended pattern](https://developer.hashicorp.com/terraform/tutorials/modules/pattern-module-creation) · [Module composition](https://developer.hashicorp.com/terraform/language/modules/develop/composition) · [Tests](https://developer.hashicorp.com/terraform/language/tests).
- Brikman, *Terraform: Up & Running*, ch. 4, 8.
- Sandi Metz, "The Wrong Abstraction".

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-04](../04-multi-env-layout/README.md)
