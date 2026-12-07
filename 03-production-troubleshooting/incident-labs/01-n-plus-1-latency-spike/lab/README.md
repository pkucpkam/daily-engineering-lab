# INC-01 · Lab — N+1 query gây latency spike

> Tái hiện ổn định endpoint `GET /api/orders?size=50` của `order-query-service` bằng **Hibernate 6.6.22 + EmbeddedPostgres (PG 14.15)**, offline, không cần Docker.

## Cấu trúc

```text
lab/
├── pom.xml
├── scripts/trigger.ps1 | trigger.sh            # staging (RTT 0) vs prod (RTT 1ms) + log SQL
├── src/main/java/lab/incident/nplus1/
│   ├── Customer.java, PurchaseOrder.java       # entity (customer: @ManyToOne LAZY)
│   └── OrderListApp.java                       # listOrdersBuggy / listOrdersFixed, đo SQL/request & latency
└── src/test/java/lab/incident/nplus1/
    └── NPlusOneIncidentTest.java               # 3 test: 51 vs 1 câu, cùng dữ liệu, chênh latency khi có RTT
```

## Chạy

```powershell
mvn -o -B verify
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --rttMs=1"
mvn -o -B -q exec:java "-Dexec.args=--mode=fixed --rttMs=1"
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --rttMs=1" "-Dlab.showSql=true"   # in từng câu SQL
```

- `--rttMs=N`: mô phỏng round-trip mạng app ↔ DB cho **mỗi** câu SQL (qua Hibernate `StatementInspector`, spin-wait để chính xác trên Windows).
- Dữ liệu: 2.000 khách hàng, 20.000 đơn; 200 request đo sau 30 request warm-up.

## Số tham khảo của người soạn

`Intel i5-11400H / Windows 11 / JDK 21.0.10 / PG 14.15 embedded / Hibernate 6.6.22`, 2026-12-07 — `Tests run: 3, Failures: 0`.

| Chế độ | RTT | SQL/request | p50 | p99 |
| :--- | ---: | ---: | ---: | ---: |
| buggy | 0 | 51 | 8,4ms | 21,1ms |
| fixed | 0 | 1 | 8,3ms | 26,5ms |
| buggy | 1ms | 51 | 60,8ms | 66,2ms |
| fixed | 1ms | 1 | 9,1ms | 12,7ms |

## Biến thể

- Thêm `hibernate.default_batch_fetch_size=50` vào `Configuration` và chạy lại `buggy` — còn bao nhiêu câu?
- Đổi `PurchaseOrder.customer` sang `FetchType.EAGER` — số câu có giảm không? Vì sao?
- Cho 50 đơn cùng thuộc 5 khách hàng (sửa `seed`) — số câu còn bao nhiêu? (persistence context)
