---
id: DB-14
title: "Connection pool: HikariCP sizing & exhaustion"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-13]
related_lessons: [DB-13, DB-15, CONC-04]
related_existing: [01-software-engineering/concept-decisions/connection-pool-sizing.md, 00-foundations/code-reading/02-hikaricp-walkthrough/README.md]
last_updated: 2026-12-07
---

# DB-14 · Connection pool: HikariCP sizing & exhaustion

> **TL;DR** — Mỗi connection PostgreSQL là **một process** riêng ở server; mở mới tốn hàng chục mili-giây (lab: `26ms` trên Windows) còn mượn từ pool chỉ `~3µs`. Kích thước pool đúng **không phải** "càng lớn càng an toàn": khi DB đã bão hòa CPU, thêm connection không tăng thông lượng mà chỉ làm **từng query chậm đi** — lab: CPU-bound đạt trần `~136 req/s` từ pool `12` (= số logical core), pool `200` vẫn `130 req/s` nhưng p50 từ `86ms` lên `1.491ms`. Ngược lại, nếu query chủ yếu **chờ** (I/O, khóa, `pg_sleep`), thông lượng tăng gần tuyến tính theo pool. Công thức khởi điểm: `connections ≈ (số core × 2) + số đĩa hiệu dụng`, rồi kiểm bằng **Little's Law**: `connections cần = throughput × thời gian giữ connection`. **Pool exhaustion** nhìn từ app là timeout hàng loạt (`Connection is not available, request timed out after 504ms (total=5, active=5, idle=0, waiting=25)`), nhìn từ DB lại thấy **chỉ 5 phiên đang ngủ** — DB trông rất rảnh.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-13](../13-advisory-locks-contention/README.md) |

**Phạm vi bắt buộc**
- chi phí 1 connection PG (process)
- công thức sizing
- pool exhaustion
- connectionTimeout
- leak detection
- PgBouncer

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao pool 200 thường chậm hơn pool 20?
- Triệu chứng pool exhaustion nhìn từ app và DB?

**Ý tưởng lab / demo**
- Load test với pool 5/20/100/200, vẽ throughput & p99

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

Ba tình huống thường gặp:

1. **"Tăng pool lên cho chắc".** Hệ thống chậm giờ cao điểm, có người tăng `maximumPoolSize` từ `20` lên `200` trên 10 instance → 2.000 connection tới một PG có 16 core, `max_connections = 2000`. Kết quả: DB CPU 100%, mọi query chậm gấp nhiều lần, thông lượng **giảm**.
2. **"Pool cạn nhưng DB rảnh".** API timeout hàng loạt, log đầy `SQLTransientConnectionException`. DBA mở dashboard: CPU `8%`, chỉ có 20 phiên, phần lớn `idle in transaction`. Mỗi bên đổ lỗi cho bên kia.
3. **Rò connection.** Sau 3 ngày chạy, app treo; restart thì chạy lại 3 ngày. Một nhánh `return` sớm trong DAO quên `close()`.

Hai câu hỏi trung tâm của bài: **pool bao nhiêu là đúng** và **khi pool cạn thì nhìn vào đâu**.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: quầy giao dịch ngân hàng.** DB server có `N` nhân viên thật (CPU core) và một số người phụ việc chờ kho (đĩa). Connection pool là **số quầy mở**. Thread của app là **khách hàng**.

- Mở thêm quầy khi nhân viên đã bận hết **không** phục vụ nhanh hơn — mỗi nhân viên phải chạy qua lại giữa nhiều quầy (context switch), ai cũng được phục vụ một chút và đều chậm.
- Nhưng nếu mỗi giao dịch có lúc phải **chờ** (gọi điện xác minh — tương ứng chờ đĩa, chờ khóa), nhân viên rảnh tay trong lúc đó → thêm quầy thì phục vụ được nhiều người hơn.
- Khách đứng xếp hàng **ở sảnh** (hàng đợi của pool, rẻ) tốt hơn chen vào quầy rồi đứng chờ nhân viên (hàng đợi CPU/khóa trong DB, đắt).

