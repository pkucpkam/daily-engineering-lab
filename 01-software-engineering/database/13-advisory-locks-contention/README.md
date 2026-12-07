---
id: DB-13
title: "Advisory locks & lock contention"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-12]
related_lessons: [DB-12, DB-14, DB-15]
related_existing: [01-software-engineering/concept-decisions/redis-lock-vs-db-lock.md]
last_updated: 2026-12-07
---

# DB-13 · Advisory locks & lock contention

> **TL;DR** — Khi "cả hệ thống treo", thủ phạm hiếm khi là query chậm nhất mà là **gốc của một chuỗi chờ khóa** — thường là một phiên *idle in transaction*. PG xếp hàng khóa gần FIFO: một `ALTER TABLE` đứng chờ phía sau transaction dài sẽ khiến **mọi `SELECT` đến sau xếp hàng sau nó** — lab tái hiện 1 phiên idle chặn **51 phiên**. Tìm gốc bằng `pg_blocking_pids()` + CTE đệ quy; phòng bằng `lock_timeout` cho DDL (lab: `200ms` → `0` phiên bị chặn) và `idle_in_transaction_session_timeout`. **Advisory lock** là khóa do ứng dụng tự đặt tên (một số `bigint`), không gắn với dòng nào; mức *session* **không nhả khi commit/rollback**, mức *xact* thì có; nó nằm trong bảng khóa chung nên **có giới hạn** (lab: ~34.000 khóa là `out of shared memory`) — khác hẳn row lock.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-12](../12-row-locks-skip-locked/README.md) |

**Phạm vi bắt buộc**
- pg_advisory_lock (session vs xact)
- pg_locks, pg_stat_activity
- lock_timeout
- tìm blocking chain

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Tìm query đang block 50 query khác thế nào?
- Advisory lock khác row lock ra sao?

**Ý tưởng lab / demo**
- Tạo chuỗi blocking và truy vết bằng pg_blocking_pids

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

**10:00 thứ Ba, deploy bản mới.** Migration Flyway chạy `ALTER TABLE accounts ADD COLUMN note TEXT` — thao tác "chỉ mất vài mili-giây". 10:00:03, dashboard API đỏ rực: p99 từ `80ms` lên `30s`, pool cạn, load balancer trả 502. CPU DB `5%`. Không có query nào chậm. 10:04, ai đó restart app → hết.

Nguyên nhân thật: lúc 09:58 một nhân viên mở báo cáo trên tool BI, tool đó `BEGIN; SELECT ... FROM accounts` rồi giữ transaction mở. `ALTER TABLE` cần khóa độc quyền → chờ transaction BI. Và **mọi `SELECT` của API đến sau phải xếp hàng sau `ALTER`**. Một phiên idle + một DDL vô hại = toàn bộ API đứng. Lab `[5a]` tái hiện đúng cảnh đó: **50/50 reader bị chặn**, cây blocking có **1 gốc, 51 nạn nhân**.

Bài này trả lời hai việc: (1) khi sự cố xảy ra, **tìm gốc trong 1 phút**; (2) hiểu đủ về các loại khóa — kể cả **advisory lock** mà ứng dụng tự đặt — để không tự tạo ra sự cố đó.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: hàng người trước cửa phòng họp.** Mỗi người cầm một loại vé: "vào đọc" (`ACCESS SHARE`), "vào sửa bàn ghế" (`ACCESS EXCLUSIVE`)... Người gác cửa có hai luật:
1. Chỉ cho vào nếu vé của bạn không xung đột với **người đang ở trong phòng**.
2. **Và** không xung đột với **người đang đứng xếp hàng trước bạn** — để người cầm vé "sửa bàn ghế" không bị bỏ đói mãi.

Luật 2 là thứ gây ra sự cố: người cầm vé "đọc" có thể vào ngay vì trong phòng chỉ có người đọc, nhưng phía trước họ là người cầm vé "sửa" đang chờ → họ cũng phải chờ.

