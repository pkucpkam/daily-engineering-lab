# OBS-08 · Đáp án — Cảnh báo theo triệu chứng

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) xóa/dashboard. (b) page. (c) ticket. (d) xóa. (e) page: chắc chắn hỏng, cần làm ngay. (f) ticket trong ngày. (g) dashboard. (h) tùy cam kết: page nếu khách chờ hóa đơn, không thì ticket.
</details>

### E2
<details><summary>Xem đáp án</summary>

0,5% × 14,4 = **7,2%**; × 6 = **3%**.
</details>

### E3
<details><summary>Xem đáp án</summary>

Ngưỡng 1,44%. Cửa sổ 5m: trung bình lên tới 4% → kêu, tắt sau ~5 phút. Cửa sổ 1h: 5% × 4/60 = 0,33% → không kêu. Cả hai: không kêu. Tiêu ngân sách: 4 phút × 5% = 0,2 phút trên 43: đúng là không đáng dậy.
</details>

### E4
<details><summary>Xem đáp án</summary>

Biểu thức rỗng → không kêu. `absent(up{job="orders"} == 1)` hoặc luật "không có traffic" ở §4.2; tốt nhất là đo ở load balancer.
</details>

### E5
<details><summary>Xem đáp án</summary>

Với cửa sổ thu nhỏ trong lab, thời gian phát hiện ≈ ngưỡng ÷ tỉ lệ lỗi × cửa sổ dài: lỗi 100% phát hiện nhanh hơn lỗi 2% nhiều lần.
</details>

### E6
<details><summary>Xem đáp án</summary>

`input_series` với `'0+97x120'` và `'0+3x120'` (mỗi phút); `alert_rule_test` tại `eval_time: 1h10m` mong có, và tại thời điểm sau khi hết lỗi 6 phút mong không.
</details>

### E7
<details><summary>Xem đáp án</summary>

Bộ luật mẫu cho Kubernetes thường dày cảnh báo theo nguyên nhân; hợp cho đội nền tảng, không hợp cho đội ứng dụng.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Hai: "DB failover đang diễn ra / đặt hàng đang lỗi" (nếu quá ngưỡng burn; 90 giây lỗi hoàn toàn là 1,5 phút trên 43 = 3,5% ngân sách, có thể kêu), và "Replication dừng".
2.
```yaml
route: { receiver: oncall, group_by: [team, alertname] }
inhibit_rules:
  - source_matchers: ['alertname="PostgresPrimaryDown"']
    target_matchers: ['alertname=~"HikariPending|HighLatency|ErrorRate|PodNotReady"']
    equal: [db_cluster]
```
Các cảnh báo service cần mang nhãn `db_cluster`.
3. Nó không phải *hậu quả tạm thời*: sau failover nó không tự hết, và nó đe dọa dữ liệu. Chỉ nén thứ sẽ biến mất khi nguyên nhân biến mất.
4. Bỏ cảnh báo theo pod; thay bằng burn rate theo service; nén theo DB; đưa ReplicationStopped thành page riêng, thêm `ReplicationLagSeconds > 300`; diễn tập failover và đếm tin.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Khách đau không, cần ngay không, người làm được gì không.
2. Không tương quan với trải nghiệm. Ngoại lệ: chắc chắn hỏng và cần thời gian.
3. 0,02 × 720 ÷ 1; 0,05 × 720 ÷ 6.
4. Xác nhận còn đang xảy ra; tự tắt nhanh.
5. Tỉ lệ của 0 request không tồn tại.
</details>
