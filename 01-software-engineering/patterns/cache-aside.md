---
id: PAT-11
title: "Cache-Aside"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-06]
related_existing: [01-software-engineering/system-design/caching-layered-strategy.md]
last_updated: 2026-12-24
---

# PAT-11 · Cache-Aside

> **Định nghĩa 1 câu:** Ứng dụng tự đọc cache trước, miss thì đọc DB rồi ghi vào cache; khi dữ liệu đổi thì cập nhật DB và xóa cache.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md) |
| **Đã có trong repo** | [caching-layered-strategy.md](../system-design/caching-layered-strategy.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- luồng đọc/ghi
- invalidation
- race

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
API đọc 8.000 req/s, mỗi lần đọc tốn 3 ms DB, DB chỉ chịu 3.000 đọc/s. Phần lớn request hỏi cùng một nhóm nhỏ dữ liệu.

## 2. Cách hoạt động
```mermaid
sequenceDiagram
    participant A as App
    participant C as Cache
    participant D as DB
    A->>C: GET
    alt miss
        A->>D: SELECT
        A->>C: SET … PX ttl
    end
    Note over A,D: khi ghi
    A->>D: UPDATE, COMMIT
    A->>C: DEL
```
**Race còn lại:** key đang trống → reader đọc DB bản cũ → writer commit và xóa → reader ghi bản cũ vào cache. Sai tới hết TTL. Thu hẹp bằng TTL ngắn; đóng bằng so version hoặc lease.

## 3. Khi nào dùng
Đọc nhiều ghi ít, chịu được dữ liệu cũ trong một khoảng xác định. Là lựa chọn mặc định.

## 4. Khi nào KHÔNG dùng
- Query chậm vì thiếu index: sửa index trước.
- Dữ liệu để ra quyết định: số dư khi trừ tiền, tồn kho khi đặt.
- Tỉ lệ ghi cao: lab ARCH-06 cho thấy ở 20% ghi, hit-rate còn 74% và lợi ích gần như biến mất.

## 5. Triển khai tham khảo
```java
Optional<Product> find(long id) {
    Optional<Product> hit = cache.get(id);            // lỗi Redis = miss, không ném ra ngoài
    if (hit.isPresent()) return hit;
    Optional<Product> loaded = repository.find(id);
    loaded.ifPresent(p -> cache.put(p, TTL));         // luôn có TTL
    return loaded;
}
@TransactionalEventListener(phase = AFTER_COMMIT)     // xóa SAU commit
void evict(PriceChanged e) { cache.evict(e.productId()); }
```

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| đơn giản, cache chết vẫn chạy | lần đọc đầu luôn chậm |
| chỉ cache thứ được đọc | app phải tự lo nhất quán |

## 7. Ví dụ thực tế
Facebook dùng memcache theo kiểu này (họ gọi là *look-aside*) và mô tả cách xử lý race bằng lease: [Scaling Memcache at Facebook](https://www.usenix.org/conference/nsdi13/technical-sessions/presentation/nishtala).

## 8. Kết hợp với pattern khác
So với [Write-Through](./write-through-cache.md) (ghi luôn cache) và [Write-Behind](./write-behind-cache.md) (ghi DB sau). Thêm single-flight để chống [stampede](../backend-architecture/07-cache-stampede-hot-key/README.md).

## 9. Checklist áp dụng
- [ ] Mọi key có TTL, có jitter
- [ ] Xóa sau commit
- [ ] Đã liệt kê *mọi* nơi ghi dữ liệu này, gồm script SQL
- [ ] Timeout Redis ngắn; đo hit/miss/error

## 10. Tham khảo
Bài sâu, có số đo race: [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md) · [Microsoft — Cache-Aside](https://learn.microsoft.com/en-us/azure/architecture/patterns/cache-aside)