```mermaid
flowchart RL
    T0["T0 · idle in transaction<br/>GIỮ AccessShareLock"]
    DDL["ALTER TABLE<br/>CHỜ AccessExclusiveLock<br/>(xung đột với T0 — hard block)"]
    R1["SELECT #1<br/>CHỜ AccessShareLock<br/>(xung đột với ALTER đứng trước — soft block)"]
    R2["SELECT #2"]
    RN["... SELECT #50"]
    DDL -- "pg_blocking_pids = {T0}" --> T0
    R1 -- "{ALTER}" --> DDL
    R2 -- "{ALTER}" --> DDL
    RN -- "{ALTER}" --> DDL
    style T0 fill:#ffd6d6,stroke:#c00
```

**Chỗ ẩn dụ không còn đúng:**
1. Có nhiều "phòng" chồng nhau: khóa cấp bảng (heavyweight lock trong bộ nhớ chung), khóa dòng (ghi trong tuple, [DB-12](../12-row-locks-skip-locked/README.md)), advisory lock (cùng bộ nhớ với khóa bảng nhưng tên do app đặt), và các lightweight lock nội bộ (`LWLock`) không bao giờ hiện trong `pg_locks`.
2. Gác cửa không xếp hàng tuyệt đối FIFO — PG có thể cho một yêu cầu "nhảy hàng" trong vài trường hợp (ví dụ phiên đã giữ một khóa trên cùng đối tượng), nhưng trong thực tế vận hành, hãy coi nó là FIFO.

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Ba tầng khóa trong PostgreSQL

| Tầng | Lưu ở đâu | Thấy ở đâu | Ví dụ | Giới hạn số lượng |
| :--- | :--- | :--- | :--- | :--- |
| **Heavyweight lock** (khóa bảng, khóa đối tượng, khóa xid, **advisory**) | Bảng băm trong shared memory (lock manager) | `pg_locks` | `AccessShareLock` của `SELECT`, `AccessExclusiveLock` của `ALTER`, `pg_advisory_lock(42)` | **Có**: ≈ `max_locks_per_transaction × (max_connections + max_prepared_transactions)` |
| **Row lock** | `xmax` + infomask trong tuple; MultiXact | `pgrowlocks`, `xmax` | `FOR UPDATE`, `UPDATE` | Không giới hạn (nhưng mỗi khóa = ghi page) |
| **LWLock / spinlock** | Shared memory, nội bộ | `pg_stat_activity.wait_event_type = 'LWLock'` | `WALWrite`, `BufferMapping`, `lock_manager` | Cố định |

### 3.2 Khóa cấp bảng: 8 mức và những xung đột hay gây sự cố

PG có 8 mức khóa bảng. Không cần thuộc cả ma trận 8×8 — cần nhớ **ai lấy gì** và **cặp nào hay gây chuyện**:

| Mức | Ai lấy | Xung đột đáng nhớ |
| :--- | :--- | :--- |
| `ACCESS SHARE` | `SELECT` | **chỉ** với `ACCESS EXCLUSIVE` |
| `ROW SHARE` | `SELECT ... FOR UPDATE/SHARE` | `EXCLUSIVE`, `ACCESS EXCLUSIVE` |
| `ROW EXCLUSIVE` | `INSERT`, `UPDATE`, `DELETE`, `MERGE` | `SHARE` (→ `CREATE INDEX` thường chặn ghi), ... |
| `SHARE UPDATE EXCLUSIVE` | `VACUUM` (không FULL), `ANALYZE`, `CREATE INDEX CONCURRENTLY`, một số `ALTER TABLE` | chính nó (2 VACUUM không chạy song song trên 1 bảng) |
| `SHARE` | `CREATE INDEX` (không CONCURRENTLY) | `ROW EXCLUSIVE` → **chặn mọi ghi** trong lúc build index |
| `SHARE ROW EXCLUSIVE` | `CREATE TRIGGER`, một số `ALTER TABLE` | ghi + chính nó |
| `EXCLUSIVE` | `REFRESH MATERIALIZED VIEW CONCURRENTLY` | mọi thứ trừ `ACCESS SHARE` |
| `ACCESS EXCLUSIVE` | đa số `ALTER TABLE`, `DROP`, `TRUNCATE`, `VACUUM FULL`, `CLUSTER`, `LOCK TABLE` (mặc định) | **mọi thứ, kể cả `SELECT`** |

