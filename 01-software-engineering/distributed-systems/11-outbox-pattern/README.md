---
id: DIST-11
title: "Transactional Outbox & CDC"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-10]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-11 · Transactional Outbox & CDC

> **TL;DR** — Ghi DB rồi gửi Kafka là **dual write**: hai hệ, không có transaction chung, crash ở giữa thì lệch vĩnh viễn.
> - **Outbox:** ghi sự kiện vào một *bảng* trong cùng transaction với nghiệp vụ. Một tiến trình khác chuyển từ bảng sang Kafka.
> - Kết quả: sự kiện **không bao giờ mất**, nhưng **có thể trùng** → consumer vẫn phải lũy đẳng.
> - Lấy sự kiện ra bằng **polling** (đơn giản) hoặc **CDC/Debezium** (ít trễ, thêm hệ thống phải vận hành).
> - Đừng lấy theo `id > lastId`: transaction commit không theo thứ tự id, sẽ bỏ sót.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-10](../10-delivery-semantics/README.md) |

**Phạm vi bắt buộc**
- dual-write problem
- outbox table
- polling publisher vs CDC (Debezium)
- ordering
- cleanup

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Ghi DB rồi gửi Kafka trong cùng method sai ở đâu? → §3.1
- Polling publisher vs Debezium chọn khi nào? → §3.4

