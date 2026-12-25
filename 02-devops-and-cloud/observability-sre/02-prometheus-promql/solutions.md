# OBS-02 · Đáp án — Prometheus & PromQL

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

60 + 60 + 30 (reset) + 60 = **210**; rate = 3,5/giây.
</details>

### E2
<details><summary>Xem đáp án</summary>

Counter; gauge; histogram; gauge; counter; gauge.
</details>

### E3
<details><summary>Xem đáp án</summary>

97%. p99 = request thứ 990 → thùng 0,3–1. Nội suy: 0,3 + 0,7 × (990 − 970)/(995 − 970) = **0,86 giây**. Giá trị thật có thể ở bất cứ đâu trong 0,3–1.
</details>

### E4
<details><summary>Xem đáp án</summary>

Dùng `sum/sum` (avg/avg chỉ đúng khi hai vế cùng tập pod; pod chưa có lỗi thì thiếu chuỗi ở tử → sai). Gauge không dùng `rate`: `deriv` hoặc đọc thẳng. Thiếu `by (le)`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Câu 5 (topk theo `_sum`) thường bất ngờ nhất: endpoint tốn tổng thời gian nhiều nhất hay là endpoint *nhanh* nhưng gọi rất nhiều.
</details>

### E6
<details><summary>Xem đáp án</summary>

Đăng ký counter cho mọi giá trị enum trong constructor để chuỗi tồn tại từ đầu.
</details>

### E7
<details><summary>Xem đáp án</summary>

p99 phải ghi *thùng* (`sum by (application, le)(rate(...))`), hoặc ghi p99 cuối cùng; không ghi p99 theo pod rồi trung bình.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Tổng trước: 2.500.000; sau khi một pod về 0: 2.250.000. `rate` thấy giảm → coi là reset từ 0 → cộng cả 2.250.000 trong cửa sổ 60 giây = **37.500/giây**, cộng 800 nền.
2. Chỉ khi pod khởi động lại tổng mới giảm.
3. Rule: `total:requests:rate1m = sum(rate(http_requests_total[1m]))`; dashboard đọc thẳng.
4. Không: thông tin từng pod đã mất khi cộng. Nếu chuỗi gốc còn trong thời hạn lưu thì tính lại được bằng `promtool tsdb create-blocks-from rules`.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Reset chỉ nhận ra được trên từng counter riêng.
2. Mất trọng số và phân bố; ví dụ §3.5.
3. Histogram gộp được giữa các pod.
4. Tỉ lệ đạt SLO tính bằng số đếm, không nội suy.
5. Đích không trả lời: `up == 0`.
</details>
