---
id: DB-15
title: "Timeout chain: client → app → pool → DB"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-14]
related_lessons: [DB-13, DB-14, CONC-05]
related_existing: [01-software-engineering/concept-decisions/connection-pool-sizing.md]
last_updated: 2026-12-07
---

# DB-15 · Timeout chain: client → app → pool → DB

> **TL;DR** — Mỗi tầng có timeout riêng: client (HTTP), gateway/LB, app (request), pool (`connectionTimeout`), driver (`connectTimeout`, `socketTimeout`, `setQueryTimeout`), DB (`statement_timeout`, `lock_timeout`, `idle_in_transaction_session_timeout`). Quy tắc: **timeout phải giảm dần từ ngoài vào trong**, để tầng trong bỏ cuộc *trước* và trả lỗi cho tầng ngoài. Sai thứ tự — ví dụ client 1s nhưng DB không giới hạn — thì client bỏ đi còn DB vẫn chạy: lab đo được **20/20 request bị client bỏ, nhưng DB vẫn chạy xong cả 20 query cho "không ai", tốn `60s` CPU-DB, pool bị chiếm `12s`**. Chuỗi đúng (pool `250ms`, statement `700ms` < client `1s`): `0` query ma, mọi client nhận lỗi trước deadline, DB rảnh sau `717ms`, traffic khỏe vẫn `20/20` thành công. Bẫy lớn nhất: **`socketTimeout` của driver không hủy query** — client thôi đọc nhưng server không hề biết.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-14](../14-connection-pool-sizing/README.md) |

**Phạm vi bắt buộc**
- các loại timeout (connect, read, statement, lock, idle-in-transaction)
- timeout phải giảm dần theo tầng
- hậu quả khi sai thứ tự

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Client timeout 5s, DB statement timeout 30s thì chuyện gì xảy ra?
- Thiết lập timeout chain hợp lý cho 1 API?

**Ý tưởng lab / demo**
- Cấu hình sai rồi đúng timeout chain, quan sát request "ma" chạy tiếp trên DB

**Tài liệu gốc gợi ý**
- PostgreSQL Docs
- Database Internals (Petrov)
- Use The Index, Luke (use-the-index-luke.com)
- The Internals of PostgreSQL (interdb.jp)

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Một query báo cáo thiếu index chạy 40 giây. API gọi nó có timeout HTTP 5 giây ở mobile app, 30 giây ở Nginx, Hikari `connectionTimeout` 30 giây mặc định, DB không đặt `statement_timeout`. Người dùng thấy lỗi sau 5 giây và **bấm lại** — mỗi lần bấm sinh thêm một query 40 giây trên DB. Sau 2 phút: pool cạn, DB CPU 100% chạy những query mà **không còn ai chờ kết quả**, mọi API khác dùng chung DB cũng chết theo.

Không có tầng nào "lỗi" riêng lẻ. Lỗi nằm ở **quan hệ giữa các timeout**. Bài này trả lời: có những loại timeout nào, mỗi loại thật sự dừng cái gì, và xếp chúng ra sao.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: đặt món qua tổng đài.** Khách gọi tổng đài, tổng đài gọi bếp. Khách chỉ chờ 5 phút rồi cúp máy. Nếu tổng đài không báo bếp hủy món, bếp vẫn nấu xong một món **không ai ăn** — và trong lúc đó các đơn khác phải chờ. Quy tắc đúng: tổng đài chỉ cho bếp *ít hơn* thời gian khách sẵn lòng chờ (trừ thời gian chuyển lời), bếp quá hạn thì **tự bỏ món**, và tổng đài kịp báo khách "hết món" trước khi khách cúp máy.

```mermaid
flowchart LR
    C["Client<br/>timeout 10s"] --> G["Gateway/LB<br/>9s"] --> A["App request deadline<br/>8s"]
    A --> P["Pool connectionTimeout<br/>≤ 1s"]
    A --> D["DB statement_timeout<br/>≤ 5s (≈ deadline còn lại)"]
    D --> L["lock_timeout<br/>≤ 1–2s"]
    A -.-> I["idle_in_transaction<br/>_session_timeout (lưới an toàn)"]
```

