---
id: PAT-17
title: "Dead Letter Queue"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-10]
related_existing: []
last_updated: 2026-12-24
---

# PAT-17 · Dead Letter Queue

> **Định nghĩa 1 câu:** Message xử lý thất bại quá số lần cho phép được chuyển sang hàng đợi riêng, để không chặn message khác và không bị mất.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-10](../distributed-systems/10-delivery-semantics/README.md) |

**Phạm vi bắt buộc**
- poison message
- redrive
- alert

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
Một message có JSON hỏng (**poison message**). Consumer Kafka ném lỗi, không commit offset, đọc lại, lỗi lại, mãi mãi. Partition đứng yên, 80.000 message phía sau chờ, lag tăng.

## 2. Cách hoạt động
```mermaid
flowchart LR
    T[[orders]] --> C{Xử lý}
    C -->|thành công| OK[commit]
    C -->|"lỗi tạm thời"| R["thử lại<br/>backoff"] --> C
    C -->|"lỗi vĩnh viễn<br/>hoặc hết lượt"| D[[orders.DLT]]
    D --> H["người xem, sửa"] -->|redrive| T
```
**Phân loại lỗi trước khi thử lại:**

| Loại | Ví dụ | Xử lý |
| :--- | :--- | :--- |
| Vĩnh viễn | JSON sai, thiếu trường bắt buộc | thẳng vào DLQ |
| Tạm thời, riêng message | tranh khóa một dòng | thử lại vài lần |
| Tạm thời, **toàn hệ thống** | DB chết | **dừng consumer**, đừng đẩy cả triệu message vào DLQ |

## 3. Khi nào dùng
Mọi consumer quan trọng.

## 4. Khi nào KHÔNG dùng
Khi thứ tự là bắt buộc: bỏ qua "tạo đơn" rồi xử lý "hủy đơn" là sai. Khi đó phải dừng khóa đó, hoặc đẩy mọi message sau của cùng khóa vào DLQ theo.

DLQ không có người xem là *cách mất dữ liệu chậm rãi*.

## 5. Triển khai tham khảo
```java
@Bean
DefaultErrorHandler errorHandler(KafkaTemplate<Object, Object> template) {
    var backOff = new ExponentialBackOffWithMaxRetries(4);
    backOff.setInitialInterval(500);
    backOff.setMultiplier(2);
    var handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), backOff);
    handler.addNotRetryableExceptions(ValidationException.class);
    return handler;
}
```
- Lỗi deserialize xảy ra *trước* listener: phải bọc bằng `ErrorHandlingDeserializer`, nếu không handler ở trên không bắt được.
- Tổng thời gian thử lại phải nhỏ hơn `max.poll.interval.ms` ([DIST-09](../distributed-systems/09-kafka-consumer-groups/README.md)).
- Message trong DLQ cần kèm: topic/partition/offset gốc, lỗi, thời điểm, số lần thử, phiên bản consumer.

**Redrive** (đưa về lại): chỉ sau khi sửa nguyên nhân; giới hạn tốc độ; consumer phải lũy đẳng, vì có message đã được xử lý một nửa.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| luồng chính không tắc | mất thứ tự cho message bị tách ra |
| giữ bằng chứng để điều tra | thêm quy trình con người |

## 7. Ví dụ thực tế
Amazon SQS có sẵn DLQ và redrive: [Using dead-letter queues](https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/sqs-dead-letter-queues.html).

## 8. Kết hợp với pattern khác
[Retry](./retry-exponential-backoff.md) đứng trước, [Idempotent Consumer](./idempotent-consumer.md) làm cho redrive an toàn.

## 9. Checklist áp dụng
- [ ] Alert khi DLQ có message **đầu tiên**, không chờ tới 1.000
- [ ] Có chủ sở hữu và thời hạn xử lý
- [ ] Có công cụ redrive, đã thử
- [ ] Thời gian giữ của DLQ dài hơn topic gốc
- [ ] Không để dữ liệu nhạy cảm lộ qua DLQ

## 10. Tham khảo
[DIST-10](../distributed-systems/10-delivery-semantics/README.md) · [Spring Kafka — Handling Exceptions](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html)
