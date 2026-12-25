# IAC-01 · Bài tập — Terraform core

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Ký hiệu
Với mỗi `+ ~ -/+ +/- -`: chuyện gì xảy ra với *dữ liệu* của một ổ đĩa?

### E2. Phụ thuộc
Vẽ đồ thị cho: VPC, subnet, IGW, route table, association, SG, EC2 (trong subnet, dùng SG). Cái nào chạy song song được? EC2 có phụ thuộc IGW *qua tham chiếu* không, và điều đó có thể gây lỗi gì?

### E3. Đúng hay sai
(a) Terraform xóa tài nguyên tạo tay không có trong code. (b) `data` có thể xóa tài nguyên. (c) Xóa khối `resource` khỏi code rồi apply sẽ xóa tài nguyên thật. (d) Apply lỗi thì tự quay lại trạng thái cũ.

### E4. count
`count = 4` với danh sách `[w,x,y,z]`, bỏ `w`. Plan sẽ thay mấy, xóa mấy? Bỏ `z` thì sao?

## 🟡 L2 — Apply
### E5. Gây ra rồi sửa bẫy count
Làm [lab phần A](./lab/README.md).
- [ ] Có plan trước/sau cho cả hai cách; giải thích được từng dòng.

### E6. VPC + EC2
Làm lab phần B.
- [ ] `apply` lần hai báo "No changes"; `destroy` về 0 resource.

### E7. Review một plan
```text
  # aws_db_instance.main must be replaced
-/+ resource "aws_db_instance" "main" {
      ~ identifier     = "orders" -> "orders-prod" # forces replacement
      ~ instance_class = "db.t4g.small" -> "db.t4g.medium"
  # aws_security_group.app will be updated in-place
  ~ resource "aws_security_group" "app" { ~ description ... }
Plan: 1 to add, 1 to change, 1 to destroy.
```
Viết comment review cho PR này.
- [ ] Nêu hậu quả bằng ngôn ngữ nghiệp vụ, và một cách đạt mục tiêu không mất dữ liệu.

## 🔴 L3 — Deep
### E8. Apply lỗi lúc 16:55 thứ Sáu
```text
aws_launch_template.app: Modifications complete
aws_autoscaling_group.app: Modifying...
Error: creating EC2 instance: VcpuLimitExceeded
Error: updating Security Group (sg-0ab) rules: InvalidPermission.Duplicate
Apply incomplete. 5 of 9 changes applied.
```
1. Production đang ở trạng thái nào? 2. Việc đầu tiên là gì, và việc nào *không* được làm? 3. `InvalidPermission.Duplicate` gợi ý điều gì đã xảy ra ngoài Terraform? 4. Đề xuất ba thay đổi quy trình.
- [ ] Có thứ tự hành động và lệnh cụ thể.

## 🏆 Challenge
Viết script đọc `terraform show -json tfplan`, thoát mã 1 nếu có resource loại `aws_db_instance` hoặc `aws_s3_bucket` bị xóa/thay.

---
➡️ Đáp án: [solutions.md](./solutions.md)