**Bất biến:** `timeout(tầng trong) + chi phí xử lý lỗi < timeout(tầng ngoài)`. Tầng trong phải **thất bại trước** để tầng ngoài nhận được một câu trả lời (dù là lỗi), thay vì tự bỏ đi trong im lặng.

**Chỗ ẩn dụ không còn đúng:** khi khách cúp máy, ngoài đời tổng đài *biết*. Trong hệ thống, khi HTTP client đóng kết nối, servlet thread thường **không biết** (không có gì báo), và PostgreSQL **không biết** client JDBC đã thôi đọc socket — trừ khi có cơ chế hủy chủ động.

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Các loại timeout và thứ mỗi loại thật sự dừng

Lab `[1]` (PostgreSQL 14.15, pgjdbc 42.7.4):

| Timeout | Đặt ở | Dừng cái gì | Lab: lỗi nhận được | Query còn chạy trên DB? |
| :--- | :--- | :--- | :--- | :---: |
| `statement_timeout` | DB (phiên/role/tx) | Server **hủy query** đang chạy quá N ms | `57014 canceling statement due to statement timeout` sau `303ms` | ❌ |
| `lock_timeout` | DB | Server hủy câu lệnh **chờ khóa** quá N ms | `55P03 canceling statement due to lock timeout` sau `308ms` | ❌ |
| `idle_in_transaction_session_timeout` | DB | Server **giết phiên** đang mở transaction mà không làm gì quá N ms | Client thấy ở câu kế tiếp: `08006 An I/O error occurred while sending to the backend` | ❌ (khóa được nhả) |
| JDBC `Statement.setQueryTimeout(s)` | Driver | Driver gửi **CancelRequest** qua một kết nối phụ → server hủy | `57014 canceling statement due to user request` sau `1030ms` | ❌ |
| pgjdbc `socketTimeout` | Driver | Client **thôi đọc** socket, đóng connection | `08006 An I/O error occurred...` sau `~1,2s` | ✅ **ma: 1** |
| pgjdbc `loginTimeout` / `connectTimeout` | Driver | Thời gian thiết lập kết nối (TCP + handshake + auth) | `08001 Connection attempt timed out.` sau `1009ms` | — |
| Hikari `connectionTimeout` | Pool | Thời gian **chờ mượn** connection | `SQLTransientConnectionException` ([DB-14](../14-connection-pool-sizing/README.md)) | — |
| Request deadline / HTTP client timeout | App / client | Bên gọi thôi chờ | tùy framework | ✅ nếu không truyền xuống |

Ba điểm quan trọng:

1. **Hủy phía server (`statement_timeout`, `lock_timeout`, cancel request) là cách duy nhất chắc chắn dừng công việc trên DB.** Server kiểm tra cờ ngắt (`CHECK_FOR_INTERRUPTS`) định kỳ trong executor, nên query dừng gần như ngay (`303ms` cho timeout `300ms`). Phiên vẫn sống, transaction chuyển sang trạng thái aborted → cần `ROLLBACK`.
2. **`socketTimeout` không hủy gì trên server.** Client chỉ ngừng chờ và đóng TCP. Backend PostgreSQL đang bận thực thi, không đọc socket, nên không biết client đã đi; nó chỉ phát hiện khi **ghi kết quả** về và nhận lỗi. Lab: sau khi client nhận lỗi `08006`, vẫn thấy `1` query `pg_sleep` đang `active`. PG 14 thêm `client_connection_check_interval` để backend định kỳ kiểm tra socket trong lúc chạy query — chỉ hỗ trợ trên một số hệ điều hành (Linux). `socketTimeout` vẫn hữu ích như **lưới cuối** chống treo vĩnh viễn khi mạng chết im lặng, nhưng đặt **lớn hơn** `statement_timeout`.
3. **`idle_in_transaction_session_timeout` là lưới an toàn cho khóa**, không phải cho query chậm. Nó xử lý trường hợp app mở transaction, khóa dòng, rồi đi làm việc khác (gọi HTTP, GC dài, thread bị kẹt). Lời giải E8: người chờ khóa được chạy sau `509ms` thay vì chờ vô hạn.

