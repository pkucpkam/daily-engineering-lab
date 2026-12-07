# DB-13 · Đáp án — Advisory locks & lock contention

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

`SELECT` cần `ACCESS SHARE` — chỉ xung đột với `ACCESS EXCLUSIVE`.

| # | Khóa bảng của A | B bị chặn? |
| :--- | :--- | :---: |
| 1 | `ROW EXCLUSIVE` | Không (và row lock không chặn đọc MVCC) |
| 2 | `SHARE` | **Không** — nhưng mọi `INSERT/UPDATE/DELETE` bị chặn suốt thời gian build index |
| 3 | `SHARE UPDATE EXCLUSIVE` | Không (và ghi cũng không bị chặn) |
| 4 | `ACCESS EXCLUSIVE` | **Có** — dù với cột nullable không default, thao tác chỉ đổi catalog và kết thúc ngay khi lấy được khóa |
| 5 | `SHARE UPDATE EXCLUSIVE` | Không |
| 6 | `ACCESS EXCLUSIVE` | **Có** |

**Sai phổ biến:** (2) "CREATE INDEX khóa bảng nên chặn đọc" — nó chặn **ghi**, không chặn đọc. (4) "ADD COLUMN nullable là thao tác tức thì nên không sao" — tức thì *sau khi* có khóa; vấn đề là thời gian *chờ* khóa và hàng đợi phía sau nó.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Sai.** Session lock độc lập với transaction; chỉ nhả khi unlock hoặc phiên kết thúc (lab `[1]`: `sessionHeldAfterRollback=true`).
2. **Sai.** Reentrant có đếm: lock N lần cần unlock N lần (`heldAfterOneUnlockOfTwo=true`). `pg_advisory_unlock_all()` nhả hết.
3. **Sai.** Advisory lock nằm trong bảng khóa chung, hữu hạn (lab `[4]`: `53200` sau `34.112` khóa). Row lock nằm trong tuple, không giới hạn.
4. **Sai.** Yêu cầu đang chờ vẫn chặn các yêu cầu xung đột đến sau (soft block) — đây chính là cơ chế pile-up (lab `[5a]`).
5. **Sai.** Phiên idle không có câu lệnh nào để hủy. Cần `pg_terminate_backend`.
</details>

### E3
<details><summary>Xem đáp án</summary>

- **Gốc là 2190** ("Process holding the lock") — đang giữ một khóa xung đột với `AccessExclusiveLock` trên `invoice` (thường chỉ là `AccessShareLock` của một transaction đã `SELECT` rồi chưa kết thúc).
- 2231 là `ALTER TABLE` đứng đầu hàng.
- 2240–2250 nhiều khả năng là `SELECT`/`INSERT`/`UPDATE` bình thường trên `invoice`. Chúng nằm trong `Wait queue` của **đối tượng** `relation 16402`: hàng đợi là của đối tượng, không phải của một mức khóa. Yêu cầu `AccessShareLock` của chúng xung đột với `AccessExclusiveLock` đang chờ phía trước → phải đợi.

Hành động: xem 2190 là ai (`pg_stat_activity`), nếu idle in transaction → terminate; sau đó sửa migration để có `lock_timeout`.
</details>

### E4
<details><summary>Xem đáp án</summary>

Hai team dùng chung **không gian khóa `bigint`** của cả database. `customerId = 1050` và `orderId = 1050` là **cùng một khóa** → khóa khách hàng 1050 sẽ chặn nhầm đơn hàng 1050: chờ vô cớ, thậm chí deadlock giữa hai luồng không liên quan.

Quy ước:
- Dùng dạng hai khóa `int`: `pg_advisory_xact_lock(namespace, id)` với bảng namespace được đăng ký tập trung (ví dụ `1001 = INVOICE_BY_CUSTOMER`, `1002 = ORDER`, `2001 = JOB_SINGLETON`).
- Nếu id là `bigint` vượt `int`: dùng một khóa `bigint` với namespace ở bit cao (`(ns::bigint << 48) | id`) và tài liệu hóa, hoặc `hashtextextended('order:' || id, 0)` — chấp nhận xác suất va chạm rất thấp.
- Không dùng `String.hashCode()` của Java (32 bit, va chạm dễ, khác ngôn ngữ khác).

`pg_locks` hiển thị khóa hai `int` với `objsubid = 2`, khóa `bigint` với `objsubid = 1` — hai dạng không va chạm nhau.
</details>

### E5
<details><summary>Xem đáp án</summary>

