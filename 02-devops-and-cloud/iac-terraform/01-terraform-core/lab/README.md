# IAC-01 · Lab — Vòng lặp Terraform

> **Mục tiêu:** đọc plan thành thạo; tự gây ra bẫy `count`; dựng rồi xóa VPC + EC2.
> **Thời lượng:** 90 phút · **Cấp:** L1 → L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính:** phần A **$0** (chỉ tạo file trên máy). Phần B: t3.micro ~$0,0104/giờ + IPv4 $0,005/giờ + đĩa → 1 giờ **< $0,03** (us-east-1, tham khảo); quên một tháng ≈ $12.

Cài: `winget install Hashicorp.Terraform`, mở terminal mới, `terraform version` ≥ 1.11.

## Phần A — Bẫy `count`, không cần cloud
`partA/main.tf`:
```hcl
terraform {
  required_providers {
    local = { source = "hashicorp/local", version = "~> 2.5" }
  }
}

variable "names" { default = ["alpha", "beta", "gamma"] }

resource "local_file" "byCount" {
  count    = length(var.names)
  filename = "${path.module}/out/count-${var.names[count.index]}.txt"
  content  = "owner=${var.names[count.index]}"
}

resource "local_file" "byKey" {
  for_each = toset(var.names)
  filename = "${path.module}/out/key-${each.key}.txt"
  content  = "owner=${each.key}"
}
```
```bash
terraform init && terraform apply
terraform state list
```
**Dự đoán:** bỏ `"beta"`. Với `byCount`: thay ___, xóa ___. Với `byKey`: xóa ___.
```bash
terraform plan -var 'names=["alpha","gamma"]'
```
| | Dự đoán | Thực tế |
| :--- | :--- | :--- |
| byCount | | |
| byKey | | |

(PowerShell: tạo file `two.tfvars` chứa `names = ["alpha","gamma"]` rồi dùng `-var-file=two.tfvars` để tránh lỗi dấu nháy.)

Thử thêm: sửa tay nội dung một file trong `out/` rồi `plan`. Xóa tay một file rồi `plan`. Terraform nhận ra bằng cách nào?

## Phần B — VPC + EC2
Kiểm tra trước: `aws sts get-caller-identity` ra đúng account lab, budget alert đã bật.

`partB/main.tf`:
```hcl
terraform {
  required_version = ">= 1.11"
  required_providers { aws = { source = "hashicorp/aws", version = "~> 6.0" } }
}

provider "aws" {
  region = "ap-southeast-1"
  default_tags { tags = { project = "lab", lesson = "iac-01" } }
}

data "aws_ssm_parameter" "ami" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64"
}

resource "aws_vpc" "main" { cidr_block = "10.20.0.0/16" }

resource "aws_internet_gateway" "main" { vpc_id = aws_vpc.main.id }

resource "aws_subnet" "public" {
  vpc_id                  = aws_vpc.main.id
  cidr_block              = "10.20.0.0/24"
  map_public_ip_on_launch = true
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id
  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }
}

resource "aws_route_table_association" "public" {
  subnet_id      = aws_subnet.public.id
  route_table_id = aws_route_table.public.id
}

resource "aws_security_group" "web" {
  name_prefix = "lab-web-"
  vpc_id      = aws_vpc.main.id
  ingress {
    from_port   = 80
    to_port     = 80
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
  lifecycle { create_before_destroy = true }
}

resource "aws_instance" "web" {
  ami                    = data.aws_ssm_parameter.ami.value
  instance_type          = "t3.micro"
  subnet_id              = aws_subnet.public.id
  vpc_security_group_ids = [aws_security_group.web.id]
  user_data              = <<-EOT
    #!/bin/bash
    dnf install -y nginx && systemctl enable --now nginx
  EOT
  depends_on             = [aws_route_table_association.public]   # user data cần đường ra internet
}

output "url" { value = "http://${aws_instance.web.public_ip}" }
```
1. `terraform plan -out=tfplan`. Đếm: bao nhiêu resource? Đoán thứ tự tạo rồi so với log apply.
2. `terraform apply tfplan`, mở `url` sau 1–2 phút.
3. `terraform plan` lần nữa → phải là "No changes".
4. Lần lượt đổi *từng* thứ, chỉ `plan`, ghi ký hiệu:

| Đổi | Đoán | Plan |
| :--- | :---: | :---: |
| `instance_type` → `t3.small` | | |
| `user_data` thêm một dòng | | |
| `cidr_block` của subnet | | |
| thêm một tag | | |

5. Vào Console sửa tag bằng tay, `plan`.

## Kỳ vọng
Plan ban đầu tạo 7 resource. Bước 4 dòng ba kéo theo việc thay cả máy.

## 🧹 Teardown
```bash
terraform destroy
aws ec2 describe-instances --filters Name=tag:project,Values=lab Name=instance-state-name,Values=running --query 'Reservations[].Instances[].InstanceId'
```
Kết quả phải rỗng.

## Khi gặp lỗi
- `No valid credential sources`: chưa đăng nhập AWS CLI, hoặc sai `AWS_PROFILE`.
- `destroy` kẹt ở VPC: có thứ *ngoài* Terraform còn trong VPC (thường là card mạng tạo tay).
- Trang web không mở: chờ user data xong; xem `sudo cat /var/log/cloud-init-output.log`.
