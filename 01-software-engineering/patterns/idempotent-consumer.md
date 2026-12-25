---
id: PAT-18
title: "Idempotent Consumer & Message Deduplication"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-10]
related_existing: [01-software-engineering/notes/idempotency.md]
last_updated: 2026-12-24
---

# PAT-18 · Idempotent Consumer & Message Deduplication

> **Định nghĩa 1 câu:** Consumer được thiết kế để nhận cùng một message nhiều lần mà kết quả vẫn như nhận một lần.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-10](../distributed-systems/10-delivery-semantics/README.md) |
| **Đã có trong repo** | [idempotency.md](../notes/idempotency.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- dedup key
- processed table
- TTL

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
Consumer trừ tiền xong, chết trước khi commit offset. Kafka giao lại message. Khách bị trừ hai lần. Trùng không phải là bug của broker: "ít nhất một lần" là bảo đảm thực tế phổ biến nhất.

## 2. Cách hoạt động
```mermaid
flowchart TB
    M[Message có event_id] --> T["BEGIN"]
    T --> I{"INSERT processed(event_id)<br/>ON CONFLICT DO NOTHING"}
    I -->|0 dòng: đã xử lý| S[bỏ qua]
    I -->|1 dòng: lần đầu| W[cập nhật nghiệp vụ]
    W --> C["COMMIT → rồi mới commit offset"]
    S --> C
```
Điểm mấu chốt: dấu "đã xử lý" và thay đổi nghiệp vụ nằm trong **cùng một transaction**. Tách ra là lại có khe để chết ở giữa.

Ba cách đạt lũy đẳng, ưu tiên từ trên xuống:

| Cách | Ví dụ |
| :--- | :--- |
| Bản thân thao tác lũy đẳng | `SET status = 'PAID'`; upsert theo khóa |
| Điều kiện theo trạng thái/version | `UPDATE … WHERE status = 'PENDING'`; `WHERE version < ?` |
| Bảng khử trùng | cho phép cộng/trừ, gọi hệ ngoài |

## 3. Khi nào dùng
Mọi consumer có tác dụng phụ; webhook từ đối tác; job có thể chạy lại.

## 4. Khi nào KHÔNG dùng bảng khử trùng
Khi thao tác đã lũy đẳng tự nhiên: thêm bảng chỉ tốn ghi.

## 5. Triển khai tham khảo
```java
@Transactional
void handle(PaymentRequested e) {
    int first = jdbc.update("INSERT INTO processed_event(consumer, event_id) VALUES ('billing', ?) ON CONFLICT DO NOTHING", e.eventId());
    if (first == 0) return;
    jdbc.update("UPDATE account SET balance = balance - ? WHERE id = ?", e.amount(), e.accountId());
}
```
**Chọn dedup key:** do *producer* sinh, gắn với *ý định nghiệp vụ*. Đừng dùng offset Kafka: producer gửi lại thì offset khác. Đừng sinh UUID ở consumer. Khóa gồm cả tên consumer, vì nhiều consumer đọc cùng sự kiện.

**`SELECT` rồi `INSERT` là sai:** hai consumer cùng thấy "chưa có". Để unique constraint quyết định.

**TTL của bảng:** giữ lâu hơn khoảng message có thể quay lại, tức ít nhất bằng thời gian giữ của topic cộng thời gian redrive DLQ. Partition theo ngày để xóa rẻ. Với tiền: giữ vĩnh viễn, hoặc dùng chính mã giao dịch làm unique key.

**Gọi hệ ngoài** (cổng thanh toán, email): bảng của bạn không che được. Truyền `event_id` làm idempotency key cho họ.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| retry, redrive, replay đều an toàn | thêm một lần ghi mỗi message |
| không cần exactly-once của broker | bảng phải dọn |

## 7. Ví dụ thực tế
Stripe khuyên người nhận webhook tự xử lý sự kiện trùng: [Webhooks — best practices](https://docs.stripe.com/webhooks#handle-duplicate-events).

## 8. Kết hợp với pattern khác
Mặt còn lại của [Outbox](./outbox.md). Cần cho [Competing Consumers](./competing-consumers.md), [Saga](./saga.md), [DLQ](./dead-letter-queue.md).

## 9. Checklist áp dụng
- [ ] Khóa do producer sinh, ổn định qua các lần gửi lại
- [ ] Khử trùng và nghiệp vụ chung transaction
- [ ] Test: gửi cùng message hai lần, tuần tự và *song song*
- [ ] Có chính sách dọn bảng

## 10. Tham khảo
Bài sâu: [DIST-10](../distributed-systems/10-delivery-semantics/README.md) · Phía HTTP: [ARCH-04](../backend-architecture/04-rest-api-design/README.md) · Ghi chú: [idempotency.md](../notes/idempotency.md)
