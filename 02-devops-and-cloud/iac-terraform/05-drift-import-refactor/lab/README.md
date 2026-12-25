# IAC-05 · Lab — Refactor và import

> **Mục tiêu:** đổi cấu trúc code với 0 destroy; đưa hạ tầng dựng tay vào Terraform.
> **Thời lượng:** 2–3 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** phần A **$0**. Phần B: SG và SSM Parameter miễn phí; nếu import cả stack AWS-08 thì tính theo ước tính của bài đó (~$0,17/giờ).

## Phần A — Refactor, không cần cloud
Dùng `partA` của [lab IAC-01](../../01-terraform-core/lab/README.md), chỉ giữ `byCount`, `apply`.

**Bước 1:** đổi `byCount` thành `ownerFile`. Plan *không có* `moved`: ghi số. Thêm `moved { from = local_file.byCount  to = local_file.ownerFile }` (mỗi thuộc tính một dòng). Plan lại.
**Bước 2:** `count` → `for_each = toset(var.names)`. Giữ nguyên `filename`. Viết ba khối `moved`.
**Bước 3:** chuyển vào `modules/files`, gọi `module "files"`.

| Bước | Không `moved` (add/destroy) | Có `moved` |
| :---: | :--- | :--- |
| 1 | | |
| 2 | | |
| 3 | | |

Kiểm chứng bằng thực tế: ghi lại thời gian sửa đổi của các file trong `out/` trước và sau; chúng có đổi không?

(Bước 3: `path.module` đổi khi vào module nên `filename` đổi theo → file bị thay. Đây là bẫy thật. Truyền thư mục đầu ra vào làm biến.)

## Phần B — Import
Tạo tay bằng CLI, giả làm người khác:
```bash
VPC=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
SG=$(aws ec2 create-security-group --group-name clickops-app --description "made by hand" --vpc-id $VPC --query GroupId --output text)
aws ec2 authorize-security-group-ingress --group-id $SG --protocol tcp --port 8080 --cidr 10.0.0.0/8
aws ssm put-parameter --name /clickops/app/poolSize --type String --value 20
echo $SG
```
`main.tf` (provider như IAC-01, rồi):
```hcl
import {
  to = aws_security_group.app
  id = "sg-THAY-ID"
}

import {
  to = aws_ssm_parameter.poolSize
  id = "/clickops/app/poolSize"
}
```
```bash
terraform init
terraform plan -generate-config-out=generated.tf
```
1. Mở `generated.tf`: bao nhiêu dòng thừa? Dọn, chuyển sang `main.tf`.
2. **Trước khi apply**, cố ý ghi `value = "10"`. Plan nói gì? Trả lại 20.
3. Plan tới khi `2 to import, 0 to add, 0 to change, 0 to destroy`. Apply, xóa khối import, plan lại.

**Drift:** `aws ssm put-parameter --name /clickops/app/poolSize --value 50 --overwrite`, rồi `plan -refresh-only` và `plan`. Quyết định ai đúng, viết lý do một câu.

**Lên cấp:** import stack [AWS-08](../../../aws-cloud/08-clickops-deploy/README.md) theo thứ tự §3.3, mỗi nhóm một commit.

## Kỳ vọng
Phần A: với `moved`, cả ba bước đều `0 to add, 0 to destroy`, thời gian sửa file không đổi.

## 🧹 Teardown
`terraform destroy` (tài nguyên đã import giờ do Terraform sở hữu nên sẽ bị xóa thật).

## Khi gặp lỗi
- `Cannot import non-existent remote object`: sai ID hoặc sai vùng.
- `Conflicting configuration arguments` trong file sinh ra: xóa một trong hai thuộc tính xung đột.
- `generated.tf already exists`: xóa trước khi sinh lại.
- Git Bash đổi `/clickops/...` thành đường dẫn Windows: chạy với `MSYS_NO_PATHCONV=1` phía trước.
