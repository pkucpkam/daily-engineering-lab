# Dashboard trích xuất — order-query-service (Grafana "Order API / Overview")

> Số liệu mô phỏng, tỉ lệ khớp với lab tái hiện (`lab/`). Mốc deploy `v3.8.0`: 2026-12-02 22:00.

| Chỉ số (GET /api/orders, size=50) | 01/12 (v3.7.4) | 03/12 (v3.8.0) |
| :--- | ---: | ---: |
| p50 latency | 11 ms | 61 ms |
| p99 latency | 19 ms | 140 ms (giờ cao điểm) |
| Request/s (đỉnh) | 420 | 415 |
| Pod CPU trung bình | 31 % | 38 % |
| Hikari `connections_active` trung bình mỗi pod (3 pod, `maximumPoolSize=10`) | 2,1 | 9,6 |
| Hikari `connections_pending` (đỉnh) | 0 | 37 |

**Database (`orders-db`, PostgreSQL 16, khác AZ với cụm app — RTT đo bằng `ping` ~0,9–1,1 ms):**

| Chỉ số | 01/12 | 03/12 |
| :--- | ---: | ---: |
| CPU | 22 % | 27 % |
| Transactions/s | 430 | 440 |
| Statements/s (`pg_stat_statements` tổng `calls`/s) | ~450 | ~21.300 |
| Mean exec time của câu chậm nhất trong top 5 | 1,9 ms | 0,04 ms |
| Slow query log (`log_min_duration_statement = 200ms`) | 0 dòng | 0 dòng |

**Staging (app và DB chạy cùng một VM):** load test 400 req/s trước khi release — p50 `9 ms`, p99 `22 ms`, "PASS".

**Changelog v3.8.0 (trích):**
- `FEAT-902` Màn hình danh sách đơn hàng hiển thị thêm cột "Khách hàng" và "Hạng khách hàng" (trước đây chỉ có mã đơn, ngày, tổng tiền, trạng thái).
- `OPS-77` Nâng Spring Boot 3.3.4 → 3.3.6, PostgreSQL JDBC 42.7.3 → 42.7.4.
- `OPS-80` Chuyển cụm app sang node pool mới (AZ `ap-southeast-1b`); DB giữ nguyên ở `ap-southeast-1a`.