Hai quy tắc vận hành rút ra:
- **Mọi DDL lấy `ACCESS EXCLUSIVE` phải có `lock_timeout`** — dù bản thân nó chạy nhanh.
- **Build index trên bảng đang có ghi: `CREATE INDEX CONCURRENTLY`** (khóa `SHARE UPDATE EXCLUSIVE`, không chặn ghi; đổi lại chậm hơn, không chạy được trong transaction block, có thể để lại index `INVALID` nếu thất bại).

Khóa bảng được giữ **tới cuối transaction**, không phải tới cuối câu lệnh. `T0` trong ví dụ chỉ chạy một `SELECT` xong từ lâu, nhưng vì transaction chưa kết thúc, `AccessShareLock` vẫn còn.

### 3.3 Hàng đợi khóa và "soft block"

Khi một yêu cầu khóa không được cấp ngay, nó vào **wait queue** của đối tượng đó. Yêu cầu mới được cấp chỉ khi tương thích với (a) mọi khóa đang được giữ **và** (b) mọi yêu cầu đang chờ **phía trước** nó. Điều kiện (b) chống *starvation*: nếu không có nó, một luồng `SELECT` liên tục sẽ khiến `ALTER TABLE` chờ vĩnh viễn.

`pg_blocking_pids(pid)` phản ánh đúng hai loại:
- **Hard block:** pid khác *đang giữ* khóa xung đột (`ALTER` bị `T0` chặn).
- **Soft block:** pid khác *đang chờ* một khóa xung đột và *đứng trước* trong hàng (`SELECT` bị `ALTER` chặn).

Lab `[5a]`, 50 reader, cây blocking từ CTE đệ quy:

```text
readersBlocked=50 readerAvgWaitMs=1225 ddl=OK
tree: {root=T0(idle tx), blocked_total=51, max_depth=2, root_state=idle in transaction,
       root_query=SELECT count(*) FROM accounts}
```

`root_query` là câu **cuối cùng** phiên gốc đã chạy — một `SELECT count(*)` hoàn toàn vô hại. Đây là lý do "tìm query chậm nhất" không bao giờ tìm ra gốc: gốc không chạy gì cả.

### 3.4 Tìm query đang block 50 query khác (Câu hỏi sâu #1)

**Bước 1 — Xác nhận đây là sự cố khóa**, không phải CPU/IO:

```sql
SELECT wait_event_type, wait_event, count(*)
FROM pg_stat_activity WHERE state = 'active'
GROUP BY 1, 2 ORDER BY 3 DESC;
-- Nhiều dòng wait_event_type = 'Lock' (relation / transactionid / tuple / advisory) → sự cố khóa
```

**Bước 2 — Dựng cây, tìm gốc** (file [`scripts/blocking-tree.sql`](./lab/scripts/blocking-tree.sql)):

```sql
WITH RECURSIVE edges AS (
    SELECT a.pid, b.blocker
    FROM pg_stat_activity a
    CROSS JOIN LATERAL unnest(pg_blocking_pids(a.pid)) AS b(blocker)
),
tree AS (
    SELECT e.blocker AS root, e.pid, 1 AS depth
    FROM edges e WHERE e.blocker NOT IN (SELECT pid FROM edges)   -- gốc: chặn người khác, không bị ai chặn
    UNION
    SELECT t.root, e.pid, t.depth + 1 FROM tree t JOIN edges e ON e.blocker = t.pid
)
SELECT t.root, count(DISTINCT t.pid) AS blocked_total, max(t.depth) AS max_depth,
       r.state, now() - r.xact_start AS xact_age, r.application_name, r.client_addr,
       left(r.query, 100) AS last_query
FROM tree t JOIN pg_stat_activity r ON r.pid = t.root
GROUP BY 1, r.state, r.xact_start, r.application_name, r.client_addr, r.query
ORDER BY blocked_total DESC;
```

Vì sao cần đệ quy: chuỗi blocking có độ sâu > 1 (row lock queue ở DB-12: `T3 → T2 → T1`; DDL pile-up: `SELECT → ALTER → T0`). Nhìn `pg_blocking_pids` một tầng sẽ chỉ thấy `ALTER` — và bạn sẽ kill nhầm migration.

**Bước 3 — Đọc thông tin gốc để quyết định:**

