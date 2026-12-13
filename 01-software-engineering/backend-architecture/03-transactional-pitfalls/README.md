---
id: ARCH-03
title: "@Transactional: proxy & cạm bẫy"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-02]
related_lessons: [ARCH-02, DB-10, DB-14, DB-15, PAT-15]
related_existing: []
last_updated: 2026-12-13
---

# ARCH-03 · @Transactional: proxy & cạm bẫy

> **TL;DR** — `@Transactional` là một **interceptor trên proxy** ([ARCH-02](../02-bean-lifecycle-proxies/README.md)). Nó lấy một connection từ pool **lúc bắt đầu**, gắn vào `ThreadLocal`, rồi commit/rollback khi method trả về. Hệ quả:
> - (1) Lời gọi `this.x()` không qua proxy, nên **không có transaction**. Lab: dữ liệu đã insert vẫn còn sau exception.
> - (2) Mặc định chỉ rollback cho `RuntimeException`/`Error`. **Checked exception thì COMMIT**, trừ khi khai báo `rollbackFor`.
> - (3) `REQUIRES_NEW` tạm dừng transaction ngoài và **lấy thêm một connection**. Nó commit độc lập nên sống sót khi transaction ngoài rollback.
> - (4) Bắt exception của một method `REQUIRED` bên trong **không cứu được** transaction: nó đã bị đánh dấu rollback-only, nên khi commit sẽ ném `UnexpectedRollbackException`.
> - (5) `readOnly` chỉ là **gợi ý**. H2 vẫn cho ghi, PostgreSQL thì chặn.
> - (6) Gọi HTTP bên trong transaction **giữ connection suốt thời gian chờ mạng**. Lab: pool 2 connection, timeout 250ms, đối tác 300ms, 8 request đồng thời. Trong transaction chỉ **2/8** thành công; tách HTTP ra ngoài thì **8/8** trong 309ms.
> - (7) `spring.jpa.open-in-view=true` (mặc định của Boot) cho phép query DB trong lúc render/serialize response. Nên tắt.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-02](../02-bean-lifecycle-proxies/README.md) |

**Phạm vi bắt buộc**
- self-invocation
- propagation (REQUIRED, REQUIRES_NEW)
- rollbackFor checked exception
- readOnly
- transaction + gọi HTTP bên ngoài
- open-in-view

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao @Transactional gọi nội bộ không hoạt động? → §3.1, §3.2, lab test `pitfall1`
- Gọi API bên ngoài trong transaction gây hậu quả gì? → §3.6, lab `TxLabRunner`

**Ý tưởng lab / demo**
- Bộ test chứng minh từng cạm bẫy

**Tài liệu gốc gợi ý**
- Spring Framework Reference
- Release It!
- Microsoft REST API Guidelines
- Resilience4j docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Một service đặt hàng, code trông hoàn toàn hợp lý:

```java
@Transactional
public Order placeOrder(OrderRequest req) throws PaymentDeclinedException {
    Order o = orderRepo.save(new Order(req));
    paymentClient.charge(o.getId(), req.amount());        // HTTP sang cổng thanh toán, 200–2.000ms
    this.reserveStock(o);                                  // có @Transactional(REQUIRES_NEW)
    if (declined) throw new PaymentDeclinedException();    // checked exception
    mailer.sendConfirmation(o);                            // gửi email
    return o;
}
```

Trong một đợt khuyến mãi, cả năm thứ sau đều xảy ra:
1. Thẻ bị từ chối nhưng **đơn hàng vẫn được lưu** — `PaymentDeclinedException` là checked, transaction commit.
2. `reserveStock` **không chạy transaction riêng** — self-invocation.
3. Cổng thanh toán chậm lên 2 giây, pool 10 connection **cạn trong vài giây**; mọi API khác (kể cả `GET /products`) lỗi `Connection is not available, request timed out after 30000ms`.
4. Khách nhận **email xác nhận cho đơn đã rollback**.
5. Tiền bị trừ ở cổng thanh toán nhưng đơn rollback do lỗi sau đó — **không ai biết** cho tới khi khách gọi.

