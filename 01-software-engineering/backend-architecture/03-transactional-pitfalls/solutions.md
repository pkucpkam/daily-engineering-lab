# ARCH-03 · Đáp án — @Transactional: proxy & cạm bẫy

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

| Trường hợp | Có transaction? | Lý do |
| :--- | :---: | :--- |
| controller gọi `a()` → `this.b()` | ❌ | `a` không có `@Transactional`; `this.b()` không qua proxy → `b` chạy không transaction (mỗi SQL auto-commit) |
| gọi `c()` (`private`) | ❌ | không thể gọi từ bean khác; và proxy không bao giờ chặn method `private` — Spring bỏ qua annotation im lặng |
| gọi `d()` (`public final`) | ❌ | CGLIB không override được `final` → không interceptor; còn nguy cơ field `null` ([ARCH-02 §3.4](../02-bean-lifecycle-proxies/README.md)) |
| gọi `e()` (`protected`) từ bean khác cùng package | ✅ | Spring 6+ hỗ trợ `protected`/package-private với proxy CGLIB |
| `init()` (`@PostConstruct`) → `b()` | ❌ | `@PostConstruct` chạy trên object thật, trước khi proxy được tạo; cũng là self-invocation |
| `f()` → `runAsync(() -> repo.save(x))` | ❌ cho `save` | `f` có transaction, nhưng `save` chạy trên **thread khác** của `ForkJoinPool` → không thấy `ThreadLocal` của transaction → `save` tự auto-commit, kể cả khi `f` rollback |
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Rollback** — `RuntimeException`.
2. **Commit** — checked exception, không có `rollbackFor`.
3. **Rollback**.
4. **Rollback** — `Error`.
5. **Commit** — exception không tới interceptor. *Ngoại lệ:* nếu exception đến từ một bean `@Transactional` khác (REQUIRED) và đi qua proxy của nó trước khi bị bắt, transaction đã bị đánh dấu rollback-only → khi commit sẽ **rollback + `UnexpectedRollbackException`**. Với JPA, `DataIntegrityViolationException` thường chỉ ném lúc flush/commit, nên "bắt bên trong" thậm chí có thể không bắt được.
6. **Commit** — `noRollbackFor` thắng quy tắc mặc định.
</details>

### E3
<details><summary>Xem đáp án</summary>

| `inner` | A | B | Ghi chú |
| :--- | :---: | :---: | :--- |
| `REQUIRED` | ❌ | ❌ | cùng transaction vật lý, rollback cùng nhau |
| `REQUIRES_NEW` | ❌ | ✅ | B commit riêng khi `inner` trả về (connection thứ hai) |
| `NESTED` | ❌ | ❌ | savepoint nằm trong transaction ngoài; ngoài rollback thì mất hết. `NESTED` chỉ giúp khi *inner* lỗi mà ngoài muốn tiếp tục |
| `NOT_SUPPORTED` | ❌ | ✅ | B chạy không transaction (auto-commit) trong khi ngoài bị tạm dừng |
| `MANDATORY` | ❌ | ❌ | có transaction ngoài nên tham gia như `REQUIRED` |

Inner `REQUIRED` ném, outer bắt rồi return: exception đi qua proxy của `inner` → `TransactionInterceptor` của inner không phải chủ transaction nên gọi `setRollbackOnly()` trên transaction chung. Outer return bình thường → interceptor outer gọi `commit` → transaction manager thấy *global rollback-only* → **rollback** và ném `UnexpectedRollbackException` (để caller biết commit không xảy ra). A và B đều mất. Lab: `pitfall3b_catchingInnerRequiredFailureStillRollsBackEverything`.
</details>

### E4
<details><summary>Xem đáp án</summary>

Little: connection bận = λ × thời gian giữ connection.

- (a) HTTP ngoài: 120 × 0,006 = **0,72** connection.
- (b) HTTP trong (p50): 120 × (0,006 + 0,25) ≈ **30,7** connection > pool 20 → **pool không đủ ngay cả ở mức trung bình**: request xếp hàng, latency tăng, rồi timeout. (Thực tế còn tệ hơn vì p99 = 2s.)
- (c) p50 = 2s: 120 × 2 ≈ **240** connection cần — gấp 12 lần pool. Pool 20 cạn trong khoảng 20 / 120 ≈ 0,17 giây; mọi request khác (kể cả API chỉ đọc, health check readiness dùng DB) chờ tới `connectionTimeout` rồi lỗi. Một dependency chậm đã đánh sập toàn bộ service — đúng kịch bản "Integration Point + Blocked Threads" trong *Release It!*.
- (d) Mỗi request cần **2 connection cùng lúc** (một của transaction ngoài bị tạm dừng nhưng vẫn giữ, một cho `REQUIRES_NEW`). 20 request song song → tối thiểu **21** connection để chắc chắn ít nhất một request lấy được connection thứ hai và giải phóng (công thức kinh điển cho tránh deadlock: `threads × (connections mỗi thread − 1) + 1` = 20 × 1 + 1 = 21). Với pool 20 và 20 request cùng giữ connection ngoài → **deadlock** cho tới timeout.
</details>

