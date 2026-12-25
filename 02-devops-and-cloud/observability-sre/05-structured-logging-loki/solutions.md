# OBS-05 · Đáp án — Log có cấu trúc

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

INFO (và một counter để phát hiện dò mật khẩu); WARN; ERROR; INFO; ERROR; WARN lúc khởi động, một lần.
</details>

### E2
<details><summary>Xem đáp án</summary>

Nhãn: `namespace, level, region`. `pod`: chấp nhận được nếu ít pod, nhưng churn; tốt hơn là structured metadata. Còn lại: trường.
</details>

### E3
<details><summary>Xem đáp án</summary>

`log.atInfo().setMessage("purchase completed").addKeyValue("userId", user.id()).addKeyValue("itemCount", …).addKeyValue("durationMs", ms).log();` Dòng thứ hai: mất stack trace, vừa log vừa ném; bỏ `catch`, để biên xử lý.
</details>

### E4
<details><summary>Xem đáp án</summary>

Phân tích JSON mọi dòng của 7 ngày rồi mới lọc. Viết lại: `{env="prod", app="orders"} |= "abc" | json | traceId="abc"` và thu khoảng thời gian.
</details>

### E5
<details><summary>Xem đáp án</summary>

Thứ tự có thể đảo vài ms do lệch đồng hồ giữa máy; quan hệ trước–sau đúng nằm ở trace.
</details>

### E6
<details><summary>Xem đáp án</summary>

Chụp `MDC.getCopyOfContextMap()` ở thread gọi, `setContextMap` trong tác vụ, `finally` khôi phục giá trị cũ. Bọc executor một lần thay vì từng chỗ gọi.
</details>

### E7
<details><summary>Xem đáp án</summary>

Mẫu số thẻ nên kèm kiểm Luhn để bớt báo nhầm mã đơn 16 số.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 800 × 3 × 4 × 120 × 180 ≈ 207 MB/giây: khớp.
2. Gốc: đối tác hỏng (không tránh được). Khuếch đại: log ở mọi tầng, mọi lần thử, stack trace đầy đủ, không có circuit breaker.
3. Log một lần ở biên; lần thử giữa chừng là WARN không stack trace; rút gọn stack (encoder có tùy chọn giới hạn độ sâu); giới hạn tốc độ theo mẫu. Kèm circuit breaker: mạch mở thì không còn lời gọi để lỗi.
4. `containerLogMaxSize`/`containerLogMaxFiles` của kubelet (hoặc `max-size` của Docker) và giới hạn `ephemeral-storage` cho pod; giới hạn tốc độ nhận theo tenant/stream ở Loki, để service ồn chỉ mất log của chính nó.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Không lọc theo giá trị, không nhất quán, không nối được, nhiều dòng (thêm: tiêm log).
2. Mất khi đổi thread; lẫn khi thread dùng lại mà không dọn.
3. ERROR cần người xử lý; WARN hệ tự xử lý được.
4. Mỗi giá trị một stream, chỉ mục nổ.
5. Hệ log chậm/chết sẽ kéo app theo.
</details>