```mermaid
flowchart LR
    subgraph App["JVM (200 thread request)"]
        T1["thread"] & T2["thread"] & T3["... 200"]
    end
    subgraph Pool["HikariCP (maximumPoolSize = N)"]
        Q["hàng đợi chờ connection<br/>≤ connectionTimeout"]
        C1["conn 1"] & C2["conn 2"] & CN["conn N"]
    end
    subgraph PG["PostgreSQL server"]
        B1["backend process 1"] & B2["backend process 2"] & BN["backend process N"]
        CPU["CPU cores · disk · locks"]
    end
    T1 & T2 & T3 --> Q --> C1 & C2 & CN
    C1 --> B1 --> CPU
    C2 --> B2 --> CPU
    CN --> BN --> CPU
```

**Chỗ ẩn dụ không còn đúng:**
1. Một "quầy" (backend process) **tốn tài nguyên kể cả khi rảnh**: bộ nhớ riêng, slot trong `ProcArray` mà mọi transaction phải quét khi chụp snapshot.
2. Hàng đợi ở sảnh của HikariCP **không công bằng tuyệt đối** — lab thấy có request chờ tới ~22–29s trong khi p50 chỉ ~51–86ms (§3.5).

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Chi phí của một connection PostgreSQL

PostgreSQL dùng kiến trúc **process-per-connection**: mỗi client kết nối, `postmaster` tạo một **backend process** riêng (`fork()` trên Linux; trên Windows là tạo process mới + nạp lại trạng thái — đắt hơn). Một lần mở connection gồm: TCP (+ TLS nếu có) → startup packet → xác thực (SCRAM: nhiều round-trip + băm) → tạo process → khởi tạo cache catalog.

Lab `[1]` đo: `newPhysicalMsAvg = 26,3ms` (mở mới) vs `pooledMicrosAvg = 3,4µs` (mượn từ Hikari) — chênh **~7.700 lần**; 30 lần mở mới tạo ra **30 process khác nhau** (`distinctBackendPids = 30`).

Chi phí khi connection **đã mở và đang rảnh**:
- **Bộ nhớ riêng** của process (catalog cache, plan cache, …) — vài MB/connection, tăng theo số bảng/partition đã chạm vào.
- **`work_mem` × số node sort/hash × số connection đang chạy** — `work_mem = 64MB` với 200 connection cùng chạy query có 2 node hash có thể đòi tới `25GB`.
- **Slot trong `ProcArray`**: khi chụp snapshot ([DB-08](../08-mvcc/README.md)), PG phải biết mọi transaction đang chạy. Trước PG 14, chi phí `GetSnapshotData()` tăng theo **số connection** (kể cả connection rảnh); PG 14 tối ưu mạnh phần này, nhưng số connection *đang hoạt động* vẫn là chi phí thật.
- **`max_connections`** (mặc định `100`) cấp phát cấu trúc shared memory theo con số này ngay khi khởi động.

→ **Pool tồn tại vì hai lý do:** tránh chi phí mở/đóng (7.700×), và **giới hạn số backend chạy đồng thời** để DB không tự bóp nghẹt.

### 3.2 Vì sao pool 200 thường chậm hơn pool 20? (Câu hỏi sâu #1)

Lab `[2]`: 200 thread client, 3.000 request, PG và client trên cùng máy `12` logical core. Mỗi request CPU-bound (`generate_series` 200.000 dòng, `~30ms` khi chạy một mình):

| Pool | req/s | p50 | p99 | Ghi chú |
| ---: | ---: | ---: | ---: | :--- |
| 2 | 47 | 51ms | 30.101ms | `382` timeout (chờ > `connectionTimeout = 30s`) |
| 4 | 86 | 51ms | 30.002ms | `190` timeout |
| 6 | 106 | 58ms | 28.104ms | |
| **12** | **136** | **86ms** | 21.892ms | **đạt trần CPU** |
| 24 | 136 | 175ms | 21.798ms | |
| 48 | 131 | 335ms | 22.700ms | |
| 100 | 132 | 770ms | 22.506ms | |
| 200 | 130 | 1.491ms | 3.145ms | không ai chờ pool |

Đọc bảng:
1. **Thông lượng tăng tới khi CPU bão hòa** (pool ≈ số logical core = 12), sau đó **đứng yên rồi giảm nhẹ** (136 → 130, −4%).
2. **Thời gian của từng query (p50) tăng tuyến tính với pool** sau điểm bão hòa: 12 query cùng chạy trên 12 core → mỗi query ~86ms; 200 query chen nhau trên 12 core → mỗi query ~1,5 giây. CPU được chia đều, không có thêm "sức" nào.
3. **Latency trung bình gần như không đổi** — đúng như Little's Law dự đoán cho hệ đóng: `200 client / 136 req/s ≈ 1,47s`. Pool chỉ quyết định thời gian đó nằm ở đâu: **chờ ở pool** (rẻ, có timeout, có metric) hay **chờ trong DB** (đắt, khó quan sát, giữ tài nguyên).

