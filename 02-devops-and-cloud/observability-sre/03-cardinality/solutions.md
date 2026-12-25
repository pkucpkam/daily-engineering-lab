# OBS-03 · Đáp án — Cardinality

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(12 + 2) × 5 × 8 × 60 × 15 = **504.000**. Thật thường chỉ 10–20% vì đa số tổ hợp không xảy ra.
</details>

### E2
<details><summary>Xem đáp án</summary>

Qua: `tenantId` (35, tăng chậm, có giá trị cao), `country`, `exception` (tên lớp), `productCategory`. Không: `sqlQuery`, `httpReferer`, `jobRunId`.
</details>

### E3
<details><summary>Xem đáp án</summary>

~10 GB. Chuỗi cũ ở lại head block tới lần cắt/dọn tiếp theo, vài giờ.
</details>

### E4
<details><summary>Xem đáp án</summary>

Thư viện chỉ biết mẫu khi bạn đưa mẫu. Chuỗi đã nối thì đường dẫn *là* giá trị.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lấy hiệu bộ nhớ trước và sau chia hiệu số chuỗi, sau khi ép GC hoặc chờ ổn định; số tuyệt đối gồm cả phần nền.
</details>

### E6
<details><summary>Xem đáp án</summary>

Gọi mỗi endpoint có tham số với *hai* giá trị khác nhau: nếu số chuỗi tăng theo số giá trị là rò.
</details>

### E7
<details><summary>Xem đáp án</summary>

(a) `api_calls{endpoint, status}`; (b) sự kiện ghi vào DB/Kafka, chính xác, đối soát được; (c) log có `customer_id` hoặc top-K.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Mã giá mới gọi `/v2/quotes/<uuid>` bằng cách nối chuỗi; nằm im sau flag cho tới chiều đó; mỗi báo giá một chuỗi × số thùng.
2. PR không có chữ "metric" nào; rò đi qua phép đo tự động của HTTP client.
3. Tắt flag (nếu nghiệp vụ cho phép): dừng ngay việc sinh chuỗi. Rồi:
```yaml
metric_relabel_configs:
  - { source_labels: [__name__, uri], regex: "http_client_requests_seconds_.*;/v2/quotes/.+", action: drop }
```
`drop` chỉ các chuỗi xấu, giữ phần còn lại của metric. `labeldrop uri` sẽ gộp mọi endpoint thành trùng nhau, sai số liệu.
4. `MeterFilter.maximumAllowableTags` cho `http.client.requests`; `sample_limit` cho mỗi job; cảnh báo theo tốc độ tạo chuỗi. Thêm: luật kiểm mã tĩnh cấm nối chuỗi trong lời gọi HTTP client.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tích số giá trị × pod × thùng.
2. Chuỗi giữ trong RAM tới khi cắt khối; trong app thì mãi mãi.
3. Meter không bị thu hồi; trang metric khổng lồ.
4. Nhiều chuỗi thành cùng một định danh; mẫu trùng bị bỏ.
5. Từ mã nguồn thì số giá trị có trần do lập trình viên đặt.
</details>