1. **Session + `pg_try_advisory_lock`**: job trải qua nhiều transaction nên xact lock không giữ được suốt 20 phút. `try` để node khác bỏ qua ngay. Bắt buộc unlock trong `finally`; giữ connection riêng suốt job (không trả về pool giữa chừng); không dùng qua PgBouncer transaction mode.
2. **Xact + `pg_advisory_xact_lock`** (chờ): ngắn, cùng transaction với INSERT, tự nhả khi commit/rollback — không thể rò.
3. **`pg_try_advisory_xact_lock` trong transaction duyệt** (nếu thao tác duyệt nằm trọn trong 1 transaction) — trả `false` → báo "đang được xử lý". Nếu "đang duyệt" kéo dài qua nhiều request HTTP (người dùng mở form 10 phút), advisory lock **không phù hợp** — dùng cột `locked_by/locked_until` (khóa nghiệp vụ có lease) hoặc optimistic lock.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

Lời giải: [`BlockingTreeSolutionTest.java`](./lab/solutions/lab/database/advisory/solutions/BlockingTreeSolutionTest.java). Truy vấn cây: `AdvisoryLocksLab.BLOCKING_TREE_SQL` (cũng có ở [`scripts/blocking-tree.sql`](./lab/scripts/blocking-tree.sql)).

```sql
WITH RECURSIVE edges AS (
    SELECT a.pid, b.blocker FROM pg_stat_activity a
    CROSS JOIN LATERAL unnest(pg_blocking_pids(a.pid)) AS b(blocker)
), roots AS (
    SELECT DISTINCT blocker AS pid FROM edges WHERE blocker NOT IN (SELECT pid FROM edges)
)
SELECT r.pid, pg_terminate_backend(r.pid)
FROM roots r JOIN pg_stat_activity s ON s.pid = r.pid
WHERE s.state = 'idle in transaction'
  AND now() - s.state_change > interval '30 seconds';
```

**Kết quả thực đo:** 2 gốc, mỗi gốc `blocked_total = 2`; truy vấn terminate trả đúng **1** dòng (gốc A); 2 UPDATE của chuỗi A hoàn tất trong < 5s; gốc B (đang `active` với `pg_sleep(3)`) không bị đụng, tự nhả advisory lock khi xong.

**Vì sao không auto-terminate gốc `active`:** phiên active có thể là migration đang chạy dở, batch đối soát cuối ngày, hoặc VACUUM — kill nó có thể mất hàng giờ công việc hoặc để lại trạng thái dở dang (index `INVALID`). Gốc idle in transaction thì gần như luôn là lỗi (rò connection, tool BI, debug breakpoint) và rollback của nó an toàn hơn. Ngay cả vậy, nên log đầy đủ thông tin trước khi terminate.

**Sai phổ biến:** dùng `state_change` của **nạn nhân** để quyết định — phải là của **gốc**. Và quên `DISTINCT` → terminate cùng pid nhiều lần (vô hại nhưng log rối).
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`PerKeyMutexSolutionTest.java`](./lab/solutions/lab/database/advisory/solutions/PerKeyMutexSolutionTest.java).

**Kết quả thực đo:** không khóa → có cặp `(customer_id, no)` trùng (test khẳng định `> 0`); với `pg_advisory_xact_lock(1001, customer_id)` → `0` trùng, và mọi khách có `count(*) = max(no)` (không lỗ hổng). Các khách khác nhau vẫn chạy song song vì khóa theo từng khách.

**Cách khác — bảng bộ đếm:**
```sql
CREATE TABLE invoice_counter (customer_id INT PRIMARY KEY, last_no INT NOT NULL);
INSERT INTO invoice_counter VALUES (:c, 1)
ON CONFLICT (customer_id) DO UPDATE SET last_no = invoice_counter.last_no + 1
RETURNING last_no;
```

| | Advisory xact lock | Bảng counter + upsert |
| :--- | :--- | :--- |
| Ép buộc | Tự giác: đường ghi nào quên khóa sẽ phá | Mọi đường ghi đi qua upsert đều đúng (row lock do DB ép buộc) |
| Ghi thêm | Không | 1 dòng/khách, sinh dead tuple → cần vacuum |
| Thấy được | `pg_locks` | Thấy bằng SQL, có thể đối soát |
| Phù hợp | Logic phức tạp hơn "số tiếp theo" | Bộ đếm thuần túy |

Thêm `UNIQUE (customer_id, no)` trên `invoice` trong cả hai cách — lưới an toàn cuối cùng.

**Sai phổ biến:** dùng `SEQUENCE` — sequence đảm bảo duy nhất nhưng **có lỗ hổng** (rollback không trả lại số) và không tách theo khách.
</details>

### E8
<details><summary>Xem đáp án</summary>

