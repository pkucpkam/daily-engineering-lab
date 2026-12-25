---
id: PAT-06
title: "Read Replicas"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [DIST-03, DIST-04]
related_existing: []
last_updated: 2026-12-24
---

# PAT-06 · Read Replicas

> **Định nghĩa 1 câu:** Sao chép dữ liệu từ primary sang một hay nhiều bản chỉ đọc và chuyển bớt truy vấn đọc sang đó.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [DIST-03](../distributed-systems/03-replication-models/README.md), [DIST-04](../distributed-systems/04-replication-lag/README.md) |

**Phạm vi bắt buộc**
- routing đọc/ghi
- lag
- read-your-writes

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
Primary ở 80% CPU, 90% là truy vấn đọc. Tăng cỡ máy có giới hạn. Báo cáo cuối tháng làm chậm giao dịch.

## 2. Cách hoạt động
```mermaid
flowchart LR
    A[App] -->|ghi, đọc cần mới nhất| P[(Primary)]
    P -->|"WAL, thường bất đồng bộ"| R1[(Replica 1)]
    P --> R2[(Replica 2)]
    A -->|đọc chịu được trễ| R1
    B[Báo cáo] --> R2
```
Replica áp dụng WAL của primary, *trễ* một khoảng: thường vài mili giây, có thể lên hàng phút khi ghi dồn dập hoặc khi truy vấn dài trên replica chặn việc áp dụng WAL.

**Replica không tăng sức ghi:** mỗi replica phải thực hiện lại mọi thay đổi của primary.

**Read-your-writes:** người dùng lưu xong, tải lại, thấy bản cũ. Các cách sửa:

| Cách | Ưu | Nhược |
| :--- | :--- | :--- |
| Sau khi ghi, đọc primary trong N giây cho người đó | đơn giản | N là con số đoán |
| Nhớ LSN lúc ghi, chỉ đọc replica đã qua LSN đó | chính xác | phải truyền LSN |
| Màn hình "dữ liệu của tôi" luôn đọc primary | dễ hiểu | giảm lợi ích |

## 3. Khi nào dùng
Tỉ lệ đọc cao, phần lớn chịu được trễ; cần tách tải báo cáo.

## 4. Khi nào KHÔNG dùng
- Nghẽn do ghi → cần [sharding](./sharding.md) hoặc giảm ghi.
- Truy vấn chậm vì thiếu index: sang replica vẫn chậm.
- Đọc để *quyết định ghi* (kiểm tra số dư rồi trừ): luôn dùng primary.

## 5. Triển khai tham khảo
```java
class RoutingDataSource extends AbstractRoutingDataSource {
    @Override protected Object determineCurrentLookupKey() {
        return TransactionSynchronizationManager.isCurrentTransactionReadOnly() ? "replica" : "primary";
    }
}
```
Bẫy: Spring lấy connection *trước* khi cờ read-only được đặt. Phải bọc bằng `LazyConnectionDataSourceProxy`, nếu không mọi thứ vẫn đi primary.

Đo trễ: `SELECT now() - pg_last_xact_replay_timestamp()` trên replica (con số này tăng cả khi primary không có ghi), hoặc so LSN trong `pg_stat_replication`.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| tăng sức đọc gần như tuyến tính | dữ liệu cũ |
| có sẵn ứng viên failover | failover bất đồng bộ có thể mất giao dịch cuối |

## 7. Ví dụ thực tế
[Amazon RDS Read Replicas](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_ReadRepl.html) dùng nhân bản bất đồng bộ.

## 8. Kết hợp với pattern khác
[CQRS](./cqrs.md) khi hình dạng dữ liệu đọc khác hẳn; [Cache-Aside](./cache-aside.md) thường nên thử trước.

## 9. Checklist áp dụng
- [ ] Danh sách truy vấn được phép đọc cũ, kèm mức trễ chấp nhận
- [ ] Alert khi trễ vượt ngưỡng, tự loại replica quá trễ
- [ ] Có phương án khi replica chết: primary gánh nổi không?

## 10. Tham khảo
Bài sâu: [DIST-04](../distributed-systems/04-replication-lag/README.md) · [PostgreSQL — Hot Standby](https://www.postgresql.org/docs/current/hot-standby.html)