Mỗi lỗi tương ứng một mục ở §3. Cả năm đều không có warning nào lúc compile hay khởi động.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: mượn phòng họp có đồng hồ.** Bắt đầu transaction = **mượn một phòng họp** (connection) từ lễ tân (pool) và khóa cửa (`autoCommit=false`). Mọi thứ bạn ghi lên bảng trong phòng chỉ là nháp cho tới khi bạn "chốt" (commit) hoặc xóa bảng (rollback). Phòng chỉ có 10 cái. Gọi điện cho đối tác **trong khi vẫn giữ phòng** = 9 người khác đang xếp hàng ngoài cửa chờ bạn nghe nhạc chờ. Và người gác cửa (proxy) chỉ đứng ở **cửa chính** — nếu bạn đi từ phòng này sang phòng bên trong qua cửa thông (`this.x()`), không ai mở phòng mới cho bạn.

```mermaid
sequenceDiagram
    participant C as Controller
    participant P as Proxy (CGLIB)
    participant TI as TransactionInterceptor
    participant TM as DataSourceTransactionManager
    participant Pool as Hikari pool
    participant S as OrderService (object thật)
    C->>P: placeOrder()
    P->>TI: invoke
    TI->>TM: getTransaction(REQUIRED)
    TM->>Pool: getConnection()  ← chờ nếu pool cạn
    TM->>TM: setAutoCommit(false), bind ThreadLocal
    TI->>S: placeOrder()
    S->>S: this.reserveStock()  ← KHÔNG qua proxy
    S-->>TI: return / throw
    alt RuntimeException hoặc Error
        TI->>TM: rollback
    else return bình thường hoặc checked exception
        TI->>TM: commit
    end
    TM->>Pool: trả connection
```

**Chỗ ẩn dụ không còn đúng:** phòng họp thật thì ai cũng thấy bạn đang dùng. Connection bị giữ thì **vô hình** — không log, không metric mặc định nào nói "connection này đang chờ HTTP". Bạn chỉ thấy hệ quả: `hikaricp_connections_pending` tăng và timeout ở *những API không liên quan*.

---

## 3. Cơ chế bên trong

### 3.1 `@Transactional` hoạt động thế nào

1. Boot bật `@EnableTransactionManagement` (qua `TransactionAutoConfiguration`) → đăng ký advisor `BeanFactoryTransactionAttributeSourceAdvisor` với `TransactionInterceptor`.
2. Bean có `@Transactional` (class hoặc method) được `AbstractAutoProxyCreator` bọc proxy CGLIB ở bước BPP after-init ([ARCH-02 §3.2](../02-bean-lifecycle-proxies/README.md)).
3. Gọi method qua proxy → `TransactionAspectSupport.invokeWithinTransaction`:
   - đọc thuộc tính (`propagation`, `isolation`, `timeout`, `readOnly`, rollback rules);
   - `PlatformTransactionManager.getTransaction(def)` — với `DataSourceTransactionManager` (Boot 3 tạo subclass `JdbcTransactionManager`): **lấy connection từ pool ngay lúc này**, `setAutoCommit(false)`, áp `isolation`/`readOnly`, gắn `ConnectionHolder` vào `TransactionSynchronizationManager` (**ThreadLocal** theo DataSource);
   - gọi method thật; `JdbcTemplate`/`DataSourceUtils`/JPA lấy đúng connection đang gắn với thread;
   - exception → kiểm tra rollback rules → rollback hoặc commit; trả về bình thường → commit;
   - chạy `TransactionSynchronization` (`afterCommit`, `@TransactionalEventListener`), trả connection về pool.

Hệ quả của **ThreadLocal**: code chạy ở **thread khác** (`@Async`, `CompletableFuture.supplyAsync`, `parallelStream()`, virtual thread mới) **không** ở trong transaction — nó lấy connection riêng, auto-commit.

### 3.2 Self-invocation — vì sao gọi nội bộ không hoạt động

Proxy là object bao ngoài; interceptor gọi `target.placeOrder()`. Bên trong, `this` = target. `this.reserveStock()` là lời gọi Java thường tới target — **không có interceptor nào ở giữa**, nên `@Transactional` trên `reserveStock` không bao giờ được đọc. Tùy ngữ cảnh:
- Gọi từ method **có** transaction: `reserveStock` chạy trong transaction ngoài — `REQUIRES_NEW`, `readOnly`, `timeout` riêng bị lờ đi.
- Gọi từ method **không** có transaction: `reserveStock` chạy **không transaction** — mỗi câu SQL auto-commit riêng, exception giữa chừng để lại dữ liệu dở dang. Lab: `placeOrderViaThis` → insert **còn lại** sau exception; gọi `saveThenFail` qua proxy → **rollback**.