`setQueryTimeout` của JDBC có độ phân giải **giây** (tham số `int seconds`). Muốn chính xác tới mili-giây theo deadline của request, dùng `SET LOCAL statement_timeout = <ms>` trong transaction (§3.4).

### 3.2 Câu hỏi sâu #1: client timeout 5s, DB statement_timeout 30s thì sao?

Giả sử query mất 20 giây (thiếu index, chờ khóa, plan tệ):

```mermaid
sequenceDiagram
    participant U as Client (timeout 5s)
    participant A as App thread
    participant P as Hikari pool
    participant D as PostgreSQL (statement_timeout 30s)
    U->>A: request
    A->>P: getConnection
    A->>D: query (20s)
    Note over U: t=5s: client timeout, đóng kết nối, (thường) retry
    U->>A: request lần 2
    A->>P: getConnection (connection thứ 2)
    A->>D: query lần 2 (20s)
    Note over A,D: t=20s: query 1 xong → app ghi response vào socket đã đóng → IOException / bị bỏ qua
    Note over D: 20s CPU/IO của DB + 1 connection bị giữ 20s cho "không ai"
```

Hậu quả, theo thứ tự xuất hiện:
1. **Công việc ma:** DB chạy hết 20 giây cho một request không còn ai nhận. Lab `[2] WRONG`: `20/20` query chạy xong cho "không ai", `60s` thời gian DB lãng phí.
2. **Pool bị chiếm:** mỗi query ma giữ một connection. Lab: `5` query ma ở thời điểm deadline + 300ms = **toàn bộ pool**; pool chỉ trống lại sau `12s` (4 đợt × 3s). Mọi request mới — kể cả request nhanh, khỏe — phải xếp hàng sau công việc ma.
3. **Retry khuếch đại:** client (hoặc người dùng bấm lại, hoặc gateway retry) tạo thêm query trong khi query cũ vẫn chạy. Tải lên DB tăng **gấp số lần retry** đúng lúc DB đang chậm → vòng xoáy (retry storm).
4. **Thread app bị chiếm:** servlet thread chờ DB 20 giây; thread pool của web server cạn; health check timeout; LB rút instance → tải dồn sang instance khác → lan truyền.
5. **Khóa giữ lâu:** nếu query đang giữ row lock ([DB-12](../12-row-locks-skip-locked/README.md)) hoặc là DDL trong hàng đợi khóa ([DB-13](../13-advisory-locks-contention/README.md)), các phiên khác cũng chờ theo.

Kết luận: `statement_timeout = 30s` với client 5s nghĩa là trong 25 giây, DB làm việc vô ích. Đặt `statement_timeout` **nhỏ hơn** client timeout (trừ thời gian các tầng khác), hoặc tốt hơn là truyền deadline xuống.

### 3.3 Hậu quả khi sai thứ tự — tổng hợp

| Sai | Hậu quả |
| :--- | :--- |
| DB timeout > app/client timeout | Query ma; pool bị chiếm; retry khuếch đại tải |
| Pool `connectionTimeout` > request timeout | Request chờ connection quá deadline rồi mới lỗi → client đã bỏ đi; thread bị giữ (Hikari mặc định 30s!) |
| Gateway timeout < app timeout | Gateway trả `504` trong khi app vẫn làm tiếp và có thể **commit thành công** → client tưởng thất bại, retry → ghi trùng (cần idempotency) |
| Retry ở nhiều tầng (client 3 × gateway 3 × app 3) | 27 lần gọi DB cho 1 hành động người dùng |
| Không có timeout nào ở DB | Một phiên quên commit giữ khóa vô hạn; một query tệ chạy hàng giờ |
| `socketTimeout` < `statement_timeout` | Client đóng connection trước khi server kịp hủy → vẫn có query ma, và mất connection (pool phải mở lại) |

### 3.4 Câu hỏi sâu #2: timeout chain hợp lý cho một API

Ví dụ API đặt hàng, SLA p99 `500ms`, mobile client timeout `10s`:

