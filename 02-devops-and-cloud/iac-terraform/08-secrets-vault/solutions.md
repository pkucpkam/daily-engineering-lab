# IAC-08 · Đáp án — Secrets

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Có. (b) Có. (c) Không. (d) Có. (e) Không, chỉ ARN.
</details>

### E2
<details><summary>Xem đáp án</summary>

S3: danh tính nền tảng, không có bí mật. Java 7: static, hai user luân phiên. Batch: dynamic, TTL 15–20 phút. Đối tác: static do họ cấp; cất trong Secrets Manager, xoay theo quy trình của họ.
</details>

### E3
<details><summary>Xem đáp án</summary>

Xoay → thu hẹp quyền → tìm ai đã đọc (CloudTrail data event, nếu có bật) → sửa code để không ghi lại → xóa version cũ. Sai phổ biến: dọn state trước. Trong lúc bạn dọn, mật khẩu vẫn dùng được.
</details>

### E4
<details><summary>Xem đáp án</summary>

Trường hợp xấu nhất: Vault ngừng ngay trước lúc gia hạn, khi còn 1/3 TTL. Cần TTL/3 > 30 phút → TTL > **90 phút**; chọn 2–3 giờ. Trả lời "31 phút" là quên rằng app không phải lúc nào cũng vừa gia hạn xong.
</details>

### E5
<details><summary>Xem đáp án</summary>

Mỗi lần đọc `creds` là một user mới. Chạy trong vòng lặp là cách nhanh nhất để thấy vì sao phải cache.
</details>

### E6
<details><summary>Xem đáp án</summary>

Câu lệnh có thể vẫn chạy: PostgreSQL xác thực lúc *kết nối*. Tuy vậy, quyền được kiểm khi thực thi: quyền đã bị `REVOKE` hoặc role đã bị xóa thì câu truy cập bảng có thể báo lỗi, trong khi `SELECT 1` vẫn được. Muốn cắt: đặt trong `revocation_statements` câu `SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE usename = '{{name}}';` trước `DROP ROLE`. User của Vault cần quyền `pg_signal_backend`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Dùng một `Clock` con có `instant` đổi được và `Supplier` đếm số lần gọi. Ca kho lỗi: `get()` trả bản cũ, không ném. Điểm nên bàn: khi kho lỗi, mã ở §4.3 thử lại ở *mỗi* lần gọi vì `loadedAt` không đổi; dưới tải cao nên thêm khoảng nghỉ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Vault sealed nên không ai gia hạn được. TTL 1 giờ → `VALID UNTIL` qua. Về thông báo: Vault sealed *không thể* chạy `DROP ROLE`. Nếu chỉ hết hạn, PostgreSQL báo `password authentication failed` (log server ghi mật khẩu hết hạn). `role does not exist` nghĩa là có thứ đã xóa role: có thể Vault được unseal ngắn rồi dọn các lease quá hạn, hoặc node khác trong cụm còn hoạt động. Xem audit log; ghi nhận mâu thuẫn chứ đừng bỏ qua. Connection *đang mở* sống thêm tới `maxLifetime` (mặc định 30 phút), nên các service có thể hỏng lệch giờ nhau.
2. Tiến trình cũ còn vài connection mở và credential trong bộ nhớ; tiến trình mới phải hỏi Vault ngay lúc khởi động.
3. Unseal Vault, xác nhận khỏe, rồi khởi động lại app lần lượt. Dự phòng: user tĩnh "khẩn cấp" cất nơi khác, có quy trình mở.
4. (i) Auto-unseal bằng KMS và cụm 3 node, vá từng node. (ii) `default_ttl` 12h, `max_ttl` 48h, gia hạn khi còn một nửa: chịu được Vault chết tới 6 giờ. (iii) Cảnh báo `sealed` trong 1 phút, và cảnh báo khi lease còn dưới 50% mà không gia hạn được.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Che màn hình và log CLI; không che state, plan.
2. Dịch vụ tự sinh; ephemeral + write-only; Terraform chỉ tạo vỏ.
3. Xin → tạo user → gia hạn → `max_ttl` → thu hồi.
4. Xác thực chỉ diễn ra khi mở kết nối.
5. Xoay bí mật đó.
</details>