| `state` của gốc | Nghĩa | Hành động |
| :--- | :--- | :--- |
| `idle in transaction` | App mở tx rồi không làm gì (chờ I/O ngoài, rò connection, người dùng tool SQL) | `pg_terminate_backend(pid)` — `pg_cancel_backend` không có tác dụng vì không có câu lệnh nào đang chạy |
| `active` | Đang chạy câu lệnh dài (batch, report, migration) | Cân nhắc `pg_cancel_backend(pid)` — hủy câu lệnh, giữ phiên |
| `idle in transaction (aborted)` | Tx đã lỗi nhưng app chưa rollback | Terminate; sửa code xử lý lỗi |

**Bước 4 — Ghi lại bằng chứng trước khi kill** (pid, `application_name`, `client_addr`, `xact_start`, `query`) — bạn cần chúng cho post-mortem.

**Bước 5 — Phòng ngừa** (§3.6).

> `pg_blocking_pids()` cần truy cập độc quyền ngắn vào trạng thái chung của lock manager — PG Docs cảnh báo gọi quá thường xuyên có thể ảnh hưởng hiệu năng. Dùng khi điều tra, không đặt vào exporter scrape mỗi giây trên hệ thống lớn.

### 3.5 Advisory lock: cơ chế

Advisory lock là heavyweight lock trên một **đối tượng ảo** do ứng dụng đặt tên bằng một số `bigint` (hoặc cặp `int, int`). PG không biết nó bảo vệ cái gì — "advisory" nghĩa là *chỉ có tác dụng nếu mọi bên tự giác xin cùng một khóa*.

| Hàm | Mức | Chờ? |
| :--- | :--- | :--- |
| `pg_advisory_lock(k)` / `pg_advisory_unlock(k)` | session | chờ |
| `pg_try_advisory_lock(k)` | session | không — trả `true/false` |
| `pg_advisory_xact_lock(k)` | transaction | chờ |
| `pg_try_advisory_xact_lock(k)` | transaction | không |
| `*_shared(k)` | biến thể chia sẻ (nhiều người giữ cùng lúc, loại trừ bản exclusive) | |
| `pg_advisory_unlock_all()` | nhả mọi session lock của phiên | |

Bốn đặc điểm, đều đã đo trong lab `[1]`–`[4]`:

1. **Session lock không quan tâm transaction.** Lấy trong transaction rồi `ROLLBACK` → **vẫn giữ** (`sessionHeldAfterRollback=true`). Chỉ nhả khi `unlock` hoặc phiên đóng.
2. **Xact lock tự nhả** ở `COMMIT`/`ROLLBACK` (`xactHeldAfterCommit=false`) và không có hàm unlock riêng.
3. **Reentrant có đếm.** Lock 2 lần phải unlock 2 lần (`heldAfterOneUnlockOfTwo=true`); `pg_locks` vẫn chỉ 1 dòng.
4. **Có giới hạn số lượng.** Nằm chung bảng khóa với khóa bảng → khi đầy: `ERROR 53200: out of shared memory, HINT: You might need to increase max_locks_per_transaction`. Lab `[4]`: `max_locks_per_transaction=64`, `max_connections=300` (cấu hình của embedded PG) → con số danh nghĩa `64 × 300 = 19.200`; thực tế một transaction lấy được `34.112` khóa trước khi lỗi vì bảng băm trong shared memory được cấp phát dư *(phần dư chính xác phụ thuộc phiên bản/cấu hình — cần kiểm chứng trên server của bạn)*. Điểm cần nhớ: **hữu hạn và dùng chung cho cả cluster** — một job lấy 30.000 advisory lock có thể làm các phiên khác không lấy nổi khóa bảng.

Trong `pg_locks`: `locktype = 'advisory'`, khóa `bigint` được tách thành `classid` (32 bit cao) + `objid` (32 bit thấp), `objsubid = 1`; khóa hai `int` có `classid = key1, objid = key2, objsubid = 2`.

### 3.6 Advisory lock khác row lock ra sao? (Câu hỏi sâu #2)

