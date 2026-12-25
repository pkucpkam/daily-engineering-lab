# IAC-03 · Lab — Module network và service dùng lại được

> **Mục tiêu:** hai module có interface gọn, gọi hai lần với cấu hình khác nhau; nâng cấp mà không phá.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính:** làm tới `plan` thôi: **$0**. Nếu apply module network không NAT: $0 (VPC, subnet, route, gateway endpoint miễn phí). Bật NAT: ~$0,045/giờ + IP.

## 1. Module network
`modules/network/main.tf`:
```hcl
terraform {
  required_version = ">= 1.11"
  required_providers { aws = { source = "hashicorp/aws", version = ">= 6.0" } }
}

variable "name" { type = string }

variable "cidr" {
  type    = string
  default = "10.0.0.0/16"
}

variable "azCount" {
  type    = number
  default = 2
  validation {
    condition     = var.azCount >= 2 && var.azCount <= 3
    error_message = "azCount phải là 2 hoặc 3: ALB và RDS cần ít nhất 2 AZ."
  }
}

data "aws_region" "current" {}
data "aws_availability_zones" "available" { state = "available" }

locals {
  azs   = slice(data.aws_availability_zones.available.names, 0, var.azCount)
  tiers = { public = 0, app = 4, data = 8 }      # chừa chỗ: thêm AZ không làm xê dịch tầng khác
  subnets = merge([
    for tier, offset in local.tiers : {
      for index, az in local.azs : "${tier}-${az}" => {
        tier = tier
        az   = az
        cidr = cidrsubnet(var.cidr, 4, offset + index)
      }
    }
  ]...)
}

resource "aws_vpc" "main" {
  cidr_block           = var.cidr
  enable_dns_hostnames = true
  tags                 = { Name = var.name }
}

resource "aws_subnet" "main" {
  for_each          = local.subnets
  vpc_id            = aws_vpc.main.id
  availability_zone = each.value.az
  cidr_block        = each.value.cidr
  tags              = { Name = "${var.name}-${each.key}", tier = each.value.tier }
}

resource "aws_internet_gateway" "main" { vpc_id = aws_vpc.main.id }

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id
  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }
}

resource "aws_route_table" "private" { vpc_id = aws_vpc.main.id }

resource "aws_route_table_association" "main" {
  for_each       = local.subnets
  subnet_id      = aws_subnet.main[each.key].id
  route_table_id = each.value.tier == "public" ? aws_route_table.public.id : aws_route_table.private.id
}

resource "aws_vpc_endpoint" "s3" {
  vpc_id          = aws_vpc.main.id
  service_name    = "com.amazonaws.${data.aws_region.current.region}.s3"
  route_table_ids = [aws_route_table.private.id]
}

output "vpcId" { value = aws_vpc.main.id }
output "subnetIds" {
  description = "Map tầng → danh sách subnet ID"
  value = { for tier in keys(local.tiers) : tier => [
    for key, subnet in aws_subnet.main : subnet.id if local.subnets[key].tier == tier
  ] }
}
```
(`data.aws_region` dùng thuộc tính `region` ở provider 6; provider 5 là `name`.)

## 2. Gọi hai lần
`envs/lab/main.tf`: provider + `module "small"` (`azCount = 2`, `10.1.0.0/16`) + `module "large"` (`azCount = 3`, `10.2.0.0/16`).

**Dự đoán:** mỗi module bao nhiêu subnet? CIDR của tầng `data` ở AZ đầu? Chạy `plan` và so.

Đổi `small` từ 2 lên 3 AZ rồi plan: có subnet nào *bị thay* không?

## 3. Validation và test
`modules/network/tests/network.tftest.hcl`:
```hcl
provider "aws" { region = "ap-southeast-1" }

run "twoAzsGiveSixSubnets" {
  command = plan
  variables { name = "t" }
  assert {
    condition     = length(aws_subnet.main) == 6
    error_message = "2 AZ × 3 tầng phải ra 6 subnet."
  }
}

run "rejectsSingleAz" {
  command = plan
  variables {
    name    = "t"
    azCount = 1
  }
  expect_failures = [var.azCount]
}
```
`cd modules/network && terraform init && terraform test`

## 4. Module service
Tự viết `modules/service`: input `name`, `image`, `network`, `databaseClientSecurityGroupId`, `tier`; output `url`. Viết *lời gọi* trước. Dùng ALB + ASG như [AWS-03](../../../aws-cloud/03-ec2-autoscaling/README.md).

## 5. Đổi tên không phá
Đổi `aws_route_table.private` → `aws_route_table.internal`. Plan khi chưa có và khi đã có `moved`:

| | add | change | destroy |
| :--- | ---: | ---: | ---: |
| Không `moved` | | | |
| Có `moved` | | | |

(Cần đã `apply` một lần để thấy khác biệt.)

## Kỳ vọng
Bước 2: 6 và 9 subnet; tầng data AZ đầu là `10.1.128.0/20`; tăng AZ chỉ *thêm*.

## 🧹 Teardown
`terraform destroy` trong `envs/lab`.

## Khi gặp lỗi
- `Invalid for_each argument … known only after apply`: khóa của map đang phụ thuộc ID chưa sinh. Khóa phải từ input hoặc data đọc được.
- `Unsupported attribute "region"`: provider bản 5, xem ghi chú ở bước 1.
