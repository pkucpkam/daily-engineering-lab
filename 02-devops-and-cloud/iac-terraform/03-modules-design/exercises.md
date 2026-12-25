# IAC-03 · Bài tập — Thiết kế module

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Phiên bản nào?
patch, minor hay major: (a) thêm biến `tags` mặc định `{}`; (b) đổi `aws_lb.this` thành `aws_lb.main`, không `moved`; (c) như b nhưng có `moved`; (d) mặc định `storageGb` 20 → 50; (e) bỏ output `arn`.

### E2. Chê module
```hcl
variable "enable_https"      { default = false }
variable "config"            { type = any }
variable "db_password"       { default = "changeme" }
variable "subnet_name_regex" {}
```
Mỗi biến sai ở đâu?

### E3. Nên tách không?
(a) SG dùng một lần. (b) bucket công ty bắt buộc mã hóa, log truy cập, chặn public; 30 đội dùng. (c) hai Lambda cùng cấu trúc hôm nay, thuộc hai sản phẩm. (d) VPC cho dev/staging/prod.

### E4. Địa chỉ
`aws_instance.web` được chuyển vào `module "app"`. Địa chỉ mới? Viết khối `moved`.

## 🟡 L2 — Apply
### E5. Module network
Làm [lab bước 1–2](./lab/README.md).
- [ ] Gọi với 2 AZ và 3 AZ chỉ bằng đổi một giá trị; subnet không chồng nhau.

### E6. Validation
Thêm validation để: `prod` phải có ≥ 2 AZ; CIDR phải là `/16` tới `/20`.
- [ ] Lỗi hiện ở `plan`, có câu tiếng người.

### E7. Test
Viết một file `.tftest.hcl` với `command = plan` cho module.
- [ ] Có một ca đúng và một ca `expect_failures`.

## 🔴 L3 — Deep
### E8. Nâng module v2.3 → v2.4
```text
CHANGELOG v2.4.0: "refactor: gom security group, không đổi interface"
Plan prod:
-/+ module.api.aws_security_group.main  (name forces replacement)
-/+ module.api.aws_lb.main              (security_groups ...)
Plan: 6 to add, 2 to change, 6 to destroy
```
1. Số phiên bản có đúng không? 2. Nếu apply thì người dùng thấy gì? 3. Hai cách nâng cấp êm (một ở phía module, một ở phía người dùng). 4. Quy trình phát hành module cần thêm bước nào?
- [ ] Có mã `moved` hoặc `lifecycle` cụ thể.

## 🏆 Challenge
Viết `examples/` và README tự sinh bằng `terraform-docs`, kiểm trong CI rằng README không cũ.

---
➡️ Đáp án: [solutions.md](./solutions.md)