Các biến thể cùng bản chất: `@Transactional` trên method **`private`** (proxy không override được — Spring bỏ qua im lặng); trên method **`final`**; gọi từ `@PostConstruct` (chưa có proxy). Từ Spring 6.0, method `protected` và package-private **được hỗ trợ** với proxy CGLIB; `private` thì không bao giờ.

Sửa: tách sang bean khác (tốt nhất), tự inject qua `ObjectProvider`, hoặc `TransactionTemplate` (lập trình tường minh — không phụ thuộc proxy).

### 3.3 Rollback rules — checked exception COMMIT

Mặc định: rollback cho **`RuntimeException` và `Error`**; **checked exception → commit**. Quy ước này thừa hưởng từ EJB: checked exception được coi là "kết quả nghiệp vụ dự kiến" (application exception), unchecked là "lỗi hệ thống". Lab: `saveThenDeclined` ném `PaymentDeclinedException` (checked) → đơn **vẫn được lưu**.

```java
@Transactional(rollbackFor = Exception.class)                       // rollback mọi exception
@Transactional(noRollbackFor = OutOfStockWarning.class)             // ngoại lệ ngược lại
```

Từ Spring Framework 6.2 có thể đặt mặc định toàn cục: `@EnableTransactionManagement(rollbackOn = RollbackOn.ALL_EXCEPTIONS)`. Với Boot (đã tự bật transaction management), cách phổ biến vẫn là quy ước team: exception nghiệp vụ là unchecked, hoặc luôn khai báo `rollbackFor`.

Lưu ý: exception bị **bắt bên trong method** không bao giờ tới interceptor → không ảnh hưởng gì (trừ trường hợp §3.4b).

### 3.4 Propagation

| Propagation | Có transaction ngoài | Không có |
| :--- | :--- | :--- |
| **`REQUIRED`** (mặc định) | tham gia (cùng connection, cùng số phận) | tạo mới |
| **`REQUIRES_NEW`** | **tạm dừng** transaction ngoài, tạo transaction mới với **connection mới**; commit/rollback độc lập | tạo mới |
| `NESTED` | savepoint trong cùng connection; lỗi bên trong rollback tới savepoint | tạo mới |
| `SUPPORTS` | tham gia | chạy không transaction |
| `MANDATORY` | tham gia | **ném lỗi** |
| `NOT_SUPPORTED` | tạm dừng, chạy không transaction | chạy không transaction |
| `NEVER` | **ném lỗi** | chạy không transaction |

**(a) `REQUIRES_NEW` sống sót khi transaction ngoài rollback.** Lab `checkoutAndFail`: audit `REQUIRED` mất theo, audit `REQUIRES_NEW` còn. Dùng cho: audit log "đã thử thanh toán", ghi nhận lỗi — những thứ phải tồn tại kể cả khi nghiệp vụ thất bại.

Cái giá: **mỗi request cần 2 connection cùng lúc**. Log DEBUG của lab cho thấy rõ: `Acquired Connection … conn0` cho transaction ngoài, rồi `Suspending current transaction` và `Acquired Connection … conn1` cho `REQUIRES_NEW` trong khi `conn0` vẫn bị giữ. Pool 10, 10 request đồng thời đều đang ở bước ngoài và chờ connection cho `REQUIRES_NEW` → không ai trả connection → **pool tự khóa chết** (pool-induced deadlock) cho tới khi `connectionTimeout`. Kích thước pool phải tính `requests × connections mỗi request` ([DB-14](../../database/14-connection-pool-sizing/README.md)).

**(b) Bắt exception của method `REQUIRED` bên trong không cứu được transaction.** Khi exception đi qua proxy của method bên trong (cùng transaction vật lý), interceptor không rollback được (không phải chủ transaction) nên **đánh dấu rollback-only** cho cả transaction. Method ngoài bắt exception và return bình thường → interceptor ngoài cố commit → phát hiện rollback-only → **rollback và ném `UnexpectedRollbackException: Transaction silently rolled back because it has been marked as rollback-only`**. Lab `checkoutSwallowingInnerFailure`: đơn hàng cũng mất. Muốn lỗi bên trong không ảnh hưởng bên ngoài → bên trong dùng `REQUIRES_NEW`/`NESTED`, hoặc không đặt `@Transactional` ở method bên trong.

