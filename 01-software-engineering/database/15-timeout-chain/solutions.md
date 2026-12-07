# DB-15 · Đáp án — Timeout chain: client → app → pool → DB

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

a–3, b–4, c–1, d–2, e–5. Thông điệp lấy đúng từ lab `[1]`. Riêng `08006` không chỉ ra nguyên nhân: cùng một thông điệp cho cả phiên bị server giết (`idle_in_transaction_session_timeout`, `pg_terminate_backend`), client tự đóng (`socketTimeout`), hoặc mạng đứt. Phải xem log DB (`FATAL: terminating connection due to idle-in-transaction timeout`) để phân biệt.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Sai.** `socketTimeout` chỉ làm client thôi đọc; query vẫn chạy (lab: ghosts = 1 sau khi client nhận `08006`).
2. **Sai.** Transaction reaper của Narayana đánh dấu rollback-only và rollback ở thread khác, không dừng câu lệnh JDBC đang chạy; query chạy hết rồi commit thất bại. Muốn dừng query: `set-tx-query-timeout` của datasource hoặc `statement_timeout`.
3. **Đúng** — `SET` (không `LOCAL`) gắn vào phiên, sống tiếp khi connection quay về pool. Dùng `SET LOCAL` trong transaction (lời giải E7 kiểm chứng `SHOW statement_timeout` = `0` sau commit).
4. **Sai.** Chờ khóa là một phần thời gian câu lệnh; `lock_timeout ≥ statement_timeout` thì `lock_timeout` không bao giờ kích hoạt (statement_timeout hủy trước). Đặt `lock_timeout` nhỏ hơn để phân biệt "chờ khóa" với "query chậm".
5. **Sai.** Áp dụng cho mọi phiên: `pg_dump`, migration, `CREATE INDEX`, báo cáo — chúng bị hủy giữa chừng. Đặt theo role (`ALTER ROLE ... SET`), role báo cáo/batch có giá trị riêng.
</details>

### E3
<details><summary>Xem đáp án</summary>

Client `10s` > Nginx `proxy_read_timeout 9s` > app deadline `8s` > `statement_timeout` `≤ 5s` (hoặc theo deadline còn lại) > `lock_timeout` `1s`. Hikari `connectionTimeout` `1s` (cùng nằm trong ngân sách app). pgjdbc `socketTimeout` **ngoài** quy tắc giảm dần: đặt `> statement_timeout`, ví dụ `15–30s`, chỉ là lưới cuối khi mạng chết im lặng. Nếu `socketTimeout < statement_timeout`, client đóng connection trước khi server kịp hủy → query ma + mất connection.
</details>

### E4
<details><summary>Xem đáp án</summary>

**Query ma:** query vẫn chạy trên DB sau khi bên yêu cầu (client/app) đã thôi chờ kết quả — tốn CPU/IO, giữ connection và có thể giữ khóa.

Ba cấu hình tạo ra:
1. Không có `statement_timeout` (hoặc lớn hơn client timeout) — lab `[2] WRONG`: 5 query ma, 20 query chạy xong cho "không ai".
2. Dựa vào `socketTimeout` để "hủy" — lab `[1]`: ghosts = 1.
3. Gateway/LB timeout nhỏ hơn app và không truyền tín hiệu hủy xuống; hoặc `future.get(timeout)` ở app mà không `Statement.cancel()`.

SQL: câu 1 của `lab/scripts/ghost-queries.sql` — `state = 'active' AND now() - query_start > '<client timeout>'`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Khi kết nối, server gửi **BackendKeyData** (PID của backend + secret key). Để hủy, client mở **kết nối TCP mới** tới postmaster và gửi gói **CancelRequest** chứa PID + secret. Postmaster kiểm tra rồi gửi tín hiệu (`SIGINT`) cho backend đó; backend đặt cờ ngắt và dừng ở lần `CHECK_FOR_INTERRUPTS` tiếp theo, trả `57014 canceling statement due to user request` trên connection gốc.

Không gửi được trên connection gốc vì giao thức là request/response tuần tự và backend đang bận thực thi — nó không đọc socket cho tới khi xong query. Đây cũng là lý do `socketTimeout` không hủy được gì. Hủy là "best effort": nếu query vừa xong trước khi tín hiệu tới, không có gì xảy ra.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng làm:** trong `chain`, khi `future.get` timeout, client submit lại request (tối đa 2 lần), mỗi lần với deadline 1s mới. Đếm query ma bằng cách lấy mẫu `activeAppQueries` mỗi 100ms và lấy max.

**Kết quả mong đợi (xu hướng — người soạn chưa đo biến thể này):**
- `WRONG`: 20 → 60 request lên server; query ma tối đa vẫn = 5 (giới hạn bởi pool), nhưng `wastedDb` ~ ×3 (≈ 180s) và `drain` ~ ×3 (≈ 36s). Pool là thứ duy nhất ngăn DB sụp — với pool lớn hơn, số query ma (và CPU DB) tăng theo.
- `RIGHT`: 60 request, mỗi request bị từ chối ở 250ms hoặc hủy ở 700ms → `wastedDb` tăng nhẹ (thêm vài lần 700ms), `drain` vẫn khoảng 2–3s (3 đợt), không có query ma.