```sql
-- (1) Thêm cột: ACCESS EXCLUSIVE, nhưng chỉ đổi catalog (cột nullable, không default / default không volatile từ PG 11)
SET lock_timeout = '2s';
ALTER TABLE orders ADD COLUMN note TEXT;
-- 55P03 → chờ 30s rồi retry, tối đa N lần; báo động nếu vẫn thất bại (có transaction dài cần xử lý)

-- (2) Index: SHARE UPDATE EXCLUSIVE — không chặn đọc/ghi; không chạy trong transaction block
SET lock_timeout = '2s';
CREATE INDEX CONCURRENTLY orders_customer_id_idx ON orders (customer_id);
-- Nếu thất bại giữa chừng → index INVALID còn lại:
--   SELECT indexrelid::regclass FROM pg_index WHERE NOT indisvalid;
--   DROP INDEX CONCURRENTLY orders_customer_id_idx;  rồi chạy lại

-- (3) FK hai bước
SET lock_timeout = '2s';
ALTER TABLE orders ADD CONSTRAINT orders_customer_fk
    FOREIGN KEY (customer_id) REFERENCES customers(id) NOT VALID;
-- SHARE ROW EXCLUSIVE trên orders và customers, nhưng không quét bảng → giữ khóa rất ngắn;
-- từ giờ mọi INSERT/UPDATE mới đã bị kiểm tra FK
ALTER TABLE orders VALIDATE CONSTRAINT orders_customer_fk;
-- SHARE UPDATE EXCLUSIVE trên orders (+ ROW SHARE trên customers): quét 50M dòng nhưng không chặn đọc/ghi
```

Lưu ý: `lock_timeout` khi không có `LOCAL` áp dụng cho cả phiên migration — đúng ý ở đây. Với Flyway, đặt trong script hoặc `initSql`.

Tái hiện bước (1) trên Docker: cửa sổ A `BEGIN; SELECT 1 FROM orders LIMIT 1;` — cửa sổ B chạy migration → `ERROR: canceling statement due to lock timeout` sau 2s — cửa sổ C `SELECT count(*) FROM orders` chạy bình thường trong và sau 2s đó. (Xem số đo tương tự từ lab `[5b]`: reader `2ms`, ALTER `55P03`.)

**Sai phổ biến:** đặt `statement_timeout` thay cho `lock_timeout` cho `VALIDATE CONSTRAINT` — sẽ hủy luôn phần quét bảng hợp lệ đang chạy lâu.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Giả thuyết**

| # | Giả thuyết | Bằng chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | Migration chờ khóa sau transaction dài, API xếp hàng sau migration | 5301 (flyway) `relation`, chặn bởi 5120; 196 phiên API chặn bởi 5301 | **Khớp** |
| H2 | Migration tự nó chậm (rewrite bảng) | `ADD COLUMN text` không default → chỉ đổi catalog; 5301 đang *chờ* (`wait_event = relation`), không chạy | Loại |
| H3 | DB quá tải CPU/IO | CPU 6%, IO bình thường | Loại |
| H4 | Bản v4.12 có query chậm mới | Phiên API chờ khóa, không chạy; query giống bản cũ | Loại |
| H5 | Pool API quá nhỏ | Pool cạn là *hậu quả*: 200 thread đều chờ khóa | Hệ quả, không phải gốc |

