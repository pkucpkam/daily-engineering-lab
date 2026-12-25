# OBS-11 · Đáp án — Chaos engineering

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Chỉ (b). (a) thêm số đo và ngưỡng. (c) "ổn" phải thành SLI, và nói rõ khi cái gì hỏng.
</details>

### E2
<details><summary>Xem đáp án</summary>

DB chậm: pool Hikari rồi thread của orders. inventory/payment: thread của orders, và pool nếu gọi trong giao dịch. orders chậm: kết nối của gateway.
</details>

### E3
<details><summary>Xem đáp án</summary>

Ví dụ: thành công < 99% trong 30 giây, hoặc tổng lỗi > 300 request (~0,1% của 28 ngày × 100 rps ≈ 242.000 → 300 lỗi là khoảng 0,12% ngân sách), hoặc p99 > 2 giây trong 1 phút.
</details>

### E4
<details><summary>Xem đáp án</summary>

Không cái nào: (a) đã biết sẽ hỏng, thêm timeout/breaker trước; (b) thời điểm; (c) làm metric trước; (d) thử khôi phục trước. Riêng (d): *chính việc khôi phục* là thí nghiệm nên làm đầu tiên.
</details>

### E5
<details><summary>Xem đáp án</summary>

Giả thuyết sai phổ biến nhất: giết pod gây vài 502 vì thiếu `preStop`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Nhớ rằng timeout *kết nối* không giúp ở đây; phải có timeout đọc.
</details>

### E7
<details><summary>Xem đáp án</summary>

Các nguồn trễ: circuit breaker còn mở (`waitDurationInOpenState`), backoff đã lên cao, hàng tồn phải xử lý, kết nối chết trong pool.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Staging tải 5%: dồn 1/3 không đáng kể. Production: 58% × 3/2 = **87%**, đúng số đo; ở mức đó latency đuôi tăng vọt.
2. Phạm vi quá lớn cho lần đầu (cả AZ, giờ làm việc, 100% traffic); điều kiện dừng không viết thành số và không tự động; nút dừng nằm trong vùng bị phá, chưa thử.
3. Có: tìm ra thiếu headroom và phụ thuộc vào một loại máy, *trong giờ làm việc, có cả đội*, thay vì 3 giờ sáng. Và thành thật: cách làm đã gây hại không cần thiết, tiêu ~27 phút, cần post-mortem.
4. Trước tiên sửa: CPU mục tiêu ≤ 55–60% × (2/3): để sau khi mất một AZ còn dưới 70% thì bình thường phải ≤ **~47%**; nhiều loại máy. Thử lại: tính trên giấy, load test staging ở tải tương đương, rồi production bằng cách rút AZ khỏi LB *từng phần* (10% → 33%), giờ thấp điểm, dừng tự động theo alarm, lệnh gỡ chạy từ ngoài vùng.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Giả thuyết đo được, phạm vi giới hạn, cách dừng đã thử.
2. Giữ thread/kết nối của bên gọi, khó phát hiện, lan ngược.
3. RED metric, phục hồi nhanh, còn ngân sách, đã qua staging.
4. Nhiều hệ không tự hồi phục: pool, breaker, hàng tồn.
5. Đang sự cố, hết ngân sách, cao điểm, đã biết sẽ hỏng.
</details>
