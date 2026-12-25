---
id: DIST-09
title: "Kafka consumer groups & rebalancing"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-09 · Kafka consumer groups & rebalancing

> **TL;DR** — Consumer group chia các partition cho các thành viên: **một partition chỉ thuộc một consumer trong group**. Consumer nhiều hơn partition thì có người ngồi chơi.
> - Hai cơ chế "còn sống": **heartbeat** (luồng nền) và **`max.poll.interval.ms`** (luồng xử lý). Xử lý một lô quá lâu là bị đuổi, dù heartbeat vẫn đều.
> - Commit offset **sau** khi xử lý → có thể xử lý lại. Commit **trước** → có thể mất. Chọn cái đầu, và làm consumer lũy đẳng.
> - Rebalance liên tục thường vì xử lý chậm, không phải vì Kafka hỏng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-08](../08-kafka-architecture/README.md) |

**Phạm vi bắt buộc**
- partition assignment
- commit offset (auto vs manual)
- rebalance và stop-the-world
- cooperative sticky
- max.poll.interval.ms
- consumer lag

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao consumer bị rebalance liên tục? → §3.4
- Commit offset trước hay sau xử lý? → §3.5

**Ý tưởng lab / demo**
- Consumer xử lý chậm gây rebalance loop, sửa bằng cấu hình đúng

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

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | nói được ai đọc partition nào khi thêm/bớt consumer |
| 2 (75') | §3.4–§4 | E3, E4 | tính được `max.poll.records` từ thời gian xử lý |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8, [INC-14](../../../03-production-troubleshooting/incident-labs/14-kafka-rebalance-loop/README.md) | tự gây và tự chữa được rebalance loop |

**Hướng tiếp cận:** hãy theo một con số duy nhất: *offset đã commit*. Mọi câu hỏi "mất hay trùng" đều quy về: lúc crash, offset đã commit nằm trước hay sau công việc đã làm?

## 1. Vấn đề: tại sao phải biết cái này?

Consumer gửi email, mỗi tin mất 1 giây, `max.poll.records` mặc định 500. Một lô mất 500 giây, quá 300 giây cho phép. Kafka tưởng consumer chết, giao partition cho người khác, người đó đọc lại *cùng 500 tin*. Khách nhận email lần hai, lần ba. Lag không bao giờ giảm. Thêm consumer làm mọi thứ tệ hơn.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đội giao hàng chia khu phố. Mỗi khu một người. Có người vào/ra thì họp chia lại khu (rebalance). Người không báo cáo về trong 5 phút bị coi là bỏ việc.

```mermaid
sequenceDiagram
    participant C as Consumer (luồng poll)
    participant G as Group coordinator
    loop vòng lặp chính
      C->>G: poll() → 500 tin
      Note over C: xử lý…
      C->>G: commitSync(offset)
    end
    Note over C,G: luồng nền gửi heartbeat mỗi 3 giây
    Note over C,G: không heartbeat 45 giây, hoặc không poll 5 phút → bị loại
```
**Chỗ ẩn dụ không còn đúng:** người giao hàng bị thay biết mình bị thay. Consumer bị loại vẫn đang xử lý nốt lô cũ, song song với người mới.

## 3. Cơ chế bên trong

### 3.1 Chia partition
12 partition, 5 consumer → 3,3,2,2,2. 12 partition, 15 consumer → 3 người rảnh. Muốn nhanh hơn số partition: tăng partition, hoặc xử lý song song *bên trong* consumer.

| Assignor | Đặc điểm |
| :--- | :--- |
| Range | chia theo từng topic, dễ lệch khi nhiều topic |
| RoundRobin | đều, xáo nhiều khi thay đổi |
| Sticky | đều, giữ nguyên nhiều nhất có thể |
| **CooperativeSticky** | như trên và rebalance tăng dần |

### 3.2 Rebalance: eager và cooperative
**Eager:** mọi consumer trả *hết* partition, dừng, rồi nhận lại. Cả group ngừng vài giây.
**Cooperative:** chỉ các partition cần chuyển mới bị thu; phần còn lại vẫn chạy. Đặt `partition.assignment.strategy=CooperativeStickyAssignor`.

Từ Kafka 4.0 có giao thức group mới (KIP-848, `group.protocol=consumer`): broker tính phân chia, không còn "dừng cả thế giới".

**Static membership:** đặt `group.instance.id` cố định (tên pod của StatefulSet). Restart trong vòng `session.timeout.ms` thì không gây rebalance: deploy êm hơn nhiều.

### 3.3 Hai đồng hồ
| Tham số | Mặc định | Ai chạy | Phát hiện |
| :--- | ---: | :--- | :--- |
| `heartbeat.interval.ms` | 3 s | luồng nền | — |
| `session.timeout.ms` | 45 s | luồng nền | tiến trình chết, mất mạng, GC dài |
| `max.poll.interval.ms` | 300 s | luồng gọi `poll()` | xử lý kẹt hoặc quá chậm |

### 3.4 Vì sao consumer bị rebalance liên tục?
1. **Xử lý một lô lâu hơn `max.poll.interval.ms`** (thường gặp nhất). Log: *"consumer poll timeout has expired"*.
2. GC pause hoặc CPU throttling dài hơn session timeout.
3. Pod crash loop hoặc autoscaler tăng giảm liên tục: mỗi lần là một rebalance.
4. Rolling deploy 20 pod: tới 40 lần rebalance nếu không có static membership.
5. Mạng chập chờn tới coordinator.

**Vòng xoáy:** bị loại → người khác nhận cùng lô nặng → cũng quá giờ → bị loại. Không ai commit được. Lag đứng yên, tin đầu tiên được xử lý hàng chục lần.

**Sửa:** bất đẳng thức cần thỏa: `max.poll.records × thời gian xấu nhất mỗi tin < max.poll.interval.ms`, chừa biên 2 lần. Tin 1 giây, biên 2 → tối đa 150 tin. Tốt hơn nữa: làm công việc nhanh hơn (ghi DB theo lô, timeout cho lời gọi ngoài).

### 3.5 Commit offset trước hay sau khi xử lý?
| | Crash giữa chừng | Gọi là |
| :--- | :--- | :--- |
| Commit **trước** | tin đã commit chưa làm → **mất** | at-most-once |
| Commit **sau** | tin đã làm chưa commit → **làm lại** | at-least-once |

Khôi phục từ "làm lại" bằng lũy đẳng thì được; khôi phục từ "mất" thì thường không biết là đã mất. Nên: **commit sau** + [consumer lũy đẳng](../../patterns/idempotent-consumer.md).

**Auto commit** (`enable.auto.commit=true`, mỗi 5 giây) commit ngay trong lần `poll()` kế tiếp các tin của lần `poll()` trước. Nếu bạn xử lý *đồng bộ trong vòng lặp*, đó là at-least-once. Nếu bạn **đẩy tin sang thread pool rồi poll tiếp**, nó commit việc chưa làm: mất tin khi crash.

Offset commit là offset của tin **tiếp theo** cần đọc: `record.offset() + 1`.

### 3.6 Lag
Lag = offset cuối − offset đã commit. Số tuyệt đối ít ý nghĩa; hãy đổi ra **thời gian**: lag 100.000 với 5.000 tin/s = 20 giây. Quan trọng nhất là *đạo hàm*: tăng đều = năng lực không đủ. Đuổi kịp mất `lag / (tốc độ xử lý − tốc độ tới)`.

`auto.offset.reset` chỉ áp dụng khi group **chưa có** offset hợp lệ: `latest` = bỏ qua hết tin cũ, `earliest` = đọc lại từ đầu. Offset của group không hoạt động bị xóa sau 7 ngày (`offsets.retention.minutes`): bật lại sau kỳ nghỉ dài là rơi vào quy tắc này.

## 4. Code minh họa

### 4.1 Sai
```java
while (true) {
    for (var record : consumer.poll(Duration.ofSeconds(1)))
        executor.submit(() -> handle(record));          // ❌ poll tiếp + auto commit = mất tin khi crash
}
```

### 4.2 Đúng
```java
consumer.subscribe(List.of("orders"), new ConsumerRebalanceListener() {
    public void onPartitionsRevoked(Collection<TopicPartition> revoked) { commitProcessed(); }  // bàn giao sạch
    public void onPartitionsAssigned(Collection<TopicPartition> assigned) { }
});
try {
    while (running) {
        ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
        for (ConsumerRecord<String, String> record : records) {
            handler.handle(record);                                    // lũy đẳng, có timeout
            processed.put(new TopicPartition(record.topic(), record.partition()),
                          new OffsetAndMetadata(record.offset() + 1));
        }
        commitProcessed();                                             // sau khi xử lý
    }
} catch (WakeupException shutdown) {
    // consumer.wakeup() từ shutdown hook
} finally {
    commitProcessed();
    consumer.close();                                                  // rời group ngay, không để chờ 45 giây
}
```

### 4.3 Spring Kafka
```yaml
spring.kafka.consumer:
  enable-auto-commit: false
  max-poll-records: 100
  properties:
    partition.assignment.strategy: org.apache.kafka.clients.consumer.CooperativeStickyAssignor
    max.poll.interval.ms: 300000
```
Mặc định `AckMode.BATCH`: commit sau khi cả lô trả về. Lỗi: `DefaultErrorHandler` thử lại rồi chuyển DLT; retry có backoff dài phải dùng [retry topic](../../patterns/dead-letter-queue.md), đừng `sleep` trong listener.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `max-poll-records: 100` | không gửi trùng email | lô xong trong hạn ngay cả khi mỗi tin 1,5 giây |
| Commit khi bị thu partition | ít việc bị làm lại khi deploy | người nhận bắt đầu đúng chỗ |
| `close()` khi tắt | deploy không làm chậm đơn 45 giây | rời group chủ động |

### 4.4 Song song trong một partition
Cần giữ thứ tự theo key: chia tin của lô vào N hàng theo `hash(key)`, chờ *cả lô* xong rồi commit. Không chờ cả lô thì phải theo dõi "offset liên tục cao nhất đã xong"; thư viện Parallel Consumer của Confluent làm sẵn việc này.

### 4.5 Legacy corner
JMS MDB trên JBoss: container giao từng tin và xác nhận từng tin; không có partition, không rebalance. Chuyển sang Kafka: "tăng số MDB" không tương đương "tăng consumer", vì trần là số partition; một tin lỗi chặn mọi tin phía sau trong partition.

## 5. Quan sát & đo đạc
```bash
kafka-consumer-groups.sh --bootstrap-server … --describe --group email
```
Metric client: `rebalance-rate-per-hour`, `last-poll-seconds-ago`, `poll-idle-ratio-avg` (gần 0 = xử lý là nút cổ chai), `records-lag-max`. Alert theo *lag tính bằng thời gian* và theo *offset không nhúc nhích trong khi có tin mới*.

## 6. Trade-offs & khi nào KHÔNG dùng
Việc dài hàng phút (render video): đừng giữ trong vòng poll. Lưu yêu cầu vào DB, commit, để worker khác làm; hoặc dùng hàng đợi công việc. `pause()` partition rồi tiếp tục `poll()` cũng là cách, phức tạp hơn.

## 7. Cạm bẫy production
1. **Tăng `max.poll.interval.ms` lên 1 giờ** — che lỗi; consumer treo thật sẽ mất 1 giờ mới phát hiện.
2. **Autoscale theo lag quá nhạy** — mỗi lần scale là rebalance → lag tăng → scale tiếp.
3. **Hai ứng dụng chung `group.id`** — mỗi bên nhận nửa số tin.
4. **Reset offset khi group còn chạy** — bị từ chối; và nhớ `--dry-run` trước.
5. **Poison message** — một tin hỏng chặn cả partition → DLQ.

## 8. Liên hệ thực tế công việc
- Với mỗi consumer: thời gian xử lý p99 mỗi tin × `max.poll.records` = ? So với `max.poll.interval.ms`.

## 9. Self-check — Explain-back
1. Vì sao heartbeat đều mà vẫn bị đuổi khỏi group?
2. Commit trước/sau: mỗi cách sai kiểu gì khi crash?
3. Khi nào auto commit làm mất tin?
4. 8 partition, 10 consumer: chuyện gì xảy ra?
5. Vòng xoáy rebalance hình thành thế nào, phá ở đâu?

## 10. Cheatsheet 1 trang
- Trần song song = số partition.
- `max.poll.records × p99 < max.poll.interval.ms / 2`.
- Xử lý → commit (`offset + 1`) → lũy đẳng.
- CooperativeSticky + `group.instance.id` cho deploy êm.
- Lag tính bằng giây; theo dõi đạo hàm.

## 11. Tài liệu tham khảo
- [Kafka — Consumer configs](https://kafka.apache.org/documentation/#consumerconfigs).
- [Javadoc KafkaConsumer](https://kafka.apache.org/39/javadoc/org/apache/kafka/clients/consumer/KafkaConsumer.html), mục "Detecting Consumer Failures".
- [KIP-429](https://cwiki.apache.org/confluence/display/KAFKA/KIP-429%3A+Kafka+Consumer+Incremental+Rebalance+Protocol) (cooperative).
- *Kafka: The Definitive Guide*, chương 4.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