| Tầng | Giá trị | Lý do |
| :--- | :--- | :--- |
| Mobile client | `10s` | Mạng di động chậm; ngoài tầm kiểm soát |
| Gateway / LB (idle/read timeout) | `9s` | < client; trả `504` cho client trước khi client tự bỏ |
| App request deadline | `8s` tổng, nhưng **mục tiêu `2s`** cho đường DB | Ngân sách cho cả request (DB + gọi service khác) |
| Hikari `connectionTimeout` | `1s` (tối thiểu `250ms`) | Chờ connection lâu hơn = pool đang cạn → fail fast, trả `503` |
| `statement_timeout` (role của API) | `2s` mặc định; ghi đè theo deadline còn lại bằng `SET LOCAL` | Không query OLTP nào cần > 2s; quá thì là bug |
| `lock_timeout` | `1s` | Chờ khóa > 1s ở OLTP = có vấn đề contention; DDL dùng giá trị nhỏ hơn ([DB-13](../13-advisory-locks-contention/README.md)) |
| `idle_in_transaction_session_timeout` | `10s` | Lưới an toàn: không transaction OLTP nào được "ngồi chơi" 10s |
| pgjdbc `socketTimeout` | `15s`–`30s` | **Lớn hơn** `statement_timeout`: chỉ để chống treo khi mạng chết im lặng |
| pgjdbc `connectTimeout` / `loginTimeout` | `5s` / `10s` | Tạo connection mới chỉ xảy ra ở pool, không trên đường request |
| Role báo cáo (`reporting`) | `statement_timeout = 5min` | Tách role/pool → giới hạn riêng |

**Truyền deadline (deadline propagation)** thay vì hằng số: request nhận deadline từ client (header) hoặc đặt khi vào app; mỗi lần gọi DB, tính thời gian còn lại:

```java
long remainingMs = deadlineMs - now() - MARGIN_MS;   // margin: thời gian trả lỗi/rollback
if (remainingMs <= 0) throw new DeadlineExceeded();   // đừng gọi DB nữa
st.execute("SET LOCAL statement_timeout = " + remainingMs);  // chỉ sống trong transaction này
```

Lời giải E7: budget `1000ms`, bước trước tiêu `600ms`, query chậm 2s bị hủy bằng `57014`; toàn request trả lời sau `968ms` — **trước** khi client bỏ đi, và không để lại query ma. `SET LOCAL` hết hiệu lực khi transaction kết thúc nên không rò sang request sau dùng lại connection (đã kiểm chứng trong cùng test).

### 3.5 Kết quả lab: chuỗi sai vs chuỗi đúng

Lab `[2]`: 20 request đến cùng lúc, pool 5, client chờ 1s, query chậm bất thường 3s:

| Cấu hình | Client nhận OK | Client bỏ đi | Query ma (deadline + 300ms) | Chạy xong cho "không ai" | DB lãng phí | Pool trống lại sau |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| **SAI**: pool 30s, statement ∞ | 0 | **20** | **5** | **20** | **60,1s** | **12.036ms** |
| **ĐÚNG**: pool 250ms, statement 700ms | 0 | **0** | 0 | 0 | 0s | 717ms |
| ĐÚNG, traffic khỏe (query 20ms) | **20** | 0 | 0 | 0 | 0s | 126ms |

Đọc bảng:
- Với chuỗi đúng, không request nào thành công (query 3s vốn không thể xong trong 1s), nhưng **mọi client đều nhận được lỗi trước deadline** (`5` bị `statement_timeout` hủy, `15` bị `connectionTimeout` của pool từ chối) → app có thể trả `503`/thông báo rõ ràng thay vì để client tự timeout.
- DB và pool hồi phục sau `<1s` thay vì `12s` → request khác không bị ảnh hưởng.
- Chuỗi đúng không làm hỏng traffic bình thường (`20/20`).

---

## 4. Code minh họa

### 4.1 Sai và đúng

