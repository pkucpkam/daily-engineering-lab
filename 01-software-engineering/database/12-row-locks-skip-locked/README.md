---
id: DB-12
title: "Row locks, FOR UPDATE, SKIP LOCKED"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-11]
related_lessons: [DB-08, DB-09, DB-11, DB-13]
related_existing: [01-software-engineering/concept-decisions/pessimistic-vs-optimistic-lock.md, 01-software-engineering/notes/idempotency.md]
last_updated: 2026-12-07
---

# DB-12 · Row locks, FOR UPDATE, SKIP LOCKED

> **TL;DR** — PostgreSQL có **4 mức row lock** (`FOR KEY SHARE` < `FOR SHARE` < `FOR NO KEY UPDATE` < `FOR UPDATE`); một `UPDATE` thường chỉ lấy `FOR NO KEY UPDATE` nên **không chặn** việc INSERT bảng con kiểm tra FK. Row lock **không nằm trong bộ nhớ** mà được ghi vào `xmax` của tuple — khóa 10.000 dòng chỉ thêm ~4 dòng trong `pg_locks`, nhưng mỗi dòng bị khóa là một lần ghi page. Khi nhiều transaction tranh một dòng, chúng xếp hàng: người đầu chờ `transactionid`, người sau chờ `tuple`. `FOR UPDATE` trên câu `JOIN` khóa dòng của **mọi bảng** trừ khi dùng `FOR UPDATE OF`. Job queue nhiều worker: `FOR UPDATE SKIP LOCKED` — lab đo `64 → 511 jobs/s` khi tăng `1 → 8` worker, trong khi `FOR UPDATE` thường đứng yên ở `64 jobs/s`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-11](../11-write-skew-serializable/README.md) |

**Phạm vi bắt buộc**
- các mức row lock
- FOR UPDATE / FOR SHARE / NOWAIT / SKIP LOCKED
- lock queue
- job queue bằng SKIP LOCKED

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Làm job queue trên PostgreSQL cho nhiều worker ra sao?
- FOR UPDATE trên query có JOIN khóa những gì?

**Ý tưởng lab / demo**
- Job queue nhiều worker bằng SKIP LOCKED, đo throughput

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

Ba tình huống thật, cùng một gốc:

1. **Job gửi email chạy 8 instance nhưng không nhanh hơn 1 instance.** Mỗi instance chạy `SELECT ... WHERE status='PENDING' ORDER BY id LIMIT 1 FOR UPDATE`. Cả 8 cùng xếp hàng chờ *một* dòng đầu tiên. Lab đo: 1 worker `64 jobs/s`, 8 worker vẫn `64 jobs/s`. Đổi một từ khóa — `SKIP LOCKED` — 8 worker đạt `511 jobs/s`.
2. **Màn hình "Cập nhật hạng khách hàng" treo 30 giây.** Ở module khác, một transaction đang `SELECT o.*, c.* FROM orders o JOIN customers c ... FOR UPDATE` để duyệt đơn — nó khóa luôn dòng khách hàng dù chỉ định sửa đơn.
3. **DBA hỏi: "query nào đang khóa 5.000 dòng?"** — `pg_locks` không có gì đáng kể. Vì row lock không nằm ở đó.

**Nếu không hiểu bài này**, bạn sẽ: dùng `FOR UPDATE` cho mọi thứ (khóa quá mạnh), viết job queue không scale, khóa nhầm bảng khi JOIN, không biết tìm ai đang chặn ai, và tạo deadlock vì khóa nhiều dòng không theo thứ tự.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: tờ giấy dán trên từng hồ sơ.** Mỗi dòng là một tập hồ sơ trong tủ. Khóa dòng = dán một tờ giấy ghi *"đang được xử lý bởi giao dịch #745"* lên chính tập hồ sơ — không có sổ đăng ký khóa trung tâm nào. Ai muốn đụng vào hồ sơ đó phải đọc tờ giấy, rồi đi hỏi *"giao dịch #745 xong chưa?"* và đứng chờ ở đó.

Có 4 loại giấy, mạnh dần. Giấy yếu nhất (`FOR KEY SHARE`) chỉ nói *"đừng xóa hay đổi mã số hồ sơ này"*; giấy mạnh nhất (`FOR UPDATE`) nói *"không ai được đụng vào"*.

```mermaid
flowchart TB
    subgraph Tuple["Tuple orders#10 (trên page heap)"]
        H["xmin=700 · xmax=745 · infomask: LOCK_ONLY + EXCL_LOCK"]
    end
    T1["T1 (xid 745)<br/>SELECT ... FOR UPDATE"] -- "ghi xmax vào tuple" --> H
    T2["T2: UPDATE orders#10"] -- "đọc xmax=745 → 745 còn chạy<br/>① lấy heavyweight lock 'tuple'<br/>② chờ ShareLock trên transactionid 745" --> T1
    T3["T3: UPDATE orders#10"] -- "chờ heavyweight lock 'tuple'<br/>(đang do T2 giữ)" --> T2
```

