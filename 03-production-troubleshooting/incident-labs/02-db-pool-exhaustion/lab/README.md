# INC-02 · Lab — Cạn connection pool

> Tái hiện `checkout-service`: HikariCP (pool 10, `connectionTimeout=1000`) + EmbeddedPostgres (PG 14.15) + cổng thanh toán giả lập (`com.sun.net.httpserver`, độ trễ chỉnh được). Offline, không cần Docker.

## Cấu trúc

```text
lab/
├── pom.xml
├── scripts/trigger.ps1 | trigger.sh                  # gateway 40ms → 600ms, kèm thread dump
├── src/main/java/lab/incident/pool/CheckoutApp.java  # placeOrder (v5.2.0) / placeOrderShortTx (sửa), tải mở, lấy mẫu pool & pg_stat_activity
└── src/test/java/lab/incident/pool/PoolExhaustionIncidentTest.java   # 3 test
```

## Chạy

```powershell
mvn -o -B verify
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --gatewayMs=40"
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --gatewayMs=600 --threadDump=target/thread-dump.txt"
mvn -o -B -q exec:java "-Dexec.args=--mode=fixed --gatewayMs=600"
```

Tải **mở**: 60 checkout/s + 200 GET/s được đưa vào pool 200 worker (như Tomcat `maxThreads=200`) trong 8 giây; latency tính từ lúc request đến (gồm thời gian xếp hàng).

## Số tham khảo của người soạn

`i5-11400H / Windows 11 / JDK 21.0.10 / PG 14.15 / HikariCP 5.1.0`, 2026-12-07 — `Tests run: 3, Failures: 0`.

| Chế độ | Gateway | Checkout ok / pool timeout / p99 | GET ok / pool timeout / p99 | Peak active / pending | DB idle in tx (peak) |
| :--- | ---: | :--- | :--- | :--- | ---: |
| buggy | 40ms | 485 / 0 / 135ms | 1.615 / 0 / 7ms | 9 / 0 | 9 |
| buggy | 600ms | 160 / **325** / 2.081ms | 521 / **1.094** / 1.458ms | 10 / **190** | 10 |
| fixed | 600ms | 485 / 0 / 676ms | 1.615 / 0 / **1ms** | 2 / 0 | 0 |

## Biến thể

- `--mode=buggy --gatewayMs=600` với pool 40 (sửa `main`) — hết timeout không? Bao nhiêu phiên `idle in transaction`? Đẩy gateway lên 2000ms thì sao?
- Thêm `Semaphore(20)` quanh `charge()` trong bản `fixed` và gateway 3000ms — checkout lỗi nhanh hay treo?
- Đặt `idle_in_transaction_session_timeout = 300ms` cho DB rồi chạy `buggy` — app thấy lỗi gì?
