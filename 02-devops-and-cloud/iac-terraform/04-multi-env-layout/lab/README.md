# IAC-04 · Lab — Layout dev/prod và một lần promote

> **Mục tiêu:** hai môi trường, hai tầng, state tách; promote phiên bản module rồi lùi lại.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** **$0**. Lab dùng provider `local` (tạo file) để tập *quy trình*. Khi quen, thay bằng module AWS của [IAC-03](../../03-modules-design/lab/README.md).

## 1. Dựng khung
```text
repo-modules/service/main.tf        ← một repo git riêng
repo-infra/envs/dev/{network,app}/main.tf
repo-infra/envs/prod/{network,app}/main.tf
```
`repo-modules/service/main.tf`:
```hcl
terraform {
  required_providers { local = { source = "hashicorp/local", version = "~> 2.5" } }
}

variable "name"     { type = string }
variable "replicas" { type = number }
variable "outDir"   { type = string }

resource "local_file" "instance" {
  for_each = toset([for i in range(var.replicas) : tostring(i)])
  filename = "${var.outDir}/${var.name}-${each.key}.conf"
  content  = "service=${var.name}\nversion=1\n"
}
```
```bash
cd repo-modules && git init && git add . && git commit -m "service module" && git tag v1.0.0
```

## 2. Hai tầng, hai môi trường
`envs/dev/network/main.tf`:
```hcl
terraform {
  required_providers { local = { source = "hashicorp/local", version = "~> 2.5" } }
  backend "local" { path = "../../../state/dev/network.tfstate" }
}

resource "local_file" "contract" {
  filename = "../../../state/dev/network.json"       # đóng vai SSM Parameter
  content  = jsonencode({ outDir = abspath("../../../out/dev") })
}
```
`envs/dev/app/main.tf`:
```hcl
terraform {
  required_providers { local = { source = "hashicorp/local", version = "~> 2.5" } }
  backend "local" { path = "../../../state/dev/app.tfstate" }
}

locals { network = jsondecode(file("../../../state/dev/network.json")) }

module "orders" {
  source   = "git::file:///F:/duong/dan/toi/repo-modules//service?ref=v1.0.0"
  name     = "orders"
  replicas = 1
  outDir   = local.network.outDir
}
```
Prod tương tự: đổi mọi `dev` thành `prod`, `replicas = 3`. Apply `network` trước, `app` sau. Thử làm ngược: lỗi gì?

## 3. Promote
Trong module: đổi `version=1` thành `version=2`, commit, tag `v1.1.0`.
1. Dev: `ref=v1.1.0` → `terraform init -upgrade` → plan → apply → xem file.
2. Prod: `plan` *trước khi* đổi gì. Dự đoán: có thay đổi không? ______
3. Đổi prod, plan, apply.
4. Lùi prod về `v1.0.0`.

| Môi trường | ref | Plan (add/change/destroy) |
| :--- | :--- | :--- |
| dev nâng | v1.1.0 | |
| prod chưa đổi | v1.0.0 | |
| prod nâng | v1.1.0 | |
| prod lùi | v1.0.0 | |

## 4. Gây lỗi có chủ đích
Chép `envs/dev/app` thành `envs/staging/app`, *quên* đổi đường dẫn state. Plan nói gì? Viết script của E7 để bắt nó.

## Kỳ vọng
Prod không đổi gì cho tới khi `ref` của prod đổi. Bước 4 plan "No changes" dù staging chưa từng tồn tại: đó chính là dấu hiệu đang dùng state của người khác.

## 🧹 Teardown
`terraform destroy` từng thư mục `app` rồi `network`, hoặc xóa thư mục lab.

## Khi gặp lỗi
- `ref` mới không ăn: quên `init -upgrade`.
- Lỗi đường dẫn git trên Windows: dùng `/`, không dùng `\`.
