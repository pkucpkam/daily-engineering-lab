# DB-12 · Đáp án — Row locks, FOR UPDATE, SKIP LOCKED

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

| # | T1 giữ | T2 cần | Bị chặn? | Giải thích |
| :--- | :--- | :--- | :---: | :--- |
| a | `FOR NO KEY UPDATE` (UPDATE không đổi PK) | `FOR KEY SHARE` (FK check) | **Không** | Hai mức này tương thích — đây là lý do chúng tồn tại (lab `[2]`) |
| b | `FOR UPDATE` (DELETE) | `FOR KEY SHARE` | **Có** | `FOR UPDATE` xung đột với mọi mức. Khi T1 commit, T2 (RC) thấy dòng đã bị xóa → trả 0 dòng |
| c | `FOR SHARE` | `FOR SHARE` | **Không** | Share–share tương thích; `xmax` chuyển thành MultiXact chứa 2 xid |
| d | `FOR SHARE` | `FOR NO KEY UPDATE` | **Có** | `FOR SHARE` chặn mọi UPDATE |
| e | *(không có row lock)* | `FOR NO KEY UPDATE` | **Không** | `SELECT` thường không khóa dòng — MVCC |

**Sai phổ biến:** (a) "UPDATE khóa dòng nên INSERT bảng con phải chờ" — đúng với PG < 9.3 và với nhiều DB khác, sai với PG hiện đại. (e) "T1 đang đọc nên T2 phải chờ" — tư duy của DB dùng khóa đọc (DB2 RR, SQL Server không bật RCSI).
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Sai.** `FOR UPDATE` ghi `xmax` + infomask vào từng tuple → page bẩn + bản ghi WAL. Đây là "ghi nhẹ".
2. **Sai.** PG không có lock escalation; row lock không chiếm bộ nhớ chung nên không cần. (SQL Server/DB2 thì có.)
3. **Sai.** `NOWAIT` chỉ áp dụng cho **row lock**. Khóa cấp bảng `ROW SHARE` mà câu lệnh cần vẫn được lấy theo cách thông thường — nếu có `ALTER TABLE` đang giữ `ACCESS EXCLUSIVE`, câu `... FOR UPDATE NOWAIT` vẫn chờ. Muốn chặn cả trường hợp đó: `lock_timeout`.
4. **Sai.** `SKIP LOCKED` bỏ qua dòng đang bị khóa → tổng doanh thu thiếu dòng một cách im lặng. Báo cáo dùng `SELECT` thường (MVCC không bị chặn bởi row lock).
5. **Sai.** Trả về những pid đang chặn *trực tiếp* — với hàng đợi row lock, người xếp sau bị chặn bởi người đứng trước (tuple lock), không phải bởi người giữ khóa gốc (lab `[4]`: `T3 → [T2]`).
</details>

### E3
<details><summary>Xem đáp án</summary>

Câu gốc khóa **mọi dòng `orders` và mọi dòng `customers` tham gia kết quả**: các đơn `NEW` của khách `VIP` và chính các khách `VIP` đó. Khách VIP có 50 đơn → dòng khách đó bị khóa (một lần) và mọi màn hình cập nhật khách VIP bị chặn.

```sql
-- (a) chỉ khóa orders
... FOR UPDATE OF o;

-- (b) khóa orders mạnh, khách hàng chỉ "không được xóa/đổi PK", vẫn cho UPDATE tier
... FOR UPDATE OF o FOR KEY SHARE OF c;
```

(b) đúng vì `FOR KEY SHARE` chỉ xung đột với `FOR UPDATE` (DELETE/đổi PK); `UPDATE customers SET tier=...` lấy `FOR NO KEY UPDATE` → tương thích.

**Sai phổ biến:** viết `FOR UPDATE OF orders` khi đã đặt alias `o` — phải dùng tên alias như xuất hiện trong `FROM`.
</details>

### E4
<details><summary>Xem đáp án</summary>

- **4101** đã khóa `orders#10` rồi đứng yên (*idle in transaction* — app mở transaction, chạy lệnh rồi không commit: đang gọi dịch vụ ngoài, hoặc rò connection). Nó là **gốc**.
- **4102** đứng đầu hàng: đã lấy tuple lock, chờ `transactionid` của 4101.
- **4103**, **4104** xếp sau: chờ tuple lock do 4102 giữ → `blocked_by = {4102}`.

