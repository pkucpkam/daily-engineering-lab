---
id: PAT-03
title: "Bulkhead"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-09]
related_existing: []
last_updated: 2026-12-24
---

# PAT-03 · Bulkhead

> **Định nghĩa 1 câu:** Chia tài nguyên thành các ngăn riêng cho từng dependency hoặc loại việc, để một ngăn cạn không kéo theo ngăn khác.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md) |

**Phạm vi bắt buộc**
- thread-pool vs semaphore
- cô lập tài nguyên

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
App có 200 thread dùng chung. Service gợi ý (không bắt buộc) chậm lên 5 giây ở 1.000 req/s: cạn thread sau 0,2 giây, khách không thanh toán được.

## 2. Cách hoạt động
```mermaid
flowchart LR
    R[Request] --> A["Ngăn thanh toán<br/>60 chỗ"]
    R --> B["Ngăn gợi ý<br/>40 chỗ"]
    R --> C["Ngăn báo cáo<br/>10 chỗ"]
    B -->|đầy| F[Từ chối ngay → fallback]
```
Cỡ ngăn theo Little's Law: `QPS × p99 + biên`. Ví dụ 300 req/s × 100 ms = 30, thêm biên → 40.

| | Semaphore | Thread pool riêng |
| :--- | :--- | :--- |
| Người gọi bỏ đi khi quá giờ | không, cần timeout ở client | có |
| Chi phí | gần 0 | thêm thread, chuyển ngữ cảnh |
| ThreadLocal (transaction, MDC) | giữ nguyên | mất |
| Với virtual thread | vẫn cần, để bảo vệ dependency | không còn ý nghĩa |

## 3. Khi nào dùng
Mặc định cho mọi dependency không bắt buộc. Tách việc nặng (báo cáo, xuất file) khỏi việc cần nhanh. Tách khách hàng lớn khỏi khách nhỏ (noisy neighbor).

## 4. Khi nào KHÔNG dùng
- Khi chỉ có một loại việc và một dependency bắt buộc.
- Chia quá nhỏ: 20 ngăn × 10 chỗ thì ngăn này đói trong khi ngăn kia rảnh.
- Tổng các ngăn lớn hơn tài nguyên thật: vách ngăn chỉ là hình vẽ.

## 5. Triển khai tham khảo
```java
if (!semaphore.tryAcquire()) return fallback();   // lấy TRƯỚC try
try { return client.call(); } finally { semaphore.release(); }
```
Các dạng khác của cùng ý tưởng: hai DataSource (giao dịch và báo cáo), hai nhóm Kafka consumer, node pool riêng trong Kubernetes.

Resilience4j: đặt `maxWaitDuration: 0`. Cho xếp hàng là lại giữ thread.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| có tác dụng ngay, không cần phát hiện | tài nguyên rảnh ở ngăn này không giúp ngăn kia |
| biết trước mức thiệt hại tối đa | phải tính và chỉnh cỡ theo tải |

## 7. Ví dụ thực tế
AWS mô tả cách chia hệ thống thành các *cell* độc lập trong [Reducing the Scope of Impact with Cell-Based Architecture](https://docs.aws.amazon.com/wellarchitected/latest/reducing-scope-of-impact-with-cell-based-architecture/reducing-scope-of-impact-with-cell-based-architecture.html).

## 8. Kết hợp với pattern khác
[Timeout](./timeout.md) giới hạn *bao lâu*, bulkhead giới hạn *bao nhiêu*, [Circuit Breaker](./circuit-breaker.md) quyết định *có gọi hay không*. [Rate Limiter](./rate-limiter.md) đếm theo thời gian, bulkhead đếm số đang chạy.

## 9. Checklist áp dụng
- [ ] Cỡ ngăn tính từ QPS và p99, không đoán
- [ ] Tổng các ngăn nhỏ hơn tài nguyên chung
- [ ] Đầy thì từ chối ngay
- [ ] Metric số chỗ đang dùng và số lần từ chối

## 10. Tham khảo
Bài sâu: [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md) · *Release It!* (2nd ed.), Bulkheads
