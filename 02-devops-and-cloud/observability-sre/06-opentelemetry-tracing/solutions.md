# OBS-06 · Đáp án — Distributed tracing

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`0af7…319c`; `b7ad6b7169203331`; cờ `00` = không được lấy mẫu.
</details>

### E2
<details><summary>Xem đáp án</summary>

N+1 (300 ms); phụ thuộc HTTP bình thường; 480 ms không có span: CPU, GC, chờ connection pool, khóa. Đối chiếu metric `pending` và GC cùng thời điểm.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) NGINX không chuyển tiếp hoặc service sau không đọc định dạng. (b) mất ngữ cảnh khi đổi thread. (c) lấy mẫu độc lập, hoặc Collector rơi span. (d) header không được truyền: outbox, hoặc client Kafka không được gắn; cũng có thể là *link* có chủ đích.
</details>

### E4
<details><summary>Xem đáp án</summary>

`checkout` + `user.id`, `cart.item_count`. `SELECT orders.t` + `db.query.text` dạng tham số hóa.
</details>

### E5
<details><summary>Xem đáp án</summary>

Hay quên: service consumer cũng phải chạy với agent; và thêm `peer.service`/`service.name` đúng, không để `unknown_service:java`.
</details>

### E6
<details><summary>Xem đáp án</summary>

100%: 37.500 span/giây, 180 trace lỗi/phút. Head 5%: 1.875 span/giây, 9 lỗi/phút. Tail: 0,2% + 0,5% + ~1% ≈ 1,7% → ~640 span/giây được *lưu*, đủ 180 lỗi/phút; nhưng Collector vẫn *nhận* 37.500/giây và giữ 15 giây ≈ 560.000 span trong RAM.
</details>

### E7
<details><summary>Xem đáp án</summary>

Dùng `W3CTraceContextPropagator` để inject vào Map rồi lưu; relay chép nguyên vào header Kafka. Đừng để relay tự tạo span làm cha của mọi message.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Gateway bỏ 99% (cờ `00`), nhưng service trong *phớt lờ* cờ vì `always_on`, nên vẫn ghi: trace không có gốc. 40 lỗi rơi vào nhóm 99%.
2. Mọi request đều được ghi từ service trong trở đi.
3. (i) `parentbased_traceidratio` ở mọi nơi: rẻ, nhất quán, vẫn mất 99% lỗi. (ii) `always_on` *cả* gateway + tail sampling ở Collector có cân bằng theo traceId.
4. Lấy `traceId` từ trace cụt → tìm trong log của gateway (log có traceId dù không lấy mẫu); thuộc tính của span payment; metric cùng thời điểm.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Phiên bản, trace-id, parent span-id, cờ.
2. Bảng §3.3.
3. Quyết định trước khi biết; xác suất giữ lỗi bằng tỉ lệ lấy mẫu.
4. Xử lý theo lô, hoặc xử lý rất lâu sau.
5. Gọi tuần tự lặp lại: N+1, nên gộp hoặc song song.
</details>
