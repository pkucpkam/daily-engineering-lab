# IAC-03 · Đáp án — Module

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) minor. (b) **major**: xóa và tạo lại. (c) patch hoặc minor: plan chỉ "has moved". (d) major: người dùng không đổi gì mà hạ tầng đổi (và đĩa RDS không thu nhỏ lại được). (e) major.
</details>

### E2
<details><summary>Xem đáp án</summary>

`enable_https` mặc định *kém an toàn*. `config` kiểu `any`: không kiểm tra được. `db_password` có mặc định, và mật khẩu đi qua biến thì vào state. `subnet_name_regex`: tự đi tìm bằng tên thay vì nhận ID.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Không. (b) Có, dù chỉ bọc một resource: giá trị nằm ở chính sách. (c) Chưa: giống nhau tình cờ. (d) Có: ba lần dùng, cùng lý do thay đổi.
</details>

### E4
<details><summary>Xem đáp án</summary>

`module.app.aws_instance.web`. Đặt ở root:
```hcl
moved {
  from = aws_instance.web
  to   = module.app.aws_instance.web
}
```
</details>

### E5
<details><summary>Xem đáp án</summary>

`cidrsubnet(var.cidr, 4, i)` chia `/16` thành các `/20`. Cho mỗi tầng một khoảng chỉ số riêng (0–2 public, 4–6 app, 8–10 data) để thêm AZ không làm xê dịch subnet cũ. Nếu bạn dùng `count` theo danh sách AZ và đánh số liên tục qua các tầng, thêm AZ thứ ba sẽ đổi CIDR của tầng sau → thay subnet.
</details>

### E6
<details><summary>Xem đáp án</summary>

```hcl
validation {
  condition     = can(cidrnetmask(var.cidr)) && tonumber(split("/", var.cidr)[1]) >= 16 && tonumber(split("/", var.cidr)[1]) <= 20
  error_message = "cidr phải từ /16 tới /20."
}
```
Điều kiện liên quan hai biến (tier và số AZ): từ Terraform 1.9 validation được tham chiếu biến khác; trước đó dùng `precondition` trong `lifecycle`. Lưu ý với `cidrsubnet(…, 4, …)`: từ `/20` sẽ ra `/24`.
</details>

### E7
<details><summary>Xem đáp án</summary>

```hcl
run "rejectsSingleAz" {
  command = plan
  variables {
    name    = "t"
    azCount = 1
  }
  expect_failures = [var.azCount]
}
```
Sai hay gặp: chỉ viết ca đúng. Ca đúng không chứng minh validation hoạt động.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Sai: gây thay thế nên phải là v3.0.0, dù interface y nguyên.
2. ALB mới có tên DNS mới. Nếu Route 53 alias do Terraform quản lý thì bản ghi đổi theo sau khi ALB mới xong; giữa hai thời điểm là gián đoạn, và mọi kết nối đang mở bị cắt. Nơi nào ghi cứng tên DNS của ALB thì hỏng hẳn.
3. Phía module: giữ `name` cũ hoặc thêm `moved` nếu chỉ là đổi địa chỉ. Ở đây `name forces replacement` nên `moved` *không đủ*: phải giữ tên cũ, hoặc `create_before_destroy` + `name_prefix` cho SG. SG đổi được trên ALB tại chỗ, nên phải tìm vì sao plan nói ALB bị thay (đọc dòng `# forces replacement`, đừng đoán). Phía người dùng: ở lại v2.3, nâng trong cửa sổ bảo trì.
4. Trước khi gắn tag: chạy plan của một môi trường mẫu *đã dựng bằng bản trước*, chặn nếu có `replace`.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Địa chỉ đổi, Terraform thấy một cái biến mất và một cái mới.
2. Ý định, ít và có kiểu, từ chối sớm, mặc định an toàn (và output đủ ghép).
3. Dùng một lần; bọc một resource không thêm quyết định; giống nhau tình cờ.
4. Major: hạ tầng người dùng đổi mà họ không sửa gì.
5. Rõ ràng, thử được, không nhầm khi có hai VPC.
</details>
