# AWS-06 · Đáp án — ALB & Route 53

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Rỗng → 503; nếu *có* máy nhưng tất cả unhealthy, ALB fail-open và gửi cho mọi máy, nên có khi vẫn chạy. (b) 504 ở giây 60. (c) 502. (d) 460. (e) 504 (kết nối bị bỏ, hết giờ).
</details>

### E2
<details><summary>Xem đáp án</summary>

Tới 150 giây. 10 giây × 2 = 20 giây, timeout 5 giây. Quá gắt: một lần GC dài hay một gói rơi là mất máy, dồn tải sang máy còn lại, chúng cũng trượt.
</details>

### E3
<details><summary>Xem đáp án</summary>

Alias A (và AAAA) cho cả ba. `mail`: CNAME, hoặc MX tùy nhà cung cấp.
</details>

### E4
<details><summary>Xem đáp án</summary>

Listener 80: redirect 301. Listener 443: (1) host admin + source-ip công ty → admin; (2) host admin → trả 403; (3) `/api/v2/*`; (4) `/api/*`; mặc định web. Cụ thể trước, rộng sau; rule (2) để admin không rơi xuống web/API.
</details>

### E5
<details><summary>Xem đáp án</summary>

Với 5% của 1.000, dao động khoảng 50 ± 14 (2 độ lệch chuẩn) là bình thường. Quay về 0%: vài giây.
</details>

### E6
<details><summary>Xem đáp án</summary>

Đúng thứ tự: deregister → chờ hết delay → SIGTERM → graceful. Với `systemctl stop` trong script deploy: gọi deregister và `aws elbv2 wait target-deregistered` trước.
</details>

### E7
<details><summary>Xem đáp án</summary>

Hỏi resolver có cache: cùng một câu trả lời tới khi hết TTL. Hỏi thẳng name server có thẩm quyền: mới gần 90/10. Đó là lý do 10% ở DNS không phải 10% người dùng.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. ALB giữ kết nối rảnh tới app. Ở giây 20, Tomcat gửi FIN. Trước khi FIN tới ALB, ALB đã gửi request trên kết nối đó. Tomcat trả RST. ALB không có response → 502.
2. Vắng khách thì kết nối rảnh tới đủ 20 giây; đông khách kết nối luôn bận.
3. ALB không gửi được trọn hoặc target đóng trước khi trả lời: không có thời gian xử lý.
4. App: keep-alive 75 giây > 60. Để ALB luôn là bên đóng trước. Hạ ALB xuống 15 giây cũng tránh được nhưng cắt các request/response rảnh lâu hợp lệ.
5. Trường hợp này app *chưa* xử lý (không có log). Nhưng client không phân biệt được với 502 do app chết giữa chừng. Phải có Idempotency-Key rồi thử lại. Sau sửa: kỳ vọng về gần 0; kiểm chứng bằng metric 502 trong 24 giờ, gồm cả đêm.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. App đóng ngang; không có ai để gửi; chờ quá lâu.
2. Fail-open: thà thử còn hơn chắc chắn lỗi.
3. Theo câu trả lời DNS được cache; theo từng request.
4. Để bên gửi request là bên đóng kết nối.
5. Trước khi đổi ít nhất bằng TTL cũ, thường một ngày.
</details>