**Quy tắc retry:** chỉ retry lỗi tạm thời (`40001`, `40P01`, `55P03`, pool timeout khi còn deadline); không retry `57014` do statement timeout (query vẫn sẽ chậm); exponential backoff + jitter; retry ở **một** tầng; giới hạn retry budget (ví dụ ≤ 10% số request); dừng khi deadline còn lại < thời gian một lần thử.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`DeadlinePropagationSolutionTest.java`](./lab/solutions/lab/database/timeout/solutions/DeadlinePropagationSolutionTest.java).

```java
long remainingMs = NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()) - MARGIN_MS;
if (remainingMs <= 0) throw new DeadlineExceeded(...);
c.setAutoCommit(false);
st.execute("SET LOCAL statement_timeout = " + remainingMs);
```

**Kết quả thực đo:** budget 1000ms, bước trước 600ms, query `pg_sleep(2)` bị hủy `57014`, toàn request **`968ms`** (< 1000ms), `activeAppQueries = 0`. Test (b): không chạm DB. Test (c): sau commit, `SHOW statement_timeout` trên chính connection đó = `0`.

**Biên an toàn (100ms):** đủ cho rollback, ghi log, serialize response, và độ trễ mạng tới client. Biên quá nhỏ → client vẫn có thể timeout trước khi nhận lỗi; quá lớn → cắt mất ngân sách của request khỏe. Đo p99 của "thời gian từ lỗi DB tới khi response rời app" để chọn.

**Sai phổ biến:** dùng `SET` thay `SET LOCAL` (rò sang request sau); quên `setAutoCommit(false)` (`SET LOCAL` ngoài transaction chỉ có tác dụng tới hết câu lệnh đó, PG cảnh báo `WARNING: SET LOCAL can only be used in transaction blocks`); dùng `setQueryTimeout` (độ phân giải giây — 400ms còn lại làm tròn thành 0 = không giới hạn!).
</details>

### E8
<details><summary>Xem đáp án</summary>

Lời giải: [`IdleInTransactionGuardSolutionTest.java`](./lab/solutions/lab/database/timeout/solutions/IdleInTransactionGuardSolutionTest.java).

```sql
ALTER ROLE app SET idle_in_transaction_session_timeout = '500ms';  -- connection MỚI của role
```

**Kết quả thực đo:** người chờ khóa được chạy sau **`509ms`**; phiên treo khi "quay lại" nhận lỗi `08xxx` (connection bị server đóng); `qty` = 9 (chỉ thay đổi của người thứ hai được commit — thay đổi của phiên treo bị rollback).

**Tác dụng phụ với app:** connection trong pool đã chết; Hikari phát hiện khi trả/kiểm tra và loại bỏ; app nhận `SQLException` (`08006`) ở câu kế tiếp hoặc lúc `commit()` → phải coi là **transaction thất bại**, không được giả định đã lưu. Nếu đã gọi SOAP thành công trước đó → cần đối soát/bù trừ (giống E9 của DB-14).

Với hệ thống thật, 500ms quá ngắn — chọn lớn hơn thời gian "nghỉ" hợp lệ dài nhất giữa các câu lệnh trong một transaction (thường `5–30s` cho OLTP), và sửa code để không gọi SOAP trong transaction.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Hệ số khuếch đại**
- Mobile: 1 + 3 retry = **4** lần, mỗi lần bỏ đi sau 8s.
- Nginx `proxy_next_upstream error timeout`: một lần mobile gửi có thể được thử trên mỗi upstream. Nhưng `proxy_read_timeout 60s` > 8s → mobile bỏ đi trước khi Nginx kịp timeout, nên lần thử tiếp ở Nginx thường không xảy ra trong vòng đời một lần gửi. Tuy nhiên Nginx **không** hủy request đang chạy ở upstream khi client đóng (mặc định `proxy_ignore_client_abort off` chỉ đóng kết nối upstream; JBoss không dừng servlet).
- Mỗi lần gửi = 1 query 45s chạy tới cùng (không `statement_timeout`; JTA 300s không dừng query).
- → Mỗi lần bấm ≥ **4 query × 45s = 180s CPU-DB**, trong đó chỉ ≤ 8s đầu có người chờ. Người dùng bấm lại nhiều lần → ×N. Với 50 người dùng mở màn hình cuối ngày: ≥ 200 query đồng thời — khớp `212 active`.

**2. Causal chain**
1. Màn hình mới chạy query 45s vào giờ cao điểm cuối tháng.
2. Mobile timeout 8s → retry 3 lần; mỗi lần tạo query mới, query cũ vẫn chạy (không có timeout nào ở tầng trong < 8s).
3. 212 query báo cáo chiếm connection (`blocking-timeout-millis=30s` → thread JBoss chờ 30s mới lỗi) và CPU DB 100%.
4. CPU bão hòa → mọi query khác chậm theo, gồm `UPDATE orders` (51 phiên): chúng cạnh tranh CPU, và có thể chờ khóa dòng do các transaction `idle in transaction` (17) đang giữ — những transaction này là request bị chậm giữa chừng.
5. Pool JBoss cạn → API khác chờ 30s rồi lỗi; thread JBoss cạn; health check thất bại; Nginx đánh dấu upstream lỗi → dồn tải sang node còn lại → node đó cũng chết.
6. Người dùng thấy lỗi → bấm lại → vòng xoáy kéo dài 25 phút.