**Chỗ ẩn dụ không còn đúng:**
1. "Dán giấy" **là ghi vào page** — `SELECT ... FOR UPDATE` làm page bẩn, sinh WAL, như một lần UPDATE nhẹ.
2. Khi **nhiều** transaction cùng giữ khóa chia sẻ (`FOR SHARE`/`FOR KEY SHARE`) trên một dòng, `xmax` không chứa nổi nhiều xid → PG thay bằng một **MultiXact ID** trỏ sang danh sách thành viên (`pg_multixact`).
3. Người đứng chờ không chờ "tờ giấy" mà chờ **giao dịch** ghi trên giấy kết thúc — nên `pg_locks` hiện chờ `transactionid`, không phải chờ "dòng".

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Bốn mức row lock và ma trận xung đột

Ma trận dưới đây **đo thật** trong lab `[1]` (T1 giữ mode ở hàng, T2 xin mode ở cột với `NOWAIT`; ✅ = lấy được ngay, ❌ = `55P03`). Khớp với bảng *Conflicting Row-Level Locks* trong PG Docs:

| T1 giữ ↓ / T2 xin → | `FOR KEY SHARE` | `FOR SHARE` | `FOR NO KEY UPDATE` | `FOR UPDATE` |
| :--- | :---: | :---: | :---: | :---: |
| **`FOR KEY SHARE`** | ✅ | ✅ | ✅ | ❌ |
| **`FOR SHARE`** | ✅ | ✅ | ❌ | ❌ |
| **`FOR NO KEY UPDATE`** | ✅ | ❌ | ❌ | ❌ |
| **`FOR UPDATE`** | ❌ | ❌ | ❌ | ❌ |

Ai tự động lấy mức nào:

| Thao tác | Row lock tự động |
| :--- | :--- |
| `UPDATE` không đổi cột "khóa" | `FOR NO KEY UPDATE` |
| `UPDATE` đổi giá trị cột có **unique index dùng được cho FK** (thường là PK), hoặc `DELETE` | `FOR UPDATE` |
| Kiểm tra FK khi INSERT/UPDATE bảng con (trigger RI) | `FOR KEY SHARE` trên dòng cha |
| `SELECT ... FOR SHARE` | `FOR SHARE` (chặn mọi UPDATE, cho phép đọc + share khác) |
| `SELECT` thường | **không có row lock** (MVCC — đọc không chặn ghi) |

**Vì sao cần tách `NO KEY UPDATE` khỏi `UPDATE`?** Trước PG 9.3 chỉ có `FOR SHARE`/`FOR UPDATE`, và kiểm tra FK dùng `FOR SHARE` → mọi `UPDATE` trên dòng cha (kể cả đổi `name`) đều chặn và bị chặn bởi INSERT bảng con → deadlock và tắc nghẽn rất phổ biến. PG 9.3 thêm hai mức yếu hơn: FK chỉ cần đảm bảo *khóa không đổi/không bị xóa* (`KEY SHARE`), và UPDATE thường tuyên bố *"tôi không đổi khóa"* (`NO KEY UPDATE`) → hai bên không xung đột. Lab `[2]`:

```text
FkOutcome[nonKeyUpdateThenChildInsert=OK, keyUpdateThenChildInsert=55P03]
```
- `UPDATE customers SET name=... WHERE id=2` đang mở → `INSERT INTO orders(customer_id=2)` chạy được ngay.
- `UPDATE customers SET id=200 WHERE id=2` đang mở → INSERT bảng con bị chặn (hết `lock_timeout = 300ms` → `55P03`).

### 3.2 Row lock nằm ở đâu?

PG **không** lưu row lock trong bảng khóa chung (shared lock table — nơi `pg_locks` đọc ra). Thay vào đó:

1. Transaction ghi **xid của mình vào `t_xmax`** của tuple và bật các bit trong `t_infomask`: `HEAP_XMAX_LOCK_ONLY` (đây là khóa, không phải xóa), `HEAP_XMAX_EXCL_LOCK` / `HEAP_XMAX_KEYSHR_LOCK` (mức khóa), `HEAP_KEYS_UPDATED` (cho `FOR UPDATE`).
2. Nếu nhiều transaction cùng giữ khóa tương thích, `t_xmax` chứa một **MultiXactId**; danh sách thành viên + mức khóa của từng người nằm trong SLRU `pg_multixact/`.
3. Khi transaction kết thúc, **không cần dọn**: người đọc sau thấy xid trong `xmax` đã commit/abort → biết khóa đã hết hiệu lực.

Lab `[3]` khóa 10.000 dòng:

```text
StorageOutcome[rowsLocked=10000, pgLocksRowsForPid=4, xmaxIsLockerXid=true, lockerXid=770]
```

