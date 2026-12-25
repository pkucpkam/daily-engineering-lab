---
id: PAT-07
title: "CQRS"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-13]
related_existing: []
last_updated: 2026-12-24
---

# PAT-07 · CQRS

> **Định nghĩa 1 câu:** Tách model dùng để thay đổi dữ liệu (command) khỏi model dùng để đọc (query), mỗi bên tối ưu cho việc của mình.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-13](../distributed-systems/13-cqrs-event-sourcing/README.md) |

**Phạm vi bắt buộc**
- tách model đọc/ghi
- projection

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
Bảng chuẩn hóa tốt cho ghi, nhưng màn hình "đơn hàng của tôi" cần JOIN 7 bảng, lọc và sắp xếp theo ý người dùng, 2.000 req/s. Thêm index cho đọc thì ghi chậm; nhồi trường hiển thị vào model ghi thì quy tắc nghiệp vụ rối.

## 2. Cách hoạt động
```mermaid
flowchart LR
    C[Command: đặt đơn] --> W[Model ghi<br/>chuẩn hóa, có quy tắc]
    W --> D[(DB ghi)]
    D -->|sự kiện| P[Projection]
    P --> V[(View đọc<br/>phi chuẩn hóa)]
    Q[Query: danh sách đơn] --> V
```
**Projection** là đoạn code nghe sự kiện và cập nhật view đọc. Nó phải lũy đẳng và *dựng lại được từ đầu*.

Ba mức, chọn mức thấp nhất đủ dùng:

| Mức | Cách làm | Độ trễ đọc |
| :---: | :--- | :--- |
| 1 | cùng bảng, khác class: query trả DTO thẳng từ SQL | không |
| 2 | cùng DB, thêm bảng/materialized view cập nhật trong transaction hoặc định kỳ | không / có |
| 3 | kho đọc riêng (Elasticsearch, Redis), cập nhật qua sự kiện | có |

## 3. Khi nào dùng
Hình dạng đọc và ghi khác hẳn nhau; tỉ lệ đọc/ghi lệch lớn; cần nhiều kiểu xem cho cùng dữ liệu.

## 4. Khi nào KHÔNG dùng
- CRUD đơn giản. Đa số hệ thống dừng ở mức 1 là đủ.
- Người dùng phải thấy ngay thay đổi của mình mà đội chưa có cách xử lý.
- Áp cho *cả hệ thống*: chỉ nên áp cho phần cần.

CQRS **không** bắt buộc đi với [Event Sourcing](./event-sourcing.md).

## 5. Triển khai tham khảo
```java
@KafkaListener(topics = "orders")
void on(OrderEvent e) {
    jdbc.update("""
        INSERT INTO order_view(order_id, customer_id, status, total, version) VALUES (?,?,?,?,?)
        ON CONFLICT (order_id) DO UPDATE SET status = excluded.status, total = excluded.total, version = excluded.version
        WHERE order_view.version < excluded.version""",      // sự kiện cũ tới muộn hoặc trùng: bỏ qua
        e.orderId(), e.customerId(), e.status(), e.total(), e.version());
}
```

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| đọc nhanh, mỗi màn hình một view | dữ liệu đọc trễ |
| model ghi gọn, đúng nghiệp vụ | thêm đường ống phải giám sát và dựng lại |

## 7. Ví dụ thực tế
[Microsoft — CQRS pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/cqrs) mô tả các mức và vấn đề nhất quán.

## 8. Kết hợp với pattern khác
[Outbox](./outbox.md) để phát sự kiện không mất; [Idempotent Consumer](./idempotent-consumer.md) cho projection.

## 9. Checklist áp dụng
- [ ] Đã thử mức 1 và index
- [ ] Dựng lại được view từ đầu, biết mất bao lâu
- [ ] Đo độ trễ của projection
- [ ] Giao diện xử lý được khoảng trễ

## 10. Tham khảo
Bài sâu: [DIST-13](../distributed-systems/13-cqrs-event-sourcing/README.md) · [Fowler — CQRS](https://martinfowler.com/bliki/CQRS.html)