### E5
<details><summary>Xem đáp án</summary>

**Kết quả của người soạn:**

```text
pool 2, timeout 250ms, 8 request đồng thời
đối tác 300ms: TRONG transaction ok=2 lỗi=6 (336ms) · NGOÀI ok=8 lỗi=0 (309ms)
đối tác 200ms: TRONG transaction ok=4 lỗi=4 (454ms) · NGOÀI ok=8 lỗi=0 (220ms)
đối tác 100ms: TRONG transaction ok=6 lỗi=2 (339ms) · NGOÀI ok=8 lỗi=0 (105ms)
```

Tính bằng tay theo "lượt": 2 connection, mỗi transaction giữ ≈ L ms. Lượt k (k = 0, 1, 2, 3) phải chờ ≈ k × L ms để lấy connection; thành công nếu k × L < 250.
- L = 300: chỉ lượt 0 → **2 ok**.
- L = 200: lượt 0 (0ms), 1 (200ms) → **4 ok**; lượt 2 chờ 400ms > 250 → lỗi.
- L = 100: lượt 0, 1 (100ms), 2 (200ms) → **6 ok**; lượt 3 chờ 300ms → lỗi.

Thời gian ~336–454ms ≈ lượt cuối thành công + thời gian các request bị lỗi chờ đủ 250ms.

Log `JdbcTransactionManager` DEBUG của `checkoutAndFail` (người soạn chạy thật, rút gọn):

```text
Creating new transaction with name [...CheckoutService.checkoutAndFail]: PROPAGATION_REQUIRED,ISOLATION_DEFAULT
Acquired Connection [HikariProxyConnection@1777381620 wrapping conn0 ...] for JDBC transaction
Participating in existing transaction                                  ← auditRequired
Suspending current transaction, creating new transaction with name [...AuditService.auditRequiresNew]
Acquired Connection [HikariProxyConnection@722321959 wrapping conn1 ...]   ← connection THỨ HAI, conn0 vẫn bị giữ
Initiating transaction commit
Committing JDBC transaction on Connection [... conn1 ...]
Releasing JDBC Connection [... conn1 ...]
Resuming suspended transaction after completion of inner transaction
Initiating transaction rollback
Rolling back JDBC transaction on Connection [... conn0 ...]
```

Dòng `conn1` là bằng chứng trực tiếp cho §3.4a: mỗi request dùng `REQUIRES_NEW` giữ **hai** connection cùng lúc. (Boot 3 tạo `JdbcTransactionManager` — subclass của `DataSourceTransactionManager` — nên logger là `org.springframework.jdbc.support.JdbcTransactionManager`.)
</details>

