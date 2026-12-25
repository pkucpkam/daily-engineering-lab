---
id: PAT-04
title: "Timeout"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-08, DB-15]
related_existing: []
last_updated: 2026-12-24
---

# PAT-04 · Timeout

> **Định nghĩa 1 câu:** Đặt giới hạn thời gian chờ cho mọi thao tác có thể treo, để một phía hỏng không giữ tài nguyên của phía kia vô hạn.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-08](../backend-architecture/08-timeout-retry-backoff/README.md), [DB-15](../database/15-timeout-chain/README.md) |

**Phạm vi bắt buộc**
- connect/read/total
- deadline propagation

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
Đối tác nhận request rồi im lặng. Client không timeout: thread đó mất tới khi restart. Vài trăm request như vậy là hết thread. Nhiều client Java mặc định chờ vô hạn (`HttpURLConnection`, `socketTimeout` của driver PostgreSQL).

## 2. Cách hoạt động
```mermaid
sequenceDiagram
    participant A as App
    participant P as Pool
    participant S as Server
    A->>P: xin connection (acquire timeout)
    P->>S: TCP/TLS (connect timeout)
    A->>S: gửi request
    S-->>A: byte đầu tiên (read timeout)
    S-->>A: … các byte sau (read timeout giữa hai lần nhận)
    Note over A,S: total timeout bao trùm tất cả
```
Read timeout chỉ đo *khoảng im lặng*. Server nhỏ giọt vẫn giữ bạn rất lâu; chỉ timeout tổng chặn được.

**Deadline propagation:** gửi kèm *thời gian còn lại* xuống tầng dưới. Tầng dưới thấy không đủ thời gian thì bỏ ngay thay vì làm việc cho người đã đi.

## 3. Khi nào dùng
Mọi lời gọi mạng, mọi lần chờ lock, chờ pool, chờ hàng đợi. Không có ngoại lệ, chỉ có giá trị khác nhau.

## 4. Khi nào KHÔNG dùng (cách dùng sai)
- Đặt ngay ở p99: tự làm hỏng 1% request vốn sẽ thành công.
- Tăng timeout để "chữa" lỗi timeout: chỉ giữ thread lâu hơn.
- Coi timeout là thất bại: timeout nghĩa là **không biết**. Lệnh chuyển tiền có thể đã xong.

## 5. Triển khai tham khảo
| Chỗ | Cách đặt | Điểm khởi đầu trong mạng nội bộ |
| :--- | :--- | :--- |
| JDK `HttpClient` | `connectTimeout`, `HttpRequest.timeout` | 300 ms; p99,9 + biên |
| HikariCP | `connectionTimeout` | 1–2 s (mặc định 30 s) |
| PostgreSQL | `statement_timeout`, `lock_timeout` | theo loại việc |
| JDBC driver | `socketTimeout` | lớn hơn `statement_timeout` |
| Redis (Lettuce) | `spring.data.redis.timeout` | 100–300 ms (mặc định 60 s) |

Kiểm tra ngược: số thread bị giữ khi dependency treo = `QPS × timeout`.

## 6. Trade-offs
| Ngắn | Dài |
| :--- | :--- |
| giải phóng nhanh | ít bỏ oan request chậm |
| nhiều lỗi giả, nhiều retry | giữ thread, sự cố lan |

## 7. Ví dụ thực tế
gRPC đưa deadline vào giao thức và khuyên luôn đặt nó ([gRPC — Deadlines](https://grpc.io/docs/guides/deadlines/)).

## 8. Kết hợp với pattern khác
Nền tảng của [Retry](./retry-exponential-backoff.md), [Circuit Breaker](./circuit-breaker.md), [Bulkhead](./bulkhead.md): cả ba đều mất tác dụng nếu lời gọi treo mãi.

## 9. Checklist áp dụng
- [ ] Có bảng liệt kê timeout của mọi client, không ô nào để mặc định
- [ ] Có timeout tổng, không chỉ connect/read
- [ ] Timeout giảm dần từ ngoài vào trong
- [ ] Có cách tra trạng thái sau khi timeout một thao tác ghi

## 10. Tham khảo
Bài sâu: [ARCH-08](../backend-architecture/08-timeout-retry-backoff/README.md) · [AWS Builders' Library](https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/)