### 3.5 `readOnly` — gợi ý, không phải lá chắn

`@Transactional(readOnly = true)` làm gì phụ thuộc tầng bên dưới:

| Tầng | Tác dụng |
| :--- | :--- |
| Spring | đánh dấu `TransactionSynchronizationManager.isCurrentTransactionReadOnly()` = true; `DataSourceTransactionManager` gọi `Connection.setReadOnly(true)`; với `enforceReadOnly=true` thì thực thi thêm `SET TRANSACTION READ ONLY` |
| JDBC driver / DB | PostgreSQL (pgjdbc): transaction read-only → `INSERT` bị từ chối `cannot execute INSERT in a read-only transaction`. MySQL: `START TRANSACTION READ ONLY` (tối ưu nội bộ InnoDB). **H2: bỏ qua** — lab ghi được trong transaction readOnly |
| Hibernate | `FlushMode.MANUAL`: **không dirty checking, không flush**; không giữ snapshot entity → tiết kiệm CPU/bộ nhớ khi đọc nhiều entity |
| Routing | `AbstractRoutingDataSource` + `LazyConnectionDataSourceProxy` có thể dùng cờ readOnly để **đẩy query sang read replica** |

Kết luận: dùng `readOnly = true` cho method chỉ đọc vì nó **tối ưu** (Hibernate, replica), không phải vì nó **bảo vệ**. Đừng dựa vào nó để chặn ghi — kiểm tra trên DB thật bạn dùng.

### 3.6 Gọi HTTP bên ngoài trong transaction — hậu quả

1. **Giữ connection suốt thời gian chờ mạng.** Connection bị lấy từ lúc **bắt đầu** transaction và chỉ trả khi commit. Thời gian giữ = thời gian SQL + **thời gian HTTP**. Theo Little ([PERF-03](../../performance/03-littles-law-queueing/README.md)): connection bận trung bình = λ × thời gian giữ. 50 req/s × (5ms SQL + 800ms HTTP) ≈ **40 connection** — thay vì 50 × 5ms = **0,25**. Pool 10 cạn ngay → mọi API dùng chung pool đều timeout. Lab: pool 2, timeout 250ms, 8 request đồng thời, đối tác 300ms → **2/8** thành công khi HTTP ở trong; **8/8** trong 309ms khi tách ra. Đối tác 100ms → trong transaction **6/8**.
2. **Giữ lock lâu hơn.** Row đã `UPDATE` bị khóa tới khi commit — transaction khác cập nhật cùng row phải chờ cả thời gian HTTP ([DB-12](../../database/12-row-locks-skip-locked/README.md)).
3. **Transaction dài làm hại MVCC.** PostgreSQL không dọn được dead tuple mới hơn snapshot của transaction đang mở → bloat ([DB-09](../../database/09-vacuum-bloat/README.md)).
4. **Không nhất quán (dual write).** DB và hệ thống ngoài không chung transaction: HTTP thành công rồi DB rollback (đã trừ tiền nhưng không có đơn), hoặc DB commit nhưng HTTP timeout không rõ kết quả. Rollback **không** thu hồi được lời gọi HTTP.
5. **Timeout chồng chéo.** `@Transactional(timeout = 5)` chỉ áp cho câu SQL (statement timeout tính theo thời gian còn lại), **không** ngắt lời gọi HTTP ([DB-15](../../database/15-timeout-chain/README.md)).

Cách làm đúng:
- **Tách transaction**: transaction ngắn ghi `PENDING` → gọi HTTP **ngoài** transaction (có timeout, idempotency key) → transaction ngắn cập nhật kết quả. Trạng thái trung gian `PENDING` + job đối soát xử lý trường hợp HTTP không rõ kết quả.
- **Side effect sau commit**: `@TransactionalEventListener(phase = AFTER_COMMIT)` hoặc `TransactionSynchronization.afterCommit` cho email/notification (lời giải E7).
- **Transactional outbox** ([PAT-15](../../patterns/outbox.md)): ghi "việc cần gọi" vào bảng outbox trong cùng transaction, một worker gọi HTTP sau — đảm bảo at-least-once, cần idempotency phía nhận.

### 3.7 Open Session in View (`spring.jpa.open-in-view`)

