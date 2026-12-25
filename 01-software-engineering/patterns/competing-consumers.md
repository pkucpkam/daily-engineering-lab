---
id: PAT-16
title: "Competing Consumers"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-09]
related_existing: []
last_updated: 2026-12-24
---

# PAT-16 · Competing Consumers

> **Định nghĩa 1 câu:** Nhiều consumer cùng lấy việc từ một hàng đợi, mỗi message do một consumer xử lý, nhờ đó tăng sức xử lý bằng cách thêm consumer.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-09](../distributed-systems/09-kafka-consumer-groups/README.md) |

**Phạm vi bắt buộc**
- scale consumer
- ordering
- partition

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
Mỗi giây có 500 ảnh cần thu nhỏ, mỗi ảnh mất 200 ms. Một worker làm được 5 ảnh/s. Cần `500 × 0,2 = 100` worker chạy song song, và phải tự co giãn theo tải.

## 2. Cách hoạt động
```mermaid
flowchart LR
    P[Producer] --> Q[[Hàng đợi]]
    Q --> C1[Consumer 1]
    Q --> C2[Consumer 2]
    Q --> C3[Consumer 3]
```
| | Queue (RabbitMQ, SQS) | Log chia partition (Kafka) |
| :--- | :--- | :--- |
| Đơn vị chia việc | từng message | từng partition |
| Song song tối đa | tùy số consumer | **số partition** |
| Thứ tự | mất khi có > 1 consumer | giữ trong từng partition |
| Một message chậm | chỉ giữ một consumer | chặn cả partition đó |

**Song song và thứ tự kéo ngược nhau.** Lối ra: chỉ giữ thứ tự *trong một khóa* (cùng đơn hàng), không giữ toàn cục. Kafka làm vậy bằng key → partition; SQS FIFO bằng message group.

## 3. Khi nào dùng
Việc độc lập với nhau, xử lý lâu hơn mức người dùng chịu chờ, tải lên xuống thất thường.

## 4. Khi nào KHÔNG dùng
- Cần kết quả ngay trong request.
- Nút cổ chai là thứ phía sau: 100 consumer cùng ghi một DB đang nghẽn chỉ làm nó chết nhanh hơn.

## 5. Triển khai tham khảo
PostgreSQL làm hàng đợi, đủ tốt cho vài trăm việc mỗi giây:
```sql
WITH picked AS (
  SELECT id FROM job WHERE status = 'READY' ORDER BY id LIMIT 10 FOR UPDATE SKIP LOCKED)
UPDATE job SET status = 'RUNNING', started_at = now()
FROM picked WHERE job.id = picked.id RETURNING job.*;
```
`SKIP LOCKED` bảo đảm hai worker không bao giờ lấy cùng một dòng, và không ai phải chờ ai.

- **Visibility timeout / lease:** worker chết thì việc phải quay lại. Đặt lớn hơn thời gian xử lý p99,9.
- **Prefetch** (RabbitMQ): để thấp, 1–10 với việc nặng, nếu không một consumer ôm hết.
- **Số consumer** = `tốc độ đến × thời gian xử lý`, thêm biên để rút hết phần tồn đọng.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| co giãn theo chiều ngang, hấp thụ đỉnh tải | không còn thứ tự toàn cục |
| consumer chết không mất việc | message có thể xử lý hai lần |

## 7. Ví dụ thực tế
[Microsoft — Competing Consumers pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/competing-consumers).

## 8. Kết hợp với pattern khác
[Idempotent Consumer](./idempotent-consumer.md) (bắt buộc) · [Dead Letter Queue](./dead-letter-queue.md) (message hỏng) · [Bulkhead](./bulkhead.md) (hàng đợi riêng cho việc nặng).

## 9. Checklist áp dụng
- [ ] Đã xác định khóa thứ tự, hoặc xác nhận không cần
- [ ] Đo lag *và* tuổi message cũ nhất
- [ ] Giới hạn trên của số consumer theo sức chịu của DB phía sau
- [ ] Tắt êm: ngừng lấy việc mới, làm nốt việc đang dở

## 10. Tham khảo
[DIST-09](../distributed-systems/09-kafka-consumer-groups/README.md) · [PERF-03](../performance/03-littles-law-queueing/README.md)
