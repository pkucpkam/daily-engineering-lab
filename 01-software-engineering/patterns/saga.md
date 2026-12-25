---
id: PAT-14
title: "Saga"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-12]
related_existing: []
last_updated: 2026-12-24
---

# PAT-14 · Saga

> **Định nghĩa 1 câu:** Thay một transaction phân tán bằng chuỗi transaction cục bộ; bước nào hỏng thì chạy các bước bù cho những bước đã xong.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-12](../distributed-systems/12-saga-pattern/README.md) |

**Phạm vi bắt buộc**
- orchestration vs choreography
- compensation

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
Đặt hàng cần tạo đơn (DB A), giữ hàng (DB B), trừ tiền (cổng thanh toán). Không có `COMMIT` chung cho ba nơi. Trừ tiền thất bại thì hàng đang bị giữ phải được nhả.

## 2. Cách hoạt động
```mermaid
sequenceDiagram
    participant O as Order
    participant I as Inventory
    participant P as Payment
    O->>O: tạo đơn PENDING
    O->>I: giữ hàng ✅
    O->>P: trừ tiền ❌
    O->>I: BÙ: nhả hàng
    O->>O: đơn → CANCELLED
```
| | Orchestration | Choreography |
| :--- | :--- | :--- |
| Ai điều khiển | một bộ điều phối giữ trạng thái | không ai; mỗi service nghe và phát sự kiện |
| Nhìn thấy tiến độ | dễ: một bảng `saga_state` | khó: ghép từ nhiều log |
| Dính nhau | vào bộ điều phối | vào định dạng sự kiện |
| Hợp với | ≥ 4 bước, có nhánh, có timeout | 2–3 bước đơn giản |

**Phân loại bước:** *bù được* (giữ hàng) → *điểm quyết định* (trừ tiền) → *thử lại được tới khi xong* (gửi email, xuất kho). Xếp việc khó hoàn tác càng muộn càng tốt.

## 3. Khi nào dùng
Nghiệp vụ trải qua nhiều service/DB và chịu được trạng thái trung gian nhìn thấy được ("đang xử lý").

## 4. Khi nào KHÔNG dùng
Các bước nằm chung một DB: dùng transaction. Nếu saga chỉ cần vì đã tách service quá nhỏ, hãy xem lại ranh giới ([ARCH-11](../backend-architecture/11-modular-monolith-vs-microservices/README.md)).

## 5. Triển khai tham khảo
- Lưu trạng thái saga trước khi gọi bước kế; khởi động lại thì tiếp tục từ trạng thái đó.
- Mỗi bước và mỗi bước bù phải **lũy đẳng**, có `sagaId` làm khóa.
- **Bù không phải rollback:** email đã gửi thì không thu lại được, chỉ gửi email xin lỗi. Tiền đã trừ thì hoàn, và sao kê có hai dòng.
- **Bước bù thất bại:** thử lại với backoff; quá hạn thì báo người xử lý. Không được bỏ qua im lặng.
- **Không có isolation:** saga khác thấy được trạng thái trung gian. Dùng trạng thái `PENDING` làm khóa ngữ nghĩa.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| không khóa tài nguyên xuyên hệ thống | mỗi bước phải nghĩ cách hoàn tác |
| từng service tự chủ | người dùng thấy trạng thái trung gian |

## 7. Ví dụ thực tế
Bài gốc: Garcia-Molina & Salem, *Sagas* (1987), dành cho transaction dài trong một DB. Công cụ hiện nay: Temporal, AWS Step Functions.

## 8. Kết hợp với pattern khác
[Outbox](./outbox.md) để gửi lệnh không mất · [Idempotent Consumer](./idempotent-consumer.md) cho mọi bước.

## 9. Checklist áp dụng
- [ ] Bảng bước ↔ bước bù, nghiệp vụ đã duyệt
- [ ] Mọi bước lũy đẳng và có timeout
- [ ] Có màn hình/truy vấn tìm saga kẹt quá N phút
- [ ] Đã test chết ở *từng* bước

## 10. Tham khảo
Bài sâu: [DIST-12](../distributed-systems/12-saga-pattern/README.md) · Chọn kiểu nào: [CD-06](../concept-decisions/saga-orchestration-vs-choreography.md) · [microservices.io — Saga](https://microservices.io/patterns/data/saga.html)
