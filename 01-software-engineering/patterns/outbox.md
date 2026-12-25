---
id: PAT-15
title: "Transactional Outbox"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-11]
related_existing: []
last_updated: 2026-12-24
---

# PAT-15 · Transactional Outbox

> **Định nghĩa 1 câu:** Ghi message cần gửi vào một bảng trong *cùng transaction* với dữ liệu nghiệp vụ; một tiến trình riêng đọc bảng đó và gửi đi.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-11](../distributed-systems/11-outbox-pattern/README.md) |

**Phạm vi bắt buộc**
- dual-write
- relay
- CDC

**Tài liệu gốc gợi ý**
- microservices.io
- Release It!
- Enterprise Integration Patterns
- AWS Builders' Library

**Gói đầu ra**
- [x] Toàn bộ file này theo [pattern-template](../../docs/templates/pattern-template.md) — 1–3 trang, link sang bài học sâu nếu có

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề nó giải quyết
```java
orderRepository.save(order);   // DB
kafka.send("orders", event);   // Kafka
```
Hai kho, không chung transaction (**dual write**). Chết giữa hai dòng: có đơn, không có sự kiện. Đổi thứ tự: có sự kiện cho đơn không tồn tại. `@Transactional` bao ngoài không giúp gì, vì Kafka không tham gia transaction của DB.

## 2. Cách hoạt động
```mermaid
flowchart LR
    A[App] -->|"một transaction:<br/>INSERT đơn + INSERT outbox"| D[(DB)]
    R[Relay] -->|đọc outbox| D
    R -->|gửi, chờ ack| K[[Kafka]]
    R -->|đánh dấu đã gửi| D
```
Relay chết sau khi gửi, trước khi đánh dấu → gửi lại. Bảo đảm là **ít nhất một lần**, nên phía nhận phải [lũy đẳng](./idempotent-consumer.md).

| Relay | Polling | CDC (Debezium) |
| :--- | :--- | :--- |
| Cách đọc | `SELECT … WHERE sent_at IS NULL` mỗi 100–500 ms | đọc WAL qua logical replication |
| Độ trễ | bằng chu kỳ poll | thường dưới một giây |
| Vận hành | một job trong app | Kafka Connect, replication slot |
| Rủi ro riêng | tải đọc, bảng phình | slot kẹt làm **WAL đầy đĩa** |

## 3. Khi nào dùng
Mỗi khi "lưu DB rồi báo cho hệ khác biết" mà không được phép mất.

## 4. Khi nào KHÔNG dùng
Mất thỉnh thoảng chấp nhận được (số liệu phân tích), hoặc hệ dùng event store sẵn.

## 5. Triển khai tham khảo
```sql
CREATE TABLE outbox (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id uuid NOT NULL UNIQUE, aggregate_id text NOT NULL,
  type text NOT NULL, payload jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(), sent_at timestamptz);
CREATE INDEX outbox_unsent ON outbox (id) WHERE sent_at IS NULL;

SELECT * FROM outbox WHERE sent_at IS NULL ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED;
```
- Kafka key = `aggregate_id` để sự kiện của một đơn giữ thứ tự.
- **Bẫy thứ tự:** `id` được cấp trước khi commit; transaction id 5 có thể commit *sau* id 6. Và nhiều relay cùng `SKIP LOCKED` có thể gửi đảo thứ tự. Cần thứ tự chặt thì một relay, hoặc chia theo `aggregate_id`, và bên nhận kiểm tra version.
- Dọn dòng đã gửi hằng ngày; partition theo ngày là cách rẻ nhất.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| không mất sự kiện, không cần 2PC | thêm bảng, relay, độ trễ nhỏ |
| Kafka chết thì app vẫn nhận đơn | trùng là chuyện bình thường |

## 7. Ví dụ thực tế
[Debezium — Outbox Event Router](https://debezium.io/documentation/reference/stable/transformations/outbox-event-router.html).

## 8. Kết hợp với pattern khác
Nền của [Saga](./saga.md) và [CQRS](./cqrs.md).

## 9. Checklist áp dụng
- [ ] Dữ liệu và outbox trong cùng transaction, có test rollback
- [ ] Alert theo tuổi của dòng chưa gửi cũ nhất
- [ ] Có dọn bảng
- [ ] Phía nhận khử trùng theo `event_id`

## 10. Tham khảo
Bài sâu: [DIST-11](../distributed-systems/11-outbox-pattern/README.md) · [microservices.io — Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html)
