# AWS-07 · Lab — Alarm p99 kêu đúng lúc

> **Mục tiêu:** làm chậm 2% request, chứng minh alarm trung bình im còn alarm p99 kêu.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo): hạ tầng như [AWS-06 lab](../../06-alb-route53/lab/README.md) ≈ $0,13 cho 2 giờ; 2 alarm ≈ $0,20/tháng (nằm trong mức miễn phí thường trực 10 alarm); log vài MB: 0. **Tổng dưới $0,20.**

## 1. App chậm có kiểm soát
Sửa `App.java` của [AWS-03 lab](../../03-ec2-autoscaling/lab/README.md):
```java
int slowPercent = Integer.getInteger("slow", 0);
server.setExecutor(java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());
server.createContext("/", exchange -> {
    long millis = java.util.concurrent.ThreadLocalRandom.current().nextInt(100) < slowPercent ? 4000 : 50;
    try { Thread.sleep(millis); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    System.out.printf("{\"level\":\"INFO\",\"route\":\"/\",\"durationMs\":%d}%n", millis);
    exchange.sendResponseHeaders(200, 2);
    exchange.getResponseBody().write("ok".getBytes());
    exchange.close();
});
```

## 2. SNS + hai alarm
Tạo topic, đăng ký email, **bấm xác nhận**. Alarm A: `Average > 1`. Alarm B: `p99 > 1` (lệnh ở [README §4](../README.md)). Thử đường báo:
```bash
aws cloudwatch set-alarm-state --alarm-name shop-p99-latency --state-value ALARM --state-reason "thử"
```

## 3. Tải
20 req/s bằng k6 hoặc `hey`, 10 phút bình thường, rồi `-Dslow=2`.

| | Dự đoán | Thực tế |
| :--- | ---: | ---: |
| Trung bình khi `slow=2` (tính tay trước!) | | |
| p50 | | |
| p99 | | |
| Alarm A kêu sau (phút) | | |
| Alarm B kêu sau (phút) | | |

## 4. Log
Đặt retention 1 ngày cho log group. Chạy câu Insights ở README §3.4 đã sửa cho trường của bạn; so p99 trong log với p99 của ALB.

## 🧹 Teardown
```bash
aws cloudwatch delete-alarms --alarm-names shop-p99-latency shop-avg-latency
aws logs delete-log-group --log-group-name /lab/app
aws sns delete-topic --topic-arn $SNS
```
Rồi dọn ALB/EC2 theo AWS-06.

## Khi gặp lỗi
- `INSUFFICIENT_DATA` mãi: sai dimension (phải là phần sau `loadbalancer/` của ARN).
- p99 không đổi: 2% của quá ít request; tăng tải hoặc `slow=5`.