Trên lab này mức giảm thông lượng nhỏ (−4%) vì query rất đơn giản và toàn bộ nằm trong bộ nhớ. Trên DB thật, pool quá lớn làm thông lượng **giảm mạnh** vì các chi phí không có trong lab:
- **Context switch & cache CPU:** hàng trăm process tranh 16 core → L1/L2 cache liên tục bị xóa.
- **Tranh chấp khóa nội bộ** (LWLock trên buffer mapping, WAL insert, lock manager — [DB-13](../13-advisory-locks-contention/README.md)): càng nhiều backend cùng chạy, càng nhiều spin/chờ.
- **I/O:** đĩa có độ sâu hàng đợi hữu hạn; 200 query đọc ngẫu nhiên cùng lúc làm mọi lần đọc đều chậm.
- **Bộ nhớ:** `work_mem × N` vượt RAM → spill ra đĩa hoặc OOM.

HikariCP wiki (*About Pool Sizing*) dẫn một thí nghiệm của nhóm Oracle Real-World Performance: giảm pool từ `2048` xuống `96` connection làm thời gian đáp ứng giảm từ khoảng `100ms` xuống khoảng `2ms`. Con số cụ thể phụ thuộc hệ thống; xu hướng thì nhất quán với lab.

**Ngoại lệ quan trọng — workload chủ yếu chờ.** Cùng lab, query `pg_sleep(0.02)` (backend ngủ, không tốn CPU):

| Pool | req/s | p99 |
| ---: | ---: | ---: |
| 6 | 192 | 15.357ms |
| 24 | 768 | 3.872ms |
| 100 | 3.188 | 921ms |
| 200 | 6.356 | 36ms |

Thông lượng tăng **tuyến tính** theo pool. Ngoài đời, "chờ" là chờ đĩa, chờ khóa, chờ network giữa app và DB. Đây là lý do công thức sizing có hạng tử "số đĩa" và vì sao pool tối ưu thường lớn hơn số core một chút. Nhưng nếu thứ đang chờ là **khóa** hay **một transaction để mở trong lúc gọi HTTP**, tăng pool chỉ che giấu vấn đề — sửa nguyên nhân thay vì tăng pool.

### 3.3 Công thức sizing

**Bước 1 — Điểm khởi đầu theo phần cứng DB** (công thức được dự án PostgreSQL và HikariCP wiki nêu):

```text
connections = (core_count × 2) + effective_spindle_count
```

- `core_count`: core vật lý của **DB server** (không tính hyper-threading theo khuyến nghị gốc).
- `effective_spindle_count`: số đĩa quay "hiệu dụng"; dữ liệu nằm hết trong RAM → `0`; SSD → thường tính như vài spindle. Đây là điểm khởi đầu, không phải chân lý.
- Ví dụ: DB 8 core, SSD → khoảng `16–20` connection **cho toàn bộ app cộng lại**.

**Bước 2 — Kiểm bằng Little's Law** (PERF-03):

```text
connections cần = throughput mục tiêu × thời gian giữ connection trung bình
```

- API cần `2.000 req/s`, mỗi request giữ connection `5ms` → `2.000 × 0,005 = 10` connection.
- Nếu mỗi request giữ connection `150ms` (vì gọi HTTP bên trong transaction) → `300` connection — dấu hiệu sai thiết kế, không phải dấu hiệu cần pool to.

**Bước 3 — Chia cho số instance:** tổng connection = `số instance × maximumPoolSize` (+ job, + công cụ BI, + replication, + `superuser_reserved_connections`). 10 pod × pool 20 = 200 — đã vượt `max_connections = 100` mặc định.

**Bước 4 — Tránh "pool-locking" (deadlock trong pool):** nếu một luồng cần **giữ đồng thời** nhiều connection (ví dụ mở connection thứ hai cho `REQUIRES_NEW`), công thức tối thiểu của HikariCP wiki:

```text
pool_size ≥ T_n × (C_m − 1) + 1
```

`T_n` = số thread tối đa, `C_m` = số connection tối đa một thread giữ cùng lúc. 8 thread × mỗi thread giữ 2 → pool ≥ 9; nhỏ hơn thì có khả năng mọi thread đều giữ 1 và chờ cái thứ 2 mãi mãi.