- `pg_locks` của phiên đó chỉ có **4 dòng** (khóa relation, index, virtualxid, transactionid) — không phải 10.000.
- `SELECT xmax FROM jobs` từ phiên khác thấy `770` trên **mọi** dòng, dù chưa ai xóa gì.

**Hệ quả thực tế:**
- **Không giới hạn số dòng khóa được** (không có "lock escalation" lên khóa bảng như SQL Server/DB2).
- Nhưng **mỗi dòng bị khóa = một lần ghi page + WAL**. `SELECT ... FOR UPDATE` trên 1 triệu dòng là một thao tác ghi nặng, không phải "đọc có khóa".
- Muốn xem ai đang khóa dòng nào: extension `pgrowlocks` (quét bảng, đọc `xmax`) — chi phí bằng một lần quét bảng.

### 3.3 Hàng đợi khóa trên một dòng (lock queue)

Khi T2 muốn khóa/sửa một dòng mà `xmax` trỏ đến transaction T1 đang chạy, trình tự (theo `heap_lock_tuple` / `heap_update` trong `heapam.c`) là:

1. T2 lấy **heavyweight lock loại `tuple`** trên (relation, page, offset) — để giành *chỗ đứng đầu hàng*.
2. T2 chờ **`ShareLock` trên `transactionid` của T1** — tức là chờ T1 kết thúc.
3. T1 commit → T2 tỉnh dậy, kiểm tra lại tuple (dưới `READ COMMITTED`: theo chuỗi update tới phiên bản mới nhất và chạy lại điều kiện `WHERE` — EvalPlanQual, [DB-10](../10-isolation-levels-anomalies/README.md)), ghi `xmax` của mình, rồi **nhả tuple lock**.

T3 đến sau T2: thấy tuple lock đang bị T2 giữ → T3 chờ **tuple lock**, không chờ trực tiếp T1. Lab `[4]`:

```text
Waiter[who=T2, waitEventType=Lock, waitEvent=transactionid, blockedBy=[T1]]
Waiter[who=T3, waitEventType=Lock, waitEvent=tuple,         blockedBy=[T2]]
```

Ý nghĩa của thiết kế này: tạo **thứ tự xếp hàng gần FIFO** — nếu mọi người đều chờ `transactionid` của T1, khi T1 xong họ sẽ ùa vào cùng lúc và người đến sau có thể chen trước. Hệ quả khi chẩn đoán: **chuỗi blocking không phải hình sao mà là hình chuỗi** — `pg_blocking_pids(T3)` trả `T2`, không phải `T1`. Muốn tìm "kẻ gây ra", phải lần theo chuỗi tới gốc (học sâu ở [DB-13](../13-advisory-locks-contention/README.md)).

### 3.4 Chính sách chờ: mặc định, `NOWAIT`, `lock_timeout`, `SKIP LOCKED`

| Chính sách | Hành vi khi dòng đang bị khóa | Lab `[5]` |
| :--- | :--- | :--- |
| *(mặc định)* | Chờ vô hạn (trừ khi có `lock_timeout`/`statement_timeout`/deadlock) | — |
| `NOWAIT` | Lỗi **ngay** `55P03 could not obtain lock on row in relation "..."` | `55P03`, `2ms` |
| `SET LOCAL lock_timeout = '300ms'` | Chờ tối đa 300ms **cho mỗi lần chờ khóa**, rồi `55P03` | `55P03`, `315ms` |
| `SKIP LOCKED` | **Bỏ qua** dòng đang bị khóa, trả về các dòng còn lại | `OK(rows=0)`, `2ms` |

Lưu ý:
- `NOWAIT`/`SKIP LOCKED` chỉ áp dụng cho **row lock** của chính câu đó. Nếu câu còn phải chờ khóa cấp bảng (ví dụ đang có `ALTER TABLE`), nó vẫn chờ.
- `lock_timeout` áp dụng cho **mọi** lần chờ khóa (cả bảng lẫn dòng), tính riêng từng lần. Đặt bằng `SET LOCAL` trong transaction để không rò sang request khác dùng chung connection từ pool.
- `SKIP LOCKED` **cố ý trả về dữ liệu không nhất quán** — PG Docs nói rõ chỉ phù hợp cho bảng kiểu hàng đợi, không dùng cho truy vấn nghiệp vụ thông thường.

### 3.5 `FOR UPDATE` trên câu có JOIN khóa những gì? (Câu hỏi sâu #2)

Quy tắc: *locking clause không có `OF` sẽ khóa **mọi dòng được dùng từ mọi bảng** trong `FROM`* — chỉ những dòng thực sự tham gia kết quả (dòng bị lọc bởi `WHERE`/JOIN không bị khóa).

