# OBS-02 · Lab — Scrape Spring Boot, 10 câu PromQL

> **Mục tiêu:** từ app tới câu trả lời. **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. App
Spring Boot 3 + `spring-boot-starter-actuator` + `micrometer-registry-prometheus`. Ba endpoint: `/fast` (5 ms), `/slow` (ngẫu nhiên 50–900 ms), `/flaky` (5% trả 500). Cấu hình ở [README §4.2](../README.md). Chạy hai bản trên cổng quản trị 8081, 8082.

`curl -s localhost:8081/actuator/prometheus | grep http_server_requests | head`

## 2. Prometheus
```yaml
# prometheus.yml
global: { scrape_interval: 15s }
scrape_configs:
  - job_name: orders
    metrics_path: /actuator/prometheus
    static_configs: [{ targets: ["host.docker.internal:8081", "host.docker.internal:8082"] }]
```
```bash
docker run -d --name prom -p 9090:9090 --add-host=host.docker.internal:host-gateway \
  -v "$PWD/prometheus.yml:/etc/prometheus/prometheus.yml" prom/prometheus:v3.1.0
```
Mở `localhost:9090/targets`: cả hai phải `UP`.

## 3. Tải và truy vấn
Dồn 90% tải vào bản 1, 10% vào bản 2; thêm 500 ms vào `/slow` ở bản 2.

| # | Câu hỏi | PromQL của bạn | Kết quả |
| :---: | :--- | :--- | :--- |
| 1 | rps tổng | | |
| 2 | rps theo endpoint | | |
| 3 | tỉ lệ 5xx | | |
| 4 | p99 của `/slow`, toàn service | | |
| 5 | p99 của `/slow`, *từng bản* | | |
| 6 | trung bình của hai số ở câu 5 | | |
| 7 | % request dưới 300 ms | | |
| 8 | latency trung bình | | |
| 9 | endpoint tốn tổng thời gian nhất | | |
| 10 | heap sau GC / heap tối đa | | |

So câu 4 và 6. Chênh bao nhiêu? Số nào mô tả người dùng?

## 4. Reset
Khởi động lại bản 1 khi đang tải. Vẽ chung `sum(rate(x[1m]))` và `rate(sum(x)[1m:15s])`.

## 5. Độ phân giải
So p99 của Prometheus với p99 do công cụ tải (k6) báo. Bỏ cấu hình `slo`, làm lại câu 7: còn tính chính xác được không?

## Kỳ vọng
Bước 4: đường thứ hai có một đỉnh vô lý. Câu 6 lệch xa câu 4 vì bản 2 chỉ nhận 10% request.

## 🧹 Teardown
`docker rm -f prom`

## Khi gặp lỗi
- Target `DOWN`, connection refused: app nghe 127.0.0.1, hoặc tường lửa Windows chặn Docker.
- Không có `_bucket`: chưa bật `percentiles-histogram`.
