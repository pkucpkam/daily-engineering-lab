# Dashboard trích xuất — checkout-service (05/12, sự cố 20:38–21:05)

> Số liệu mô phỏng, tỉ lệ khớp với lab tái hiện (`lab/`, tỉ lệ 1 pod). 6 pod, mỗi pod Hikari `maximumPoolSize=10`, `connectionTimeout=1000`; Tomcat `maxThreads=200`.

| Chỉ số (mỗi pod) | 19:30 (bình thường) | 20:45 (sự cố) |
| :--- | ---: | ---: |
| `POST /api/checkout` rate | 60/s | 60/s |
| `POST /api/checkout` p99 | 135 ms | 2.100 ms; 67 % trả 503 |
| `GET /api/orders/{id}` rate | 200/s | 200/s |
| `GET /api/orders/{id}` p99 | 7 ms | 1.500 ms; 68 % trả 503 |
| `hikaricp_connections_active` | 1–9 | 10 (luôn đầy) |
| `hikaricp_connections_pending` | 0 | 190 |
| `hikaricp_connections_usage_seconds` p50 | 0,045 s | 0,61 s |
| Tomcat `busy threads` | 5–15 | 200 (max) |
| Pod CPU | 18 % | 9 % |
| Readiness probe | OK | 3/6 pod bị rút khỏi Service lúc 20:41 |

**Database `checkout-db` (PostgreSQL 16, 8 vCPU):** CPU `11 % → 4 %`; số phiên `checkout-service`: 60 (không đổi).

`pg_stat_activity` lúc 20:44 (gom theo state):
```text
 application_name |        state        | count | max(now() - xact_start)
------------------+---------------------+-------+-------------------------
 checkout-service | idle in transaction |    58 | 00:00:00.71
 checkout-service | active              |     1 | 00:00:00.001
 checkout-service | idle                |     1 |
```

**Phụ thuộc ngoài:** `payment-gateway` (đối tác) — `http_client_requests_seconds{uri="/v1/charges"}` p50 `40 ms → 600 ms` từ 20:37 (trang status của đối tác: "degraded performance" 20:35–21:10).

**Changelog gần nhất:** `v5.2.0` (01/12) — `PAY-140` chuyển từ "ghi đơn → đẩy queue thanh toán" sang "thanh toán đồng bộ trong luồng checkout" để trả kết quả ngay cho khách.