**2. Causal chain**
1. 09:40 người dùng Metabase mở dashboard; Metabase để lại phiên 5120 `idle in transaction` (xact_age 21'40") giữ `AccessShareLock` trên `invoice`.
2. 10:00:02 Flyway chạy `ALTER TABLE invoice ADD COLUMN` → cần `AccessExclusiveLock` → xung đột với 5120 → chờ (không có `lock_timeout`).
3. Mọi query API trên `invoice` cần `AccessShareLock` → xung đột với yêu cầu `AccessExclusiveLock` đứng trước trong hàng → xếp hàng (soft block).
4. 200 thread HikariCP đều bị giữ bởi query đang chờ → pool cạn (`pending threads 200`) → request mới chờ `connectionTimeout` → timeout 30s → LB 502.
5. Hồi phục chỉ có thể xảy ra khi **5120 kết thúc** hoặc **5301 bị hủy**.

**Mâu thuẫn "restart pod" vs "migration xong 10:04:11":** restart pod đóng các phiên API — và, nếu Flyway chạy trong pod lúc khởi động, đóng luôn phiên 5301 → hàng đợi tan → API hồi phục. Nhưng pod mới khởi động lại chạy Flyway → `ALTER` lại phải chờ 5120... *trừ khi 5120 đã kết thúc*. Migration hoàn tất ngay 10:04:11 (một giây sau restart) cho thấy gần như chắc chắn **5120 kết thúc quanh 10:04:10** — ví dụ người dùng đóng dashboard, Metabase tái chế connection, hoặc ai đó kill nó cùng lúc. Restart pod **được ghi công nhầm**. Dữ liệu cần để xác nhận: log PG với `log_disconnections = on` (thời điểm 5120 ngắt), log Metabase, `flyway_schema_history.installed_on` và `installed_by`, thời điểm pod Flyway thực sự chạy. Bài học: không kết luận "restart sửa được" khi chưa giải thích được cơ chế.

**3. Fix ngay (runbook)**
1. Chạy `blocking-tree.sql` → gốc 5120, `idle in transaction`, `application_name = Metabase`.
2. Ghi lại bằng chứng (pid, user, client_addr, xact_start, query).
3. `SELECT pg_terminate_backend(5120);` → `ALTER` lấy khóa, hoàn tất trong mili-giây, API hồi phục trong vài giây. Không cần restart pod.

**Phòng ngừa (nhiều tầng)**
- **DB config:** `ALTER ROLE metabase_ro SET idle_in_transaction_session_timeout = '60s'`; cân nhắc mức database cho mọi role (`5min`).
- **Migration:** mọi script DDL bắt đầu bằng `SET lock_timeout = '2s'` + retry có giới hạn trong pipeline; lint chặn `CREATE INDEX` thiếu `CONCURRENTLY`; chạy migration như một job riêng (không trong mỗi pod khởi động).
- **Quyền truy cập BI:** Metabase/BI đọc từ **replica**, không đọc primary; bật `autocommit` cho kết nối BI.
- **Giám sát:** alert khi có phiên `idle in transaction` > 2 phút trên primary; alert khi số phiên `wait_event_type = 'Lock'` > 10; `log_lock_waits = on`.
- **Ứng dụng:** HikariCP `connectionTimeout` ngắn (vài giây) để fail nhanh thay vì giữ thread 30s ([DB-14](../14-connection-pool-sizing/README.md), [DB-15](../15-timeout-chain/README.md)).

**4. Tái hiện:** lab `[5a]`/`[5b]` chính là sự cố này thu nhỏ. Số đo: không `lock_timeout` → `50/50` reader bị chặn, trung bình chờ `1225ms` (chỉ vì lab tự commit gốc sau ~1s; ngoài đời là tới khi gốc kết thúc); `lock_timeout = 200ms` → `0` reader bị chặn, reader `2ms`, migration nhận `55P03` và có thể retry.

**Sai phổ biến:** "kill Flyway" — giải quyết triệu chứng nhưng migration vẫn chưa chạy, và lần deploy sau sẽ lặp lại nếu gốc (phiên BI) còn đó.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. `ALTER` đang chờ `AccessExclusiveLock` (bị chặn bởi một transaction giữ `AccessShareLock`). `SELECT` mới cần `AccessShareLock` — tương thích với người đang giữ, nhưng xung đột với `ALTER` đang chờ **phía trước** trong hàng → phải đợi (soft block). Hàng: `[T0 giữ] ← ALTER chờ ← SELECT₁ ← SELECT₂ ...`.
2. (1) Xác nhận sự cố khóa (`wait_event_type = 'Lock'`); (2) dựng cây blocking bằng CTE đệ quy, tìm gốc (không bị ai chặn); (3) đọc `state`, `application_name`, `xact_age` của gốc; (4) ghi bằng chứng; (5) cancel/terminate gốc, rồi phòng ngừa. Cần đệ quy vì chuỗi có nhiều tầng: nhìn một tầng chỉ thấy nạn nhân đứng đầu hàng (ALTER), không thấy gốc.
3. `cancel` gửi tín hiệu hủy câu lệnh đang chạy, phiên và transaction vẫn còn (transaction chuyển sang aborted, khóa còn tới khi rollback). `terminate` đóng cả phiên → transaction rollback → khóa nhả. `cancel` vô tác dụng với phiên `idle in transaction` vì không có câu lệnh nào đang chạy.
4. Gắn với (dòng tồn tại vs số tùy ý) · ép buộc (DB vs tự giác) · lưu trữ (tuple + WAL vs shared memory) · số lượng (không giới hạn vs hữu hạn) · thời gian sống (tới cuối tx vs session/xact). Row lock: cập nhật số dư một tài khoản; khóa đơn hàng trước khi duyệt. Advisory: singleton job trên nhiều node; mutex cấp số hóa đơn theo khách khi chưa có dòng nào.
5. Lấy session lock rồi exception trước unlock → connection (phiên) trả về pool vẫn giữ khóa → phiên khác không bao giờ lấy được; request tình cờ nhận lại đúng connection thì lấy được (reentrant). Phòng: dùng xact lock; nếu bắt buộc session lock thì unlock trong `finally` và reset connection khi trả pool (`DISCARD ALL` / `pg_advisory_unlock_all()`).
</details>