### E6
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../PendingStateSolutionTest.java`](./lab/solutions/lab/architecture/tx/solutions/PendingStateSolutionTest.java) — 8/8 request đều `PAID` với pool 2; đối tác ném exception → đơn ở `FAILED`.

```java
void payWithPendingState(String id) {
    tx.executeWithoutResult(s -> repo.insertOrder(id, "PENDING"));
    String result;
    try { result = partner.apply(id); } catch (RuntimeException e) { result = "FAILED"; }
    String finalStatus = result;
    tx.executeWithoutResult(s -> repo.updateStatus(id, finalStatus));
}
```

**Process chết giữa bước 2 và 3:** đơn kẹt ở `PENDING`, và **không biết** đối tác đã trừ tiền hay chưa. Phải có:
- **Idempotency key** gửi kèm lời gọi (ví dụ = order id) để gọi lại an toàn ([ARCH-04](../04-rest-api-design/README.md)).
- **Job đối soát** quét đơn `PENDING` quá N phút: hỏi trạng thái ở đối tác (API "get payment by idempotency key") rồi chốt `PAID`/`FAILED`, hoặc gọi lại với cùng key.
- Metric số đơn `PENDING` quá hạn và alert.

Đây là cái giá của việc bỏ transaction dài: nhất quán trở thành **eventual** và phải được thiết kế tường minh — nhưng đó là sự thật dù bạn có giữ transaction hay không (transaction DB không bao giờ bao được hệ thống ngoài).
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../AfterCommitSolutionTest.java`](./lab/solutions/lab/architecture/tx/solutions/AfterCommitSolutionTest.java) — `ok-1` có email, `bad-1` (rollback) không.

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void onPlaced(OrderPlaced e) { mailer.send(...); }
```
`publishEvent` trong transaction chỉ đăng ký một `TransactionSynchronization`; listener chạy sau khi commit thành công. Rollback → listener không chạy.

**Listener cần ghi DB:** ở pha `AFTER_COMMIT`, transaction gốc đã commit nhưng tài nguyên vẫn còn gắn với thread; mọi ghi DB tham gia (`REQUIRED`) sẽ **không được commit** nữa. Phải đặt method ghi DB (hoặc chính listener) với `@Transactional(propagation = REQUIRES_NEW)` để có transaction mới. Lưu ý thêm: nếu app chết ngay sau commit, trước khi listener chạy → email mất; cần at-least-once thì dùng **outbox** ([PAT-15](../../patterns/outbox.md)).
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**1. Chuỗi nhân quả:**
1. `sendVoucher` lấy connection ngay khi bắt đầu transaction, giữ suốt `findById` → `save` → **`smsGateway.send` (HTTP)**.
2. Nhà mạng chậm → mỗi lần gửi mất tới 30s (timeout). Thời gian giữ connection ≈ 25–40s (khớp `xact_start`).
3. Job 32 thread nhưng pool chỉ 10 → 10 thread giữ 10 connection, 22 thread job chờ connection. Little: để chạy đủ 32 thread cần 32 connection; nhu cầu của job **vượt pool ngay lập tức**.
4. API thường (λ ≈ vài trăm req/s) dùng **chung pool** → mỗi request chờ connection tới `connectionTimeout` 30s → lỗi. `/health/readiness` có DB health check → cũng timeout → K8s đánh dấu pod NotReady → cắt traffic toàn bộ.
5. CPU app 8%, DB 5%: không ai làm việc — tất cả đang **chờ**.

**2. `idle in transaction`:** PostgreSQL đã thực thi xong `UPDATE`, transaction vẫn mở (chưa `COMMIT`), session không chạy câu lệnh nào — vì phía Java đang chờ HTTP. `active` chỉ khi đang chạy SQL.

**3. Hậu quả dữ liệu:**
- SMS gửi thành công, sau đó commit lỗi (timeout, deadlock, pod bị kill) → khách nhận voucher, DB ghi `voucher_sent = false` → **lần chạy sau gửi lại** (trùng).
- SMS timeout 30s (không rõ nhà mạng đã gửi chưa) → exception → rollback → có thể khách đã nhận, DB nói chưa.
- Row `customer` bị khóa 25–40s → API cập nhật thông tin khách bị chặn.

**4. Thiết kế lại:**
- **Tách transaction / outbox:** bước chọn khách ghi một dòng `voucher_outbox(customer_id, status=PENDING, idempotency_key)` trong transaction ngắn; worker đọc outbox (`FOR UPDATE SKIP LOCKED`, [DB-12](../../database/12-row-locks-skip-locked/README.md)), gọi SMS **ngoài** transaction, rồi cập nhật `SENT`/`FAILED` bằng transaction ngắn khác.
- **Không gửi trùng:** idempotency key gửi tới nhà mạng nếu họ hỗ trợ; nếu không, trạng thái `SENDING` + đối soát với báo cáo của nhà mạng; chấp nhận at-least-once có kiểm soát.
- **Bulkhead:** job dùng **pool connection riêng** (DataSource thứ hai, nhỏ) hoặc giới hạn concurrency của job ≤ một phần pool; tốt hơn nữa chạy job ở deployment riêng. API và readiness không bao giờ chia pool với batch.
- **Timeout HTTP ngắn** (2–3s) + retry có backoff ([ARCH-08](../08-timeout-retry-backoff/README.md)), circuit breaker cho nhà mạng ([ARCH-09](../09-circuit-breaker-bulkhead/README.md)).
- **Readiness không nên phụ thuộc pool bị cạn bởi job** — hoặc tách pool như trên.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Controller gọi proxy → `TransactionInterceptor` đọc thuộc tính → `DataSourceTransactionManager.getTransaction`: **lấy connection từ pool lúc này**, `setAutoCommit(false)`, gắn vào `ThreadLocal` → gọi method thật (repository dùng connection đó) → không exception (hoặc checked không có `rollbackFor`) → commit; ngược lại rollback → chạy synchronization (`afterCommit`) → trả connection về pool.
2. `this` là object thật, không phải proxy → không interceptor. Biến thể: method `private`, `final`, gọi từ `@PostConstruct`, code chạy trên thread khác. Sửa: tách bean, tự inject qua `ObjectProvider`, hoặc `TransactionTemplate`.
3. `IOException` là checked → mặc định **commit**, dữ liệu còn. Sửa: `rollbackFor = Exception.class` (hoặc `IOException.class`), hoặc bọc thành unchecked.
4. Một method `REQUIRED` bên trong (cùng transaction vật lý) ném exception qua proxy của nó → transaction bị đánh dấu rollback-only; method ngoài bắt exception và return bình thường → commit bị từ chối → rollback + `UnexpectedRollbackException`.
5. (1) giữ connection suốt thời gian chờ mạng → pool cạn, API khác timeout; (2) giữ row lock lâu → contention; (3) transaction dài cản VACUUM/MVCC; (4) không nhất quán DB ↔ hệ thống ngoài (rollback không thu hồi HTTP). Thiết kế lại: transaction ngắn ghi `PENDING` → gọi HTTP có timeout + idempotency key ngoài transaction → transaction ngắn ghi kết quả; job đối soát `PENDING`; side effect sau commit bằng `AFTER_COMMIT`/outbox.
</details>