**Ý tưởng lab / demo**
- Outbox với polling publisher, kill app giữa chừng để chứng minh không mất message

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
| 1 (60') | §1–§3.2 | E1, E2 | chỉ ra được lỗi ở cả ba cách "sửa nhanh" |
| 2 (75') | §3.3–§4 | E3, E4 | viết được bảng outbox và relay chạy nhiều instance |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | giết app ở mọi điểm mà không mất sự kiện |

**Hướng tiếp cận:** trước khi đọc §3.1, tự liệt kê mọi cách bạn nghĩ có thể giữ DB và Kafka khớp nhau, rồi đặt một dấu crash vào giữa từng cách.

## 1. Vấn đề: tại sao phải biết cái này?

```java
@Transactional
public void placeOrder(Order order) {
    orderRepository.save(order);
    kafkaTemplate.send("orders", order.id(), toJson(order));
}
```
Đoạn này có ở rất nhiều dự án, chạy đúng 99,9%. 0,1% còn lại: đơn có mà kho không biết; hoặc kho xuất hàng cho đơn không tồn tại. Không có log lỗi vì *lúc crash không ai kịp ghi log*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** khay "thư đi" trên bàn. Ký hợp đồng xong, bỏ thư vào khay *trong cùng một động tác*. Nhân viên văn thư đi gom khay, gửi, đánh dấu đã gửi. Bạn ngất xỉu thì thư vẫn nằm trong khay.

```mermaid
flowchart LR
    A[App] -->|"một transaction"| D[("DB<br/>orders + outbox")]
    D -->|"polling hoặc CDC"| R[Relay]
    R -->|"gửi, chờ ack"| K[(Kafka)]
    R -.->|"đánh dấu đã gửi"| D
    K --> C[Consumer lũy đẳng]
```
**Chỗ ẩn dụ không còn đúng:** văn thư gửi xong rồi quên đánh dấu thì sẽ gửi lần nữa. Vì vậy là at-least-once, không phải exactly-once.

## 3. Cơ chế bên trong

### 3.1 Ghi DB rồi gửi Kafka sai ở đâu?
| Cách | Crash ở giữa | Kết quả |
| :--- | :--- | :--- |
| Gửi *trong* transaction, rồi commit | gửi xong, commit thất bại (constraint, mất mạng) | sự kiện **ma** cho đơn không tồn tại |
| Commit, rồi gửi (`AFTER_COMMIT`) | chết sau commit, hoặc Kafka sập | đơn **câm**, không ai biết |
| Gửi rồi chờ ack trong transaction | như dòng 1; thêm: giữ kết nối và row lock suốt thời gian chờ Kafka | ma + chậm |
| 2PC giữa DB và Kafka | — | Kafka không hỗ trợ XA như một resource manager |

`@TransactionalEventListener(AFTER_COMMIT)` là cải thiện (hết sự kiện ma) nhưng *không phải* lời giải: nó đổi "ma" thành "câm".

### 3.2 Outbox
Bảng nằm **cùng DB** với dữ liệu nghiệp vụ nên một `COMMIT` quyết định cả hai. Phần chuyển đi được phép hỏng và thử lại bao nhiêu lần cũng được, vì *ý định* đã bền.

```sql
CREATE TABLE outbox (
    id            uuid PRIMARY KEY,            -- cũng là khóa khử trùng cho consumer
    aggregate_type text NOT NULL,
    aggregate_id  text NOT NULL,               -- key của Kafka → giữ thứ tự theo đơn
    type          text NOT NULL,
    payload       jsonb NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    sent_at       timestamptz
);
CREATE INDEX outbox_unsent ON outbox (created_at) WHERE sent_at IS NULL;
```

### 3.3 Polling publisher
```sql
SELECT * FROM outbox WHERE sent_at IS NULL ORDER BY created_at, id LIMIT 500 FOR UPDATE SKIP LOCKED;
-- gửi Kafka, chờ MỌI ack
UPDATE outbox SET sent_at = now() WHERE id = ANY(:ids);
```
- `FOR UPDATE SKIP LOCKED`: nhiều relay không giẫm nhau.
- **Thứ tự:** nhiều relay chạy song song thì hai sự kiện của cùng đơn có thể đi qua hai relay và đảo chỗ. Cần thứ tự theo đơn: chạy **một** relay (leader bằng advisory lock), hoặc chia theo `hash(aggregate_id)`.
- **Bẫy `id > lastId`:** T1 lấy id 10, T2 lấy id 11 và commit trước. Relay thấy 11, đặt `lastId = 11`. T1 commit sau: id 10 không bao giờ được gửi. Dùng cờ `sent_at IS NULL` thì không bị.

### 3.4 Polling hay Debezium CDC, chọn khi nào?
**CDC** đọc WAL qua logical replication slot: mọi `INSERT` vào `outbox` thành một tin, *đúng thứ tự commit*, không query DB.

| | Polling | Debezium |
| :--- | :--- | :--- |
| Độ trễ | bằng chu kỳ (0,2–5 s) | hàng chục tới vài trăm ms |
| Tải DB | query đều + `UPDATE` từng dòng (dead tuple) | đọc WAL, nhẹ hơn |
| Vận hành | vài chục dòng code | Kafka Connect + connector + slot |
| Hỏng kiểu nào | bảng dồn lại, dễ thấy | **slot giữ WAL → đầy đĩa DB** |
| Thứ tự | phải tự lo | theo commit |

**Chọn polling khi:** vài trăm sự kiện/giây trở xuống, chấp nhận trễ 1 giây, chưa có Kafka Connect. **Chọn CDC khi:** hàng nghìn/giây, nhiều service cùng cần, hoặc *không sửa được* ứng dụng cũ. Bắt đầu bằng polling; bảng outbox giữ nguyên khi chuyển sang CDC.

CDC thẳng trên bảng nghiệp vụ (`orders`) cũng làm được, nhưng lộ cấu trúc bảng ra ngoài: đổi tên cột là phá mọi consumer. Outbox là **hợp đồng** có chủ đích.

### 3.5 Dọn dẹp
Bảng outbox phình làm chậm polling và vacuum nặng. Cách: partition theo ngày + `DROP`; hoặc xóa theo lô các dòng đã gửi quá 7 ngày. Giữ vài ngày là có chủ đích: phát lại được khi consumer hỏng.

Với CDC có mẹo `INSERT` rồi `DELETE` ngay trong cùng transaction: WAL vẫn có bản insert, bảng luôn rỗng. Đổi lại không còn gì để tra.

### 3.6 Nội dung sự kiện
*Sự kiện đầy đủ* (consumer khỏi gọi lại) hay *thông báo mỏng* (chỉ id)? Mỏng thì consumer gọi API và có thể thấy trạng thái *mới hơn* sự kiện. Nên đưa dữ liệu tại thời điểm xảy ra, kèm `version` của aggregate để consumer bỏ bản cũ.

## 4. Code minh họa

### 4.1 Phía ghi
```java
@Transactional
public Order placeOrder(NewOrder command) {
    Order order = orders.save(Order.create(command));
    outbox.append(new OutboxEvent(UUID.randomUUID(), "order", order.id(), "OrderPlaced.v1", toJson(order)));
    return order;                       // không có lời gọi Kafka nào ở đây
}
```

### 4.2 Relay
```java
@Scheduled(fixedDelay = 500)
@Transactional
public void publishPending() {
    if (!locks.tryTransactionLock("outbox-relay")) return;       // pg_try_advisory_xact_lock: một relay tại một thời điểm
    List<OutboxEvent> batch = outbox.findUnsent(500);
    if (batch.isEmpty()) return;
    List<CompletableFuture<?>> acks = batch.stream()
            .<CompletableFuture<?>>map(e -> kafka.send(topicOf(e), e.aggregateId(), e.payload()))
            .toList();
    CompletableFuture.allOf(acks.toArray(CompletableFuture[]::new)).orTimeout(30, SECONDS).join();   // ❗ chờ ack
    outbox.markSent(batch.stream().map(OutboxEvent::id).toList());
}
```
Crash sau khi ack, trước `COMMIT` → gửi lại cả lô. Đúng thiết kế.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Sự kiện cùng transaction | kho luôn biết về mọi đơn | một COMMIT, một sự thật |
| Chờ ack rồi mới đánh dấu | không mất sự kiện khi Kafka sập | `send()` là bất đồng bộ |
| Một relay | "đã hủy" không tới trước "đã tạo" | đủ nhanh nhờ gửi theo lô 500 |

Kafka sập 2 giờ: đơn vẫn nhận bình thường, outbox dồn lại, tự chảy khi Kafka về. Đây là lợi ích phụ rất đáng giá.

### 4.3 Legacy corner
Hệ JBoss + Oracle: đã có thể đang dùng outbox mà không gọi tên: bảng `T_INTERFACE` và job quét. Kiểm tra: ghi bảng có cùng transaction? đánh dấu *sau* khi bên kia xác nhận? chạy hai job có gửi đôi? XA giữa Oracle và JMS giải cùng bài toán, trả bằng hiệu năng và transaction in-doubt.

## 5. Quan sát & đo đạc
- **Tuổi của sự kiện chưa gửi cũ nhất** — alert quan trọng nhất: `SELECT now() - min(created_at) FROM outbox WHERE sent_at IS NULL`.
- Số dòng chưa gửi, tốc độ gửi.
- CDC: `pg_wal_lsn_diff(pg_current_wal_lsn(), confirmed_flush_lsn)` của slot.

## 6. Trade-offs & khi nào KHÔNG dùng
Không cần khi sự kiện mất cũng được (metric), hoặc khi Kafka là nguồn sự thật: ghi Kafka trước rồi dựng DB từ đó. Trong modular monolith, outbox + dispatcher nội bộ vẫn hữu ích mà không cần Kafka.

## 7. Cạm bẫy production
1. **Không chờ ack** — đánh dấu đã gửi trong khi tin còn trong bộ đệm.
2. **Outbox ở DB khác** — lại thành dual write.
3. **Sự kiện hỏng ở đầu hàng** (payload quá 1 MB) chặn mọi cái sau → đếm số lần thử, chuyển sang trạng thái lỗi, alert.
4. **Slot Debezium bị bỏ quên** sau khi tắt connector → đầy đĩa.
5. **Tắt trigger/ghi thẳng SQL** khi sửa dữ liệu tay → không có sự kiện.

## 8. Liên hệ thực tế công việc
- Tìm `kafkaTemplate.send` hoặc lời gọi HTTP bên trong/ngay sau `@Transactional`. Mỗi chỗ là một dual write. Đếm.

## 9. Self-check — Explain-back
1. Sự kiện ma và đơn câm: mỗi cái do thứ tự nào?
2. Vì sao `AFTER_COMMIT` chưa đủ?
3. Vì sao outbox vẫn sinh trùng?
4. Vì sao `id > lastId` bỏ sót?
5. Khi nào chuyển từ polling sang CDC?

## 10. Cheatsheet 1 trang
- Cùng DB, cùng transaction, gửi sau.
- `sent_at IS NULL` + index một phần; chờ ack; rồi đánh dấu.
- Key Kafka = aggregate id. Id sự kiện = khóa khử trùng.
- Alert theo tuổi cũ nhất. Dọn bằng partition.

## 11. Tài liệu tham khảo
- Chris Richardson — [Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html).
- Debezium — [Outbox Event Router](https://debezium.io/documentation/reference/stable/transformations/outbox-event-router.html).
- Gunnar Morling — [Reliable Microservices Data Exchange With the Outbox Pattern](https://debezium.io/blog/2019/02/19/reliable-microservices-data-exchange-with-the-outbox-pattern/).
- [Pattern: Outbox](../../patterns/outbox.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
