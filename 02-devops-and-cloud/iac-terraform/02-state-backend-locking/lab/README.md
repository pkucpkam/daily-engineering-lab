# IAC-02 · Lab — Phá và cứu state

> **Mục tiêu:** remote state trên S3 có khóa; thấy hai apply tranh nhau; khôi phục state bị hỏng.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính:** dưới $0,01 (vài object S3, SSM parameter loại standard miễn phí). Có thể làm bằng LocalStack, nhưng nên dùng S3 thật để thấy khóa thật.

## Phần A — Bootstrap
`bootstrap/main.tf`: dùng khối ở [README §4.2](../README.md), thêm provider `aws ~> 6.0` và `output "bucket"`. `init`, `apply`, ghi lại tên bucket.

`app/main.tf`:
```hcl
terraform {
  required_version = ">= 1.11"
  required_providers {
    aws  = { source = "hashicorp/aws", version = "~> 6.0" }
    time = { source = "hashicorp/time", version = "~> 0.12" }
  }
  backend "s3" {
    bucket       = "THAY-TEN-BUCKET"
    key          = "lab/app/terraform.tfstate"
    region       = "ap-southeast-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" { region = "ap-southeast-1" }

variable "note" { default = "v1" }

resource "time_sleep" "slow" {
  create_duration = "60s"
  triggers        = { note = var.note }        # đổi note → chờ 60 giây, đủ lâu để tranh khóa
}

resource "aws_ssm_parameter" "note" {
  name  = "/lab/iac02/note"
  type  = "String"
  value = time_sleep.slow.triggers.note
}

resource "aws_ssm_parameter" "secret" {
  name  = "/lab/iac02/secret"
  type  = "SecureString"
  value = "not-a-real-password"
}
```
```bash
terraform init && terraform apply
terraform state pull | grep not-a-real-password
```
Dòng cuối tìm thấy gì? Đó là toàn bộ lý lẽ của §3.2.

## Phần B — Tranh khóa
**Dự đoán:** terminal 2 sẽ chờ, lỗi, hay đè?
```bash
# terminal 1
terraform apply -auto-approve -var note=v2
# terminal 2, trong lúc 1 đang chạy
terraform apply -auto-approve -var note=v3
aws s3 ls s3://THAY-TEN-BUCKET/lab/app/
terraform apply -auto-approve -var note=v3 -lock-timeout=2m
```
Thử tiếp plan cũ: `plan -var note=v4 -out=old.tfplan`, rồi `apply -auto-approve -var note=v5`, rồi `apply old.tfplan`.

| Tình huống | Thông báo | Cơ chế nào chặn |
| :--- | :--- | :--- |
| Hai apply cùng lúc | | |
| Plan cũ | | |

Khóa mồ côi: chạy apply rồi *đóng hẳn* cửa sổ terminal giữa chừng. Chạy lại, đọc lỗi, xác nhận không còn tiến trình `terraform`, `force-unlock <ID>`.

## Phần C — Mất state
```bash
terraform state pull > backup.tfstate
aws s3 rm s3://THAY-TEN-BUCKET/lab/app/terraform.tfstate
terraform plan
```
Plan nói gì? **Đừng apply.** Khôi phục bằng versioning:
```bash
aws s3api list-object-versions --bucket THAY-TEN-BUCKET --prefix lab/app/terraform.tfstate \
  --query '{V:Versions[].[VersionId,LastModified,Size],D:DeleteMarkers[].[VersionId,IsLatest]}'
aws s3api delete-object --bucket THAY-TEN-BUCKET --key lab/app/terraform.tfstate --version-id <ID của delete marker>
terraform plan
```
Xóa *delete marker* làm version trước hiện lại.

## Phần D — Drift
Sửa `/lab/iac02/note` trên Console. Chạy `plan -refresh-only`, rồi `plan`. Hai kết quả khác nhau thế nào?

## Kỳ vọng
Phần C kết thúc bằng "No changes".

## 🧹 Teardown
`terraform destroy` trong `app/`. Với bucket: gỡ `prevent_destroy`, thêm `force_destroy = true`, `apply`, rồi `destroy` trong `bootstrap/`.

## Khi gặp lỗi
- `NoSuchBucket` khi init: sai tên hoặc sai vùng.
- `AccessDenied` lúc *nhả* khóa: thiếu `s3:DeleteObject` trên `*.tflock`.
- `Backend configuration changed`: chạy `init -reconfigure` (bỏ state cũ) hoặc `-migrate-state` (mang theo). Chọn nhầm là mất dấu state.
