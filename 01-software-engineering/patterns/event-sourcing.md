---
id: PAT-08
title: "Event Sourcing"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-13]
related_existing: []
last_updated: 2026-12-24
---

# PAT-08 · Event Sourcing

> **Định nghĩa 1 câu:** Lưu chuỗi sự kiện đã xảy ra làm nguồn sự thật; trạng thái hiện tại được tính ra bằng cách phát lại các sự kiện đó.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-13](../distributed-systems/13-cqrs-event-sourcing/README.md) |

**Phạm vi bắt buộc**
- event store
- snapshot
- replay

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
Bảng `account(balance)` chỉ biết số dư bây giờ. "Vì sao hôm qua là 5 triệu mà nay còn 2?", "lúc 14:03 số dư là bao nhiêu?": `UPDATE` đã xóa câu trả lời.

## 2. Cách hoạt động
```mermaid
flowchart LR
    C[Command] --> L["Nạp sự kiện cũ<br/>(từ snapshot nếu có)"]
    L --> V{Quy tắc cho phép?}
    V -->|có| A["Thêm sự kiện mới<br/>với expected version"]
    A --> ES[(Event store<br/>chỉ thêm)]
    ES --> P[Projection → view đọc]
```
- **Event store:** mỗi dòng gồm `stream_id, version, type, payload, occurred_at`. Unique `(stream_id, version)` chính là optimistic lock.
- **Replay:** `state = events.reduce(empty, apply)`.
- **Snapshot:** lưu trạng thái ở version N để chỉ phát lại từ N+1. Snapshot là cache: xóa đi vẫn tính lại được.

## 3. Khi nào dùng
Lịch sử là yêu cầu nghiệp vụ (kế toán, bảo hiểm, y tế); cần trả lời "tại thời điểm X"; nhiều cách nhìn trên cùng một chuỗi sự việc.

## 4. Khi nào KHÔNG dùng
- Chỉ cần nhật ký thay đổi: một bảng audit là đủ.
- Đội chưa quen eventual consistency.
- Dữ liệu cá nhân phải xóa được theo luật, mà chưa có cách (xem §5).

## 5. Triển khai tham khảo
```sql
CREATE TABLE event (
  stream_id text, version int, type text NOT NULL, payload jsonb NOT NULL,
  occurred_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (stream_id, version));
```
- Đặt tên theo việc đã xảy ra: `MoneyWithdrawn`, không phải `AccountUpdated`.
- **Đổi cấu trúc sự kiện:** không sửa sự kiện cũ. Viết *upcaster* chuyển v1 → v2 lúc đọc.
- **Replay không được gây tác dụng phụ:** không gửi lại email khi dựng lại view.
- **Xóa dữ liệu cá nhân:** mã hóa bằng khóa riêng từng người, xóa khóa (crypto-shredding).

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| lịch sử đầy đủ | không `SELECT` thẳng trạng thái được, cần projection |
| thêm view mới cho dữ liệu cũ | mọi phiên bản sự kiện phải đọc được mãi mãi |
| gỡ lỗi bằng phát lại | kho dữ liệu chỉ tăng |

## 7. Ví dụ thực tế
Sổ kế toán: không ai tẩy bút toán, chỉ thêm bút toán đảo. Git cũng lưu lịch sử và dựng ra trạng thái, dù chi tiết khác.

## 8. Kết hợp với pattern khác
Gần như luôn đi với [CQRS](./cqrs.md) (chiều ngược lại thì không cần). [Outbox](./outbox.md): event store tự nó đã là outbox.

## 9. Checklist áp dụng
- [ ] Có câu hỏi nghiệp vụ *cụ thể* cần lịch sử
- [ ] Giới hạn cho một phần hệ thống
- [ ] Có kế hoạch version cho sự kiện
- [ ] Đã đo thời gian dựng lại projection

## 10. Tham khảo
Bài sâu: [DIST-13](../distributed-systems/13-cqrs-event-sourcing/README.md) · [Fowler — Event Sourcing](https://martinfowler.com/eaaDev/EventSourcing.html)
