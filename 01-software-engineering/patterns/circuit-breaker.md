---
id: PAT-01
title: "Circuit Breaker"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-09]
related_existing: []
last_updated: 2026-12-24
---

# PAT-01 · Circuit Breaker

> **Định nghĩa 1 câu:** Theo dõi kết quả các lời gọi tới một dependency; khi tỉ lệ lỗi hoặc chậm vượt ngưỡng thì ngừng gọi và trả lời ngay, rồi định kỳ thử lại.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md) |

**Phạm vi bắt buộc**
- trạng thái
- ngưỡng
- half-open
- fallback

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
Đối tác chết 30 phút, mỗi lời gọi chờ hết timeout 2 giây. 50 req/s nghĩa là luôn có 100 thread đứng chờ một kết quả ai cũng biết trước, và đối tác vừa ngoi lên đã bị 50 req/s dìm xuống.

## 2. Cách hoạt động
```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN: đủ mẫu và lỗi/chậm ≥ ngưỡng
    OPEN --> HALF_OPEN: hết thời gian chờ
    HALF_OPEN --> CLOSED: lời gọi thử đạt
    HALF_OPEN --> OPEN: lời gọi thử hỏng
```
- **CLOSED:** cho qua, ghi kết quả vào cửa sổ trượt.
- **OPEN:** từ chối ngay, không chạm mạng.
- **HALF_OPEN:** cho qua vài lời gọi để thăm dò.

## 3. Khi nào dùng
Dependency từ xa, lưu lượng đủ để có mẫu (hàng chục lời gọi mỗi cửa sổ), và có câu trả lời thay thế hoặc chấp nhận lỗi nhanh.

## 4. Khi nào KHÔNG dùng
- DB chính của app: mở breaker cũng không có gì để trả.
- Lưu lượng vài lời gọi mỗi phút: không bao giờ đủ mẫu.
- Dùng *thay* timeout: lời gọi treo thì không có kết quả để đếm.

## 5. Triển khai tham khảo
```yaml
resilience4j.circuitbreaker.instances.partner:
  slidingWindowType: TIME_BASED
  slidingWindowSize: 10
  minimumNumberOfCalls: 20            # ít hơn thì chưa kết luận, chống mở nhầm
  failureRateThreshold: 50
  slowCallDurationThreshold: 300ms    # bắt trường hợp "chậm nhưng vẫn thành công"
  slowCallRateThreshold: 60
  waitDurationInOpenState: 20s        # đủ để dependency khởi động lại
  permittedNumberOfCallsInHalfOpenState: 10
```
Không tính 4xx là lỗi. Cho retry bỏ qua `CallNotPermittedException`.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| trả lời nhanh khi hỏng | có thể mở nhầm |
| dependency có thời gian hồi | thêm trạng thái phải theo dõi |
| người dùng thấy thông báo rõ | mỗi instance có một góc nhìn riêng |

## 7. Ví dụ thực tế
Netflix phổ biến pattern này qua [Hystrix](https://github.com/Netflix/Hystrix/wiki) (nay đã ngừng phát triển, khuyên dùng Resilience4j).

## 8. Kết hợp với pattern khác
[Timeout](./timeout.md) (bắt buộc đi kèm) · [Bulkhead](./bulkhead.md) (chặn lan trước khi breaker kịp có mẫu) · [Retry](./retry-exponential-backoff.md) (nằm ngoài breaker) · [Fallback](./fallback-graceful-degradation.md).

## 9. Checklist áp dụng
- [ ] Lời gọi đã có timeout tổng
- [ ] Một breaker cho mỗi dependency, tách theo loại thao tác
- [ ] Có ngưỡng lời gọi chậm
- [ ] Fallback được nghiệp vụ đồng ý
- [ ] Đếm số lần chuyển trạng thái; alert khi mở quá lâu

## 10. Tham khảo
Bài sâu: [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md) · [Fowler — CircuitBreaker](https://martinfowler.com/bliki/CircuitBreaker.html) · *Release It!* (2nd ed.)