Spring Boot **bật mặc định** `OpenEntityManagerInViewInterceptor` cho ứng dụng web có JPA: `EntityManager` được mở từ đầu tới cuối HTTP request. Mục đích: lazy loading trong controller/view/lúc Jackson serialize không ném `LazyInitializationException`. Khi khởi động, Boot in cảnh báo: *`spring.jpa.open-in-view is enabled by default. Therefore, database queries may be performed during view rendering. Explicitly configure spring.jpa.open-in-view to disable this warning`*.

Vấn đề:
- Query chạy **ngoài** service/transaction, trong lúc serialize JSON — mỗi lazy association một query (N+1 ẩn), ở chế độ auto-commit.
- Persistence context sống suốt request — gồm cả thời gian gọi HTTP khác, render, ghi response chậm cho client mạng yếu; tầng web phụ thuộc vào DB theo cách không thấy trong code.
- Ranh giới transaction mờ đi: dữ liệu "đọc được" ở controller không còn nằm trong transaction nào.

Khuyến nghị: `spring.jpa.open-in-view=false`; service trả về **DTO** đã nạp đủ dữ liệu cần thiết (fetch join, `@EntityGraph`, projection). Gặp `LazyInitializationException` sau khi tắt = phát hiện chỗ đang query ẩn — sửa ở service.

---

## 4. Code minh họa

### 4.1 Sai → đúng cho ví dụ ở §1

```java
// ✅ Mỗi bước rõ ràng, transaction ngắn, không có HTTP bên trong transaction
public Order placeOrder(OrderRequest req) {
    Order o = tx.execute(s -> orderRepo.save(Order.pending(req)));              // transaction 1: vài ms
    PaymentResult r = paymentClient.charge(o.getId(), req.amount(),
                                           idempotencyKey(o));                    // HTTP ngoài transaction, có timeout
    return tx.execute(s -> {                                                      // transaction 2: vài ms
        Order saved = orderRepo.findById(o.getId()).orElseThrow();
        if (!r.approved()) { saved.markDeclined(); return saved; }               // kết quả nghiệp vụ, không phải exception
        stockService.reserve(saved);                                              // bean khác → qua proxy
        saved.markPaid();
        events.publishEvent(new OrderPaid(saved.getId()));                        // email gửi AFTER_COMMIT
        return saved;
    });
}
```

### 4.2 Lab — mỗi cạm bẫy một test

```java
// pitfall 2: checked exception → COMMIT
assertThatThrownBy(() -> svc.saveThenDeclined("checked")).isInstanceOf(PaymentDeclinedException.class);
assertThat(repo.countOrders("checked")).isOne();

// pitfall 3b: nuốt lỗi của method REQUIRED bên trong → UnexpectedRollbackException, mất cả đơn
assertThatThrownBy(() -> svc.checkoutSwallowingInnerFailure("c2"))
        .isInstanceOf(UnexpectedRollbackException.class).hasMessageContaining("rollback-only");
assertThat(repo.countOrders("c2")).isZero();
```

### 4.3 Legacy corner (Java 7 / JBoss)

- **Spring 2.5/3 XML:** `<tx:annotation-driven transaction-manager="txManager"/>` (proxy JDK mặc định!) hoặc AOP theo tên method: `<tx:advice><tx:attributes><tx:method name="save*" rollback-for="Exception"/><tx:method name="find*" read-only="true"/></tx:attributes></tx:advice>`. Đọc kỹ pattern tên method — method đổi tên `persist*` là mất transaction.
- **JBoss + JTA:** thường dùng `JtaTransactionManager` (Spring) hoặc **EJB CMT** (`@TransactionAttribute(REQUIRES_NEW)`). Rollback rule của EJB giống hệt: *system exception* (unchecked) → rollback; *application exception* (checked) → **không**, trừ `@ApplicationException(rollback = true)`. Self-invocation trên EJB cũng bỏ qua interceptor (`sessionContext.getBusinessObject(...)` để gọi qua proxy).
- **JTA timeout mặc định của JBoss** (300 giây cho transaction manager) ≠ timeout của DataSource — transaction treo vì gọi HTTP sẽ giữ connection rất lâu trước khi bị hủy.
- Không có `@TransactionalEventListener` (Spring 4.2+): dùng `TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronizationAdapter() { afterCommit() {...} })`.

---

## 5. Quan sát & đo đạc

Output lab (chi tiết [lab/README.md](./lab/README.md)):

