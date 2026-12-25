---
id: PAT-09
title: "Sharding / Partitioning"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-05]
related_existing: []
last_updated: 2026-12-24
---

# PAT-09 · Sharding / Partitioning

> **Định nghĩa 1 câu:** Chia dữ liệu của một bảng logic ra nhiều máy theo một khóa, để dung lượng và sức ghi vượt giới hạn một máy.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-05](../distributed-systems/05-partitioning-consistent-hashing/README.md) |

**Phạm vi bắt buộc**
- shard key
- resharding
- cross-shard query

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
Primary nghẽn vì *ghi*: 40.000 ghi/s, 12 TB, vacuum chạy không kịp. Replica không giúp được vì mỗi replica phải ghi lại tất cả.

*Partitioning* (chia bảng trong **cùng** một máy) giúp quản lý dữ liệu lớn và xóa dữ liệu cũ. *Sharding* chia ra **nhiều** máy. Hãy thử partitioning trước.

## 2. Cách hoạt động
```mermaid
flowchart LR
    A[App / router] -->|"hash(customer_id)"| S1[(Shard 1)]
    A --> S2[(Shard 2)]
    A --> S3[(Shard 3)]
```
**Chọn shard key** là quyết định khó sửa nhất. Ba tiêu chí: phân tán đều; có mặt trong hầu hết truy vấn; dữ liệu cần chung transaction nằm cùng shard.

| Khóa | Được | Hỏng ở đâu |
| :--- | :--- | :--- |
| `customer_id` | mọi thứ của một khách ở một chỗ | khách khổng lồ |
| `created_at` | xóa dữ liệu cũ dễ | mọi ghi dồn vào shard mới nhất |
| `order_id` (hash) | rải đều | "đơn của khách X" phải hỏi mọi shard |

## 3. Khi nào dùng
Đã tối ưu query, đã cache, đã replica, đã partition, đã nâng máy, mà *ghi* hoặc *dung lượng* vẫn là nút cổ chai.

## 4. Khi nào KHÔNG dùng
Khi còn bất kỳ cách nào ở trên. Sharding lấy đi `JOIN`, unique toàn cục, transaction đơn giản, và thêm việc vận hành mãi mãi.

## 5. Triển khai tham khảo
- **Nhiều shard logic, ít máy:** tạo 1.024 shard logic ngay từ đầu, bảng ánh xạ shard → máy. Resharding thành "chuyển shard 37 sang máy mới" thay vì băm lại tất cả.
- **Không** dùng `hash % số_máy`: từ 4 lên 5 máy phải chuyển 80% dữ liệu.
- **Truy vấn chéo shard:** hỏi song song rồi gộp (đuôi độ trễ bằng shard chậm nhất), hoặc giữ view riêng theo chiều kia.
- **ID:** UUIDv7 hoặc Snowflake thay cho sequence.
- Công cụ: Citus (PostgreSQL), Vitess (MySQL), hoặc DB phân tán sẵn.

**Resharding không downtime:** ghi cả hai nơi → chép dữ liệu cũ → so khớp → chuyển đọc → bỏ ghi cũ.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| ghi và dung lượng tăng theo số máy | transaction và join chéo shard |
| một shard chết chỉ ảnh hưởng một phần khách | nâng cấp, sao lưu, migration nhân lên N |

## 7. Ví dụ thực tế
Notion kể lại quá trình chia PostgreSQL thành shard logic trên nhiều máy: [Herding elephants](https://www.notion.com/blog/sharding-postgres-at-notion).

## 8. Kết hợp với pattern khác
[Read Replicas](./read-replicas.md) cho từng shard · [CQRS](./cqrs.md) cho truy vấn chéo · [Saga](./saga.md) khi nghiệp vụ trải qua nhiều shard.

## 9. Checklist áp dụng
- [ ] Đã viết ra lý do các cách rẻ hơn không đủ
- [ ] ≥ 90% truy vấn có shard key
- [ ] Đã xem phân phối thật của khóa, gồm khách lớn nhất
- [ ] Có quy trình chuyển shard, đã diễn tập

## 10. Tham khảo
Bài sâu: [DIST-05](../distributed-systems/05-partitioning-consistent-hashing/README.md) · DDIA, chương Partitioning