```java
// ❌ SAI: mọi timeout để mặc định
HikariConfig cfg = new HikariConfig();            // connectionTimeout = 30s
cfg.setJdbcUrl("jdbc:postgresql://db/app");      // socketTimeout = 0 (vô hạn), DB statement_timeout = 0
// HTTP client phía trước: 5s → mọi query > 5s thành query ma

// ✅ ĐÚNG: mỗi tầng nhỏ hơn tầng ngoài
cfg.setConnectionTimeout(1_000);
cfg.addDataSourceProperty("options", "-c statement_timeout=2000 -c lock_timeout=1000"
        + " -c idle_in_transaction_session_timeout=10000");
cfg.addDataSourceProperty("socketTimeout", "30");      // giây; > statement_timeout — lưới cuối
cfg.addDataSourceProperty("connectTimeout", "5");      // giây
cfg.addDataSourceProperty("ApplicationName", "order-api");
// (hoặc ALTER ROLE order_api SET statement_timeout = '2s' ... — áp dụng cả cho psql, job, công cụ khác)
```

```java
// ❌ SAI: dựa vào socketTimeout để "hủy" query
props.setProperty("socketTimeout", "5");          // client thôi chờ, query vẫn chạy trên DB

// ✅ ĐÚNG: hủy phía server
st.setQueryTimeout(5);                            // CancelRequest → 57014 "user request"
// hoặc SET LOCAL statement_timeout theo deadline còn lại
```

Spring: `@Transactional(timeout = 3)` đặt **deadline cho transaction** — với `JdbcTemplate`, Spring gọi `Statement.setQueryTimeout(thời gian còn lại)` (`DataSourceUtils.applyTransactionTimeout`); với JPA, nó đặt hint query timeout. Kết quả là hủy phía server qua CancelRequest, độ phân giải giây.

### 4.2 Legacy corner (Java 7 / JBoss AS 7 / JDBC thuần)

- **JTA transaction timeout** (`standalone.xml` → `<coordinator-environment default-timeout="300"/>`, mặc định 300s). Khi hết hạn, Arjuna/Narayana **đánh dấu rollback-only** và rollback ở một thread riêng (reaper) — nhưng **không dừng** thread đang chạy query; query vẫn chạy tới khi xong, rồi commit thất bại (`ARJUNA012117: TransactionReaper::check timeout for TX ... in state RUN`). Nghĩa là JTA timeout **không** thay thế được `statement_timeout`.
- Datasource IronJacamar: `<timeout><query-timeout>`, `<set-tx-query-timeout>true</set-tx-query-timeout>` — đặt `setQueryTimeout` theo thời gian còn lại của JTA transaction (tương tự Spring). Đây là cách gần nhất với deadline propagation trên JBoss AS 7.
- `blocking-timeout-millis` ≈ Hikari `connectionTimeout` ([DB-14](../14-connection-pool-sizing/README.md)).
- EJB `@AccessTimeout` chỉ áp dụng cho chờ khóa của Singleton/Stateful bean — không phải timeout của business method.
- Không có cách chuẩn trong Servlet 3.0 để biết client đã ngắt; chỉ phát hiện khi ghi response (`ClientAbortException` trên Tomcat/JBoss Web). Vì vậy timeout phải nằm **bên trong** (DB, driver), không trông chờ vào client.
- Java 6/7 không có `CompletableFuture.orTimeout`; dùng `ExecutorService.submit(...).get(timeout)` thì nhớ `future.cancel(true)` không dừng được JDBC đang chặn — phải gọi `Statement.cancel()` từ thread khác.

---

## 5. Quan sát & đo đạc

