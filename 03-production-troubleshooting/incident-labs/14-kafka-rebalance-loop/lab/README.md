# INC-14 · Lab

> **Thời lượng:** 35 phút · **Cấp:** L2/L3 · Chỉ cần JDK 21, mỗi lần chạy 20 giây.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.
> ⚠️ Đây là mô phỏng. Phần Kafka thật bên dưới **chưa chạy kiểm chứng**.

```bash
java -Dstdout.encoding=UTF-8 ScoringConsumer.java [tồn đọng mỗi partition] [ms mỗi lời gọi API]
java -Dstdout.encoding=UTF-8 fixed/ScoringConsumer.java      # sau khi điều tra
```

## Thử nghiệm
1. Tìm ngưỡng: tham số thứ hai là 40, 50, 55, 60, 70. Hệ chuyển từ khỏe sang kẹt ở đâu? Có vùng "nửa vời" không?
2. Tồn đọng 5, 10, 20, 40 với API 70 ms. Từ mức nào hệ không tự thoát được?
3. Chỉ giảm `MAX_POLL_RECORDS`, không song song hóa. Bao lâu thì hết lag?

## Với Kafka thật
Dùng broker ở [DIST-09 lab](../../../../01-software-engineering/distributed-systems/09-kafka-consumer-groups/lab/README.md), đặt `max.poll.interval.ms=10000`, `max.poll.records=50`, `Thread.sleep(300)` mỗi bản ghi, nạp sẵn 1.000 bản ghi. Quan sát:
```bash
kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group scoring
```
`CURRENT-OFFSET` đứng yên, `CONSUMER-ID` đổi liên tục.