**Bước 5 — Đo** bằng load test thật (PERF-05), tìm "đầu gối" của đường thông lượng như bảng ở §3.2.

### 3.4 HikariCP: các tham số quan trọng

| Tham số | Mặc định | Ý nghĩa & khuyến nghị |
| :--- | :--- | :--- |
| `maximumPoolSize` | `10` | Trần số connection. Đặt theo §3.3. |
| `minimumIdle` | = `maximumPoolSize` | HikariCP khuyên **pool cố định** (`minimumIdle` = max) để không phải mở connection khi tải tăng đột ngột |
| `connectionTimeout` | `30.000ms` (tối thiểu `250ms`) | Thời gian tối đa **chờ mượn** connection. Mặc định 30s quá dài cho API online — xem [DB-15](../15-timeout-chain/README.md) |
| `maxLifetime` | `1.800.000ms` (30 phút) | Đóng và thay connection già. Phải **ngắn hơn vài giây** so với giới hạn idle/lifetime của firewall, LB, PgBouncer, DB |
| `idleTimeout` | `600.000ms` | Chỉ có tác dụng khi `minimumIdle < maximumPoolSize` |
| `leakDetectionThreshold` | `0` (tắt), **tối thiểu `2.000ms`** | Connection bị mượn lâu hơn ngưỡng → log `WARN` kèm **stack trace nơi mượn**. Lab xác nhận: đặt `500ms` → Hikari báo `leakDetectionThreshold is less than 2000ms ... disabling it` |
| `keepaliveTime` | — | Ping connection rảnh định kỳ để tránh bị firewall/LB cắt im lặng |

Bên trong HikariCP, `ConcurrentBag` lưu connection: mượn thì thử **danh sách thread-local** (connection thread này vừa dùng) trước, rồi danh sách chung, rồi mới chờ trên hàng đợi trao tay. Thiết kế này tối ưu tốc độ mượn (lab: `3,4µs`) hơn là sự công bằng giữa các thread chờ. Đọc kỹ source ở [READ-02 — HikariCP walkthrough](../../../00-foundations/code-reading/02-hikaricp-walkthrough/README.md).

### 3.5 Pool exhaustion — triệu chứng nhìn từ app và từ DB (Câu hỏi sâu #2)

Lab `[3]`: pool `5`, `connectionTimeout = 500ms`, 40 request đồng thời, mỗi request giữ connection `1s` (`pg_sleep(1)` mô phỏng query chậm/khóa/transaction gọi HTTP):

```text
Exhaustion[requests=40, ok=5, timedOut=35, peakThreadsAwaiting=38, peakActive=5,
           dbActiveSessions=5, dbWaitEvent=PgSleep,
           firstError=lab-5 - Connection is not available, request timed out after 504ms
                      (total=5, active=5, idle=0, waiting=25)]
```

**Nhìn từ app:**

| Tín hiệu | Giá trị khi cạn | Nguồn |
| :--- | :--- | :--- |
| Exception | `SQLTransientConnectionException: ... Connection is not available, request timed out after Xms (total=N, active=N, idle=0, waiting=W)` | log |
| `hikaricp_connections_active` | = `maximumPoolSize` liên tục | Micrometer/JMX `HikariPoolMXBean.getActiveConnections()` |
| `hikaricp_connections_pending` | > 0 kéo dài (lab: `38`) | `getThreadsAwaitingConnection()` |
| `hikaricp_connections_acquire` (thời gian mượn) | tăng vọt, chạm `connectionTimeout` | Micrometer |
| Thread dump | nhiều thread `TIMED_WAITING` trong `HikariPool.getConnection` → `ConcurrentBag.borrow` → `SynchronousQueue.poll` | `jstack` ([CONC-10](../../concurrency/10-thread-dump-analysis/README.md)) |
| Latency | tăng đúng bằng `connectionTimeout` cho các request thất bại | APM |

**Nhìn từ DB:**

| Tín hiệu | Giá trị | Ý nghĩa |
| :--- | :--- | :--- |
| Số phiên từ app | = `instances × maximumPoolSize` (lab: `5`) — **không tăng** | Pool đang làm đúng việc giới hạn |
| CPU | thấp (lab: các phiên đang `PgSleep`) | DB **không** phải nút thắt |
| `state` của các phiên | `active` với query dài, **hoặc** `idle in transaction`, **hoặc** chờ khóa (`wait_event_type = Lock`) | Đây là chỗ tìm nguyên nhân thật |

