# IAC-07 · Đáp án — Provisioning, config, image

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Build: JDK, CA, jar, agent, `vm.max_map_count`. Boot: hostname DB, tên môi trường, *tên* của bí mật. Run: mật khẩu (app đọc lúc chạy, xoay vòng được), mức log, danh sách IP chặn.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Terraform. (b) Ansible. (c) Packer (có thể gọi Ansible). (d) Dockerfile. (e) Ansible, `serial` vài máy một lượt; rồi đưa bản vá vào image để không mất.
</details>

### E3
<details><summary>Xem đáp án</summary>

A = 175s, B = 80s, C = 65s. Không giảm bằng image: boot, JVM, health check. Giảm bằng: warm pool của ASG, CDS/AppCDS hoặc AOT cho JVM, khoảng health check ngắn hơn, và nhất là *co giãn sớm hơn* theo lịch hoặc dự báo.
</details>

### E4
<details><summary>Xem đáp án</summary>

Sửa máy đang sống là mutable. Máy ASG mới sinh sẽ mang app cũ cho tới lần chạy Ansible kế tiếp: hai phiên bản cùng phục vụ. Immutable nghĩa là *thay máy*.
</details>

### E5
<details><summary>Xem đáp án</summary>

Tự chấm: từ một máy đang chạy, truy được git SHA qua tag AMI không?
</details>

### E6
<details><summary>Xem đáp án</summary>

Chênh lệch gần bằng thời gian cài gói. Đo *tới lúc health check đạt*, không phải tới `running`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Trước khi xóa AMI, kiểm tra không có launch template version hay instance nào dùng, *và* giữ ít nhất 2 bản gần nhất để lùi. Xóa AMI (`deregister-image`) rồi xóa snapshot đi kèm; hoặc dùng Data Lifecycle Manager.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Máy cũ đã cài java ba tuần trước. Máy mới cài lúc boot và kho gói đang lỗi. Cùng AMI, khác kết quả: bằng chứng image chưa đủ đầy.
2. Một máy cũ chết là không thay được; tải tăng cũng không co giãn được. Hệ đang chạy mà không có dự phòng.
3. (i) Bảo vệ hai máy cũ: bật scale-in protection, tạm dừng tiến trình `Terminate`/`ReplaceUnhealthy` hoặc `AZRebalance` để ASG không vô tình gỡ chúng; dừng mọi deploy. (ii) Tạo AMI từ một máy cũ đang khỏe (`create-image --no-reboot`), dùng tạm trong launch template. AMI chụp từ máy sống có thể chứa log và cấu hình của máy đó: chỉ là băng cứu thương.
4. Đưa java vào AMI. Phát hiện sớm: hằng ngày thử bật một máy từ launch template *đang dùng*; cảnh báo khi số lần launch thất bại > 0. Khả năng co giãn là một tính năng, phải được kiểm thử.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Build, boot, run; giống nhau và chậm → build, khác nhau theo môi trường → boot.
2. Không ai sửa máy sống; thay đổi nào cũng là máy mới.
3. Thay máy sẽ mất dữ liệu nằm trên máy.
4. Node tự quản, thiết bị ngoài container, build image nền, việc vận hành theo lượt.
5. Cùng một image phải chạy được ở mọi môi trường.
</details>