- **Phát hiện query ma:** [`lab/scripts/ghost-queries.sql`](./lab/scripts/ghost-queries.sql) — query `active` lâu hơn timeout của client (`now() - query_start > '5s'`), phiên `idle in transaction`.
- **Log của DB:** query bị hủy ghi `ERROR: canceling statement due to statement timeout` kèm câu lệnh (`log_min_error_statement = error`, mặc định). Đếm số dòng này theo thời gian là một metric tốt. `log_min_duration_statement = 1s` để thấy query chậm vẫn chạy xong.
- **Phía app:** đếm lỗi theo SQLState: `57014` (bị hủy), `55P03` (lock timeout), `08006` (connection hỏng — có thể do `idle_in_transaction` hoặc `socketTimeout`), `SQLTransientConnectionException` (pool).
- **Chỉ số "công việc ma":** so sánh số request app báo client đã ngắt (`ClientAbortException`, `broken pipe` khi ghi response) với số query hoàn thành — chênh lệch lớn là dấu hiệu timeout chain sai.
- `pg_stat_statements` (PERF-02): `max_exec_time` lớn hơn nhiều timeout của client → có query chạy cho "không ai".

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| `statement_timeout` theo role | Áp dụng mọi nơi (app, psql, job) | Một giá trị cho mọi query của role | Mặc định cho role OLTP |
| `SET LOCAL statement_timeout` theo deadline | Chính xác theo ngân sách còn lại | Thêm 1 round-trip mỗi transaction; phải có framework | API có SLA chặt, nhiều bước |
| `setQueryTimeout` (JDBC/Spring) | Chuẩn JDBC, không phụ thuộc DB | Độ phân giải giây; tạo kết nối phụ để gửi cancel | Khi dùng Spring `@Transactional(timeout)` |
| `statement_timeout` ngắn cho migration | Không treo DDL | Migration lớn có thể bị hủy giữa chừng | Dùng `lock_timeout` ngắn + `statement_timeout` dài hơn cho DDL |
| Không đặt timeout | — | Mọi rủi ro ở §3.3 | Chỉ phiên quản trị thủ công (vẫn nên đặt `lock_timeout`) |

**Khi KHÔNG đặt `statement_timeout` ngắn:** batch/ETL, `VACUUM`/`CREATE INDEX CONCURRENTLY`, `pg_dump` — dùng role riêng với giới hạn riêng (hoặc `SET statement_timeout = 0` có chủ đích trong phiên đó).

---

## 7. Cạm bẫy production

1. **`statement_timeout` đặt ở `postgresql.conf` cho mọi người** — triệu chứng: `pg_dump`, `CREATE INDEX`, job bảo trì và migration bị hủy giữa chừng (autovacuum không bị ảnh hưởng). Cách tránh: đặt theo role/database, không đặt toàn cục.
2. **Tin rằng `socketTimeout` hủy query** — triệu chứng: query ma, `active` sessions vẫn cao sau khi app báo timeout. Cách tránh: hủy phía server; `socketTimeout` > `statement_timeout`.
3. **Gateway timeout ngắn hơn app** — triệu chứng: client thấy `504` nhưng đơn hàng vẫn được tạo; client retry → đơn trùng. Cách tránh: gateway > app; idempotency key cho thao tác ghi.
4. **Retry ở mọi tầng** — triệu chứng: sự cố nhỏ biến thành DB quá tải. Cách tránh: retry ở **một** tầng, có backoff + jitter, giới hạn ngân sách retry, chỉ retry lỗi tạm thời (`40001`, `40P01`, `55P03`) và chỉ khi deadline còn đủ.
5. **Transaction aborted sau `57014` không được rollback** — triệu chứng: `25P02 current transaction is aborted, commands ignored until end of transaction block` ở câu tiếp theo. Cách tránh: luôn rollback trong `catch`; framework thường làm việc này.
6. **Hikari `connectionTimeout` 30s mặc định** — triệu chứng: request treo 30s khi pool cạn, thread web cạn theo ([DB-14](../14-connection-pool-sizing/README.md)). Cách tránh: `connectionTimeout` < request deadline.
7. **`idle_in_transaction_session_timeout` quá ngắn với batch** — triệu chứng: batch xử lý file lớn giữa các câu lệnh bị giết phiên. Cách tránh: role riêng, hoặc thiết kế lại để không giữ transaction trong lúc xử lý ở app.

---

## 8. Liên hệ thực tế công việc

