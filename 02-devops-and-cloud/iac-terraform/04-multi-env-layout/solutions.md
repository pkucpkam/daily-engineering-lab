# IAC-04 · Đáp án — Multi-environment

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

network: NAT, Route 53 zone. data: RDS, SG của DB (đi theo thứ nó bảo vệ), bucket ảnh. app: ALB, ASG, alarm, bucket file tạm. Hai bucket cùng loại nhưng khác tầng: vòng đời dữ liệu quyết định, không phải loại dịch vụ.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Thư mục mỗi môi trường, 1–2 tầng. (b) Workspace. (c) Terragrunt hoặc backend-config sinh tự động. (d) Một thư mục, state cục bộ, `destroy` tối Chủ nhật.
</details>

### E3
<details><summary>Xem đáp án</summary>

| Biện pháp | Chặn | Không chặn |
| :--- | :--- | :--- |
| Thư mục | quên đang ở môi trường nào | chép nhầm `key` |
| Account | khóa dev phá prod | người có cả hai role |
| `allowed_account_ids` | đăng nhập nhầm | thay đổi sai đúng account |
| Tách tầng | deploy app xóa DB | xóa subnet đang dùng |
| Ghim `ref` | dev thử làm đổi prod | bản đã ghim vốn có lỗi |
</details>

### E4
<details><summary>Xem đáp án</summary>

Terraform đọc state *prod*, so với giá trị staging: plan muốn sửa/thu nhỏ tài nguyên prod thành cỡ staging. Nếu account tách riêng và `allowed_account_ids` có, nó lỗi trước khi làm hại. Dấu hiệu: môi trường *mới tinh* mà plan không phải toàn `+`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Tự chấm: chọn ngẫu nhiên một state, hỏi "destroy ở đây mất gì". Tầng app phải trả lời "gián đoạn, dựng lại được trong N phút, không mất dữ liệu".
</details>

### E6
<details><summary>Xem đáp án</summary>

Diff phải chỉ gồm dòng `ref`. Diff có thêm giá trị nghĩa là bạn trộn hai việc: tách ra.
</details>

### E7
<details><summary>Xem đáp án</summary>

```bash
status=0
for file in envs/*/*/backend.tf; do
  expected="$(echo "$file" | cut -d/ -f2-3)/terraform.tfstate"
  grep -Eq "key[[:space:]]*=[[:space:]]*\"$expected\"" "$file" || { echo "SAI KEY: $file (cần $expected)"; status=1; }
done
exit $status
```
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Dev không có gì trong subnet. Prod có card mạng của ASG, ALB, RDS.
2. Chúng ở state `app`/`data`; plan của `network` không biết.
3. Subnet cũ không xóa được nên vẫn còn, máy đang chạy tiếp tục chạy. Nhưng Terraform có thể đã gỡ *association* của route table trước khi thử xóa subnet: subnet rơi về main route table, app mất đường ra NAT. Phải kiểm tra ngay, đừng kết luận "không sao vì chưa xóa được".
4. PR1 (network): **thêm** subnet mới, xuất ID. PR2 (app): chuyển ASG và ALB sang subnet mới, chờ máy thay hết. PR3 (data): chuyển subnet group nếu có dùng. PR4 (network): xóa subnet cũ sau khi `describe-network-interfaces` rỗng.

Bài học: "plan giống dev" không đồng nghĩa "hậu quả giống dev".
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Blast radius, nhịp đổi, chủ sở hữu/quyền, vòng đời.
2. Mất tham chiếu trực tiếp, tự lo thứ tự, plan không thấy ảnh hưởng chéo.
3. State và dữ liệu khác nhau nên plan và hậu quả khác nhau.
4. Chạy lệnh khi đang đăng nhập nhầm account.
5. Hàng chục thư mục gần giống nhau.
</details>
