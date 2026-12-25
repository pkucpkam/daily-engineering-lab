---
id: PAT-02
title: "Retry with Exponential Backoff & Jitter"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-08]
related_existing: []
last_updated: 2026-12-24
---

# PAT-02 · Retry with Exponential Backoff & Jitter

> **Định nghĩa 1 câu:** Thử lại thao tác gặp lỗi tạm thời, khoảng chờ tăng theo cấp số nhân và có thành phần ngẫu nhiên để các client không thử lại cùng lúc.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-08](../backend-architecture/08-timeout-retry-backoff/README.md) |

**Phạm vi bắt buộc**
- công thức backoff
- full/equal/decorrelated jitter
- retry budget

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
Mạng rớt gói, instance đang deploy, DB vừa failover: lỗi kéo dài dưới một giây rồi hết. Không thử lại thì người dùng thấy lỗi vô cớ. Thử lại bừa thì 1.000 client cùng quay lại một lúc và dìm chết thứ vừa hồi.

## 2. Cách hoạt động
Đặt `B = min(cap, base × 2^n)` với `n` là số lần đã thử lại (bắt đầu từ 0):

| Kiểu | Khoảng chờ | Đặc điểm |
| :--- | :--- | :--- |
| Không jitter | `B` | các client đồng bộ, tạo sóng |
| **Full** | `rand(0, B)` | rải đều nhất, nên là mặc định |
| Equal | `B/2 + rand(0, B/2)` | luôn chờ tối thiểu một nửa |
| Decorrelated | `min(cap, rand(base, prev × 3))` | dựa trên lần chờ trước |

Ví dụ base 100 ms, cap 2 s: trần lần lượt là 100, 200, 400, 800, 1.600, 2.000 ms.

```mermaid
flowchart LR
    E[Lỗi] --> T{Tạm thời?} -->|không| X[Báo lỗi]
    T -->|có| I{Idempotent?} -->|không| X
    I -->|có| B{"Còn lượt, deadline,<br/>budget?"} -->|không| X
    B -->|có| W[Chờ rand] --> R[Gọi lại]
```

**Retry budget:** tổng retry không quá khoảng 10% số request gốc. Mỗi request nạp 0,1 token, mỗi retry tiêu 1. Lỗi lẻ tẻ thì retry thoải mái; lỗi hàng loạt thì tự tắt.

## 3. Khi nào dùng
503, 429 (theo `Retry-After`), connection refused, deadlock/serialization failure của DB, và timeout *nếu* thao tác idempotent.

## 4. Khi nào KHÔNG dùng
- 4xx do dữ liệu sai.
- `POST` không có idempotency key khi gặp read timeout.
- Khi tầng trên hoặc dưới đã retry: 3 tầng × 3 lần gọi = 27 lần tải.

## 5. Triển khai tham khảo
```java
long cap = Math.min(MAX_DELAY_MS, BASE_DELAY_MS << attempt);
Thread.sleep(ThreadLocalRandom.current().nextLong(cap + 1));   // full jitter
```
Resilience4j: `maxAttempts` là **tổng** số lần gọi, tính cả lần đầu. Kafka: dùng `ExponentialBackOff` của Spring Kafka rồi [DLQ](./dead-letter-queue.md).

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| che lỗi thoáng qua | tăng độ trễ đuôi |
| tỉ lệ thành công cao hơn | thêm tải đúng lúc yếu nhất |

## 7. Ví dụ thực tế
AWS SDK có sẵn chế độ retry với backoff, jitter và token bucket ([Retry behavior](https://docs.aws.amazon.com/sdkref/latest/guide/feature-retry-behavior.html)).

## 8. Kết hợp với pattern khác
[Timeout](./timeout.md) · [Circuit Breaker](./circuit-breaker.md) · [Idempotent Consumer](./idempotent-consumer.md).

## 9. Checklist áp dụng
- [ ] Chỉ một tầng trong chuỗi gọi được retry
- [ ] Danh sách lỗi được retry là danh sách *cho phép*, không phải danh sách cấm
- [ ] Tổng thời gian mọi lần thử < deadline của người gọi
- [ ] Đo tỉ lệ thành công của lần thử thứ hai

## 10. Tham khảo
Bài sâu: [ARCH-08](../backend-architecture/08-timeout-retry-backoff/README.md) · [AWS — Exponential Backoff And Jitter](https://aws.amazon.com/blogs/architecture/exponential-backoff-and-jitter/)
