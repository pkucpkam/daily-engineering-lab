# CTR-17 · Đáp án — Autoscaling

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

400/500 = 80% → `ceil(5 × 80/60)` = 7. rps: `ceil(5 × 45/60)` = 4. Lấy lớn nhất: **7**.
</details>

### E2
<details><summary>Xem đáp án</summary>

rps hoặc concurrency; CPU; lag; số kết nối (và chú ý khi giảm phải ngắt kết nối êm).
</details>

### E3
<details><summary>Xem đáp án</summary>

Không có metrics-server; container thiếu request CPU; pod vừa tạo chưa có số liệu. Nguy hiểm: HPA mù, tải tăng cũng đứng ở 3.
</details>

### E4
<details><summary>Xem đáp án</summary>

900/150 = **6 pod** chỉ để theo kịp, 7–8 để đuổi lag. Threshold = 150 × 60 = **9.000**. Lưu ý: lag 0 mà KEDA về min 2 thì lại tụt; dao động. Đặt min gần 6 khi biết tải nền.
</details>

### E5
<details><summary>Xem đáp án</summary>

App chờ I/O: HPA theo CPU có thể *không nhúc nhích* dù p99 tăng vài lần.
</details>

### E6
<details><summary>Xem đáp án</summary>

Thường chặng dài nhất là khởi động JVM hoặc node mới, không phải HPA.
</details>

### E7
<details><summary>Xem đáp án</summary>

Cửa sổ giảm dài hơn chu kỳ răng cưa (240 giây) là hết dao động; đổi lại trả tiền cho phần dư.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. DB chậm → request ở lại lâu → concurrency tăng → thêm pod → thêm kết nối → DB chậm hơn.
2. L = λ × W. Giả sử một request có truy vấn này: trước 300 × 0,008 = 2,4 truy vấn đồng thời; sau 420 × 0,09 = **37,8**, gấp ~16 lần. rps chỉ góp 1,4 lần; phần còn lại là latency.
3. 60 bản × pool 10 = 600 kết nối: DB sụp hẳn. Đúng: *giảm* max về ~12, tạo lại index (`CONCURRENTLY`) hoặc rollback bản sáng nay, cắt bớt tải bằng rate limit.
4. `maxReplicas` tính từ kết nối DB (hoặc PgBouncer); mở rộng theo rps thay vì concurrency, vì rps không tăng khi DB chậm; circuit breaker/bulkhead quanh DB; cảnh báo "nhiều bản hơn mà thông lượng không tăng".
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. `ceil(n × đo/mục tiêu)`; phần trăm của request.
2. Thread chờ I/O không dùng CPU.
3. JVM không trả heap; chỉ tăng, không giảm.
4. Trần là partition; mỗi lần đổi là rebalance; threshold từ tốc độ × độ trễ.
5. Từ sức chịu của phụ thuộc chậm nhất, thường là kết nối DB.
</details>
