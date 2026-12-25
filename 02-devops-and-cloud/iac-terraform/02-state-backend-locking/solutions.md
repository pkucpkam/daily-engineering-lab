# IAC-02 · Đáp án — State

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Địa chỉ → ID (biết mình sở hữu gì); thuộc tính (so sánh, tham chiếu); phụ thuộc (thứ tự xóa khi code không còn); metadata `serial`/`lineage` (chống ghi đè nhầm).
</details>

### E2
<details><summary>Xem đáp án</summary>

`moved`; `import`; `removed` với `destroy = false`; `plan -refresh-only`; `init -migrate-state`.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Tạo mới toàn bộ; đồ cũ vẫn chạy, không ai quản lý. (b) Tạo *bản thứ hai*. (c) Xóa máy thật. (d) Tạo lại.
</details>

### E4
<details><summary>Xem đáp án</summary>

Khóa; serial (plan cũ); `lineage`. Lưu ý: nếu ai đó thay thẳng object trên S3 thì không có cơ chế nào chặn *lúc thay*: Terraform chỉ kiểm tra khi chính nó ghi. Đó là việc của quyền trên bucket và versioning.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lỗi có `ID`, `Path`, `Operation`, `Who`, `Created`. Lần chạy thứ hai dùng `-lock-timeout=2m` sẽ chờ rồi chạy tiếp.
</details>

### E6
<details><summary>Xem đáp án</summary>

Chép version cũ lên trên cùng key. "No changes" chứng minh state khớp thực tế, đó mới là phép thử; file có nội dung chưa đủ.
</details>

### E7
<details><summary>Xem đáp án</summary>

CI prod: `s3:GetObject`, `s3:PutObject` trên `prod/*`; `s3:DeleteObject` **chỉ** trên `prod/*.tflock`; `s3:ListBucket` với điều kiện prefix. Không cho `DeleteObjectVersion`. Developer: `GetObject` trên `dev/*`. Muốn developer chạy `plan` ở dev thì phải cho ghi/xóa `dev/*.tflock` hoặc dùng `-lock=false` cho plan chỉ đọc. Không đọc `prod/*` vì state chứa bí mật ở dạng rõ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Version 09:04 chỉ 182 byte: một state gần như trống. Dữ kiện chưa đủ để biết *vì sao* (bước CI chạy nhầm `init` với state mới, script ghi đè…); đừng khẳng định, hãy xem log #881.
2. (i) Báo cả đội ngừng apply. (ii) `aws s3api list-object-versions --bucket … --prefix prod/app/terraform.tfstate`. (iii) Tải version 08:30 về, kiểm tra số resource. (iv) Lưu bản 182 byte để điều tra. (v) `aws s3api copy-object` từ version 08:30 lên cùng key. (vi) `terraform plan`: đọc kỹ.
3. Chúng mồ côi: có thật, không có trong state 08:30. Plan sẽ muốn *tạo thêm*. Tìm bằng CloudTrail (sự kiện Create/Run từ role CI trong khoảng 09:02–09:04) hoặc tag, rồi `import` hoặc xóa tay.
4. `force-unlock` sau một phút, không kiểm tra runner còn sống không. Lần này runner chết thật nên không hỏng thêm. Thứ cứu hệ là *đọc plan* trước khi gõ yes.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Không mất; lần sau Terraform tạo mới tất cả.
2. Khóa: ghi đồng thời. Serial: quyết định dựa trên dữ liệu cũ.
3. Chỉ che màn hình; file vẫn chứa dạng rõ.
4. `state rm`: quên, máy còn. Xóa khối: hủy máy.
5. Khi đã xác nhận tiến trình giữ khóa đã chết.
</details>
