---
id: DIST-08
title: "Kafka architecture"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-08 · Kafka architecture

> **TL;DR** — Kafka là một **cuốn log chỉ ghi thêm**, chia thành partition, sao ra nhiều broker. Đọc không làm mất tin; mỗi consumer tự nhớ mình đọc tới đâu.
> - **Partition** là đơn vị của thứ tự, của song song và của nhân bản. Thứ tự chỉ có *trong* một partition.
> - Không mất dữ liệu = `replication.factor=3` + `min.insync.replicas=2` + `acks=all`. Thiếu một trong ba là có lỗ hổng.
> - Nhanh vì ghi tuần tự, page cache, gom lô, zero-copy; không phải vì "chạy trong RAM".

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-07](../07-time-clocks-ordering/README.md) |

**Phạm vi bắt buộc**
- topic, partition, segment, offset
- broker, replication, ISR
- acks
- KRaft
- ordering chỉ trong partition
- retention & compaction

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- acks=all + min.insync.replicas=2 đảm bảo gì? → §3.4
- Vì sao Kafka nhanh dù ghi xuống đĩa? → §3.5

**Ý tưởng lab / demo**
- Kafka cluster 3 broker bằng Compose, kill broker và quan sát ISR

**Tài liệu gốc gợi ý**
- Designing Data-Intensive Applications
- Kafka: The Definitive Guide
- Raft paper (raft.github.io)
- Jepsen analyses
- microservices.io

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | vẽ được topic → partition → segment → offset |
| 2 (75') | §3.3–§3.7 | E3, E4 | nói được tin nào mất khi broker chết, theo từng cấu hình |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md), E5–E8 | giết broker trong lúc gửi và đếm được tin mất |

**Hướng tiếp cận:** quên chữ "message queue". Nghĩ Kafka là *file log* được chia và sao chép. Đa số câu hỏi ("sao không xóa tin đã đọc?", "sao đọc lại được?") tự trả lời.

## 1. Vấn đề: tại sao phải biết cái này?

Đơn hàng tạo xong cần báo cho kho, email, phân tích, tích điểm. Gọi HTTP lần lượt: một bên chậm là cả luồng chậm; thêm bên thứ năm phải sửa service đơn hàng. Với log: ghi *một* lần "đơn 42 đã tạo", ai cần thì đọc, theo tốc độ của mình, kể cả đọc lại tuần trước.

Nhưng cấu hình mặc định không tự động an toàn. Một topic tạo vội với `replication.factor=1` mất hết dữ liệu khi *một* ổ đĩa hỏng.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** sổ nhật ký dùng chung ở phòng trực. Chỉ viết thêm vào cuối. Mỗi người đọc giữ thẻ đánh dấu riêng. Đọc xong không xé trang.

```mermaid
flowchart LR
    P[Producer] -->|"key=42 → hash"| P1
    subgraph T["Topic orders"]
      P0["Partition 0: 0 1 2 3 4"]
      P1["Partition 1: 0 1 2 3 4 5 6"]
      P2["Partition 2: 0 1 2"]
    end
    P0 --> C1["Group kho<br/>consumer A"]
    P1 --> C2["Group kho<br/>consumer B"]
    P2 --> C2
    P0 & P1 & P2 --> C3["Group phân tích"]
```
**Chỗ ẩn dụ không còn đúng:** đây là *nhiều* cuốn sổ (partition). Không có thứ tự chung giữa các cuốn. Và trang cũ bị hủy theo hạn, dù có ai chưa đọc.

## 3. Cơ chế bên trong

### 3.1 Topic, partition, segment, offset
- **Partition:** một log, nằm trọn trên một broker (cộng các bản sao). **Offset:** số thứ tự trong partition.
- **Segment:** partition được cắt thành file (mặc định 1 GB); chỉ segment cuối đang được ghi. Kèm `.index` (offset → vị trí) và `.timeindex`.
- Xóa dữ liệu là xóa *cả segment* cũ, nên rất rẻ, và nên dữ liệu có thể sống lâu hơn `retention.ms` một chút.

### 3.2 Key và thứ tự
`partition = murmur2(key) % số_partition`. Cùng key → cùng partition → đúng thứ tự. Không key → rải theo lô (sticky partitioner).

Chọn key = **thứ cần thứ tự**: `orderId` cho vòng đời đơn. Key quá thô (`country`) tạo partition nóng. Tăng số partition làm key đổi chỗ, thứ tự gãy tại thời điểm đó.

### 3.3 Replication và ISR
Mỗi partition có một leader và các follower *kéo* dữ liệu từ leader. **ISR** (in-sync replicas) = các bản bắt kịp trong `replica.lag.time.max.ms` (30 giây). **High watermark** = offset mà mọi ISR đã có; consumer chỉ đọc được tới đó.

Leader chết → controller chọn một bản trong ISR làm leader. ISR rỗng:
- `unclean.leader.election.enable=false` (mặc định): partition ngừng phục vụ, chờ.
- `true`: chọn bản lạc hậu, có lại dịch vụ, **mất dữ liệu**. Lại là [CAP](../02-cap-pacelc/README.md).

### 3.4 `acks=all` + `min.insync.replicas=2` nghĩa là gì?
| `acks` | Producer coi là xong khi | Mất khi |
| :--- | :--- | :--- |
| `0` | gửi đi | bất kỳ lỗi nào |
| `1` | leader đã ghi | leader chết trước khi follower chép |
| `all` | **mọi bản trong ISR** đã ghi | tùy ISR còn mấy bản |

Cái bẫy: "all" là *mọi bản đang trong ISR*, không phải mọi bản. ISR tụt còn 1 (chỉ leader) thì `acks=all` = `acks=1`. `min.insync.replicas=2` chặn: ISR < 2 thì broker **từ chối** ghi bằng `NotEnoughReplicasException`.

Với RF = 3, min ISR = 2: chết một broker vẫn ghi được; chết hai thì từ chối ghi, *vẫn đọc được*. Tin đã xác nhận nằm trên ít nhất hai broker.

RF = 3, min ISR = 3: bảo trì một broker là ngừng ghi. RF = 2, min ISR = 2: tương tự.

**fsync:** Kafka xác nhận khi dữ liệu vào page cache, không phải khi xuống đĩa. Độ bền dựa vào *nhiều máy không cùng chết*. Cả ba broker chung một nguồn điện thì giả định đó sai: hãy đặt `broker.rack`.

### 3.5 Vì sao Kafka nhanh dù ghi ra disk?
1. **Ghi tuần tự:** không seek; đĩa quay cũng được hàng trăm MB/s, SSD hơn nhiều.
2. **Page cache của OS:** consumer bắt kịp thì đọc từ RAM mà Kafka không cần tự cache; heap nhỏ, GC nhẹ.
3. **Gom lô và nén** từ đầu tới cuối: `linger.ms`, `batch.size`, `compression.type=lz4|zstd`. Broker lưu nguyên lô đã nén.
4. **Zero-copy** (`sendfile`): từ page cache thẳng ra card mạng. *Bật TLS thì mất lợi thế này*, vì phải mã hóa ở user space.
5. **Cấu trúc đơn giản:** không có index theo từng tin, không theo dõi trạng thái từng tin.

Vì vậy một consumer đọc lại dữ liệu cũ (không còn trong page cache) có thể làm chậm cả producer: đĩa bắt đầu phải đọc thật.

### 3.6 KRaft
Siêu dữ liệu (topic, partition, leader) trước đây ở ZooKeeper; nay ở một topic nội bộ do nhóm controller đồng thuận bằng [Raft](../06-raft-consensus/README.md). Kafka 4.0 đã bỏ hẳn ZooKeeper. Chạy 3 controller; môi trường thật nên tách khỏi broker.

### 3.7 Retention và compaction
| `cleanup.policy` | Giữ gì | Dùng cho |
| :--- | :--- | :--- |
| `delete` | theo thời gian (`retention.ms`, 7 ngày) hoặc dung lượng | sự kiện |
| `compact` | **bản cuối cùng của mỗi key** | trạng thái: hồ sơ khách, cấu hình |

Xóa một key khỏi topic compact: gửi giá trị `null` (tombstone). Compaction chạy nền, không tức thì; đừng dựa vào nó để xóa dữ liệu cá nhân đúng hạn.

`retention.bytes` tính theo **partition**, không theo topic.

## 4. Code minh họa

### 4.1 Producer
```java
Properties config = new Properties();
config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "k1:9092,k2:9092,k3:9092");
config.put(ProducerConfig.ACKS_CONFIG, "all");
config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);        // mặc định từ 3.0; ghi rõ cho người đọc
config.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 120_000);    // tổng ngân sách, gồm cả retry
config.put(ProducerConfig.LINGER_MS_CONFIG, 10);
config.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "zstd");

producer.send(new ProducerRecord<>("orders", order.id(), payload), (metadata, error) -> {
    if (error != null) failedEvents.record(order.id(), error);      // ❗ bỏ callback = không biết mình mất tin
});
```
`send()` là **bất đồng bộ**: nó chỉ cho vào bộ đệm. Không xem callback/`Future` thì lỗi biến mất.

### 4.2 Topic
```bash
kafka-topics.sh --create --topic orders --partitions 12 --replication-factor 3 \
  --config min.insync.replicas=2 --config retention.ms=604800000
```
Bao nhiêu partition? `max(thông lượng cần / thông lượng một producer trên một partition, … / thông lượng một consumer)`, cộng dư cho 2 năm. Cần 60 MB/s, consumer xử lý 10 MB/s → ít nhất 6; chọn 12.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Key = mã đơn | "đã hủy" không được xử lý trước "đã tạo" | thứ tự chỉ có trong partition |
| RF 3, ISR 2, acks all | sự kiện đơn hàng là tiền | chịu một broker chết khi đang bảo trì |
| 12 partition từ đầu | tăng trưởng không phải đổi key | tăng partition làm gãy thứ tự |

### 4.3 Legacy corner
IBM MQ / ActiveMQ / JMS: broker nhớ từng tin, xác nhận thì xóa, định tuyến phong phú. Kafka không thay được mọi chỗ: hàng đợi công việc cần ưu tiên, trễ từng tin, request-reply thì MQ hợp hơn. Xem [so sánh Kafka và RabbitMQ](../../concept-decisions/kafka-vs-rabbitmq.md).

## 5. Quan sát & đo đạc
| Metric | Báo động |
| :--- | :--- |
| `UnderReplicatedPartitions` | > 0 kéo dài |
| `UnderMinIsrPartitionCount` | > 0: đang từ chối ghi |
| `OfflinePartitionsCount` | > 0: mất dịch vụ |
| Consumer lag | tăng đều |
| Dung lượng đĩa broker | > 70% |

`kafka-topics.sh --describe --under-replicated-partitions` là lệnh đầu tiên khi có chuyện.

## 6. Trade-offs & khi nào KHÔNG dùng
Không nên dùng khi: vài trăm việc mỗi giờ (bảng `jobs` trong PostgreSQL là đủ); cần độ ưu tiên; cần trả lời ngay; đội không có người vận hành. Tin lớn (> 1 MB): lưu ở S3, gửi đường dẫn.

## 7. Cạm bẫy production
1. **`acks=all` nhưng `min.insync.replicas=1`** (mặc định!) — an toàn giả.
2. **Auto-create topic** — gõ sai tên tạo topic mới với RF mặc định → tắt `auto.create.topics.enable`.
3. **`retention` ngắn hơn thời gian consumer có thể chết** — cuối tuần dài, thứ Hai mất dữ liệu.
4. **Quá nhiều partition** — tốn file handle, failover lâu, độ trễ tăng.
5. **Đĩa đầy** — broker dừng; xóa file log bằng tay làm hỏng partition → giảm `retention.ms` rồi chờ.

## 8. Liên hệ thực tế công việc
- Chạy `--describe` cho các topic quan trọng: RF, min ISR là bao nhiêu? Producer đặt `acks` gì? Ba con số đó khớp nhau không?

## 9. Self-check — Explain-back
1. Vì sao `acks=all` một mình chưa đủ?
2. RF=3, min ISR=2, hai broker chết: đọc? ghi?
3. Ba lý do Kafka nhanh, và điều gì làm mất zero-copy?
4. Tăng partition từ 6 lên 12 ảnh hưởng gì tới thứ tự?
5. `compact` khác `delete` thế nào?

## 10. Cheatsheet 1 trang
- Thứ tự = trong partition = theo key.
- Bền = RF 3 + min ISR 2 + acks all + unclean off + khác rack.
- `send()` bất đồng bộ: luôn xử lý callback.
- Partition cấp dư từ đầu. Retention > thời gian chết dài nhất.

## 11. Tài liệu tham khảo
- [Apache Kafka — Design](https://kafka.apache.org/documentation/#design), [Topic configs](https://kafka.apache.org/documentation/#topicconfigs).
- Jay Kreps — [The Log: What every software engineer should know](https://engineering.linkedin.com/distributed-systems/log-what-every-software-engineer-should-know-about-real-time-datas-unifying).
- *Kafka: The Definitive Guide*, chương 3, 6, 7.
- [KIP-500](https://cwiki.apache.org/confluence/display/KAFKA/KIP-500%3A+Replace+ZooKeeper+with+a+Self-Managed+Metadata+Quorum).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