```sql
-- Khóa orders#10 VÀ customers#1
SELECT o.id, c.name FROM orders o JOIN customers c ON c.id = o.customer_id
WHERE o.id = 10 FOR UPDATE;

-- Chỉ khóa orders#10 — customers chỉ được đọc theo MVCC
SELECT o.id, c.name FROM orders o JOIN customers c ON c.id = o.customer_id
WHERE o.id = 10 FOR UPDATE OF o;

-- Có thể trộn mức khóa theo bảng
... FOR UPDATE OF o FOR KEY SHARE OF c;
```

Lab `[6]`: JOIN + `FOR UPDATE` → phiên khác `FOR NO KEY UPDATE NOWAIT` trên `customers#1` nhận `55P03`; với `FOR UPDATE OF o` → `OK`.

Các giới hạn cần nhớ:
- **Outer join:** không khóa được phía có thể NULL — `ERROR 0A000: FOR UPDATE cannot be applied to the nullable side of an outer join` (lab `[6]`). Dùng `FOR UPDATE OF <bảng phía không null>`.
- **Không dùng được với** `GROUP BY`, `HAVING`, `DISTINCT`, aggregate, window function, `UNION`/`INTERSECT`/`EXCEPT` — vì kết quả không còn tương ứng 1-1 với dòng vật lý. (Đó là lý do [DB-11](../11-write-skew-serializable/README.md) phải lấy dòng ra rồi đếm ở Java.)
- **Subquery:** `WHERE id IN (SELECT ... FOR UPDATE)` khóa dòng của subquery — đây chính là mẫu claim job ở §3.6.
- **View / CTE:** khóa xuyên vào bảng gốc của view; CTE có `FOR UPDATE` bên trong chỉ khóa những dòng CTE thực sự trả ra.

### 3.6 Job queue nhiều worker trên PostgreSQL (Câu hỏi sâu #1)

**Vì sao `FOR UPDATE` thường không scale.** Plan của câu claim là `Limit → LockRows → Index Scan (jobs_pending_idx)`. Tất cả worker cùng đi tới **dòng đầu tiên**. Worker A khóa được; B, C, D xếp hàng theo §3.3. Khi A commit, B tỉnh dậy, EvalPlanQual kiểm lại `status = 'PENDING'` → không còn khớp → `LockRows` bỏ dòng đó và kéo dòng kế tiếp từ index… mà dòng đó rất có thể A (đã quay lại vòng mới) vừa khóa. Kết quả: các worker **chạy nối đuôi nhau** — lab `[7]`: `64 jobs/s` bất kể 1, 2, 4 hay 8 worker. Không có job nào bị xử lý trùng (`duplicates=0`) — nó *đúng*, chỉ không *song song*.

**`SKIP LOCKED` (PG 9.5+)**: `LockRows` gặp dòng đang bị khóa thì **bỏ qua ngay** thay vì chờ, chuyển sang dòng kế tiếp. Mỗi worker lấy một job khác nhau, không ai chờ ai:

```text
SKIP_LOCKED workers=1  64 jobs/s
SKIP_LOCKED workers=2 128 jobs/s
SKIP_LOCKED workers=4 256 jobs/s
SKIP_LOCKED workers=8 511 jobs/s   duplicates=0 leftover=0
```

*(Mỗi job "xử lý" bằng `Thread.sleep(5)`; trên Windows độ phân giải timer mặc định ~15,6ms nên mỗi job thực tế ~15,6ms → trần lý thuyết 1 worker ≈ 64 jobs/s. Điều cần nhìn là **tỉ lệ tuyến tính**, không phải số tuyệt đối.)*

Hai kiểu thiết kế queue bằng `SKIP LOCKED`:

**Kiểu A — giữ khóa trong lúc xử lý** (lab `[7]`):

```sql
BEGIN;
SELECT id, payload FROM jobs WHERE status = 'PENDING'
ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED;
-- xử lý trong khi transaction còn mở
UPDATE jobs SET status = 'DONE' WHERE id = :id;
COMMIT;
```

- ✅ Đơn giản; worker chết → connection đứt → transaction rollback → job tự động về lại hàng đợi.
- ❌ Giữ **1 connection + 1 transaction mở** suốt thời gian xử lý. Job 30 giây × 20 worker = 20 connection *idle in transaction* → chặn VACUUM dọn dead tuple ([DB-09](../09-vacuum-bloat/README.md)), tốn pool ([DB-14](../14-connection-pool-sizing/README.md)). Chỉ hợp với job ngắn (dưới ~1 giây).

**Kiểu B — claim ngắn + lease, xử lý ngoài transaction** (lời giải E6/E9):

