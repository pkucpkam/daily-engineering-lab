# INC-14 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Thời gian xử lý một lô đầy (`50 × 70 ms = 3,5 s`, đo được 3,9 s) vượt giới hạn giữa hai lần `poll` (3 s). Coordinator loại consumer, giao partition cho người khác, commit bị từ chối, chủ mới đọc lại *đúng những bản ghi đó*, lại quá hạn. Vòng lặp này không tự thoát.

**Yếu tố kích hoạt** là tồn đọng, không phải code mới. Ngày thường mỗi lần poll chỉ được 1–2 bản ghi, xong trong 80 ms. Sau 20 phút dừng, mọi lô đều đầy.

## 2. Bằng chứng
| Tín hiệu | Ý nghĩa |
| :--- | :--- |
| `left the group: poll timeout has expired` ở 3,09 s; `processed 50 records in 3912 ms` ở 3,98 s | bị loại *trước khi* làm xong |
| `CommitFailedException` ở mọi lô | công sức bị bỏ |
| `scored` 512, `distinct` 100, không commit được bản ghi nào | mỗi đơn bị chấm khoảng 5 lần |
| `lag` 432 → 726 trong 18 giây ≈ 16/s | gần bằng tốc độ vào (khoảng 16–20/s): tiến độ bằng 0 |
| 22 lần rebalance trong 20 giây | mỗi vòng 4 lần: hai người ra, hai người vào |
| `normal-day.log`: 2 lần rebalance, lag 2 | cùng code, lô nhỏ |

**Vì sao khởi động lại vô ích?** Offset đã commit không đổi, tồn đọng còn nhiều hơn, thêm vài lần rebalance.

**Vì sao heartbeat không cứu?** Từ KIP-62, heartbeat chạy ở thread nền, chỉ chứng minh *tiến trình* còn sống. `max.poll.interval.ms` chứng minh *vòng xử lý* còn tiến. Đây là hai câu hỏi khác nhau ([DIST-09](../../../01-software-engineering/distributed-systems/09-kafka-consumer-groups/README.md)).

## 3. Xử lý
**Hotfix (đổi cấu hình):** `max.poll.records` 500 → 50. Mỗi lô ngắn lại 10 lần và bắt đầu commit được. Hoặc tăng `max.poll.interval.ms`; giá: khi consumer treo thật, phải lâu hơn mới phát hiện.

**Sửa đúng** ([lab/fixed/ScoringConsumer.java](./lab/fixed/ScoringConsumer.java)): lô 10 bản ghi *và* gọi API song song trong lô, commit sau khi cả lô xong.

| 20 giây, cùng tồn đọng | Bản lỗi | Bản sửa |
| :--- | ---: | ---: |
| Lag cuối | 726 | **1** |
| Rebalance | 22 | 2 |
| Đơn khác nhau đã chấm | 100 | 724 |

Chỉ giảm lô mà không song song: 2 consumer × 1000/70 ≈ 28 đơn/s, đủ hơn 20 đơn/s vào nhưng dư rất ít, tồn đọng 400 cần khoảng 50 giây ở lab (hơn 1 giờ ở thang thật). Song song hóa đúng khi các đơn độc lập; nếu cần thứ tự theo khách thì nhóm theo khách trong lô. Kiểm tra API chịu được gấp bao nhiêu lần tải trước khi bật.

Ghi chú trung thực: ngay cả bản sửa vẫn có `scored − distinct = 10`: 10 đơn chấm hai lần do rebalance lúc khởi động. At-least-once nghĩa là vậy; xử lý phải lũy đẳng.

## 4. Phòng ngừa
- Quy tắc cấu hình: `max.poll.records × p99 mỗi bản ghi < max.poll.interval.ms / 3`. API ngoài phải có timeout, nếu không p99 không có trần.
- Alert: số lần rebalance trong 10 phút; `lag` tăng *trong khi* tốc độ commit bằng 0. Coi `CommitFailedException` là lỗi.
- Diễn tập: dừng consumer 20 phút ở staging rồi bật lại. Lỗi này chỉ hiện khi có tồn đọng.

## 5. Kiến thức liên quan
[DIST-09 · Consumer groups](../../../01-software-engineering/distributed-systems/09-kafka-consumer-groups/README.md) · [INC-15 · Xử lý trùng](../15-duplicate-message-processing/README.md) · [ARCH-08 · Timeout](../../../01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md)
</details>
