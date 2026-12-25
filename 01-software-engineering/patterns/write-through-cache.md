---
id: PAT-12
title: "Write-Through Cache"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-06]
related_existing: []
last_updated: 2026-12-24
---

# PAT-12 · Write-Through Cache

> **Định nghĩa 1 câu:** Mỗi lần ghi cập nhật cả DB và cache trước khi trả lời, để lần đọc sau thấy ngay bản mới từ cache.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md) |

**Phạm vi bắt buộc**
- ghi đồng bộ
- nhất quán
- độ trễ ghi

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
Với cache-aside, mỗi lần ghi xóa key, lần đọc kế tiếp phải chờ DB. Key vừa nóng vừa hay đổi (tỉ số trận đấu, cấu hình) sẽ miss liên tục, đôi khi thành stampede.

## 2. Cách hoạt động
```mermaid
sequenceDiagram
    participant A as App
    participant C as Lớp cache
    participant D as DB
    A->>C: write(key, value)
    C->>D: UPDATE, COMMIT
    C->>C: SET bản mới
    C-->>A: xong
```
"Đồng bộ" không có nghĩa là "nguyên tử". Hai kho không chung transaction, nên có hai khe:
- DB xong, chết trước khi ghi cache → cache cũ tới hết TTL.
- Hai writer ghi DB theo thứ tự 1, 2 nhưng ghi cache theo thứ tự 2, 1 → cache giữ bản 1.

Khe thứ hai đóng bằng **version**: chỉ ghi khi bản mới hơn bản đang có.

## 3. Khi nào dùng
Đọc ngay sau ghi; key nóng thường xuyên thay đổi; tập dữ liệu nhỏ, gần như tất cả đều được đọc.

## 4. Khi nào KHÔNG dùng
- Ghi nhiều, ít đọc lại: lấp đầy cache bằng thứ không ai cần.
- Value ghép từ nhiều bảng: mỗi writer phải biết dựng lại toàn bộ; xóa đơn giản hơn.

## 5. Triển khai tham khảo
```lua
-- KEYS[1]=key  ARGV: json, version, ttlMillis
local cur = redis.call('GET', KEYS[1])
if cur and cjson.decode(cur).version >= tonumber(ARGV[2]) then return 0 end
redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[3])
return 1
```
`version` tăng ngay trong câu `UPDATE … SET version = version + 1`, nên thứ tự do row lock của DB quyết định. Vẫn giữ TTL.

`@CachePut` của Spring là write-through nhưng **không** so version.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| đọc sau ghi thường hit | ghi chậm thêm một vòng Redis |
| tránh stampede do xóa key | cache cả dữ liệu không ai đọc |

## 7. Ví dụ thực tế
Amazon DynamoDB Accelerator là cache write-through đặt trước DynamoDB: [DAX — How it works](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DAX.concepts.html).

## 8. Kết hợp với pattern khác
Thường ghép với đọc kiểu [Cache-Aside](./cache-aside.md) cho key chưa có. Muốn giảm tải ghi DB thì xem [Write-Behind](./write-behind-cache.md).

## 9. Checklist áp dụng
- [ ] Ghi DB trước, cache sau, có so version
- [ ] Ghi cache lỗi không làm hỏng lần ghi DB đã commit
- [ ] Vẫn có TTL

## 10. Tham khảo
Bài sâu: [ARCH-06 §3.3, §3.5](../backend-architecture/06-redis-caching-strategies/README.md)