```sql
-- Transaction 1 (vài ms): claim theo lô, gắn lease
UPDATE jobs
   SET status = 'RUNNING', locked_by = :worker,
       lease_until = now() + interval '30 seconds', attempts = attempts + 1
 WHERE id IN (SELECT id FROM jobs
               WHERE status = 'PENDING'
                  OR (status = 'RUNNING' AND lease_until < now())   -- worker chết → lease hết hạn
               ORDER BY id LIMIT 10
               FOR UPDATE SKIP LOCKED)
RETURNING id, payload;
-- xử lý NGOÀI transaction
-- Transaction 2: đánh dấu xong, chỉ khi mình vẫn giữ lease
UPDATE jobs SET status = 'DONE' WHERE id = :id AND locked_by = :worker AND status = 'RUNNING';
```

- ✅ Không giữ transaction dài; claim theo lô giảm round-trip; job dài thoải mái.
- ❌ Ngữ nghĩa **at-least-once**: worker chết sau khi xử lý nhưng trước khi đánh dấu DONE → job chạy lại. Xử lý phải **idempotent** (xem [idempotency.md](../../notes/idempotency.md)). Lời giải đo được: 10 job của worker "chết" có `attempts = 2`.

**Chi tiết thiết kế bắt buộc cho cả hai kiểu:**

| Vấn đề | Giải pháp |
| :--- | :--- |
| Tìm "đầu hàng" nhanh | Partial index `CREATE INDEX ON jobs (id) WHERE status = 'PENDING'` — chỉ chứa job đang chờ, nhỏ và nóng |
| Bloat | Mỗi job sinh ≥ 2 phiên bản dòng chết → bảng queue cần autovacuum mạnh hơn mặc định (`autovacuum_vacuum_scale_factor` thấp cho riêng bảng), xóa/partition job cũ |
| Polling tốn CPU khi rảnh | `LISTEN/NOTIFY` để đánh thức worker, kèm polling thưa làm dự phòng |
| Thứ tự | `SKIP LOCKED` **không** đảm bảo FIFO nghiêm ngặt; cần thứ tự theo khóa nghiệp vụ → partition theo khóa hoặc dùng khóa khác |
| Job độc hại (luôn lỗi) | Cột `attempts` + ngưỡng → chuyển `status = 'DEAD'` (dead-letter) |

> Khi nào **không** dùng PG làm queue: thông lượng hàng chục nghìn message/giây, nhiều consumer group đọc cùng một luồng, cần replay lịch sử → Kafka/RabbitMQ (CD về Kafka vs RabbitMQ ở Q4). Dưới vài trăm–vài nghìn job/giây và cần **transactional enqueue** (INSERT job trong cùng transaction với dữ liệu nghiệp vụ), PG queue là lựa chọn đơn giản và đúng.

### 3.7 `FOR UPDATE` dưới các isolation level

- **`READ COMMITTED`:** sau khi chờ, PG lấy phiên bản *mới nhất* của dòng và chạy lại `WHERE` (EPQ). Dòng không còn khớp → bị bỏ khỏi kết quả. Hệ quả hiếm gặp được PG Docs ghi chú: với `ORDER BY` + locking clause, kết quả có thể **không đúng thứ tự** (sắp xếp xảy ra trước khi chờ khóa, giá trị cột sắp xếp có thể đã đổi).
- **`REPEATABLE READ` / `SERIALIZABLE`:** nếu dòng đã bị sửa bởi transaction commit sau snapshot → `40001 could not serialize access due to concurrent update` (first-updater-wins áp dụng cả cho khóa).

### 3.8 Deadlock với row lock

Hai transaction khóa hai dòng theo thứ tự ngược nhau → chờ vòng tròn. PG không phát hiện ngay: một transaction phải chờ hết **`deadlock_timeout` (mặc định `1s`)** rồi mới chạy thuật toán dò chu trình; một bên bị hủy với `40P01 deadlock detected`. Lời giải E7 tái hiện chuyển tiền A→B và B→A đồng thời: `["OK", "40P01"]`. Sửa: khóa mọi dòng cần thiết **trong một câu với `ORDER BY` khóa chính** → `["OK", "OK"]` qua 5 lần chạy.

Ở [DB-11](../11-write-skew-serializable/README.md) ta đã gặp hậu quả định lượng: thiếu `ORDER BY id` trong câu `FOR UPDATE` nhiều dòng → `82` deadlock, thông lượng `143 op/s`; có `ORDER BY` → `0` deadlock, `5.952 op/s`.

---

## 4. Code minh họa

### 4.1 Sai và đúng