| Tiêu chí | Row lock (`FOR UPDATE`...) | Advisory lock |
| :--- | :--- | :--- |
| Gắn với | Một tuple cụ thể đang tồn tại | Một số do app tự quy ước — **không cần dòng nào tồn tại** |
| Ai tôn trọng | Mọi câu SQL ghi vào dòng đó (DB ép buộc) | Chỉ code nào chủ động xin cùng khóa (tự giác) |
| Lưu ở | Tuple header (`xmax`) — ghi page, sinh WAL | Shared memory — không ghi page, không WAL |
| Số lượng | Không giới hạn | Giới hạn bởi bảng khóa chung |
| Thời gian sống | Tới cuối transaction | Session: tới khi unlock/đóng phiên · Xact: tới cuối transaction |
| Thấy ở | `pgrowlocks`, `xmax`; `pg_locks` chỉ thấy người *chờ* | `pg_locks` (`locktype = 'advisory'`) |
| Mức | 4 mức (KEY SHARE … UPDATE) | exclusive / shared |
| MVCC | Có tương tác (EPQ, 40001 ở RR) | Không liên quan MVCC |
| Replica | Không lấy được trên hot standby (cần ghi tuple) | **Dùng được** trên hot standby (PG Docs: advisory lock hoạt động bình thường khi recovery vì không được WAL-log) — nhưng khóa trên standby và trên primary **độc lập**, không loại trừ nhau |

**Khi nào dùng advisory lock:**
- **Mutex cho thứ không có dòng nào để khóa:** cấp số hóa đơn tuần tự theo khách hàng khi khách chưa có hóa đơn nào (lời giải E7), "chỉ một tiến trình import file X tại một thời điểm".
- **Singleton job trên nhiều node:** `pg_try_advisory_xact_lock(42)` — node nào lấy được thì chạy, các node khác bỏ qua ngay. Lab `[2]`: 8 node, đúng **1** node chạy.
- **Khóa migration** (Flyway/Liquibase dùng advisory lock để hai instance không chạy migration cùng lúc).

**Khi nào không dùng:** khi đã có dòng để khóa (row lock rõ ràng hơn và được DB ép buộc); khi cần khóa qua nhiều DB/dịch vụ (xem [redis-lock-vs-db-lock.md](../../concept-decisions/redis-lock-vs-db-lock.md)); khi dùng PgBouncer ở chế độ *transaction pooling* với session lock (phiên server bị chia sẻ giữa nhiều client → khóa "rơi" sang client khác).

### 3.7 Contention: khi khóa đúng nhưng vẫn chậm

Không phải mọi sự cố khóa đều do bug. **Lock contention** là khi nhiều transaction *hợp lệ* cùng cần một khóa — thông lượng bị giới hạn bởi `1 / thời gian giữ khóa`:

- Một dòng "tổng số dư toàn hệ thống" được `UPDATE` trong mọi giao dịch: giữ khóa 2ms → trần lý thuyết **500 tx/s** cho cả hệ thống, bất kể bao nhiêu CPU.
- Một advisory lock "import" giữ 30 giây → mọi request import khác xếp hàng.

Cách giảm: rút ngắn thời gian giữ khóa (đưa I/O ngoài ra khỏi transaction, khóa muộn nhất có thể), chia nhỏ khóa (shard bộ đếm thành N dòng rồi `SUM`), hoặc đổi thiết kế (append-only + tổng hợp định kỳ). Chi tiết định lượng sẽ gặp lại ở Little's Law (PERF-03).

---

## 4. Code minh họa

### 4.1 Sai và đúng

```java
// ❌ SAI: session advisory lock + exception → khóa rò theo connection về pool (lab [3])
stmt.execute("SELECT pg_advisory_lock(42)");
runImport();                                   // ném exception
stmt.execute("SELECT pg_advisory_unlock(42)"); // không bao giờ chạy tới

// ✅ ĐÚNG 1: xact lock — tự nhả ở commit/rollback, không thể rò
conn.setAutoCommit(false);
stmt.execute("SELECT pg_advisory_xact_lock(42)");
runImportInSameTx(conn);
conn.commit();

// ✅ ĐÚNG 2: buộc phải dùng session lock (job dài nhiều transaction) → finally + kiểm tra kết quả unlock
boolean got = queryBool("SELECT pg_try_advisory_lock(42)");
if (!got) return;                               // node khác đang chạy
try { runLongImport(); }
finally { queryBool("SELECT pg_advisory_unlock(42)"); }

// ❌ SAI: khóa theo chuỗi bằng hashCode của Java — va chạm và khác nhau giữa các ngôn ngữ/phiên bản
stmt.execute("SELECT pg_advisory_lock(" + ("invoice:" + id).hashCode() + ")");
// ✅ ĐÚNG: khóa 2 int (namespace, id) — không va chạm giữa các loại tài nguyên
stmt.execute("SELECT pg_advisory_xact_lock(1001, " + customerId + ")");   // 1001 = INVOICE

// ❌ SAI: migration không giới hạn chờ
stmt.execute("ALTER TABLE accounts ADD COLUMN note TEXT");
// ✅ ĐÚNG: fail nhanh rồi retry ngoài giờ cao điểm
stmt.execute("SET lock_timeout = '2s'");
stmt.execute("ALTER TABLE accounts ADD COLUMN note TEXT");   // 55P03 nếu không lấy được khóa trong 2s
```