- **Tuần này:** vẽ timeout chain thật của một API trong hệ thống JBoss: client (mobile/web) → Nginx/F5 (`proxy_read_timeout`) → JBoss (JTA `default-timeout`, `blocking-timeout-millis`, `query-timeout`) → PostgreSQL (`SHOW statement_timeout` dưới role của app). Đánh dấu chỗ nào **tăng** dần thay vì giảm dần.
- Chạy câu 1 trong `ghost-queries.sql` vào giờ cao điểm: có query nào chạy lâu hơn timeout của client không?
- Kiểm tra xem có chỗ nào gọi HTTP/SOAP trong JTA transaction không (liên hệ E9 của [DB-14](../14-connection-pool-sizing/README.md)) — mỗi chỗ là ứng viên `idle in transaction`.
- Đề xuất `ALTER ROLE ... SET` cho role của app ở môi trường test trước, theo dõi số lỗi `57014`/`55P03` trong một tuần.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Đáp án gợi ý trong [solutions.md](./solutions.md#self-check-từ-readme-9--đáp-án-gợi-ý).

1. Kể 6 loại timeout từ client tới DB; với mỗi loại, nó dừng cái gì và query có còn chạy trên DB không?
2. Vì sao `socketTimeout` để lại query ma còn `setQueryTimeout` thì không? Cơ chế CancelRequest hoạt động thế nào?
3. Client 5s, `statement_timeout` 30s, query 20s: kể 5 hậu quả theo thứ tự.
4. Thiết kế timeout chain cho một API SLA 500ms, client 10s. Giải thích từng con số.
5. Deadline propagation là gì, vì sao dùng `SET LOCAL` mà không dùng `SET`?

---

## 10. Cheatsheet 1 trang

```text
client > gateway > app deadline > (pool connectionTimeout, statement_timeout ≈ deadline còn lại) 
lock_timeout ≤ statement_timeout        socketTimeout > statement_timeout (chỉ là lưới cuối)
idle_in_transaction_session_timeout: lưới an toàn cho khóa
```

| Lỗi | Nghĩa |
| :--- | :--- |
| `57014 ... statement timeout` | `statement_timeout` hủy query (server) |
| `57014 ... user request` | `setQueryTimeout`/`pg_cancel_backend` hủy query |
| `55P03 ... lock timeout` | chờ khóa quá `lock_timeout` |
| `08006 I/O error` | connection chết: `idle_in_tx` timeout, `socketTimeout`, mạng, `pg_terminate_backend` |
| `08001 Connection attempt timed out` | `loginTimeout`/`connectTimeout` |
| `25P02 transaction is aborted` | quên rollback sau lỗi |

- Hủy phía server (statement_timeout / cancel) mới dừng được công việc trên DB.
- Đặt timeout DB theo **role**, không toàn cục; role báo cáo/batch có giới hạn riêng.
- Retry ở một tầng, chỉ khi còn deadline.

---

## 11. Tài liệu tham khảo

- [PostgreSQL Docs — 20.11 Client Connection Defaults (`statement_timeout`, `lock_timeout`, `idle_in_transaction_session_timeout`)](https://www.postgresql.org/docs/current/runtime-config-client.html) (§3.1).
- [PostgreSQL Docs — 20.3 Connections (`client_connection_check_interval`, PG 14+)](https://www.postgresql.org/docs/current/runtime-config-connection.html) (§3.1).
- [PostgreSQL Docs — 55.2.8 Canceling Requests in Progress (CancelRequest)](https://www.postgresql.org/docs/current/protocol-flow.html#PROTOCOL-FLOW-CANCELING-REQUESTS) (§3.1).
- [PostgreSQL Docs — 9.28.2 Server Signaling Functions (`pg_cancel_backend`, `pg_terminate_backend`)](https://www.postgresql.org/docs/current/functions-admin.html) (§5).
- [pgJDBC — Connection parameters (`socketTimeout`, `connectTimeout`, `loginTimeout`, `options`)](https://jdbc.postgresql.org/documentation/use/) (§3.1, §4.1).
- [HikariCP README — `connectionTimeout`](https://github.com/brettwooldridge/HikariCP#gear-configuration-knobs-baby) (§3.4).
- Google SRE Book — *Handling Overload* & *Addressing Cascading Failures* (deadline propagation, retry budget) (§3.3, §3.4).
- Marc Brooker (AWS) — *Timeouts, retries, and backoff with jitter* (Amazon Builders' Library) (§7).
- Spring Framework Docs — `@Transactional(timeout)` (§4.1); Narayana/WildFly docs — transaction reaper (§4.2).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