```text
mvn -B verify → Tests run: 9 (TransactionalPitfallsTest 6 · HttpInsideTransactionTest 1 · AfterCommitSolutionTest 1 · PendingStateSolutionTest 1)

== Pool 2 connection, connectionTimeout 250ms, đối tác 300ms, 8 request đồng thời
gọi HTTP TRONG transaction   ok=2  lỗi=6  thời gian= 336ms
gọi HTTP NGOÀI transaction   ok=8  lỗi=0  thời gian= 309ms

== ... đối tác 100ms
gọi HTTP TRONG transaction   ok=6  lỗi=2  thời gian= 339ms
gọi HTTP NGOÀI transaction   ok=8  lỗi=0  thời gian= 105ms
```

| Câu hỏi | Cách xem |
| :--- | :--- |
| Method này có chạy trong transaction không? | `TransactionSynchronizationManager.isActualTransactionActive()`; log `logging.level.org.springframework.transaction.interceptor=TRACE` (`Getting transaction for [...]`, `Completing transaction for [...]`) |
| Transaction mở/đóng, propagation | `logging.level.org.springframework.jdbc.support.JdbcTransactionManager=DEBUG` (`Creating new transaction`, `Suspending current transaction`, `Participating in existing transaction`) |
| Connection bị giữ bao lâu? | Hikari `leakDetectionThreshold=2000` (log stack trace của connection giữ > 2s); metric `hikaricp_connections_usage_seconds` |
| Pool có cạn không? | `hikaricp_connections_pending`, `_active`, `_timeout_total` ([DB-14](../../database/14-connection-pool-sizing/README.md)) |
| Transaction dài trên DB | PostgreSQL `pg_stat_activity` cột `xact_start`, `state = 'idle in transaction'` |

`idle in transaction` trên PostgreSQL gần như luôn có nghĩa: ứng dụng đang giữ transaction mở trong khi làm việc khác — rất thường là gọi HTTP.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| `@Transactional` khai báo | gọn, đọc dễ | ẩn (proxy), dễ dính self-invocation, ranh giới không thấy trong code | service method với ranh giới rõ |
| `TransactionTemplate` | ranh giới tường minh, không phụ thuộc proxy, chia nhỏ được trong một method | dài hơn | luồng phức tạp có HTTP ở giữa, batch theo chunk |
| `REQUIRES_NEW` | ghi độc lập (audit, log lỗi) | thêm 1 connection mỗi request; nguy cơ pool deadlock | audit/ghi nhận lỗi thật sự cần sống sót |
| `NESTED` (savepoint) | rollback một phần trong cùng connection | chỉ JDBC (`DataSourceTransactionManager`), không JPA/JTA | xử lý từng dòng trong batch |
| Transaction dài bao trọn HTTP | code đơn giản | pool cạn, lock lâu, dual write | **không bao giờ** trong hệ thống có tải |
| Outbox | nhất quán DB ↔ message/HTTP | thêm bảng, worker, idempotency | side effect bắt buộc phải xảy ra sau commit |

**Không đặt `@Transactional`** ở controller, ở method chỉ gọi HTTP, hay ở mọi method "cho chắc" — mỗi cái là một lần mượn connection.

---

## 7. Cạm bẫy production

1. **Self-invocation / `private` / `final`** — transaction không được áp, không có warning → tách bean; review code tìm `this.` gọi method có `@Transactional`.
2. **Checked exception commit** — đơn bị từ chối vẫn được lưu → `rollbackFor = Exception.class` hoặc exception nghiệp vụ unchecked; test rollback cho từng loại exception.
3. **Nuốt exception của method `REQUIRED` bên trong** → `UnexpectedRollbackException` ở tầng ngoài, mất toàn bộ dữ liệu → đừng bắt lỗi của bean transactional bên trong rồi tiếp tục; dùng `REQUIRES_NEW`/`NESTED` nếu thực sự cần độc lập.
4. **`REQUIRES_NEW` + pool nhỏ** — pool deadlock dưới tải → pool ≥ concurrency × 2, hoặc bỏ `REQUIRES_NEW` cho luồng nóng.
5. **HTTP trong transaction** — pool cạn, API không liên quan timeout, `idle in transaction` trên PostgreSQL → tách transaction, outbox, `leakDetectionThreshold` để phát hiện.
6. **Open-in-view** — query ẩn khi serialize, N+1, connection gắn với thời gian render → `spring.jpa.open-in-view=false`, trả DTO.
7. **`@Async`/thread khác trong transaction** — tưởng cùng transaction, thực ra auto-commit riêng → truyền dữ liệu đã commit cho async, hoặc publish event `AFTER_COMMIT`.