**3. Timeout chain mới**

| Tầng | Giá trị | Lý do |
| :--- | :--- | :--- |
| Mobile | 8s, retry tối đa 1 lần với backoff + jitter, chỉ cho GET/idempotent | giảm khuếch đại |
| Nginx `proxy_read_timeout` | 7s; `proxy_next_upstream error` (bỏ `timeout`) cho POST | không retry khi upstream có thể đang xử lý |
| App deadline (filter) | 6s | < Nginx |
| JBoss `blocking-timeout-millis` | 1000 | fail fast khi pool cạn |
| `set-tx-query-timeout=true` + JTA timeout 6s | hủy query theo thời gian còn lại của tx | gần nhất với deadline propagation |
| Role `app_oltp`: `statement_timeout` | 3s | không query OLTP nào được > 3s |
| `lock_timeout` | 1s | |
| `idle_in_transaction_session_timeout` | 15s | lưới an toàn |
| Role `app_report` (pool riêng, 3–5 connection): `statement_timeout` | 2min | báo cáo được phép chậm, nhưng có giới hạn và bị bulkhead |
| pgjdbc `socketTimeout` | 30s (OLTP), 180s (report) | > statement_timeout |

**4. Không phải timeout**
- Báo cáo **bất đồng bộ**: bấm "Tạo báo cáo" → job (hàng đợi [DB-12](../12-row-locks-skip-locked/README.md)) → thông báo khi xong; chống bấm trùng bằng khóa theo (user, kỳ báo cáo) — advisory lock ([DB-13](../13-advisory-locks-contention/README.md)).
- Materialized view/bảng tổng hợp cập nhật định kỳ; hoặc chạy trên read replica.
- Bulkhead: pool riêng cho báo cáo ([DB-14](../14-connection-pool-sizing/README.md) E8).
- Index phù hợp cho query (DB-05/06) — 45s có thể chỉ còn vài giây.
- Retry budget và circuit breaker ở mobile/BFF.

**5. Khắc phục ngay (5 phút đầu)**
```sql
-- 1. Hủy query báo cáo đang chạy quá 10s (đã không còn ai chờ)
SELECT pg_cancel_backend(pid)
FROM pg_stat_activity
WHERE state = 'active' AND query LIKE 'SELECT b.region, sum(o.amount)%'
  AND now() - query_start > interval '10 seconds';
-- 2. Chặn query mới của màn hình đó tái tạo sự cố (tạm thời; connection mới của role)
ALTER ROLE app SET statement_timeout = '10s';
-- (connection cũ trong pool vẫn giữ giá trị cũ → kết hợp tắt tính năng bằng feature flag)
-- 3. Giết transaction treo giữ khóa quá 60s
SELECT pg_terminate_backend(pid) FROM pg_stat_activity
WHERE state = 'idle in transaction' AND now() - state_change > interval '60 seconds';
```
Song song: tắt màn hình bằng feature flag, tắt retry tự động ở mobile qua remote config nếu có.

**Sai phổ biến:** chỉ tăng `max_connections`/pool — thêm chỗ cho nhiều query ma hơn; restart DB — mất mọi transaction đang chạy, và sự cố quay lại khi người dùng bấm tiếp.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Client/gateway (thôi chờ — query còn chạy nếu không truyền xuống); pool `connectionTimeout` (chờ mượn connection — chưa chạm DB); `connectTimeout/loginTimeout` (thiết lập kết nối); `socketTimeout` (thôi đọc — **query còn chạy**); `setQueryTimeout` (CancelRequest — query bị hủy); `statement_timeout` (server hủy query); `lock_timeout` (server hủy khi chờ khóa); `idle_in_transaction_session_timeout` (server giết phiên, nhả khóa).
2. `socketTimeout` chỉ dừng phía client; backend đang thực thi không đọc socket nên không biết. `setQueryTimeout` mở kết nối phụ gửi CancelRequest (PID + secret key) → postmaster gửi SIGINT → backend dừng ở `CHECK_FOR_INTERRUPTS`.
3. Công việc ma 15s/request; connection bị giữ → pool cạn; retry khuếch đại tải; thread app bị chiếm → health check fail → lan truyền; khóa giữ lâu chặn phiên khác.
4. Client 10s > gateway 9s > app 8s (mục tiêu DB 2s) > pool 1s, statement 2s (hoặc deadline còn lại), lock 1s; idle_in_tx 10s; socketTimeout 15–30s (> statement). Mỗi tầng trong thất bại trước để tầng ngoài nhận câu trả lời.
5. Mỗi lần gọi DB dùng thời gian **còn lại** của request (trừ biên) làm `statement_timeout`, thay vì hằng số. `SET LOCAL` chỉ sống trong transaction → không rò sang request khác dùng lại connection từ pool.
</details>