Code lab: [`AdvisoryLocksLab.java`](./lab/src/main/java/lab/database/advisory/AdvisoryLocksLab.java).

### 4.2 Legacy corner (Java 7 / JBoss AS 7 / JDBC thuần)

- **Datasource của JBoss không tự `DISCARD ALL`** khi trả connection về pool. Session advisory lock, `SET` (không `LOCAL`), prepared statement, temp table đều sống sót sang request kế tiếp. Lab `[3]`: connection "bẩn" giữ khóa → connection khác **không bao giờ** lấy được khóa, trong khi request tình cờ nhận lại đúng connection đó lại lấy được (reentrant) — lỗi kiểu "lúc được lúc không" rất khó debug. Nếu bắt buộc dùng session lock, cấu hình câu reset trong `<validation>`/check SQL hoặc dùng xact lock.
- **Quartz clustered trên JBoss** dùng row lock trên `QRTZ_LOCKS`, không phải advisory lock; nhưng "singleton job" tự viết trong EJB `@Schedule` trên nhiều node thì nên dùng `pg_try_advisory_xact_lock`.
- **Oracle/DB2:** tương đương advisory lock là `DBMS_LOCK.REQUEST` (Oracle) — cũng có chế độ giữ qua commit (`release_on_commit => FALSE`). DB2 không có tương đương trực tiếp; thường dùng bảng mutex + `SELECT ... FOR UPDATE`.

---

## 5. Quan sát & đo đạc

**Ảnh chụp nhanh tình trạng chờ khóa:**

```sql
SELECT pid, state, wait_event_type, wait_event, pg_blocking_pids(pid) AS blocked_by,
       now() - xact_start AS xact_age, now() - query_start AS query_age, left(query, 60)
FROM pg_stat_activity
WHERE datname = current_database()
ORDER BY xact_start NULLS LAST;
```

**Khóa đang chờ, theo đối tượng:**

```sql
SELECT locktype, relation::regclass, mode, count(*) AS waiters
FROM pg_locks WHERE NOT granted
GROUP BY 1, 2, 3 ORDER BY waiters DESC;
```

**Advisory lock đang giữ:**

```sql
SELECT pid, classid, objid, objsubid, mode, granted
FROM pg_locks WHERE locktype = 'advisory';
```

**Log mọi lần chờ khóa > `deadlock_timeout`:** `log_lock_waits = on` (lab Docker đã bật). Log có dạng:

```text
LOG:  process 812 still waiting for AccessExclusiveLock on relation 16384 of database 5 after 1000.123 ms
DETAIL:  Process holding the lock: 790. Wait queue: 812, 815, 817, ...
```

`Wait queue` trong log chính là hàng đợi của §3.3.

**Các timeout liên quan** (chi tiết ở [DB-15](../15-timeout-chain/README.md)):

| Tham số | Giới hạn | Gợi ý |
| :--- | :--- | :--- |
| `lock_timeout` | Thời gian chờ **một** lần xin khóa | `SET` cho migration (2–5s); `SET LOCAL` cho request online |
| `statement_timeout` | Tổng thời gian một câu lệnh | Theo SLA endpoint |
| `idle_in_transaction_session_timeout` | Phiên idle trong transaction | 30–120s ở cấp role/database của app |

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Row lock (`FOR UPDATE`) | DB ép buộc với mọi người ghi; không giới hạn số | Cần dòng tồn tại; ghi page | Bảo vệ dữ liệu của một dòng cụ thể |
| Advisory **xact** lock | Không rò; không cần dòng; rẻ (không WAL) | Tự giác; giới hạn số lượng; phải trong 1 transaction | Mutex theo khóa nghiệp vụ trong 1 transaction |
| Advisory **session** lock | Giữ qua nhiều transaction | **Rò** nếu quên unlock; nguy hiểm với PgBouncer transaction mode | Job dài nhiều bước, singleton process, migration |
| Bảng mutex + `FOR UPDATE` | Thấy được bằng SQL, có thể thêm cột (owner, since) | Ghi page, cần dọn | Cần audit "ai đang giữ khóa, từ khi nào" |
| Distributed lock ngoài DB (Redis/ZooKeeper) | Khóa qua nhiều hệ thống | Thêm hạ tầng, khó đúng (lease, fencing token) | Tài nguyên không nằm trong 1 DB |