```java
// ❌ SAI: khóa quá rộng — JOIN khóa luôn customers, chặn màn hình cập nhật khách hàng
"SELECT o.*, c.tier FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = ? FOR UPDATE"
// ✅ ĐÚNG: chỉ khóa thứ mình định sửa
"SELECT o.*, c.tier FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = ? FOR UPDATE OF o"

// ❌ SAI: khóa mạnh nhất khi chỉ cần "đảm bảo dòng cha không bị xóa"
"SELECT 1 FROM customers WHERE id = ? FOR UPDATE"
// ✅ ĐÚNG: FOR KEY SHARE — không chặn UPDATE thường của người khác
"SELECT 1 FROM customers WHERE id = ? FOR KEY SHARE"

// ❌ SAI: worker queue tranh nhau 1 dòng
"SELECT id FROM jobs WHERE status='PENDING' ORDER BY id LIMIT 1 FOR UPDATE"
// ✅ ĐÚNG
"SELECT id FROM jobs WHERE status='PENDING' ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED"

// ❌ SAI: khóa 2 tài khoản theo thứ tự nguồn → đích  → deadlock khi chuyển ngược chiều
lock(from); lock(to);
// ✅ ĐÚNG: 1 câu, thứ tự cố định
"SELECT id FROM account WHERE id IN (?, ?) ORDER BY id FOR UPDATE"

// ❌ SAI: chờ vô hạn trong request HTTP
// ✅ ĐÚNG: đặt giới hạn trong transaction
"SET LOCAL lock_timeout = '2s'"
```

Code đầy đủ: [`RowLocksLab.java`](./lab/src/main/java/lab/database/rowlocks/RowLocksLab.java).

### 4.2 Legacy corner (Java 7 / JBoss AS 7 / JDBC thuần)

- **Hibernate cũ:** `LockMode.UPGRADE` / `PESSIMISTIC_WRITE` sinh `FOR UPDATE`; `UPGRADE_NOWAIT` sinh `FOR UPDATE NOWAIT`. `SKIP LOCKED` chỉ có từ Hibernate 5.2 (`LockOptions.SKIP_LOCKED`) — trên Hibernate 4.x của JBoss AS 7, viết native SQL.
- **Hibernate + JOIN FETCH + PESSIMISTIC_WRITE** sinh `FOR UPDATE` không có `OF` → khóa mọi bảng được fetch. Kiểm tra SQL thật bằng log `org.hibernate.SQL` trước khi tin vào "tôi chỉ khóa order".
- **Không có `SET LOCAL` trong framework?** Với JDBC thuần: `stmt.execute("SET LOCAL lock_timeout = '2s'")` ngay sau khi `setAutoCommit(false)`. Đừng dùng `SET` (không `LOCAL`) — connection trả về pool mang theo cấu hình cho request kế tiếp.
- **Batch Quartz chạy cluster nhiều node JBoss:** đây chính là job queue nhiều worker. Bảng `QRTZ_LOCKS` của Quartz dùng `SELECT ... FOR UPDATE` trên một dòng (`LOCK_NAME = 'TRIGGER_ACCESS'`) làm khóa toàn cục khi các node giành trigger — mọi node xếp hàng trên đúng một dòng, nên đây là điểm nghẽn khi số node/số trigger lớn.
- **DB2/Oracle:** Oracle có `FOR UPDATE SKIP LOCKED` từ lâu (11g), `FOR UPDATE OF col` khóa theo bảng chứa cột. DB2 dùng `SKIP LOCKED DATA`. SQL Server có **lock escalation** (khóa nhiều dòng → khóa bảng) — PG thì không.

---

## 5. Quan sát & đo đạc

**Ai đang chờ ai (dạng chuỗi):**

```sql
SELECT pid, state, wait_event_type, wait_event,
       pg_blocking_pids(pid) AS blocked_by,
       now() - xact_start AS xact_age,
       left(query, 80) AS query
FROM pg_stat_activity
WHERE datname = current_database() AND pid <> pg_backend_pid()
ORDER BY xact_start;
```

Đọc kết quả: `wait_event = transactionid` → đang chờ một transaction kết thúc (đứng đầu hàng); `wait_event = tuple` → đang xếp hàng phía sau một người chờ khác.

**Các khóa đang chờ trong `pg_locks`:**

```sql
SELECT l.pid, l.locktype, l.mode, l.granted, l.relation::regclass, l.page, l.tuple, l.transactionid
FROM pg_locks l
WHERE NOT l.granted;
```

**Ai đang khóa dòng nào (tốn bằng 1 lần quét bảng — đừng chạy trên bảng lớn giờ cao điểm):**

```sql
CREATE EXTENSION IF NOT EXISTS pgrowlocks;
SELECT * FROM pgrowlocks('orders');   -- locked_row, locker, multi, xids, modes, pids
```

**Xem trực tiếp `xmax`:**

```sql
SELECT ctid, xmin, xmax, * FROM orders WHERE id = 10;
```