---

## 8. Liên hệ thực tế công việc

- Grep codebase: `@Transactional` trên method gọi `RestTemplate`/`WebClient`/`FeignClient`/SOAP client. Mỗi chỗ là một ứng viên tách transaction.
- Grep `throws` trong method `@Transactional` không có `rollbackFor` — liệt kê checked exception nào có thể commit dữ liệu dở dang.
- Trên PostgreSQL production: `SELECT pid, now() - xact_start AS dur, state, query FROM pg_stat_activity WHERE state = 'idle in transaction' ORDER BY dur DESC;` — transaction nào đang mở lâu?
- Kiểm tra `spring.jpa.open-in-view` trong mọi service JPA; tắt ở môi trường test trước để thấy `LazyInitializationException` nằm ở đâu.

---

## 9. Self-check — Explain-back

1. Mô tả từng bước điều gì xảy ra từ lúc controller gọi một method `@Transactional` tới khi connection được trả về pool. Connection được lấy ở thời điểm nào?
2. Vì sao `this.method()` có `@Transactional` không chạy transaction? Kể 3 biến thể khác của cùng vấn đề và 2 cách sửa.
3. Method `@Transactional` ném `IOException` sau khi insert. Dữ liệu có còn không? Sửa thế nào?
4. Giải thích `UnexpectedRollbackException: Transaction silently rolled back because it has been marked as rollback-only` — khi nào xảy ra?
5. Liệt kê 4 hậu quả của việc gọi HTTP bên trong transaction và cách thiết kế lại luồng thanh toán.

---

## 10. Cheatsheet 1 trang

- `@Transactional` = proxy + `TransactionInterceptor` + `PlatformTransactionManager`; connection lấy **lúc bắt đầu**, gắn **ThreadLocal**, trả khi commit/rollback.
- Không qua proxy = không transaction: `this.x()`, `private`, `final`, `@PostConstruct`, thread khác.
- Rollback mặc định: `RuntimeException` + `Error`. **Checked → COMMIT.** `rollbackFor = Exception.class`.
- `REQUIRED` tham gia; `REQUIRES_NEW` tạm dừng + **connection mới** + độc lập; `NESTED` savepoint (JDBC). Bắt lỗi của `REQUIRED` bên trong → rollback-only → `UnexpectedRollbackException`.
- `readOnly` = gợi ý: Hibernate không flush/dirty-check, có thể route replica; PostgreSQL chặn ghi, H2 không.
- HTTP trong transaction: connection bận = λ × (SQL + HTTP); lock lâu; MVCC bloat; dual write. → transaction ngắn – HTTP – transaction ngắn; `AFTER_COMMIT`; outbox.
- `spring.jpa.open-in-view=false`; service trả DTO.
- Debug: `org.springframework.transaction.interceptor=TRACE`, `JdbcTransactionManager=DEBUG`, Hikari `leakDetectionThreshold`, `pg_stat_activity` `idle in transaction`.

---

## 11. Tài liệu tham khảo

- [Spring Framework Reference — Declarative Transaction Management](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative.html) — proxy, self-invocation, rollback rules, `@Transactional` settings.
- [Spring Framework Reference — Transaction Propagation](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/tx-propagation.html) — `REQUIRED`, `REQUIRES_NEW`, `NESTED`, `UnexpectedRollbackException`.
- [Spring Framework Reference — Transaction-bound Events](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html) — `@TransactionalEventListener`.
- [Spring Boot Reference — `spring.jpa.open-in-view`](https://docs.spring.io/spring-boot/reference/data/sql.html#data.sql.jpa-and-spring-data.open-entity-manager-in-view).
- Vlad Mihalcea — [The Open Session In View Anti-Pattern](https://vladmihalcea.com/the-open-session-in-view-anti-pattern/) và [Spring read-only transaction Hibernate optimization](https://vladmihalcea.com/spring-read-only-transaction-hibernate-optimization/).
- Michael T. Nygard — *Release It!*, 2nd ed., ch.4 "Stability Antipatterns" (Integration Points, Blocked Threads) — gọi ra ngoài trong khi giữ tài nguyên dùng chung.
- Chris Richardson — [Pattern: Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
