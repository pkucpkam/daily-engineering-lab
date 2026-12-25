# OBS-01 · Đáp án — Observability và ba tín hiệu

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Metric; log; trace; metric; log kiểm toán (audit, kho riêng, giữ lâu); profile.
</details>

### E2
<details><summary>Xem đáp án</summary>

Known: đĩa, chứng chỉ, pool. Unknown: emoji, phút thứ 0 (cho tới khi gặp lần đầu; sau đó nên thành known).
</details>

### E3
<details><summary>Xem đáp án</summary>

400 × 8 × 600 × 86.400 ≈ **166 GB**. Một sự kiện: 400 × 1.500 × 86.400 ≈ **52 GB**, và trả lời được nhiều câu hơn.
</details>

### E4
<details><summary>Xem đáp án</summary>

Phụ thuộc câu chữ và lưu lượng: dùng tỉ lệ lỗi từ metric. Nổ số chuỗi: chuyển `user_id` sang log/trace. Không trả lời câu hỏi nào: dùng span.
</details>

### E5
<details><summary>Xem đáp án</summary>

Câu hay thiếu nhất: "bản nào đang chạy khi lỗi bắt đầu", "ảnh hưởng bao nhiêu khách".
</details>

### E6
<details><summary>Xem đáp án</summary>

Nhãn được: `method, provider, outcome, declineReason (tập cố định), region`. Chỉ log/trace: `paymentId, customerId, amount, traceId`. Cấm: số thẻ, CVV; `last4` cân nhắc theo chính sách.
</details>

### E7
<details><summary>Xem đáp án</summary>

Chỗ chép tay thường là `traceId` từ log sang giao diện trace: cấu hình liên kết dữ liệu trong Grafana (derived fields).
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 0,3% request nằm trên p99,7. Tất cả có chậm 9 giây thì p99 cũng không nhúc nhích.
2. "Chậm có tập trung ở loại khách nào không?" Thiếu `customerTier` ở metric và `customerId` trong log.
3. Lọc log theo `done in` ≥ 5000 ms, lấy mốc thời gian, đối chiếu access log của proxy (có đường dẫn, có thể có mã khách) và giờ trong ticket; lấy một khách trong ticket, chạy lại đúng thao tác ở staging với dữ liệu cỡ tương đương; xem slow query log.
4. Nhãn `customer_tier` (3 giá trị) cho histogram latency; sự kiện có cấu trúc với `customerId, itemCount, dbMs, traceId`; SLO riêng cho nhóm doanh nghiệp.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Ví dụ: đĩa đầy; lỗi chỉ xảy ra với một tổ hợp phiên bản và vùng.
2. Metric: số tổ hợp nhãn. Log: lượng request.
3. Khi vừa cần cảnh báo/xu hướng vừa cần điều tra từng trường hợp.
4. traceId trong log, exemplar, nhãn thống nhất (và mốc deploy).
5. Trả lời được câu hỏi mới mà không deploy.
</details>