**Kill 4101**: `SELECT pg_terminate_backend(4101);` — `pg_cancel_backend` không đủ vì phiên idle không có câu lệnh nào đang chạy để hủy. Transaction của 4101 rollback → khóa hết hiệu lực → 4102 chạy, rồi tới 4103/4104.

**Vì sao không kill 4102:** 4102 chỉ là nạn nhân đứng đầu hàng. Kill nó thì 4103 hoặc 4104 lên đầu hàng và lại chờ 4101 — không giải quyết gì, còn mất một request hợp lệ.

**Phòng ngừa:** `idle_in_transaction_session_timeout` (ví dụ `60s`) để PG tự kết thúc phiên kiểu 4101; sửa code để không giữ transaction trong lúc chờ I/O.
</details>

### E5
<details><summary>Xem đáp án</summary>

Trước 9.3, PG chỉ có `FOR SHARE` và `FOR UPDATE`. Trigger kiểm tra FK khi INSERT bảng con dùng `SELECT ... FOR SHARE` trên dòng cha, và *mọi* `UPDATE` trên dòng cha (kể cả chỉ đổi `last_login`) lấy khóa exclusive. Hệ quả:

- INSERT đơn hàng mới cho khách #1 (FOR SHARE trên khách #1) chặn và bị chặn bởi `UPDATE customers SET last_login = now() WHERE id = 1`.
- Kịch bản deadlock kinh điển: T1 INSERT order (share-lock khách #1) rồi UPDATE khách #1; T2 cũng vậy → cả hai giữ share, cả hai xin exclusive → deadlock.

9.3 tách: FK check chỉ cần đảm bảo **khóa của dòng cha không đổi và dòng không bị xóa** → `FOR KEY SHARE`. UPDATE không đổi cột khóa tuyên bố điều đó → `FOR NO KEY UPDATE`. Hai mức này tương thích → hai luồng trên không còn chặn nhau. Chỉ DELETE hoặc đổi PK mới lấy `FOR UPDATE` và xung đột với FK check.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

Lời giải chạy được: [`LeaseQueueSolutionTest.java`](./lab/solutions/lab/database/rowlocks/solutions/LeaseQueueSolutionTest.java) — test `crashedWorkerJobsAreReclaimedAfterLeaseExpires`.

```sql
CREATE TABLE jobs (
    id BIGINT PRIMARY KEY, status TEXT NOT NULL,
    locked_by TEXT, lease_until TIMESTAMPTZ,
    attempts INT NOT NULL DEFAULT 0, done_count INT NOT NULL DEFAULT 0);
CREATE INDEX jobs_open_idx ON jobs (id) WHERE status IN ('PENDING', 'RUNNING');

-- claim (autocommit — transaction chỉ vài ms)
UPDATE jobs SET status='RUNNING', locked_by=:w,
       lease_until = clock_timestamp() + make_interval(secs => :lease), attempts = attempts + 1
 WHERE id IN (SELECT id FROM jobs
               WHERE status='PENDING' OR (status='RUNNING' AND lease_until < clock_timestamp())
               ORDER BY id LIMIT :batch FOR UPDATE SKIP LOCKED)
RETURNING id;

-- complete: chỉ người đang giữ lease
UPDATE jobs SET status='DONE', done_count = done_count + 1
 WHERE id = :id AND locked_by = :w AND status = 'RUNNING';
```

**Kết quả thực đo:** 300 job, 4 worker + 1 worker "chết" giữ 10 job (lease 1s): mọi job `DONE`, `done_count = 1` cho tất cả, đúng **10** job `attempts = 2`, `0` phiên idle in transaction.

**Ngữ nghĩa giao hàng: at-least-once.** Worker có thể xử lý xong (gửi mail) rồi chết trước khi `complete` → job được claim lại và gửi lần 2. Không thể đạt exactly-once chỉ bằng DB khi side effect nằm ngoài DB. Hệ quả: xử lý phải idempotent — ví dụ gửi kèm idempotency key cho nhà cung cấp, hoặc ghi "đã gửi" trong cùng transaction với side effect nếu side effect là ghi DB.

**Vì sao điều kiện `locked_by = :w` ở complete:** worker A bị treo quá lease, worker B claim lại (đổi `locked_by = B`). A tỉnh dậy và gọi complete → `0 rows` → A biết mình đã mất quyền, không ghi đè.

**Sai phổ biến:**
- Claim bằng `SELECT ... FOR UPDATE SKIP LOCKED` rồi commit *mà không đổi status* → khóa mất ngay khi commit, worker khác lấy lại cùng job.
- Dùng `now()` trong transaction dài để so lease — `now()` là thời điểm bắt đầu transaction.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`LockOrderingSolutionTest.java`](./lab/solutions/lab/database/rowlocks/solutions/LockOrderingSolutionTest.java).

