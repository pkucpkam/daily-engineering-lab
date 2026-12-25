---
id: DIST-10
title: "At-most/at-least/exactly-once & idempotent consumer"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-09]
related_lessons: []
related_existing: [01-software-engineering/notes/idempotency.md]
last_updated: 2026-12-25
---

# DIST-10 · At-most/at-least/exactly-once & idempotent consumer

> **TL;DR** — Mạng cho ta hai lựa chọn: **có thể mất** (at-most-once) hoặc **có thể trùng** (at-least-once). "Exactly-once" có thật, nhưng chỉ *trong phạm vi Kafka*.
> - Cái bạn cần gần như luôn là: **at-least-once + xử lý lũy đẳng = hiệu quả đúng một lần**.
> - Producer lũy đẳng chống trùng do *retry của chính nó*, không chống việc app gọi `send()` hai lần.
> - Transaction của Kafka bao trùm đọc-xử lý-ghi *từ Kafka vào Kafka*. DB, email, cổng thanh toán nằm ngoài.
> - Mẫu chuẩn: bảng `processed_message` ghi **cùng transaction** với thay đổi nghiệp vụ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-09](../09-kafka-consumer-groups/README.md) |
| **Đã có trong repo** | [idempotency.md](../../notes/idempotency.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- delivery semantics
- idempotent producer
- Kafka transactions
- exactly-once thực tế = at-least-once + idempotent
- dedup table

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Exactly-once end-to-end có thật không? → §3.4
- Thiết kế consumer idempotent cho nghiệp vụ trừ tiền? → §3.5

**Ý tưởng lab / demo**
- Consumer xử lý trùng message, sửa bằng dedup key trong DB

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
| 1 (60') | §1–§3.3 | E1, E2 | chỉ ra được trùng/mất sinh ra ở mắt xích nào |
| 2 (75') | §3.4–§4 | E3, E4 | viết được consumer trừ tiền an toàn, giải thích từng dòng |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8, [INC-15](../../../03-production-troubleshooting/incident-labs/15-duplicate-message-processing/README.md) | giết app ở điểm bất kỳ mà số dư vẫn đúng |

**Hướng tiếp cận:** với mỗi luồng, vẽ các bước và đặt một dấu ✂️ (crash) vào *từng khe* giữa hai bước. Mỗi dấu hỏi: sau khi chạy lại, mất gì, trùng gì?

## 1. Vấn đề: tại sao phải biết cái này?

"Kafka hỗ trợ exactly-once, bật lên là xong." Đội bật `enable.idempotence` và `transactional.id`. Consumer trừ tiền trong PostgreSQL, crash trước khi commit offset, đọc lại, trừ lần hai. Kafka đã làm *đúng* lời hứa của nó; lời hứa đó không bao gồm PostgreSQL.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** bưu tá và thư bảo đảm. Bưu tá giao lại cho tới khi có chữ ký. Chữ ký lạc thì giao thêm lần nữa. Người nhận tự kiểm tra *số thư*: đã nhận rồi thì ký và bỏ qua.

```mermaid
flowchart LR
    A[App] -->|"① gửi, retry"| K[(Kafka)]
    K -->|"② đọc"| C[Consumer]
    C -->|"③ ghi DB"| D[(DB)]
    C -->|"④ commit offset"| K
    C -->|"⑤ gọi ngoài"| E[Email / PSP]
```
Trùng có thể sinh ở ① (retry), giữa ③ và ④ (crash), và ở ⑤ (timeout).

**Chỗ ẩn dụ không còn đúng:** người nhận thư nhớ mình đã nhận. Consumer mất trí nhớ khi restart, trừ khi ghi trí nhớ đó *cùng lúc* với việc đã làm.

## 3. Cơ chế bên trong

### 3.1 Ba mức
| | Cách đạt | Dùng khi |
| :--- | :--- | :--- |
| At-most-once | không retry, commit trước | metric, log ít quan trọng |
| **At-least-once** | retry, commit sau | mặc định |
| Exactly-once *trong Kafka* | transaction + `read_committed` | xử lý luồng Kafka → Kafka |

### 3.2 Producer lũy đẳng
Broker cấp **PID**; mỗi tin mang (PID, partition, sequence). Broker thấy sequence đã có thì bỏ qua, và vẫn trả OK. Mặc định bật từ Kafka 3.0 (cần `acks=all`, `max.in.flight ≤ 5`).

Nó **không** chống:
- App restart: PID mới.
- App gọi `send()` hai lần cho cùng một việc (request HTTP được thử lại, outbox phát lại).

### 3.3 Transaction của Kafka
```text
initTransactions() → begin → gửi tin ra topic B → sendOffsetsToTransaction(offset đã đọc từ A) → commit
```
Tin ra và offset vào cùng được thấy hoặc cùng không. Consumer phía sau phải đặt `isolation.level=read_committed`; mặc định là `read_uncommitted`! `transactional.id` ổn định cho phép broker **chặn** (fence) producer cũ còn sống. Kafka Streams bật bằng `processing.guarantee=exactly_once_v2`.

Giá: độ trễ bằng chu kỳ commit; transaction treo chặn consumer `read_committed` ở **last stable offset**.

### 3.4 Exactly-once end-to-end có tồn tại không?
*Giao hàng* đúng một lần qua mạng không tin cậy: **không**. Người gửi không phân biệt được "chưa tới" với "tới rồi mà mất xác nhận", nên hoặc gửi lại, hoặc bỏ.

*Hiệu quả* đúng một lần: **có**, khi *trạng thái* và *dấu vết đã xử lý* được ghi **nguyên tử với nhau**:
- Kafka → Kafka: transaction của Kafka.
- Kafka → DB: ghi nghiệp vụ + khóa khử trùng (hoặc offset) trong một transaction DB.
- Kafka → hệ ngoài: chỉ khi hệ ngoài nhận **idempotency key**. Email thì không: bạn chỉ có thể làm trùng *hiếm*.

### 3.5 Thiết kế consumer xử lý trừ tiền thế nào?
1. Tin mang **mã nghiệp vụ duy nhất**, sinh ở nguồn: `paymentId`. Không dùng offset hay id sinh lúc gửi: phát lại sẽ khác.
2. Một transaction DB: chèn khóa → trừ tiền → ghi sổ.
3. Commit DB **trước**, commit offset **sau**.
4. Trùng → chèn khóa thất bại/0 dòng → bỏ qua, vẫn commit offset.
5. Lỗi tạm thời → ném ra để thử lại; lỗi dữ liệu → DLQ.

Vì sao chèn khóa *trước*? Hai consumer cùng xử lý một tin (rebalance): người thứ hai **bị chặn** ở unique index cho tới khi người thứ nhất commit, rồi thấy trùng. Kiểm tra bằng `SELECT` trước rồi mới ghi thì cả hai cùng thấy "chưa có".

### 3.6 Ba cách khử trùng
| Cách | Ưu | Nhược |
| :--- | :--- | :--- |
| Bảng `processed_message` | dùng cho mọi loại việc | bảng lớn dần, phải dọn |
| Unique trên bảng nghiệp vụ (`ledger.payment_id`) | không thêm bảng, giữ mãi | chỉ khi mỗi tin sinh một dòng |
| Tự nhiên lũy đẳng (`SET status='PAID'`, version) | không cần nhớ gì | không dùng cho phép cộng/trừ |

Redis `SETNX` làm khử trùng: không nguyên tử với DB. Đặt khóa rồi crash trước khi ghi DB = **mất**. Chỉ dùng để giảm tải, không dùng để bảo đảm.

Giữ khóa bao lâu? Dài hơn khoảng phát lại dài nhất: retention của topic, cộng thời gian outbox hoặc DLQ có thể được phát lại. Thường 30–90 ngày; partition theo ngày để dọn rẻ.

## 4. Code minh họa

### 4.1 Sai
```java
if (processedRepository.existsById(event.id())) return;    // hai luồng cùng qua được
accounts.debit(event.accountId(), event.amount());         // commit riêng
processedRepository.save(event.id());                      // crash ở đây = trừ lần hai
```

### 4.2 Đúng
```java
@KafkaListener(topics = "payments", groupId = "ledger")
@Transactional                                              // transaction của DB
public void onPayment(PaymentConfirmed event) {
    int inserted = jdbc.update("""
        INSERT INTO processed_message(consumer, message_id, processed_at) VALUES ('ledger', ?, now())
        ON CONFLICT DO NOTHING""", event.paymentId());
    if (inserted == 0) return;                              // đã làm: để listener kết thúc và commit offset

    int updated = jdbc.update("UPDATE account SET balance = balance - ? WHERE id = ? AND balance >= ?",
            event.amount(), event.accountId(), event.amount());
    if (updated == 0) throw new InsufficientBalance(event.paymentId());   // rollback cả khóa → vào DLQ
    ledger.append(event);
}
```
Offset được container commit sau khi phương thức trả về, tức sau khi transaction DB commit.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Khóa = `paymentId` | một thanh toán trừ một lần, kể cả phát lại tháng sau | ổn định qua mọi lần gửi lại |
| Khóa kèm tên consumer | email và sổ cái đều xử lý cùng sự kiện | mỗi consumer một trí nhớ |
| Ném lỗi thì rollback cả khóa | giao dịch lỗi được làm lại đúng cách | "đã xử lý" chỉ khi thật sự xong |

### 4.3 Gọi hệ thống ngoài
Không gọi PSP bên trong transaction DB: giữ kết nối và row lock trong lúc chờ mạng. Ghi ý định `PENDING` + khóa → commit → gọi PSP với `Idempotency-Key: paymentId` → cập nhật kết quả. Crash ở giữa: job quét `PENDING` cũ, gọi lại với *cùng* khóa.

### 4.4 Legacy corner
JTA/XA trên JBoss giữa JMS và Oracle cho đúng "exactly-once" kiểu cũ: hai tài nguyên, một 2PC. Kafka không tham gia XA. Khi chuyển đổi, thay XA bằng bảng khử trùng; đừng tìm cách tái tạo XA.

## 5. Quan sát & đo đạc
- Đếm `duplicate_skipped_total`: > 0 là bình thường và là bằng chứng cơ chế hoạt động; tăng vọt = rebalance hoặc ai đó phát lại.
- Đối soát hằng ngày: tổng sự kiện ở nguồn = tổng dòng sổ cái. Đây là lưới cuối cùng.

## 6. Trade-offs & khi nào KHÔNG dùng
Trùng vô hại (ghi đè cùng giá trị, tăng chỉ số gần đúng) thì đừng thêm bảng. EOS của Kafka đáng dùng cho Kafka Streams; đừng bật cho một consumer ghi DB rồi yên tâm.

## 7. Cạm bẫy production
1. **Khóa sinh mới mỗi lần gửi** (`UUID.randomUUID()` trong hàm gửi) — khử trùng vô dụng.
2. **Commit khóa ở transaction riêng** (`REQUIRES_NEW`) — crash sau đó = mất việc.
3. **Quên `read_committed`** ở consumer phía sau.
4. **Dọn khóa sớm hơn retention** — phát lại DLQ sau 40 ngày, khóa giữ 30 ngày.
5. **Khử trùng theo nội dung** — hai lần nạp 100.000 đ hợp lệ bị coi là một.

## 8. Liên hệ thực tế công việc
- Với mỗi consumer ghi dữ liệu: nếu chạy lại 1.000 tin gần nhất ngay bây giờ, số liệu có đổi không? Thử trên môi trường test.

## 9. Self-check — Explain-back
1. Vì sao không có giao hàng exactly-once?
2. Producer lũy đẳng chống gì và không chống gì?
3. Vì sao khóa phải cùng transaction với nghiệp vụ?
4. Vì sao `INSERT … ON CONFLICT` tốt hơn `SELECT` rồi `INSERT`?
5. Gửi email có thể exactly-once không?

## 10. Cheatsheet 1 trang
- At-least-once + lũy đẳng. Luôn luôn.
- Khóa nghiệp vụ, sinh ở nguồn, cùng transaction.
- DB commit → offset commit.
- Ngoài DB: idempotency key hoặc chấp nhận trùng hiếm.
- Kafka EOS: Kafka → Kafka + `read_committed`.

## 11. Tài liệu tham khảo
- [Kafka — Message Delivery Semantics](https://kafka.apache.org/documentation/#semantics).
- Confluent — [Exactly-Once Semantics Are Possible: Here's How Kafka Does It](https://www.confluent.io/blog/exactly-once-semantics-are-possible-heres-how-apache-kafka-does-it/).
- Tyler Treat — [You Cannot Have Exactly-Once Delivery](https://bravenewgeek.com/you-cannot-have-exactly-once-delivery/).
- [Pattern: Idempotent consumer](../../patterns/idempotent-consumer.md) · DDIA, chương 11.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
