# AWS-07 · Đáp án — CloudWatch

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Average (hoặc max theo máy); p99; Sum và chia cho tổng request; Minimum; Maximum; Minimum.
</details>

### E2
<details><summary>Xem đáp án</summary>

`notBreaching`: điểm vượt ở phút 2, 4, 6. Cửa sổ phút 2–6 có 3 → kêu ở phút 6. `breaching`: phút 5 tính là vượt → phút 2, 4, 5 → kêu ở phút 5. (CloudWatch thật có thể nhìn thêm vài điểm cũ khi thiếu dữ liệu; đây là mô hình đơn giản.)
</details>

### E3
<details><summary>Xem đáp án</summary>

300 × 8 × 350 = 840 KB/s = 72,6 GB/ngày = 2.177 GB/tháng ≈ **$1.090**. Một dòng: 210 KB/s ≈ 544 GB ≈ $272.
</details>

### E4
<details><summary>Xem đáp án</summary>

3 × 5 × 20.000 = 300.000 metric × $0,30 = $90.000 (trước chiết khấu theo bậc). Bỏ `customerId` khỏi dimension, để nó là *trường trong log*, tra bằng Insights; hoặc Contributor Insights cho top N.
</details>

### E5
<details><summary>Xem đáp án</summary>

Thường 4–7 phút: 3 điểm + độ trễ metric của ALB + SNS. Nếu mục tiêu là 2 phút: 2 trong 3, chấp nhận nhiễu hơn.
</details>

### E6
<details><summary>Xem đáp án</summary>

Ví dụ tỉ lệ lỗi: `stats sum(status >= 500) * 100 / count(*) as errorPct by bin(5m)`. Exception mới: `stats min(@timestamp) as firstSeen by exceptionClass | sort firstSeen desc` trên 7 ngày, chú ý dung lượng quét.
</details>

### E7
<details><summary>Xem đáp án</summary>

Gọi điện: tỉ lệ lỗi (ELB + target) > 2%; p99 > ngưỡng; số target khỏe < 1 mỗi AZ; đĩa RDS sắp đầy trong 4 giờ. Giờ làm: connection > 80%, CPU credit thấp, replica lag, chứng chỉ < 30 ngày.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 5XX của *target*: không target nào nhận request nên không có điểm dữ liệu → INSUFFICIENT_DATA, không có action cho trạng thái này. Latency: cũng không có dữ liệu, `ignore` giữ OK. Email chưa xác nhận: kể cả kêu cũng không tới.
2. 503 do ALB tự trả vì không có target khỏe: nằm ở `HTTPCode_ELB_5XX`.
3. Tỉ lệ lỗi = (ELB_5XX + Target_5XX) / RequestCount; `HealthyHostCount < 1` với `breaching`; latency `notBreaching` là được khi đã có hai cái kia.
4. Kiểm tra tổng hợp từ bên ngoài: CloudWatch Synthetics/Route 53 health check hoặc dịch vụ ngoài AWS gọi trang đặt hàng mỗi phút; "số đơn mỗi 10 phút = 0 vào giờ có khách" với `breaching`.
5. Bấm thử alarm mỗi tuần (`set-alarm-state`), người trực phải xác nhận; kiểm tra subscription ở trạng thái Confirmed; heartbeat tới một dịch vụ báo khi *không* nhận được nhịp.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. 2% rất chậm bị 98% nhanh pha loãng.
2. notBreaching; breaching; missing.
3. DEBUG/body, nhiều dòng mỗi request, log hạ tầng (flow log, health check).
4. Percentile không cộng, không trung bình được; cần phân bố gốc.
5. Sớm nhất 3 phút, muộn nhất khoảng 5, cộng độ trễ metric.
</details>