- **Bản lỗi:** `["OK", "40P01"]` (thứ tự hai phần tử thay đổi giữa các lần chạy). Bên bị hủy nhận lỗi sau khoảng `deadlock_timeout` = **~1 giây** chờ — PG chỉ chạy bộ dò chu trình khi một phiên đã chờ lâu hơn ngưỡng này.
- **Bản sửa:**
  ```sql
  SELECT id FROM account WHERE id IN (:from, :to) ORDER BY id FOR UPDATE;
  ```
  Cả hai transaction cùng cố khóa `id = 1` trước → một bên chờ ở dòng đầu tiên, không bao giờ giữ dòng 2 trong lúc chờ dòng 1 → không có chu trình. 5/5 lần `["OK", "OK"]`, tổng số dư vẫn `2000`.

**Vì sao không chỉ "bắt 40P01 rồi retry":** retry vẫn cần (deadlock có thể đến từ nơi khác), nhưng mỗi deadlock tốn ≥ 1 giây chờ + một lần rollback. Khóa theo thứ tự loại bỏ nguyên nhân.

**Sai phổ biến:** sắp xếp trong Java bằng `Math.min/max` rồi gọi 2 câu `FOR UPDATE` — đúng, nhưng dễ bị phá khi người sau thêm tài khoản thứ ba (phí) mà quên sắp xếp. Một câu SQL với `ORDER BY` an toàn hơn.
</details>

### E8
<details><summary>Xem đáp án</summary>

> ⚠️ Số liệu dưới đây là **ước tính theo cơ chế**, chưa đo trong môi trường soạn — bạn cần tự đo.

- **(a)** `SELECT count(*)`: ~0 byte WAL (có thể vài byte nếu lần đọc đầu tiên đặt hint bit và `wal_log_hints`/checksum bật — khi đó có thể sinh full-page image).
- **(b)** `FOR UPDATE` 100.000 dòng: mỗi dòng một bản ghi WAL `LOCK` cỡ vài chục byte → **vài MB**; ngoài ra lần sửa đầu tiên mỗi page sau checkpoint có thể ghi **full-page image** (8 KB/page) → con số thực tế có thể lớn hơn nhiều.
- **(c)** `FOR SHARE` từ 2 transaction: transaction thứ hai phải tạo **MultiXact** cho từng dòng (ghi vào `pg_multixact/offsets` + `members`, cũng được WAL-log) và cập nhật lại `xmax` → thường **nhiều hơn (b)**.

Điểm cần rút ra: "khóa để đọc" trên tập lớn là thao tác ghi tốn kém, ảnh hưởng replication lag và checkpoint.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Giả thuyết**

| # | Giả thuyết | Kiểm chứng | Kết quả |
| :--- | :--- | :--- | :--- |
| H1 | Worker giữ khóa trong lúc gọi gateway chậm, các worker khác xếp hàng | `pg_stat_activity`: 7001 idle in transaction 6'41", 7002–7006 chờ theo chuỗi | **Khớp** |
| H2 | Gateway nhà mạng chậm/treo | Log/metric HTTP client: thời gian phản hồi, số timeout 60s | Cần thu thêm — khả năng cao là kích hoạt |
| H3 | DB quá tải | CPU DB 12% → loại | Loại |
| H4 | Worker chết / Quartz không chạy | CPU worker 2% nhưng có phiên DB active đang chờ → worker vẫn chạy, chỉ bị chặn | Loại |
| H5 | Thiếu index làm query claim chậm | `wait_event` là `transactionid`/`tuple` (chờ khóa), không phải I/O | Loại |

**2. Causal chain**
1. Gateway nhà mạng chậm (H2) → mỗi `gateway.send` mất tới 60s (timeout).
2. Worker 7001 khóa **50 dòng cũ nhất** (`ORDER BY created_at LIMIT 50 FOR UPDATE`) rồi gửi tuần tự → giữ transaction tới 50 × 60s = **50 phút** trong trường hợp xấu nhất. Khi đang chờ HTTP, phiên DB ở trạng thái *idle in transaction*.
3. 5 worker còn lại chạy cùng câu claim, nhắm **cùng 50 dòng** → 7002 đứng đầu hàng chờ xid của 7001; 7003–7006 chờ tuple lock sau 7002 (không có `SKIP LOCKED`).
4. Không worker nào lấy được job mới → hàng đợi tăng ~300 dòng/phút, OTP trễ.
5. Restart: kill các phiên → khóa nhả → 6 worker chạy lại, *ai* claim trước lại khóa 50 dòng và gặp gateway chậm → **kẹt lại sau ~3 phút** (thời gian để vài lần gửi đầu tiên chạm timeout). Restart không sửa nguyên nhân.