---

## 7. Cạm bẫy production

1. **DDL kéo sập API** — triệu chứng: deploy xong, mọi query treo, CPU DB thấp; `wait_event = relation`. Nguyên nhân: `ALTER` chờ sau transaction dài, mọi query đến sau xếp hàng sau `ALTER` (lab `[5a]`). Cách tránh: `SET lock_timeout = '2s'` + retry cho mọi migration (lab `[5b]`: ALTER nhận `55P03`, `0` reader bị chặn, reader trung bình `2ms`).
2. **Kill nhầm nạn nhân** — triệu chứng: kill phiên `ALTER` (vì nó "đứng đầu"), một lúc sau lại treo. Nguyên nhân: chỉ nhìn một tầng `pg_blocking_pids`. Cách tránh: luôn dựng cây đệ quy, tìm phiên không bị ai chặn.
3. **`pg_cancel_backend` không giải phóng phiên idle** — triệu chứng: đã "kill" mà khóa vẫn còn. Nguyên nhân: cancel chỉ hủy câu lệnh đang chạy; phiên `idle in transaction` không có câu nào. Cách tránh: `pg_terminate_backend`.
4. **Session advisory lock rò qua pool** — triệu chứng: singleton job "lúc chạy lúc không", có node không bao giờ chạy được. Nguyên nhân: exception trước unlock; connection mang khóa về pool (lab `[3]`). Cách tránh: xact lock; `finally`; reset connection khi trả pool.
5. **Advisory lock với PgBouncer transaction pooling** — triệu chứng: khóa "biến mất" hoặc bị client khác giữ. Nguyên nhân: session lock gắn với *server connection*, mà server connection được chia cho nhiều client giữa các transaction. Cách tránh: chỉ dùng xact lock qua PgBouncer transaction mode.
6. **Lấy advisory lock trong query có `LIMIT`/`WHERE` phức tạp** — triệu chứng: khóa nhiều hơn số dòng trả về, không bao giờ được unlock. Nguyên nhân: `SELECT pg_advisory_lock(id) FROM t WHERE ... LIMIT 100` — PG Docs cảnh báo hàm có thể được gọi cho dòng bị loại bỏ trước khi `LIMIT` áp dụng. Cách tránh: chọn id trong subquery trước, khóa ở query ngoài.
7. **Hết bảng khóa** — triệu chứng: `out of shared memory` ở các phiên không liên quan. Nguyên nhân: một job lấy hàng chục nghìn advisory lock (hoặc một transaction chạm vào hàng nghìn partition). Cách tránh: khóa theo lô, tăng `max_locks_per_transaction` có chủ đích (cần restart).

---

## 8. Liên hệ thực tế công việc

