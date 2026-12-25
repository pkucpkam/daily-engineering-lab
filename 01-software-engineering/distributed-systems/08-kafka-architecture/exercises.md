# DIST-08 · Bài tập — Kiến trúc Kafka

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đọc describe
```text
Topic: orders  PartitionCount: 3  ReplicationFactor: 3  Configs: min.insync.replicas=2
  Partition: 0  Leader: 1  Replicas: 1,2,3  Isr: 1,3
  Partition: 1  Leader: 3  Replicas: 2,3,1  Isr: 3
  Partition: 2  Leader: 3  Replicas: 3,1,2  Isr: 3,1
```
Broker nào có vấn đề? Partition nào ghi được với `acks=all`? Đọc được? `acks=1`?

### E2. Mất hay không?
RF=3. Leader nhận tin rồi cháy ngay. Tin có mất không với: (a) acks=1; (b) acks=all, min ISR=1, ISR đang {leader}; (c) acks=all, min ISR=2; (d) như (c) nhưng cả ba broker mất điện cùng lúc.

### E3. Dung lượng
8.000 tin/s × 1,2 KB, nén còn 40%, giữ 7 ngày, RF 3. Tổng đĩa? Mỗi broker nếu có 4 broker và muốn đĩa < 70%?

### E4. Chọn key
(a) Trạng thái đơn hàng; (b) log truy cập; (c) giao dịch theo tài khoản, một tài khoản chiếm 30%; (d) cấu hình mới nhất của từng cửa hàng.

## 🟡 L2 — Apply
### E5. Giết broker
Làm [lab/](./lab/README.md).
- [ ] Bảng số tin báo thành công, số tin thực có, cho ba cấu hình.

### E6. Tính partition
Đo thông lượng consumer của bạn (tin/giây với 1 luồng), rồi tính số partition cho 5.000 tin/s, có dư 2 năm tăng gấp đôi, và phải bắt kịp 1 giờ tồn trong 30 phút.
- [ ] Trình bày phép tính.

### E7. Compaction
Tạo topic compact, gửi 5 phiên bản cho 3 key và một tombstone. Đọc lại từ đầu.
- [ ] Giải thích vì sao có thể vẫn thấy bản cũ, và cấu hình nào làm compaction chạy sớm hơn.

## 🔴 L3 — Deep
### E8. "Kafka không bao giờ mất tin"
```text
Cụm 3 broker, một kệ máy. RF=3, min.insync.replicas=1, producer acks=all, không callback
14:02 broker 2 và 3 bị treo mạng 4 phút (switch). Producer không báo lỗi
14:06 mạng lại. 14:07 broker 1 hỏng đĩa.
Đối soát cuối ngày: thiếu 211.000 sự kiện thanh toán từ 14:02 tới 14:07
unclean.leader.election.enable=true (ai đó bật năm ngoái "để cụm luôn chạy")
```
1. Dựng lại từng phút: ISR, leader, tin nằm ở đâu. 2. Mỗi cấu hình trong số ba cái (min ISR, unclean, không callback) đóng góp gì? 3. Nếu min ISR=2 thì 14:02 khách thấy gì? Đánh đổi này nên do ai quyết? 4. Khôi phục 211.000 sự kiện bằng cách nào? 5. Alert nào đáng lẽ kêu?
- [ ] Nêu rõ vì sao outbox giúp khôi phục được.

## 🏆 Challenge
Đo thông lượng `kafka-producer-perf-test.sh` với `linger.ms` 0/5/50 và nén none/lz4/zstd; vẽ thông lượng và p99.

---
➡️ Đáp án: [solutions.md](./solutions.md)
