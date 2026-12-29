# Backend Architecture (Spring Boot & API)

Spring Boot internals, API design, caching, resilience và các kiểu kiến trúc backend.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** xây một service Spring Boot mà bạn giải thích được mọi điều "tự động" trong đó, và service đó đứng vững khi những thứ xung quanh hỏng.

### Bản đồ
```mermaid
flowchart TB
    subgraph A["Bên trong framework"]
        A1["Auto-config"] --> A2["Bean, proxy"] --> A3["@Transactional"] --> A4["JPA/Hibernate"]
    end
    subgraph B["Biên ngoài"]
        B1["REST API"] --> B2["Error, version"]
    end
    subgraph C["Sống sót"]
        C1["Cache"] --> C2["Timeout, retry"] --> C3["Circuit breaker, bulkhead"]
    end
    subgraph D["Chia hệ thống"]
        D1["DDD"] --> D2["Hexagonal"] --> D3["Modular monolith"]
    end
    A --> B --> C --> D
```
"Phép thuật" của Spring chỉ là **proxy**. Hiểu proxy thì hiểu luôn `@Transactional`, `@Async`, `@Cacheable`, `@PreAuthorize`, và lý do cả bốn cùng hỏng khi gọi `this.x()`.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Proxy | object đứng trước bean thật, chặn lời gọi từ ngoài | gọi nội bộ không qua nó |
| Persistence context | bản đồ object của transaction, tự ghi thay đổi | `save()` không phải lúc SQL chạy |
| Idempotency key | mã giúp gửi lại request mà không làm hai lần | chỉ có ích khi lưu cùng transaction |
| Cache-aside | app tự đọc cache, trượt thì đọc DB rồi ghi lại | invalidation mới là phần khó |
| Jitter | trộn ngẫu nhiên vào thời gian chờ | thiếu nó, retry tạo sóng tải |

### Thứ tự học
1. **Framework:** [ARCH-02](./02-bean-lifecycle-proxies/README.md) → [ARCH-03](./03-transactional-pitfalls/README.md) → [ARCH-12](./12-jpa-hibernate-internals/README.md), lướt [ARCH-01](./01-spring-boot-autoconfiguration/README.md), làm [INC-09](../../03-production-troubleshooting/incident-labs/09-transactional-self-invocation/README.md).
2. **API và sống sót:** [ARCH-04](./04-rest-api-design/README.md) → [ARCH-05](./05-error-model-versioning/README.md) → [ARCH-06](./06-redis-caching-strategies/README.md) → [ARCH-07](./07-cache-stampede-hot-key/README.md) → [ARCH-08](./08-timeout-retry-backoff/README.md) → [ARCH-09](./09-circuit-breaker-bulkhead/README.md), làm [INC-10](../../03-production-troubleshooting/incident-labs/10-cache-stampede/README.md), [INC-11](../../03-production-troubleshooting/incident-labs/11-retry-storm/README.md).
   Rồi phần chạy nền: [ARCH-14](./14-batch-reconciliation/README.md) → [INC-20](../../03-production-troubleshooting/incident-labs/20-batch-skips-half/README.md).
3. **Kiến trúc:** [ARCH-11](./11-modular-monolith-vs-microservices/README.md) → [ARCH-13](./13-ddd-tactical-essentials/README.md) → [ARCH-10](./10-layered-hexagonal-clean/README.md). Chia đúng trước, xếp lớp sau.
4. **Theo bài toán (khi cần):** [ARCH-15](./15-external-integration/README.md) khi nối với đối tác, [ARCH-16](./16-multi-tenancy/README.md) khi nhiều khách dùng chung hệ. Làm [INC-23](../../03-production-troubleshooting/incident-labs/23-migration-freezes-table/README.md), [INC-24](../../03-production-troubleshooting/incident-labs/24-revenue-wrong-day/README.md).

### Tự thí nghiệm
- In `bean.getClass()` của một service có `@Transactional` và một service không có.
- Dùng Toxiproxy thêm 3 giây trễ cho DB. Service của bạn trả lỗi sau bao lâu? Ai quyết định con số đó?

### Kiểm tra cả chủ đề
<details><summary>Một API phụ trợ chậm làm cả service ngừng trả lời. Chuỗi nguyên nhân?</summary>

Không có timeout → thread đứng chờ → hết thread pool → cả endpoint không liên quan cũng chờ. Chặn bằng: timeout ngắn, bulkhead để API đó chỉ chiếm được một phần thread, circuit breaker để ngừng gọi, và fallback.
</details>
<details><summary>Dữ liệu trong cache sai so với DB. Kể ba đường dẫn tới đó.</summary>

(1) Ghi DB rồi chết trước khi xóa cache. (2) Người đọc lấy giá trị cũ, người ghi xóa cache, rồi người đọc ghi giá trị cũ vào. (3) Có đường ghi khác (job, SQL tay) không biết tới cache. TTL là lưới an toàn cho cả ba.
</details>

**Bẫy khi học:** xem Hexagonal và Clean là đích đến. Chúng chỉ là cách giữ luật nghiệp vụ khỏi dính vào framework; ứng dụng ít luật thì không cần.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| ARCH-01 | [Spring Boot auto-configuration](01-spring-boot-autoconfiguration/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-02 | [Bean lifecycle & proxies (JDK vs CGLIB)](02-bean-lifecycle-proxies/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-03 | [@Transactional: proxy & cạm bẫy](03-transactional-pitfalls/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-04 | [REST API design](04-rest-api-design/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-05 | [Error model, validation & versioning](05-error-model-versioning/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-06 | [Redis & caching strategies](06-redis-caching-strategies/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-07 | [Cache stampede, hot key, penetration, avalanche](07-cache-stampede-hot-key/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-08 | [Timeout, Retry, Backoff & Jitter](08-timeout-retry-backoff/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-09 | [Circuit Breaker, Bulkhead, Rate limiter (Resilience4j)](09-circuit-breaker-bulkhead/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-10 | [Layered, Hexagonal, Clean Architecture](10-layered-hexagonal-clean/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-11 | [Modular monolith vs Microservices](11-modular-monolith-vs-microservices/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-12 | [JPA/Hibernate internals: persistence context, flush, fetch, batch](12-jpa-hibernate-internals/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-13 | [DDD vừa đủ: bounded context, aggregate, ranh giới transaction](13-ddd-tactical-essentials/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-14 | [Xử lý theo lô và đối soát: chunk, chạy lại an toàn, Spring Batch](14-batch-reconciliation/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-15 | [Tích hợp hệ thống ngoài: webhook, API đối tác, trao đổi file](15-external-integration/README.md) | Năm 1 · Q3 | ✍️ |
| ARCH-16 | [Multi-tenancy: một hệ thống, nhiều khách hàng](16-multi-tenancy/README.md) | Năm 1 · Q3 | ✍️ |

**Tài liệu gốc của chủ đề:** Spring Framework Reference · Release It! · Microsoft REST API Guidelines · Resilience4j docs

<!-- CURRICULUM:END -->
