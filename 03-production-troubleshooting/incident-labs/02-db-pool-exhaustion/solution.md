# INC-02 · Phân tích & Đáp án — Cạn connection pool

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 35 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Giả thuyết & kiểm chứng

| # | Giả thuyết | Kiểm chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | DB chậm/quá tải | CPU DB `11% → 4%`; chỉ 1 phiên `active` | Loại |
| H2 | Pool quá nhỏ cho lưu lượng | Lưu lượng không đổi (60 + 200/s); trước đó pool dư (`active` 1–9) | Loại — là triệu chứng |
| H3 | Rò connection | `active` về thấp ngay khi cổng hết chậm (lab: chạy lại `--gatewayMs=40`); không có ngoại lệ bỏ quên `close()` | Loại |
| H4 | Connection bị giữ trong lúc gọi cổng thanh toán | 58/60 phiên `idle in transaction` (~0,7s); `usage p50 0,045 → 0,61s` ≈ latency cổng `40 → 600ms`; thread dump: **10 thread = pool** nằm trong `HttpClientImpl.send` ← `charge` ← `placeOrder` | **Root cause** |

## 2. Root cause

`v5.2.0` (`PAY-140`) gọi cổng thanh toán **đồng bộ bên trong transaction** của `placeOrder`: connection bị giữ từ `INSERT` tới `COMMIT`, bao trọn lời gọi HTTP. Khi đối tác chậm từ 40ms lên 600ms, thời gian giữ connection tăng ×13 trong khi lưu lượng không đổi.

Little's Law (mỗi pod):

| | Thời gian giữ connection (W) | λ checkout | L = λ·W | Pool |
| :--- | ---: | ---: | ---: | ---: |
| Bình thường | ~0,045s | 60/s | **2,7** | 10 ✅ |
| Sự cố | ~0,61s | 60/s | **36,6** | 10 ❌ |
| "Tăng pool lên 50" | ~0,61s (và tăng nữa nếu đối tác chậm hơn) | 60/s | 36,6 | 50 — tạm đủ |

Tăng lên 50 *có thể* qua được lúc này, nhưng: 6 pod × 50 = **300 phiên** tới một DB 8 vCPU, 290 phiên ngồi `idle in transaction` giữ row lock và snapshot (chặn VACUUM — [DB-09](../../../01-software-engineering/database/09-vacuum-bloat/README.md)); đối tác chậm lên 2s thì cần 120/pod; và vẫn còn rủi ro dữ liệu (mục 5). **Không tăng pool.**

## 3. Causal chain

```text
PAY-140: charge() gọi trong transaction của placeOrder
  └─► 20:35 đối tác chậm 40ms → 600ms
        └─► mỗi checkout giữ connection ~610ms (idle in transaction trên DB)
              └─► cần ~37 connection/pod > pool 10 → active=10, pending=190
                    ├─► GET /orders (dùng chung pool) chờ > connectionTimeout 1s → 503 (68%)
                    ├─► 200 worker Tomcat đều kẹt chờ pool → không nhận request mới
                    └─► health check cũng cần DB → readiness fail → 3/6 pod bị rút
                          └─► tải dồn sang 3 pod còn lại → cạn nhanh hơn (cascading)
```

Bằng chứng lab (1 pod): bình thường 0 timeout; sự cố checkout `325/485` và GET `1.094/1.615` timeout, `pending` đỉnh 190, `idleInTx` = 10; bản sửa 0 timeout, GET p99 `1ms`.

## 4. Hotfix (15 phút)

1. **Feature flag** quay về luồng cũ (ghi đơn → đẩy queue thanh toán bất đồng bộ) nếu còn.
2. Nếu không: giảm timeout HTTP tới cổng (ví dụ 10s → 1,5s) + circuit breaker để fail nhanh — giảm W, cắt đuôi.
3. Tách health check khỏi DB pool chính (hoặc cho readiness không phụ thuộc DB) để tránh rút pod hàng loạt.
4. Tạm thời có thể tăng pool **có giới hạn** (ví dụ 20) nếu DB dư sức — chỉ để mua thời gian, kèm `idle_in_transaction_session_timeout` ([DB-15](../../../01-software-engineering/database/15-timeout-chain/README.md)).

## 5. Proper fix

`placeOrderShortTx` (lab `--mode=fixed`):

```java
long id = insertPending(...);          // tx1 (ms) — status PENDING_PAYMENT
String ref = charge(id, amount);        // KHÔNG giữ connection, Idempotency-Key = order-{id}
markPaid(id, ref);                      // tx2 (ms) — UPDATE ... WHERE status = 'PENDING_PAYMENT'
```

- Trạng thái trung gian `PENDING_PAYMENT` + **job đối soát**: đơn kẹt `PENDING_PAYMENT` > N phút → hỏi cổng theo idempotency key → `PAID`/`FAILED`. Xử lý được ca "thanh toán thành công nhưng app chết trước tx2".
- `UPDATE ... WHERE status = 'PENDING_PAYMENT'` làm tx2 idempotent.
- Với Spring: tách `@Transactional` ra hai method ở **bean khác** (tránh self-invocation — INC-09), hoặc `TransactionTemplate`.
- Bulkhead: giới hạn số lời gọi đồng thời tới cổng (Semaphore/Resilience4j), timeout + circuit breaker.

## 6. Prevention

- **Quy tắc review:** không I/O mạng (HTTP, SOAP, MQ đồng bộ, email) trong transaction. Có thể tự động hóa: ArchUnit cấm gọi `*Client` từ method `@Transactional`; hoặc `leakDetectionThreshold` ở staging (cảnh báo connection giữ > 2s).
- **Metric/alert:** `hikaricp_connections_usage_seconds` p99 > 200ms; `hikaricp_connections_pending > 0` trong 1 phút; số phiên `idle in transaction` > 5.
- **DB guardrail:** `ALTER ROLE checkout SET idle_in_transaction_session_timeout = '5s'`.
- **Load test có dependency chậm:** giả lập đối tác trả 500ms–2s (chaos/fault injection) trước khi release thay đổi tích hợp.
- **Health check:** readiness không nên phụ thuộc vào pool đang bận của request; dùng pool riêng hoặc kiểm tra nhẹ.

## 7. Bài học hệ thống

- "Pool cạn + DB rảnh" = connection bị **giữ** lâu. Nhìn `idle in transaction` và thread dump trước khi đụng vào pool size.
- Một dependency ngoài chậm có thể đánh sập cả những endpoint không dùng nó, qua **tài nguyên dùng chung** (pool, worker thread) — lý do của bulkhead.
- Health check phụ thuộc tài nguyên đang cạn biến sự cố một phần thành sự cố toàn phần.
- Lý thuyết: [DB-14](../../../01-software-engineering/database/14-connection-pool-sizing/README.md) (pool exhaustion, bulkhead), [DB-15](../../../01-software-engineering/database/15-timeout-chain/README.md) (timeout chain), [CONC-10](../../../01-software-engineering/concurrency/10-thread-dump-analysis/README.md) (đọc thread dump).

</details>
