# IAC-05 · Đáp án — Drift, import & refactor

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`import`: state. `moved`: state (và code, vì bạn viết). `state rm`: state. `apply -refresh-only`: state. Console: thực tế.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) ASG làm đúng việc của nó: `ignore_changes`. (b) Lỗ hổng: tìm ai qua CloudTrail, apply để đóng ngay. (c) Tự nâng bản vá: khai báo `17` thay vì `17.2`. (d) Gần như chắc là cứu sự cố: **không** apply; hỏi người trực, rồi đưa cỡ mới vào code.
</details>

### E3
<details><summary>Xem đáp án</summary>

Tag: được. `7 -> 0`: code thiếu thuộc tính nên Terraform áp mặc định 0, tức **tắt backup tự động** của DB thật. Thêm `backup_retention_period = 7`. Đây là loại dòng nguy hiểm nhất vì trông nhỏ.
</details>

### E4
<details><summary>Xem đáp án</summary>

```hcl
moved {
  from = aws_sqs_queue.work[0]
  to   = module.queues.aws_sqs_queue.work["orders"]
}
moved {
  from = aws_sqs_queue.work[1]
  to   = module.queues.aws_sqs_queue.work["emails"]
}
```
Làm hai bước (for_each trước, module sau) thì dễ kiểm hơn; Terraform nối được chuỗi `moved`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Nếu plan có `destroy`: `from` không khớp địa chỉ trong `state list` (thiếu chỉ số, thiếu dấu nháy ở khóa), hoặc bạn đổi cả `filename`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Khó nhất thường là SG (rule trong khối và rule riêng), rồi RDS (`password`: đừng ghi vào code; dùng `manage_master_user_password` sau, ở PR khác vì nó đổi mật khẩu thật).
</details>

### E7
<details><summary>Xem đáp án</summary>

```bash
set +e
terraform plan -refresh-only -detailed-exitcode -no-color > drift.txt
code=$?
set -e
[ $code -eq 1 ] && exit 1
if [ $code -eq 2 ]; then
  open=$(gh issue list --label drift --state open --json number --jq '.[0].number')
  if [ -n "$open" ]; then gh issue comment "$open" --body-file drift.txt
  else gh issue create --title "Drift: $TARGET" --label drift --body-file drift.txt; fi
fi
```
Nội dung plan có thể chứa thông tin nhạy cảm: repo phải private, hoặc chỉ đăng danh sách địa chỉ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (i) Bật `prevent_destroy` + `deletion_protection`, sao lưu cả hai state. (ii) Tạm dừng CI apply của `prod/all`. (iii) Trong `prod/data`: viết code + `import`, plan tới khi chỉ có import, apply. (iv) Trong `prod/all`: thay ba khối bằng `removed { destroy = false }`, đổi chỗ tham chiếu; plan phải là "3 to forget, 0 to destroy"; apply. (v) Mở lại CI.
2. Giữa (iii) và (iv): tài nguyên nằm trong *hai* state. Hai bên có code như nhau thì apply vô hại, nhưng ai đổi một bên là giằng nhau. Chặn bằng cách dừng CI và giữ khóa thay đổi.
3. Dừng sau (iii): vẫn chạy, chỉ là sở hữu kép. Làm (iv) trước (iii): tài nguyên không ai quản lý, vẫn chạy, nhưng dễ quên. Không trường hợp nào mất dữ liệu nếu (i) đã làm.
4. `prod/data` ghi endpoint ra SSM; `app` đọc SSM. Giá trị không đổi nên plan của app không đổi.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Đổi state; không đổi code và thực tế.
2. Sửa code cho khớp thực tế.
3. Trước khi so sánh code với state.
4. Nó chỉ xem những gì có trong state.
5. Không giữ dữ liệu và dựng lại rẻ.
</details>
