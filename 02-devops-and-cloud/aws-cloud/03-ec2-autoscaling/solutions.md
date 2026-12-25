# AWS-03 · Đáp án — EC2 & ASG

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) `m7g.large` (8 GB). (b) `c`. (c) `r7g.xlarge` (32 GB). (d) `t4g.small`. (e) Spot, `c` hoặc `m`.
</details>

### E2
<details><summary>Xem đáp án</summary>

Tiêu 2 credit/phút, tích 0,2/phút → ròng 1,8. `288 / 1,8 = 160 phút`. Sau đó: về 10% (standard) hoặc tính tiền thêm (unlimited).
</details>

### E3
<details><summary>Xem đáp án</summary>

45 (phát hiện) + 45 + 100 + 35 + 30 = **255 giây**. Giảm: AMI nướng sẵn (−90), warm pool, rút ngắn khởi động app (CDS/AOT). Và quan trọng hơn: chạy dư để không ai thấy 255 giây này.
</details>

### E4
<details><summary>Xem đáp án</summary>

min 1 và một AZ; EC2 check không thấy app treo; grace 30 giây; secret trong user data; log mất theo máy; 90% là quá muộn (nhắm 50–60%).
</details>

### E5
<details><summary>Xem đáp án</summary>

Terminate qua ASG/EC2: ALB ngừng gửi trong vài giây tới vài chục giây; có thể có một ít 502/504. Đo bằng vòng `curl` mỗi 0,5 giây.
</details>

### E6
<details><summary>Xem đáp án</summary>

`stop`: systemd *không* bật lại (dừng có chủ đích); ELB check thấy → thay máy. `kill -STOP`: tiến trình còn, systemd không biết; ELB check timeout → thay máy. Terminate: ASG thay. Chỉ `ELB` bắt được cả ba.
</details>

### E7
<details><summary>Xem đáp án</summary>

Thường bớt được phần lớn thời gian user data. Nhớ xóa dữ liệu riêng của máy (host key, log, machine-id) trước khi tạo image, và có lịch nướng lại để có bản vá.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. CPU cao → thêm máy → thêm connection → DB nghẽn → request giữ thread lâu hơn, chậm hơn → health check (dùng DB) trượt → thay máy → máy mới mở pool mới + tải khởi động → DB nặng hơn.
2. 4 × 30 = 120; 8 × 30 = 240 > 200. Vượt ngay ở nấc đầu.
3. (i) `max × pool > max_connections`. (ii) health check sâu biến lỗi DB thành lỗi của *mọi* máy.
4. *Suspend* `Terminate` và `Launch` của ASG; đưa desired về ~6; bật giới hạn đồng thời/trang chờ; không khởi động lại DB.
5. `(200 − 20 dự trữ) / max 12 = 15` mỗi pool, hoặc PgBouncer; health check chỉ tự kiểm tra mình; scale theo request mỗi máy, ngưỡng thấp; scale trước theo lịch lúc 19:45.
6. Load test *tới số máy tối đa*, không chỉ trên một máy.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Họ bộ nhớ, đời 7, Graviton, 4 vCPU (32 GB).
2. Phụ thuộc credit còn lại.
3. App treo mà máy vẫn chạy.
4. Phát hiện, terminate, launch, boot, user data, app, health check: 3–6 phút.
5. Lũy đẳng, chia nhỏ được, không giữ trạng thái.
</details>
