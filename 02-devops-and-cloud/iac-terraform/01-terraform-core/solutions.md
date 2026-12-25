# IAC-01 · Đáp án — Terraform core

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`+` đĩa trống mới. `~` dữ liệu còn. `-/+` **mất**, đĩa mới trống. `+/-` cũng **mất**: thứ tự khác, kết quả với dữ liệu như nhau, vì đĩa mới không chép từ đĩa cũ. `-` mất (có thể còn snapshot nếu cấu hình).
</details>

### E2
<details><summary>Xem đáp án</summary>

VPC trước. Sau đó subnet, IGW, SG song song. Route table cần IGW. Association cần subnet và route table. EC2 cần subnet và SG, *không* tham chiếu IGW hay route. Hậu quả: máy có thể khởi động trước khi có đường ra, user data `dnf install` lỗi, lúc được lúc không. Đây là trường hợp đúng cho `depends_on = [aws_route_table_association.public]`.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Sai: không thấy nên không đụng. (b) Sai. (c) Đúng, đây là cách xóa bình thường; muốn "quên" mà không xóa thì dùng khối `removed` hoặc `state rm`. (d) Sai.
</details>

### E4
<details><summary>Xem đáp án</summary>

Bỏ `w`: `[0]` w→x, `[1]` x→y, `[2]` y→z: thay **3**, xóa **1**. Bỏ `z`: chỉ xóa **1**. Cùng một thao tác, hậu quả tùy *vị trí*: đó là lý do lỗi này lọt qua khi thử với phần tử cuối.
</details>

### E5
<details><summary>Xem đáp án</summary>

Bản `count`: `1 to add, 0 to change, 2 to destroy` (một thay = một add + một destroy). Bản `for_each`: `0 to add, 0 to change, 1 to destroy`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Nếu lần hai vẫn có thay đổi: thường do bạn khai báo thuộc tính mà API trả về dạng khác, hoặc trộn rule SG viết trong khối với resource rule riêng.
</details>

### E7
<details><summary>Xem đáp án</summary>

Chặn merge. "Đổi `identifier` khiến RDS bị **xóa và tạo mới trống**: mất toàn bộ đơn hàng. Mục tiêu của PR hình như là tăng cỡ máy; tách ra: PR này chỉ đổi `instance_class` (sửa tại chỗ, có gián đoạn khi đổi, làm trong cửa sổ bảo trì). Việc đổi tên không có giá trị nghiệp vụ; nếu bắt buộc thì qua API đổi tên của RDS rồi cập nhật code, hoặc khôi phục từ snapshot, có kế hoạch riêng. Thêm `deletion_protection = true` và `prevent_destroy`."

Lỗi phổ biến: chỉ nhìn dòng tổng "1 to destroy" mà không thấy đó là DB. Ghi chú: thuộc tính nào buộc thay có thể khác giữa các bản provider; tin vào plan, không tin trí nhớ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Trộn: launch template mới đã có, ASG đang dở. Máy cũ có thể vẫn phục vụ; kiểm tra ngay số target healthy, đừng đoán.
2. Trước tiên: xác nhận người dùng có bị ảnh hưởng không. Rồi `terraform plan` để thấy phần còn lại. *Không*: xóa state, `-target` lung tung, sửa tay thêm. Muốn lùi: revert commit rồi plan/apply bản cũ.
3. Ai đó đã thêm đúng rule đó bằng tay: drift. Import rule hoặc xóa rule tay rồi apply lại.
4. Không apply vào chiều thứ Sáu; kiểm tra hạn mức trước khi tăng máy; phát hiện drift hằng ngày; chia nhỏ PR.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Code (file), state (backend), thực tế (API qua refresh).
2. Thứ tự suy từ đồ thị tham chiếu.
3. `count` xê dịch chỉ số, thay các phần tử sau; `for_each` xóa đúng khóa đó.
4. Quyền, hạn mức, trùng tên, hết chỗ, thực tế đổi…
5. Khi xóa cả khối resource khỏi code (dòng bảo vệ mất theo), và khi ai đó xóa bằng Console.
</details>