**Kết luận chẩn đoán:** pool cạn trong khi DB rảnh nghĩa là **connection bị giữ lâu** — không phải thiếu connection. Ba nguyên nhân phổ biến theo thứ tự: (1) giữ transaction/connection trong lúc gọi dịch vụ ngoài; (2) query chậm hoặc chờ khóa ([DB-13](../13-advisory-locks-contention/README.md)); (3) rò connection. Tăng pool chỉ làm sự cố đến muộn hơn và nặng hơn.

### 3.6 Rò connection và leak detection

Lab `[4]`: DAO quên `close()` ở nhánh `return` sớm, pool `3`:

```text
LeakOutcome[leaked=3, nextBorrowTimedOut=true, elapsedMs=713, activeAfter=3]
WARN com.zaxxer.hikari.pool.ProxyLeakTask - Connection leak detection triggered for
     org.postgresql.jdbc.PgConnection@6d026701 on thread main, stack trace follows
```

Sau 3 lần gọi, pool cạn vĩnh viễn: lần mượn tiếp theo chờ đủ `connectionTimeout` (`~700ms`) rồi lỗi. `leakDetectionThreshold` **không sửa** rò rỉ — nó chỉ in stack trace nơi connection được mượn mà chưa trả sau N giây, giúp tìm dòng code lỗi. Đặt ngưỡng lớn hơn thời gian giữ connection hợp lệ dài nhất (ví dụ `30s` cho API, lớn hơn cho batch) để tránh báo nhầm.

### 3.7 PgBouncer: pool phía server

Khi có nhiều app instance (hoặc serverless/PHP mở connection mỗi request), pool phía app không đủ: tổng connection tới PG vẫn là `instances × pool`. **PgBouncer** đứng giữa, nhận hàng nghìn connection client và dồn chúng vào vài chục connection thật tới PG.

| Chế độ | Connection thật được trả về pool khi | Dồn được bao nhiêu | Phá vỡ gì |
| :--- | :--- | :--- | :--- |
| `session` | client ngắt kết nối | ít (1 client = 1 server conn suốt phiên) | không gì |
| `transaction` | **transaction kết thúc** | nhiều nhất trong thực tế | mọi trạng thái **phiên**: `SET` (không `LOCAL`), session advisory lock ([DB-13](../13-advisory-locks-contention/README.md)), `LISTEN/NOTIFY`, temp table qua nhiều tx, prepared statement phía server (PgBouncer ≥ 1.21 hỗ trợ ở mức protocol qua `max_prepared_statements`) |
| `statement` | mỗi câu lệnh | tối đa | không cho phép transaction nhiều câu |

Hai tầng pool cùng tồn tại: Hikari (giảm chi phí mượn trong JVM) → PgBouncer `transaction` mode (giới hạn tổng số backend) → PG. Khi đó `maximumPoolSize` của Hikari có thể lớn hơn, còn `default_pool_size` của PgBouncer mới là con số theo §3.3. Lưu ý pgjdbc mặc định dùng server-side prepared statement sau 5 lần chạy (`prepareThreshold=5`) — với PgBouncer cũ ở transaction mode cần `prepareThreshold=0`.

---

## 4. Code minh họa

### 4.1 Sai và đúng

```java
// ❌ SAI: pool khổng lồ "cho chắc", timeout mặc định 30s
cfg.setMaximumPoolSize(200);                 // × 10 instance = 2000 backend
// (connectionTimeout mặc định 30_000 → request treo 30s trước khi báo lỗi)

// ✅ ĐÚNG: pool theo phép tính, fail nhanh, có leak detection
cfg.setMaximumPoolSize(10);                  // 2000 req/s × 5ms = 10 (Little's Law), chia theo instance
cfg.setMinimumIdle(10);                      // pool cố định
cfg.setConnectionTimeout(2_000);             // < timeout của request (DB-15)
cfg.setLeakDetectionThreshold(30_000);       // ≥ 2000ms; lớn hơn thời gian giữ hợp lệ dài nhất
cfg.setMaxLifetime(25 * 60_000);             // ngắn hơn timeout idle của firewall/PgBouncer

// ❌ SAI: giữ connection trong lúc gọi dịch vụ ngoài
try (Connection c = ds.getConnection()) {
    c.setAutoCommit(false);
    Order o = load(c, id);
    PaymentResult r = paymentGateway.charge(o);   // 2–30s, connection bị giữ suốt thời gian này
    save(c, o, r);
    c.commit();
}
// ✅ ĐÚNG: gọi ngoài trước/sau, transaction ngắn
Order o;
try (Connection c = ds.getConnection()) { o = load(c, id); }
PaymentResult r = paymentGateway.charge(o);       // không giữ connection
try (Connection c = ds.getConnection()) { c.setAutoCommit(false); saveIfUnchanged(c, o, r); c.commit(); }
```