**Theo dõi deadlock:** `SELECT deadlocks FROM pg_stat_database WHERE datname = current_database();` và bật `log_lock_waits = on` để log mọi lần chờ khóa lâu hơn `deadlock_timeout`.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| `FOR UPDATE` | Khóa chắc nhất, chặn cả DELETE/đổi khóa | Chặn cả FK check của bảng con | Sẽ DELETE hoặc đổi PK |
| `FOR NO KEY UPDATE` | Như trên nhưng không chặn INSERT bảng con | Không chặn được người khác `FOR KEY SHARE` | Read-modify-write thông thường (đây là mức `UPDATE` tự lấy) |
| `FOR SHARE` / `FOR KEY SHARE` | Nhiều người cùng giữ; đảm bảo dòng không đổi / không mất | Dùng MultiXact khi nhiều người giữ; vẫn chặn UPDATE | Kiểm tra tồn tại dòng cha trước khi ghi dòng con |
| `NOWAIT` | Fail-fast, không treo thread | Người dùng nhận lỗi, phải xử lý | UI cần phản hồi ngay ("bản ghi đang được người khác sửa") |
| `lock_timeout` | Giới hạn thời gian chờ | Có thể fail dưới tải cao | Mọi request online — luôn nên có |
| `SKIP LOCKED` | Song song tuyến tính cho queue | Kết quả không nhất quán, không FIFO tuyệt đối | **Chỉ** bảng kiểu hàng đợi/phân việc |
| Optimistic (`version`) | Không giữ khóa | Retry khi xung đột | Xung đột hiếm, thao tác qua nhiều request — xem [pessimistic-vs-optimistic-lock.md](../../concept-decisions/pessimistic-vs-optimistic-lock.md) |

**Khi nào KHÔNG dùng row lock:** khi một atomic `UPDATE ... SET x = x + ?` diễn đạt được toàn bộ logic (row lock được lấy ngầm và giữ ngắn nhất có thể); khi transaction phải chờ I/O bên ngoài (HTTP, file) trong lúc giữ khóa.

---

## 7. Cạm bẫy production

1. **Queue không scale khi thêm worker** — triệu chứng: thêm instance, thông lượng không đổi; `pg_stat_activity` thấy nhiều worker chờ `transactionid`/`tuple`. Nguyên nhân: `FOR UPDATE` không có `SKIP LOCKED`. Cách tránh: `SKIP LOCKED` + partial index.
2. **`FOR UPDATE` trên JOIN khóa thừa bảng tham chiếu** — triệu chứng: màn hình không liên quan treo; chuỗi blocking chỉ về transaction "duyệt đơn". Nguyên nhân: thiếu `OF`. Cách tránh: luôn viết `FOR UPDATE OF <alias>` khi có JOIN; review SQL do ORM sinh.
3. **Transaction giữ khóa trong lúc gọi dịch vụ ngoài** — triệu chứng: p99 tăng vọt khi dịch vụ ngoài chậm, kéo theo pool cạn. Nguyên nhân: khóa dòng → gọi HTTP 10s → commit. Cách tránh: kiểu B (claim + lease) hoặc gọi ngoài trước, khóa + ghi sau.
4. **Deadlock do khóa không theo thứ tự** — triệu chứng: `40P01` lác đác, mỗi lần làm request chậm thêm ≥ 1s. Cách tránh: khóa nhiều dòng trong một câu `ORDER BY id`; trong code, sắp xếp danh sách id trước khi lặp khóa.
5. **`SELECT ... FOR UPDATE` hàng loạt làm WAL/IO tăng vọt** — triệu chứng: job "chỉ đọc có khóa" làm replication lag. Nguyên nhân: mỗi dòng khóa = ghi `xmax` vào page + WAL. Cách tránh: khóa đúng số dòng cần, theo lô nhỏ.
6. **MultiXact tăng nhanh** — triệu chứng: thư mục `pg_multixact` phình, autovacuum "to prevent wraparound" trên bảng cha bận rộn. Nguyên nhân: rất nhiều transaction đồng thời cùng `FOR SHARE`/`FOR KEY SHARE` (thường do FK check từ nhiều INSERT con) trên cùng dòng cha. Cách tránh: theo dõi `age(datminmxid)` / `mxid_age(relminmxid)`, giảm khóa chia sẻ không cần thiết.
7. **`SET lock_timeout` (không `LOCAL`) rò qua pool** — triệu chứng: request ngẫu nhiên khác bị `55P03` dù code của nó không đặt timeout. Cách tránh: `SET LOCAL` hoặc reset khi trả connection.

---

## 8. Liên hệ thực tế công việc