- **Tuần này:** chuẩn bị sẵn [`scripts/blocking-tree.sql`](./lab/scripts/blocking-tree.sql) trong bộ công cụ trực sự cố. Chạy thử trên môi trường test khi có người đang giữ transaction để quen output.
- Kiểm tra cấu hình `idle_in_transaction_session_timeout` của DB công ty (thường là `0` = tắt). Đề xuất bật ở cấp role của ứng dụng: `ALTER ROLE app_user SET idle_in_transaction_session_timeout = '60s'`.
- Rà quy trình deploy: migration có `lock_timeout` chưa? Có chạy `CREATE INDEX` thường trên bảng lớn không?
- Liệt kê các "job chỉ được chạy 1 bản" trên cluster JBoss: chúng được bảo vệ bằng gì? Nếu bằng cờ trong bảng (`UPDATE flag SET running = 1`), điều gì xảy ra khi node chết giữa chừng?

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Đáp án gợi ý trong [solutions.md](./solutions.md#self-check-từ-readme-9--đáp-án-gợi-ý).

1. Vì sao một `SELECT` thường có thể bị chặn bởi `ALTER TABLE` *chưa được cấp khóa*? Vẽ hàng đợi.
2. Mô tả quy trình 5 bước tìm và xử lý gốc khi 50 query đang treo. Vì sao cần CTE đệ quy?
3. `pg_cancel_backend` và `pg_terminate_backend` khác nhau thế nào? Khi nào cái đầu vô tác dụng?
4. So sánh advisory lock và row lock theo 5 tiêu chí. Cho 2 tình huống mỗi loại phù hợp hơn.
5. Session advisory lock rò qua connection pool như thế nào? Hai cách phòng tránh.

---

## 10. Cheatsheet 1 trang

```text
Gốc blocking = phiên chặn người khác nhưng không bị ai chặn  → CTE đệ quy trên pg_blocking_pids()
idle in transaction           → pg_terminate_backend(pid)
active (câu lệnh dài)         → pg_cancel_backend(pid)
```

- Khóa bảng giữ **tới cuối transaction**. `SELECT` (ACCESS SHARE) chỉ xung đột với ACCESS EXCLUSIVE (ALTER/DROP/TRUNCATE/VACUUM FULL).
- Hàng đợi gần FIFO: yêu cầu mới phải tương thích với cả **người giữ** và **người chờ phía trước** → DDL chờ = mọi query chờ.
- DDL: `SET lock_timeout = '2s'` + retry · index: `CREATE INDEX CONCURRENTLY`.
- `idle_in_transaction_session_timeout` ở cấp role app.
- Advisory: `pg_advisory_xact_lock(k)` (an toàn) · `pg_try_advisory_lock(k)` (singleton) · session lock nhớ `unlock` trong `finally`, reentrant có đếm.
- Advisory nằm trong bảng khóa chung → hữu hạn (`53200 out of shared memory`); row lock thì không.
- Khóa theo tên: `pg_advisory_xact_lock(namespace_int, id_int)` thay vì hash chuỗi.
- `log_lock_waits = on` → log có `Wait queue: ...`.

---

## 11. Tài liệu tham khảo

- [PostgreSQL Docs — 13.3 Explicit Locking](https://www.postgresql.org/docs/current/explicit-locking.html) — 8 mức khóa bảng, ma trận xung đột, advisory lock, cảnh báo `LIMIT` (§3.2, §3.5, §7).
- [PostgreSQL Docs — 9.27 System Information Functions (`pg_blocking_pids`)](https://www.postgresql.org/docs/current/functions-info.html) — hard/soft block, cảnh báo hiệu năng (§3.3, §3.4).
- [PostgreSQL Docs — 9.28.10 Advisory Lock Functions](https://www.postgresql.org/docs/current/functions-admin.html#FUNCTIONS-ADVISORY-LOCKS) (§3.5).
- [PostgreSQL Docs — 54.12 `pg_locks`](https://www.postgresql.org/docs/current/view-pg-locks.html) — cách advisory key hiện trong `classid/objid/objsubid` (§3.5).
- [PostgreSQL Docs — 20.12 Lock Management](https://www.postgresql.org/docs/current/runtime-config-locks.html) — `max_locks_per_transaction`, `deadlock_timeout`, `log_lock_waits` (§3.5, §5).
- [PostgreSQL Docs — 20.11 Client Connection Defaults](https://www.postgresql.org/docs/current/runtime-config-client.html) — `lock_timeout`, `statement_timeout`, `idle_in_transaction_session_timeout` (§5).
- Source PG: [`src/backend/storage/lmgr/README`](https://github.com/postgres/postgres/blob/master/src/backend/storage/lmgr/README) — lock manager, wait queue, deadlock detection (§3.3).
- [PostgreSQL Wiki — Lock Monitoring](https://wiki.postgresql.org/wiki/Lock_Monitoring) — các truy vấn giám sát khóa.
- GoCardless Engineering blog — *Zero-downtime Postgres migrations: the hard parts* (2015) — sự cố DDL pile-up thật và `lock_timeout` (§1, §7).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