Bulkhead — tách pool theo loại tải (lời giải E8): pool báo cáo `3` + pool OLTP `7` thay vì một pool `10` dùng chung. Lab đo: pool chung → `234/500` request OLTP timeout khi 12 người chạy báo cáo `2s`; pool tách → `0` timeout.

### 4.2 Legacy corner (Java 7 / JBoss AS 7 / JDBC thuần)

JBoss AS 7 dùng **IronJacamar** làm pool, cấu hình trong `standalone.xml`:

```xml
<datasource jndi-name="java:jboss/datasources/AppDS" pool-name="AppDS">
  <connection-url>jdbc:postgresql://db:5432/app</connection-url>
  <pool>
    <min-pool-size>10</min-pool-size>
    <max-pool-size>10</max-pool-size>          <!-- tương đương maximumPoolSize -->
    <prefill>true</prefill>                    <!-- mở sẵn khi khởi động -->
  </pool>
  <timeout>
    <blocking-timeout-millis>2000</blocking-timeout-millis>  <!-- ≈ connectionTimeout -->
    <idle-timeout-minutes>10</idle-timeout-minutes>
  </timeout>
  <validation>
    <check-valid-connection-sql>SELECT 1</check-valid-connection-sql>
    <background-validation>true</background-validation>
  </validation>
</datasource>
```

- Lỗi khi cạn: `javax.resource.ResourceException: IJ000453: Unable to get managed connection for java:jboss/datasources/AppDS` (kèm `IJ000655: No managed connections available within configured blocking timeout`).
- Xem trạng thái pool: CLI `/subsystem=datasources/data-source=AppDS/statistics=pool:read-resource(include-runtime=true)` → `ActiveCount`, `AvailableCount`, `MaxWaitCount`, `InUseCount` (cần bật `statistics-enabled=true`).
- Leak: IronJacamar có cơ chế "cached connection manager" cảnh báo `IJ000100: Closing a connection for you. Please close them yourself` khi connection mượn trong EJB không được đóng — đó là dấu hiệu rò.
- Java 6/7 không có try-with-resources ở mọi codebase (Java 7 có, nhưng code cũ viết từ Java 6): mẫu `finally` đóng `ResultSet → Statement → Connection` trong lời giải E7.

---

## 5. Quan sát & đo đạc

