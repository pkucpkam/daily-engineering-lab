# Patterns

This directory contains reusable architectural and operational patterns worth understanding deeply.

## How to Use

Each file in this directory captures one pattern:

- **What it is** — A clear, one-sentence definition
- **When to use it** — The specific problem it solves
- **When NOT to use it** — The traps and misapplications
- **How it works** — The mechanics, with diagrams where helpful
- **Real-world examples** — Where you've seen it in production systems
- **Trade-offs** — What you give up by using it

## Pattern Categories

### Reliability Patterns
- Circuit Breaker
- Retry with Exponential Backoff
- Bulkhead
- Timeout
- Fallback / Graceful Degradation

### Scalability Patterns
- Read Replicas
- CQRS (Command Query Responsibility Segregation)
- Event Sourcing
- Sharding / Partitioning
- Fan-out on Write vs Fan-out on Read

### Data Patterns
- Cache-Aside (Lazy Loading)
- Write-Through Cache
- Write-Behind (Write-Back) Cache
- Saga Pattern (Distributed Transactions)
- Outbox Pattern

### Messaging Patterns
- Competing Consumers
- Dead Letter Queue
- Idempotent Consumer
- Message Deduplication

## Naming Convention

Files should be named in lowercase with hyphens:

```
patterns/
├── circuit-breaker.md
├── cache-aside.md
├── outbox-pattern.md
└── saga-pattern.md
```

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** gọi tên giải pháp trong một câu, và quan trọng hơn, nói được **khi nào không dùng** nó.

### Bản đồ: bắt đầu từ triệu chứng
| Triệu chứng | Pattern | Đi kèm |
| :-- | :-- | :-- |
| Dịch vụ ngoài chậm hoặc chết | [PAT-04](./timeout.md) trước tiên | [PAT-02](./retry-exponential-backoff.md), [PAT-01](./circuit-breaker.md), [PAT-03](./bulkhead.md), [PAT-05](./fallback-graceful-degradation.md) |
| DB quá tải vì đọc | [PAT-11](./cache-aside.md) | [PAT-06](./read-replicas.md), [PAT-12](./write-through-cache.md) |
| Ghi dồn dập | [PAT-13](./write-behind-cache.md) | [PAT-16](./competing-consumers.md) |
| Cần ghi DB **và** báo hệ khác | [PAT-15](./outbox.md) | [PAT-18](./idempotent-consumer.md), [PAT-17](./dead-letter-queue.md) |
| Nghiệp vụ qua nhiều service | [PAT-14](./saga.md) | [PAT-15](./outbox.md) |
| Đọc và ghi cần hình dạng khác nhau | [PAT-07](./cqrs.md) | [PAT-08](./event-sourcing.md) nếu lịch sử là nghiệp vụ |
| Một máy không chứa nổi | [PAT-09](./sharding.md) | |
| Một người gửi, triệu người nhận | [PAT-10](./fan-out-write-vs-read.md) | |
| Khách gọi quá nhiều | [PAT-20](./rate-limiter.md) | |
| Thay hệ cũ mà không dừng | [PAT-19](./strangler-fig.md) | |

### Cách học một card (20 phút)
1. Che phần giải pháp, đọc vấn đề, **tự nghĩ cách** trong 5 phút.
2. So với card: bạn thiếu trường hợp hỏng nào?
3. Viết một câu theo mẫu: "Dùng X khi …, trả giá bằng …, đừng dùng khi …".
4. Tìm nó trong một thư viện bạn đang dùng.

### Thứ tự
Đọc card **cùng tuần** với bài học sâu tương ứng: nhóm Reliability với [ARCH-08](../backend-architecture/08-timeout-retry-backoff/README.md), [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md); nhóm Cache với [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md); nhóm Messaging với [DIST-10](../distributed-systems/10-delivery-semantics/README.md) tới [DIST-12](../distributed-systems/12-saga-pattern/README.md).

### Kiểm tra cả chủ đề
<details><summary>Vì sao retry mà không có circuit breaker có thể làm sự cố nặng hơn?</summary>

Dịch vụ đang quá tải nhận thêm tải từ các lần thử lại. Ba tầng, mỗi tầng thử 3 lần thành 27 lần. Chỉ retry ở một tầng, có backoff, jitter, có ngân sách retry, và breaker để ngừng hẳn.
</details>
<details><summary>Thứ tự lồng timeout, retry, circuit breaker?</summary>

Thường gặp: retry bọc ngoài breaker, breaker bọc ngoài timeout của *từng lần* gọi. Thêm một thời hạn tổng cho cả chuỗi. Thư viện có thứ tự mặc định riêng, hãy kiểm tra trước khi tin.
</details>

**Bẫy khi học:** dùng pattern vì vừa học xong. Không có triệu chứng thì pattern chỉ là chi phí.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Pattern card** · Template: [pattern-template.md](../../docs/templates/pattern-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| PAT-01 | [Circuit Breaker](circuit-breaker.md) | Năm 1 · Q3 | ✍️ |
| PAT-02 | [Retry with Exponential Backoff & Jitter](retry-exponential-backoff.md) | Năm 1 · Q3 | ✍️ |
| PAT-03 | [Bulkhead](bulkhead.md) | Năm 1 · Q3 | ✍️ |
| PAT-04 | [Timeout](timeout.md) | Năm 1 · Q3 | ✍️ |
| PAT-05 | [Fallback & Graceful Degradation](fallback-graceful-degradation.md) | Năm 1 · Q3 | ✍️ |
| PAT-06 | [Read Replicas](read-replicas.md) | Năm 1 · Q3 | ✍️ |
| PAT-07 | [CQRS](cqrs.md) | Năm 1 · Q3 | ✍️ |
| PAT-08 | [Event Sourcing](event-sourcing.md) | Năm 1 · Q3 | ✍️ |
| PAT-09 | [Sharding / Partitioning](sharding.md) | Năm 1 · Q3 | ✍️ |
| PAT-10 | [Fan-out on Write vs on Read](fan-out-write-vs-read.md) | Năm 1 · Q3 | ✍️ |
| PAT-11 | [Cache-Aside](cache-aside.md) | Năm 1 · Q3 | ✍️ |
| PAT-12 | [Write-Through Cache](write-through-cache.md) | Năm 1 · Q3 | ✍️ |
| PAT-13 | [Write-Behind Cache](write-behind-cache.md) | Năm 1 · Q3 | ✍️ |
| PAT-14 | [Saga](saga.md) | Năm 1 · Q3 | ✍️ |
| PAT-15 | [Transactional Outbox](outbox.md) | Năm 1 · Q3 | ✍️ |
| PAT-16 | [Competing Consumers](competing-consumers.md) | Năm 1 · Q3 | ✍️ |
| PAT-17 | [Dead Letter Queue](dead-letter-queue.md) | Năm 1 · Q3 | ✍️ |
| PAT-18 | [Idempotent Consumer & Message Deduplication](idempotent-consumer.md) | Năm 1 · Q3 | ✍️ |
| PAT-19 | [Strangler Fig](strangler-fig.md) | Năm 1 · Q3 | ✍️ |
| PAT-20 | [Rate Limiter](rate-limiter.md) | Năm 1 · Q3 | ✍️ |

**Tài liệu gốc của chủ đề:** microservices.io · Release It! · Enterprise Integration Patterns · AWS Builders' Library

<!-- CURRICULUM:END -->