- **Tuần này:** grep `FOR UPDATE` trong codebase (và log SQL của Hibernate). Với mỗi chỗ: có JOIN không — có `OF` chưa? Có khóa nhiều dòng không — có `ORDER BY` chưa? Transaction có gọi gì bên ngoài trong lúc giữ khóa không?
- Tìm các batch/job chạy nhiều thread hoặc nhiều node lấy việc từ một bảng trạng thái (`status = 'NEW'`). Nếu đang dùng `FOR UPDATE` hoặc "UPDATE ... WHERE status='NEW' AND rownum..." — đó là ứng viên cho `SKIP LOCKED`.
- Thêm `SET LOCAL lock_timeout` cho các luồng online quan trọng; ghi lại giá trị đã chọn và lý do (sẽ nối với timeout chain ở [DB-15](../15-timeout-chain/README.md)).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Đáp án gợi ý trong [solutions.md](./solutions.md#self-check-từ-readme-9--đáp-án-gợi-ý).

1. Kể 4 mức row lock theo thứ tự mạnh dần. `UPDATE customers SET name = ...` lấy mức nào và vì sao nó không chặn INSERT bảng con?
2. Row lock được lưu ở đâu? Vì sao khóa 10.000 dòng không làm `pg_locks` có 10.000 dòng, và cái giá phải trả là gì?
3. T1 giữ khóa, T2 rồi T3 cùng muốn sửa dòng đó. Mỗi người chờ cái gì? `pg_blocking_pids(T3)` trả về ai?
4. `FOR UPDATE` trên `orders JOIN customers` khóa những gì? Viết lại để chỉ khóa `orders`. Vì sao `LEFT JOIN ... FOR UPDATE` báo lỗi?
5. Thiết kế job queue cho 10 worker trên PG: câu SQL claim, index cần có, cách xử lý worker chết giữa chừng, và đảm bảo giao hàng (at-most/at-least/exactly-once) của thiết kế.

---

## 10. Cheatsheet 1 trang

```text
Mạnh dần:  FOR KEY SHARE  <  FOR SHARE  <  FOR NO KEY UPDATE  <  FOR UPDATE
           (FK check)        (chặn UPDATE)  (UPDATE thường)       (DELETE / đổi PK)
KEY SHARE chỉ xung đột với FOR UPDATE · NO KEY UPDATE không chặn KEY SHARE
```

- Row lock = `xmax` + infomask trong tuple (nhiều người giữ → MultiXact). Không giới hạn số dòng, nhưng **mỗi dòng = 1 lần ghi page + WAL**.
- Hàng đợi: người đầu chờ `transactionid`, người sau chờ `tuple` → chuỗi blocking hình chuỗi.
- `NOWAIT` → `55P03` ngay · `SET LOCAL lock_timeout` → `55P03` sau N ms · `SKIP LOCKED` → bỏ qua.
- JOIN: không `OF` = khóa mọi bảng; outer join phía nullable → lỗi; không dùng với aggregate/DISTINCT/GROUP BY/UNION.
- Queue: `... ORDER BY id LIMIT n FOR UPDATE SKIP LOCKED` + partial index `WHERE status='PENDING'`; job dài → claim + lease (at-least-once → idempotent).
- Nhiều dòng: một câu `ORDER BY id FOR UPDATE` → tránh deadlock (`40P01`, phát hiện sau `deadlock_timeout = 1s`).
- RR/SERIALIZABLE: khóa dòng đã bị sửa sau snapshot → `40001`.

---

## 11. Tài liệu tham khảo

- [PostgreSQL Docs — 13.3.2 Row-Level Locks](https://www.postgresql.org/docs/current/explicit-locking.html#LOCKING-ROWS) — 4 mức khóa, bảng xung đột, lưu trữ trên đĩa (§3.1, §3.2).
- [PostgreSQL Docs — SELECT: The Locking Clause](https://www.postgresql.org/docs/current/sql-select.html#SQL-FOR-UPDATE-SHARE) — `OF`, `NOWAIT`, `SKIP LOCKED`, giới hạn với JOIN/aggregate, ghi chú về ORDER BY (§3.4, §3.5, §3.7).
- [PostgreSQL Docs — pgrowlocks](https://www.postgresql.org/docs/current/pgrowlocks.html) — xem row lock (§5).
- [PostgreSQL Docs — Lock Management (`deadlock_timeout`, `log_lock_waits`)](https://www.postgresql.org/docs/current/runtime-config-locks.html) (§3.8).
- [PostgreSQL 9.5 release notes — SKIP LOCKED](https://www.postgresql.org/docs/9.5/release-9-5.html); [PostgreSQL 9.3 release notes — FOR KEY SHARE / FOR NO KEY UPDATE](https://www.postgresql.org/docs/9.3/release-9-3.html) (§3.1).
- Source PG: [`src/backend/access/heap/README.tuplock`](https://github.com/postgres/postgres/blob/master/src/backend/access/heap/README.tuplock) — thiết kế tuple lock, MultiXact, thứ tự chờ (§3.2, §3.3).
- Hironobu Suzuki — [The Internals of PostgreSQL, ch. 5 (Concurrency Control)](https://www.interdb.jp/pg/pgsql05.html) — tuple header, `t_xmax`, infomask.
- Craig Ringer — *What is SKIP LOCKED for in PostgreSQL 9.5?* (2ndQuadrant blog, 2016) — mẫu job queue (§3.6).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