**Phía app (Spring Boot + Micrometer/Actuator):** `hikaricp_connections_active`, `hikaricp_connections_idle`, `hikaricp_connections_pending`, `hikaricp_connections_acquire_seconds` (histogram), `hikaricp_connections_usage_seconds` (thời gian giữ connection — chính là tham số trong Little's Law), `hikaricp_connections_timeout_total`.

Truy vấn PromQL gợi ý:

```text
# Tỉ lệ sử dụng pool
hikaricp_connections_active / hikaricp_connections_max
# Có thread đang chờ connection
hikaricp_connections_pending > 0
# Thời gian giữ connection p99 (dùng cho Little's Law)
histogram_quantile(0.99, rate(hikaricp_connections_usage_seconds_bucket[5m]))
```

**Phía DB:** [`lab/scripts/pool-observe.sql`](./lab/scripts/pool-observe.sql) — số phiên theo `application_name`/`state`, slot còn lại, phiên `idle in transaction`. Đặt `ApplicationName` trong JDBC URL (`?ApplicationName=order-api`) để phân biệt nguồn.

**Thread dump khi pool cạn:**

```text
"http-nio-8080-exec-57" #112 daemon prio=5 TIMED_WAITING (parking)
    at jdk.internal.misc.Unsafe.park(Native Method)
    at java.util.concurrent.locks.LockSupport.parkNanos(LockSupport.java:269)
    at java.util.concurrent.SynchronousQueue$TransferQueue.transfer(...)
    at java.util.concurrent.SynchronousQueue.poll(SynchronousQueue.java:...)
    at com.zaxxer.hikari.util.ConcurrentBag.borrow(ConcurrentBag.java:...)
    at com.zaxxer.hikari.pool.HikariPool.getConnection(HikariPool.java:...)
```

Hàng chục thread dừng ở đây = pool cạn. Tiếp theo: tìm các thread **đang giữ** connection làm gì (thường là đang chờ HTTP hoặc đang chạy query chậm).

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Pool nhỏ (≈ core × 2) | DB chạy ở điểm hiệu quả; query nhanh; chờ ở pool (quan sát được) | Request phải xếp hàng ở app khi tải đỉnh | Mặc định cho OLTP |
| Pool lớn | Chịu được workload chờ I/O/khóa; ít xếp hàng ở app | Mỗi query chậm hơn; rủi ro bộ nhớ/CPU ở DB; che giấu bug giữ connection | Query chủ yếu chờ đĩa/mạng mà không sửa được |
| Pool cố định (`minimumIdle = max`) | Không có độ trễ mở connection khi tải tăng | Giữ connection kể cả lúc rảnh | Hầu hết dịch vụ chạy liên tục |
| Nhiều pool (bulkhead) | Cô lập tải chậm khỏi tải nhanh | Tổng connection tăng; cấu hình phức tạp hơn | Có báo cáo/batch chạy chung DB với API |
| PgBouncer `transaction` | Hàng nghìn client trên vài chục backend | Mất tính năng phiên; thêm 1 hop | Nhiều instance/serverless; tổng connection vượt khả năng PG |

---

## 7. Cạm bẫy production

1. **Nhân pool theo số instance mà quên** — triệu chứng: scale out lúc cao điểm thì DB báo `FATAL: sorry, too many clients already`. Nguyên nhân: 20 pod × 20 = 400 > `max_connections`. Cách tránh: tính tổng ở cấp hệ thống; dùng PgBouncer khi số instance biến động.
2. **Tăng pool để chữa pool cạn** — triệu chứng: sự cố quay lại nặng hơn, DB CPU tăng. Nguyên nhân: connection bị giữ lâu (HTTP trong transaction, query chậm, rò). Cách tránh: đo `hikaricp_connections_usage` và nhìn `pg_stat_activity` trước khi đụng tới pool size.
3. **`connectionTimeout` mặc định 30s** — triệu chứng: request treo 30s, thread của web server cạn theo, health check timeout, LB rút instance → cascading failure. Cách tránh: `connectionTimeout` < timeout của request ([DB-15](../15-timeout-chain/README.md)).
4. **Firewall/LB cắt connection rảnh** — triệu chứng: sáng thứ Hai lỗi `I/O error ... Connection reset` cho vài request đầu tiên. Nguyên nhân: connection rảnh cả cuối tuần bị thiết bị mạng cắt im lặng. Cách tránh: `maxLifetime` ngắn hơn timeout của thiết bị, `keepaliveTime`.
5. **Rò connection** — triệu chứng: hệ thống chậm dần rồi treo sau N giờ/ngày, restart thì hết. Cách tránh: try-with-resources (hoặc `finally`), bật `leakDetectionThreshold` ở môi trường test/staging, alert khi `active` không bao giờ về thấp.
6. **Pool-locking** — triệu chứng: treo hoàn toàn dưới tải dù DB rảnh, không có exception cho tới `connectionTimeout`. Nguyên nhân: mỗi thread giữ 1 connection và chờ connection thứ 2 (`REQUIRES_NEW`, gọi DAO dùng DataSource khác trong transaction). Cách tránh: công thức `T_n × (C_m − 1) + 1`, hoặc bỏ việc giữ 2 connection.
7. **Session state rò qua pool** — `SET` không `LOCAL`, session advisory lock, `search_path` đổi giữa chừng → request kế tiếp nhận connection "bẩn". Cách tránh: `SET LOCAL`, reset khi trả connection.

---

## 8. Liên hệ thực tế công việc

- **Tuần này:** tìm cấu hình datasource trong `standalone.xml` của hệ thống JBoss. Ghi lại `min/max-pool-size`, `blocking-timeout-millis`, số node JBoss, `max_connections` của DB. Tính tổng connection tối đa toàn hệ thống. Vượt `max_connections` không?
- Bật `statistics-enabled` cho datasource ở môi trường test, theo dõi `MaxWaitCount` và `InUseCount` trong một ngày tải thật — đó là dữ liệu cho Little's Law.
- Grep các đoạn gọi HTTP/SOAP/MQ nằm trong method có transaction (`@TransactionAttribute`, `UserTransaction.begin()`, `setAutoCommit(false)`): mỗi chỗ là ứng viên giữ connection lâu.
- Liên hệ concept decision có sẵn: [connection-pool-sizing.md](../../concept-decisions/connection-pool-sizing.md) (CD-02 sẽ được soạn lại dựa trên số đo của bài này).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Đáp án gợi ý trong [solutions.md](./solutions.md#self-check-từ-readme-9--đáp-án-gợi-ý).

1. Mở một connection PG mới tốn những gì? Vì sao lab đo được chênh ~7.700 lần so với mượn từ pool?
2. Giải thích bảng sizing ở §3.2: vì sao thông lượng đứng yên sau pool 12, còn p50 tăng tuyến tính? Vì sao latency trung bình gần như không đổi?
3. Trên DB thật, những cơ chế nào làm pool 200 *giảm* thông lượng so với pool 20? Khi nào pool lớn lại tốt hơn?
4. Liệt kê ít nhất 4 tín hiệu pool exhaustion ở phía app và 3 tín hiệu ở phía DB. Kết luận chẩn đoán khi "pool cạn nhưng DB rảnh" là gì?
5. PgBouncer transaction mode giải quyết vấn đề gì và phá vỡ những tính năng nào?

---

## 10. Cheatsheet 1 trang

```text
Khởi điểm:     connections ≈ core × 2 + effective_spindles       (cho TOÀN hệ thống, phía DB)
Kiểm tra:      connections ≈ throughput × thời gian giữ connection  (Little's Law)
Tổng thật:     instances × maximumPoolSize + jobs + BI + reserved ≤ max_connections
Pool-locking:  pool ≥ threads × (conn_mỗi_thread − 1) + 1
```

- 1 connection = 1 process PG; mở mới ~ms (lab 26ms Windows), mượn ~µs (lab 3,4µs).
- CPU-bound: thông lượng bão hòa ở ~số core; pool lớn hơn → từng query chậm đi. Wait-bound: thông lượng ~tuyến tính theo pool.
- Hikari: pool cố định · `connectionTimeout` vài giây (không phải 30s) · `leakDetectionThreshold ≥ 2000ms` · `maxLifetime` < timeout mạng.
- Pool cạn + DB rảnh = connection bị **giữ lâu** (HTTP trong tx / query chậm / khóa / rò) → đừng tăng pool.
- App: `active == max`, `pending > 0`, `SQLTransientConnectionException ... (total, active, idle, waiting)`, thread dump `ConcurrentBag.borrow`.
- DB: số phiên = pool, CPU thấp, phiên `idle in transaction` / `active` lâu / `wait_event_type = Lock`.
- Bulkhead: tách pool báo cáo và OLTP.
- PgBouncer transaction mode: dồn connection; mất `SET`, session advisory lock, LISTEN, (prepared statement với bản cũ).

---

## 11. Tài liệu tham khảo

- [HikariCP Wiki — About Pool Sizing](https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing) — công thức `core × 2 + spindles`, pool-locking, dẫn chứng Oracle RWP (§3.2, §3.3).
- [HikariCP README — Configuration](https://github.com/brettwooldridge/HikariCP#gear-configuration-knobs-baby) — mặc định và giới hạn của các tham số (§3.4).
- [PostgreSQL Docs — 20.3 Connections and Authentication (`max_connections`)](https://www.postgresql.org/docs/current/runtime-config-connection.html) (§3.1).
- [PostgreSQL Docs — 20.4 Resource Consumption (`work_mem`)](https://www.postgresql.org/docs/current/runtime-config-resource.html) (§3.1).
- [PostgreSQL Wiki — Number Of Database Connections](https://wiki.postgresql.org/wiki/Number_Of_Database_Connections) — lý do pool nhỏ, công thức gốc (§3.3).
- Andres Freund — *Improving Postgres Connection Scalability: Snapshots* (Microsoft Tech Community, 2020) — chi phí `GetSnapshotData` theo số connection và cải tiến PG 14 (§3.1).
- [PgBouncer — Features & config](https://www.pgbouncer.org/features.html), [config](https://www.pgbouncer.org/config.html) — chế độ pool, tính năng bị ảnh hưởng, `max_prepared_statements` (§3.7).
- [pgJDBC — Connection parameters (`prepareThreshold`, `ApplicationName`)](https://jdbc.postgresql.org/documentation/use/) (§3.7, §5).
- WildFly/IronJacamar docs — datasource pool, `blocking-timeout-millis`, statistics (§4.2).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
