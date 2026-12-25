---
id: PAT-13
title: "Write-Behind Cache"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-06]
related_existing: []
last_updated: 2026-12-24
---

# PAT-13 · Write-Behind Cache

> **Định nghĩa 1 câu:** Ghi vào cache rồi trả lời ngay; một tiến trình nền gom nhiều thay đổi và đẩy xuống DB sau.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md) |

**Phạm vi bắt buộc**
- ghi bất đồng bộ
- rủi ro mất dữ liệu
- batching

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
Đếm lượt xem video: 20.000 lượt/s, phần lớn dồn vào vài trăm video. `UPDATE … SET views = views + 1` cho từng lượt nghĩa là 20.000 transaction/s tranh nhau vài trăm dòng.

## 2. Cách hoạt động
```mermaid
sequenceDiagram
    participant A as App
    participant R as Redis
    participant F as Flusher
    participant D as DB
    A->>R: HINCRBY views:pending 42 1
    R-->>A: ok (trả lời ngay)
    loop mỗi vài giây
        F->>R: RENAME views:pending views:flushing
        F->>D: UPDATE theo lô (1 transaction)
        F->>R: DEL views:flushing
    end
```
Hai nguồn lợi: **gộp** (1.000 lượt xem trên một video thành một lần cộng 1.000) và **theo lô** (nhiều dòng trong một transaction).

`RENAME` là nguyên tử: lượt xem đến trong lúc đẩy rơi vào hash mới.

## 3. Khi nào dùng
Bộ đếm, "online lần cuối", vị trí thiết bị, số liệu thống kê: ghi dày, mất vài giây cuối chấp nhận được.

## 4. Khi nào KHÔNG dùng
Tiền, đơn hàng, tồn kho, bất cứ gì đã hứa với người dùng là "đã lưu". Cần bền *và* gom lô thì dùng Kafka làm vùng đệm thay cho Redis.

## 5. Triển khai tham khảo
Ba thời điểm chết và hậu quả:

| Chết khi nào | Hậu quả | Xử lý |
| :--- | :--- | :--- |
| Redis mất trước khi flush | mất dữ liệu | AOF giảm rủi ro; vẫn phải chấp nhận |
| Flusher chết trước khi DB commit | lô còn đó, lần sau đẩy tiếp | — |
| Flusher chết **sau** commit, trước `DEL` | cộng hai lần | gắn batch id, ghi batch id cùng transaction |

- Redis này phải tách khỏi Redis làm cache: `allkeys-lru` sẽ đuổi mất dữ liệu chưa flush.
- Chỉ một flusher chạy mỗi lúc, hoặc chia khóa theo flusher.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| ghi nhanh, tải DB giảm mạnh | có thể mất dữ liệu |
| chịu được DB chậm ngắn hạn | DB luôn trễ so với cache |

## 7. Ví dụ thực tế
Chính PostgreSQL làm vậy ở tầng dưới: sửa trang trong shared buffers, ghi xuống đĩa sau. Khác biệt là có WAL bảo đảm không mất ([DB-02](../database/02-wal-durability/README.md)). Thiếu "WAL" là lý do write-behind trên Redis có thể mất dữ liệu.

## 8. Kết hợp với pattern khác
[Idempotent Consumer](./idempotent-consumer.md) cho batch id. So với [Write-Through](./write-through-cache.md): cùng ghi cache trước mắt người dùng, khác ở thời điểm ghi DB.

## 9. Checklist áp dụng
- [ ] Nghiệp vụ đã đồng ý mức mất dữ liệu tối đa, tính bằng giây
- [ ] Đẩy lại một lô không cộng đôi
- [ ] Đo kích thước vùng chờ và tuổi của lô cũ nhất
- [ ] Tắt app thì flush trước khi thoát

## 10. Tham khảo
Bài sâu, có code và test cho cả ba thời điểm chết: [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md)