**3. Thiết kế lại**
- Claim ngắn + lease (lời giải E6), **`SKIP LOCKED`**, lô nhỏ (5–10), `ORDER BY id`.
- Gọi gateway **ngoài transaction**, timeout HTTP ngắn hơn lease (ví dụ HTTP 10s, lease 60s cho lô 5 job).
- `complete` có điều kiện `locked_by = :me`; thất bại → tăng `attempts`, quá ngưỡng → `DEAD`.
- Chống gửi trùng "quá nhiều": idempotency key `sms_id` gửi kèm gateway (nếu hỗ trợ); OTP vốn chịu được gửi lặp hiếm hoi; ghi `sent_at` trước khi complete.
- Phía DB: `idle_in_transaction_session_timeout = '60s'` cho role của worker — lưới an toàn.

**4. Test:** [`LeaseQueueSolutionTest.hungWorkerOnlyDelaysItsOwnJobsByOneLease`](./lab/solutions/lab/database/rowlocks/solutions/LeaseQueueSolutionTest.java) — 400 job, 5 worker khỏe + 1 worker claim 5 job rồi treo 60s. Thực đo: `baseline=1357ms`, `with hung=1348ms` — worker treo **không** làm chậm các worker khác; 5 job của nó được claim lại sau 1 lease (0,5s).

**5. Giám sát**

| Metric / alert | Ngưỡng gợi ý |
| :--- | :--- |
| Tuổi job `PENDING` cũ nhất: `now() - min(created_at)` | > 60s → cảnh báo, > 120s → page |
| Số job `PENDING` | tăng liên tục 5 phút |
| Phiên `idle in transaction` quá 30s (`pg_stat_activity`) | > 0 |
| Số phiên đang chờ khóa (`wait_event_type = 'Lock'`) | > 3 trong 1 phút |
| p99 thời gian gọi gateway | > 5s |

**Sai phổ biến:** "tăng số worker lên 20" — với `FOR UPDATE` không `SKIP LOCKED`, thêm worker chỉ thêm người xếp hàng.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. `FOR KEY SHARE` < `FOR SHARE` < `FOR NO KEY UPDATE` < `FOR UPDATE`. `UPDATE ... SET name` không đổi cột có unique index dùng cho FK → lấy `FOR NO KEY UPDATE`; FK check lấy `FOR KEY SHARE`; hai mức tương thích → INSERT bảng con chạy được.
2. Trong tuple: `t_xmax` = xid người khóa + bit `HEAP_XMAX_LOCK_ONLY` và bit mức khóa; nhiều người giữ → MultiXact. `pg_locks` chỉ chứa khóa trong bộ nhớ chung (bảng, xid...), nên không tăng theo số dòng. Cái giá: mỗi dòng bị khóa là một lần sửa page + WAL.
3. T2 lấy tuple lock rồi chờ `transactionid` của T1. T3 chờ tuple lock do T2 giữ. `pg_blocking_pids(T3)` = `{T2}`.
4. Khóa dòng của cả `orders` lẫn `customers` tham gia kết quả. Viết `FOR UPDATE OF o`. Phía nullable của outer join có thể là dòng "NULL" không tồn tại vật lý → không có tuple để khóa → PG từ chối (`0A000`).
5. Claim: `UPDATE jobs SET status='RUNNING', locked_by, lease_until, attempts+1 WHERE id IN (SELECT id ... WHERE status='PENDING' OR (status='RUNNING' AND lease_until < now()) ORDER BY id LIMIT n FOR UPDATE SKIP LOCKED) RETURNING ...`; partial index `ON jobs(id) WHERE status IN ('PENDING','RUNNING')`; worker chết → lease hết hạn → claim lại; complete có `locked_by = me`. Đảm bảo: at-least-once → xử lý idempotent. (Biến thể giữ khóa trong lúc xử lý: worker chết → connection đứt → rollback → job tự về hàng đợi; chỉ hợp job ngắn.)
</details>
