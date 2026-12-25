# CICD-07 · Đáp án — Deployment strategies

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Recreate và blue-green: bậc thang 0→100%; blue-green không gián đoạn. Rolling: dốc đều, phút 5 thường 40–80%. Canary: 5% ở phút 5. Diện tích dưới đường cho tới lúc phát hiện = tổng tác hại.
</details>

### E2
<details><summary>Xem đáp án</summary>

Tối đa 12, tối thiểu 9 sẵn sàng. Kẹt: gỡ 1 pod cũ (còn 9), tạo tới tổng 12, tức 3 pod mới không ready; dừng ở đó, `progressDeadlineSeconds` báo thất bại nhưng **không tự lùi**.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) An toàn. (b) Không. (c) Không: client cũ có thể vỡ khi gặp enum lạ. (d) An toàn *nếu* đã đo là không ai gọi trong một chu kỳ đủ dài. (e) Không: hai bản đọc chung khóa; đổi tên khóa thì an toàn.
</details>

### E4
<details><summary>Xem đáp án</summary>

6 req/s → 250 giây, ~4 phút. Với 6 req/s: 0,3 req/s → 5.000 giây, ~83 phút mỗi bậc: canary không thực tế.
</details>

### E5
<details><summary>Xem đáp án</summary>

Nếu chỉ nhìn tỉ lệ lỗi tổng, canary 10% lỗi 20% chỉ hiện 2%: dễ cho là nhiễu.
</details>

### E6
<details><summary>Xem đáp án</summary>

Tự chấm: người không biết dự án có thể thực hiện kế hoạch và ra *cùng* quyết định không?
</details>

### E7
<details><summary>Xem đáp án</summary>

Ví dụ: green ghi `status='ON_HOLD'`, blue `Enum.valueOf` ném `IllegalArgumentException`. Sửa: phát hành trước một bản blue biết bỏ qua giá trị lạ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 412 request đều là health check: không có khách nào vào canary.
2. Bản mới của cùng một mã hiếm khi nhanh gấp 5. Khác biệt lớn theo hướng *tốt* thường nghĩa là đang đo thứ khác.
3. (i) Bộ chia traffic chưa trỏ vào canary (sai tên service, trọng số chưa áp dụng). (ii) Canary bị readiness hoặc LB loại nên chỉ nhận probe. Phân biệt bằng log truy cập của LB theo target.
4. Loại health check khỏi metric; yêu cầu số request nghiệp vụ tối thiểu, thiếu thì *tạm dừng*, không phải đạt:
```text
n = sum(increase(http_requests_total{version="canary",uri!~"/actuator.*"}[10m]))
n < 1000            → inconclusive, dừng, gọi người
errorRate(canary) > errorRate(baseline) + 0.01 → fail
```
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Bản khởi động được, ready, nhưng sai nghiệp vụ hoặc lỗi dần.
2. Schema, giá trị dữ liệu, cache, message, phiên, JS phía trình duyệt.
3. Migration không được phá blue; hai bên cùng ghi lúc chuyển; blue phải đọc được dữ liệu green.
4. JVM chưa nóng, cache trống.
5. Có thể không có request nào tới nó.
</details>
