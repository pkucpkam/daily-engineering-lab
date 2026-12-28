# DB-14 · Đáp án — Connection pool: HikariCP sizing & exhaustion

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. `8 × 2 + 0 = 16` connection — **tổng cho mọi client** của DB, là điểm khởi đầu để đo, không phải con số cuối.
2. Little's Law: `3.000 req/s × 0,004s = 12` connection ở trung vị. Nên tính thêm với một phân vị cao hơn hoặc trung bình (trung bình mới là đại lượng trong Little's Law, và trung bình > p50 khi có đuôi dài). Với p99 = 20ms: `3.000 × 0,02 = 60` — không cần 60 liên tục, nhưng dao động có thể chạm tới. Thực tế: chọn ~16–20, đặt `connectionTimeout` hợp lý để hấp thụ dao động ngắn. Không dùng p99 làm trung bình — sẽ thừa gấp nhiều lần.
3. Hiện tại: `12 × 15 + 2 × 10 + 5 = 205` > `200 − 3 = 197` slot cho user thường → ngay hôm nay đã có thể nhận `FATAL: sorry, too many clients already` khi mọi pool đầy (Hikari pool cố định thì gần như chắc chắn khi khởi động hết). Scale lên 16 pod: `16 × 15 + 25 = 265`. Cần: giảm pool mỗi pod (16 core DB → tổng ~32–40 là đủ cho OLTP), hoặc PgBouncer.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Sai.** CPU-bound: thông lượng bão hòa ở ~số core, pool lớn hơn chỉ làm từng query chậm hơn (lab: pool 12 `136 req/s, p50 86ms`; pool 200 `130 req/s, p50 1.491ms`), và trên DB thật còn giảm thông lượng.
2. **Sai.** HikariCP không chấp nhận giá trị < `2000ms` — nó **tắt** leak detection và log `leakDetectionThreshold is less than 2000ms or more than maxLifetime, disabling it` (đã gặp trong lab).
3. **Sai.** Pool cạn thường đi kèm DB rảnh (lab `[3]`: 5 phiên ngủ). Nghĩa là connection bị giữ lâu, không phải DB thiếu sức.
4. **Sai.** Khi tải tăng đột ngột, pool phải mở connection mới (lab: `~26ms`/connection trên Windows, + xác thực) đúng lúc đang cần nhanh nhất. HikariCP khuyên pool cố định.
5. **Sai.** Ở transaction mode, server connection được chia giữa nhiều client sau mỗi transaction → `SET` cấp phiên "rò" sang client khác. Dùng `SET LOCAL` trong transaction, hoặc đặt ở cấp role/database.
</details>

### E3
<details><summary>Xem đáp án</summary>

- `30004ms` — chờ đúng `connectionTimeout` mặc định (30s) rồi bỏ cuộc → mỗi request lỗi đã treo 30 giây.
- `total=20` — pool đã mở đủ 20 connection (đúng max).
- `active=20, idle=0` — cả 20 đang bị mượn.
- `waiting=143` — 143 thread đang xếp hàng chờ.

Ba câu hỏi đầu tiên:
1. **20 connection đang được dùng để làm gì?** → `pg_stat_activity` lọc theo `application_name`: `idle in transaction`? query dài? chờ khóa?
2. **Thời gian giữ connection có tăng đột biến không?** → `hikaricp_connections_usage_seconds`; nếu tăng → tìm thứ chậm bên trong (HTTP trong transaction, query, khóa).
3. **Có rò không?** → `active` có về 0 lúc thấp điểm không; bật `leakDetectionThreshold`; thread dump xem thread nào đang giữ.

Thêm: `connectionTimeout = 30s` cần giảm — đang biến mỗi lỗi thành 30 giây treo thread.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Với pool 2, chỉ 2 query chạy cùng lúc → mỗi query gần như có CPU riêng (~30–50ms). Những thread "may mắn" vừa trả connection và mượn lại ngay (thread-local reuse của `ConcurrentBag`) hoặc chen vào lúc connection vừa rảnh đều có latency thấp → p50 thấp. Những thread kém may mắn chờ rất lâu, nhiều thread chạm `connectionTimeout = 30s` (`382` timeout) → p99 = 30s. Latency trung bình ≈ `200 / 47 ≈ 4,3s`. Phân phối cực kỳ lệch.

(b) Pool 200 (`p99 = 3.145ms`) là cấu hình duy nhất trong bảng có p99 < 5s — vì **không ai phải chờ pool**, CPU được chia đều nên mọi request đều ~1,5s. Các pool nhỏ hơn có p99 ~22s do hàng chờ không công bằng.

(c) Không áp dụng trực tiếp vì: (1) với 200 client đóng (closed loop) và CPU-bound, latency trung bình bị Little's Law cố định ở `200 / X` — vấn đề thật là **quá tải** (200 request đồng thời trên 12 core với query 30ms → cần ~6,7 giây CPU cho mỗi vòng), không có pool size nào "chữa" được; giải pháp đúng là giảm tải/tăng năng lực/giới hạn đồng thời ở cửa vào và trả lỗi nhanh. (2) Production là hệ mở với tốc độ đến biến động, có I/O, khóa, bộ nhớ — chi phí pool lớn cao hơn nhiều so với lab cùng máy. (3) Hàng chờ không công bằng có thể giảm bằng `connectionTimeout` ngắn + giới hạn đồng thời ở tầng HTTP.
</details>

### E5
<details><summary>Xem đáp án</summary>

| Thói quen | Vì sao hỏng | Thay thế |
| :--- | :--- | :--- |
| `SET search_path/statement_timeout/...` (không `LOCAL`) | Trạng thái gắn server connection, bị chia cho client khác | `SET LOCAL` trong tx; cấu hình ở `ALTER ROLE ... SET` |
| Session advisory lock (`pg_advisory_lock`) | Khóa ở lại server connection sau khi tx xong, client khác "thừa kế" | `pg_advisory_xact_lock` |
| Server-side prepared statement (pgjdbc dùng sau `prepareThreshold=5` lần) | Statement được prepare trên server conn A, lần sau client được gán server conn B → `prepared statement "S_1" does not exist` | `prepareThreshold=0`, hoặc PgBouncer ≥ 1.21 với `max_prepared_statements > 0` |
| `LISTEN/NOTIFY` | Cần phiên cố định để nhận notify | Kết nối riêng không qua PgBouncer (hoặc session mode) cho listener |
| Temp table dùng qua nhiều transaction | Bảng tạm gắn phiên server | `ON COMMIT DROP` trong 1 tx, hoặc bảng thường |
| `WITH HOLD` cursor | Sống qua transaction | Đọc theo trang (keyset pagination) |
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng làm:** thêm vào `PoolLab` một biến thể `sizing` nhận "bộ chọn câu SQL" — ví dụ `i % 10 < 7 ? CPU_SQL : WAIT_SQL`. Chạy pool `6, 12, 18, 24, 36, 48, 100`.

**Kết quả mong đợi (xu hướng — chưa đo trong môi trường soạn):** đầu gối của MIXED nằm **giữa** CPU (~số logical core = 12 trên máy người soạn) và WAIT (càng lớn càng tốt) — thường khoảng `1,3–2 ×` số core. Lý do: 30% thời gian, một connection đang ngủ không dùng CPU → cần thêm connection để giữ CPU bận.

**So với công thức:** `core × 2 + spindles` với 6 core vật lý → `12` + `0` (dữ liệu trong RAM). Khớp với CPU-bound vì hyper-threading cho 12 logical core. Little's Law với số đo thật: `X × E[usage]` — ví dụ X = 140 req/s, E[usage] ≈ 80ms → `~11`. Lệch giữa công thức và đo thường đến từ: (1) client và DB chung máy; (2) hyper-threading không bằng 2 core thật; (3) query không thuần CPU.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`LeakFreeDaoSolutionTest.java`](./lab/solutions/lab/database/pool/solutions/LeakFreeDaoSolutionTest.java).

```java
Connection c = null; PreparedStatement ps = null; ResultSet rs = null;
try {
    c = ds.getConnection();
    ps = c.prepareStatement(...);
    rs = ps.executeQuery();
    if (!rs.next()) return null;      // vẫn qua finally
    ...
    return v;
} finally {
    closeQuietly(rs);                 // ngược thứ tự mở
    closeQuietly(ps);
    closeQuietly(c);                  // cuối cùng: trả connection về pool
}
```

**Kết quả thực đo:** 1.000 lần gọi, `50` exception (khi `customerId % 20 == 13`), sau cùng `active = 0`, `idle = total`.

- **Thứ tự đóng:** ngược thứ tự mở. Đóng connection trước có thể làm `rs.close()` ném lỗi; với pool, `Connection.close()` trả connection về — pool (Hikari) sẽ đóng statement còn mở, nhưng không nên dựa vào.
- **Không che lỗi gốc:** nếu `close()` ném exception trong `finally` mà không bắt, exception đó **thay thế** exception gốc từ khối `try` → mất thông tin lỗi thật. Mỗi lệnh đóng phải tự bắt lỗi (Java 7 try-with-resources làm điều này và gắn lỗi đóng vào `getSuppressed()`).

**Sai phổ biến:** đóng trong `catch` thay vì `finally` (bỏ sót nhánh `return`); một `try/catch` chung cho cả 3 lệnh close (lỗi ở cái đầu làm bỏ qua cái sau → rò connection).
</details>

### E8
<details><summary>Xem đáp án</summary>

Lời giải: [`BulkheadPoolSolutionTest.java`](./lab/solutions/lab/database/pool/solutions/BulkheadPoolSolutionTest.java).

**Kết quả thực đo** (500 request API, 12 luồng báo cáo liên tục):

| Cấu hình | API thành công | API timeout | p99 API |
| :--- | ---: | ---: | ---: |
| Pool chung 10 | 266 | **234** | 953ms |
| Báo cáo 3 + API 7 | **500** | **0** | 607ms |

*(Số dao động giữa các lần chạy: một lần khác người soạn đo `137 / 363` cho pool chung.)*

**Vì sao tổng 10 như nhau mà (b) tốt hơn:** vấn đề không phải *số* connection mà là *ai* được dùng chúng. Trong pool chung, 12 báo cáo × 2 giây chiếm gần như toàn bộ 10 connection mọi lúc; request API 5ms phải đợi một báo cáo kết thúc (~2s) > `connectionTimeout = 1s`. Bulkhead giới hạn báo cáo ở 3 connection → 7 connection luôn dành cho API, mà API chỉ cần `X × 5ms` connection.

**Cách khác:**
1. Giới hạn đồng thời của báo cáo ở tầng app (Semaphore/Resilience4j Bulkhead với 3 permit) trước khi mượn connection.
2. Chạy báo cáo trên **read replica** (pool + DB riêng hoàn toàn).
3. Đưa báo cáo vào hàng đợi (job bất đồng bộ — [DB-12](../12-row-locks-skip-locked/README.md)) với số worker cố định.

**Sai phổ biến:** tăng pool chung lên 30 — báo cáo sẽ chiếm 12 connection, API còn 18, *tạm* ổn; đến khi có 30 người chạy báo cáo thì lặp lại.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Giả thuyết**

| # | Giả thuyết | Kiểm chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | Connection bị giữ lâu do gọi HTTP trong `@Transactional` | `usage p50 = 1,9s`, `p99 = 12,4s` ≈ `payment p99 = 11,8s`; 104/120 phiên `idle in transaction` | **Khớp** |
| H2 | Pool quá nhỏ | Little's Law bên dưới — pool 20 đủ nếu giữ connection 6ms | Loại (là triệu chứng) |
| H3 | DB quá tải | CPU 22%, phần lớn phiên idle | Loại |
| H4 | Query `/checkout` chậm đi | 16 phiên active; nhiều khả năng đang **chờ row lock** của `inventory.reserve` do các tx idle giữ | Hệ quả của H1 |

**Little's Law** (mỗi pod):
- Hiện tại: `L = λ × W = 9 req/s × 1,9s ≈ 17` connection ở trung vị; chỉ cần W tăng nhẹ (đuôi 12,4s) là vượt 20 → cạn, `pending = 85`.
- Tăng pool lên 60: tại 11:30, W của cổng thanh toán tiếp tục tăng; `9 × 12,4 ≈ 112` > 60 → vẫn cạn khi W chạm đuôi. Thêm vào đó: `6 pod × 60 = 360` phiên tới DB, phần lớn `idle in transaction` **giữ row lock trên inventory** → các checkout khác chờ khóa → W còn tăng thêm. **Không tăng pool.**

**2. Causal chain**
1. Release tuần trước đưa lời gọi HTTP đồng bộ tới cổng thanh toán vào **giữa** `@Transactional`.
2. 11:25–11:40 cổng thanh toán chậm (p99 11,8s) — nhiều khả năng giờ cao điểm của *họ* (cần xác nhận bằng `payment_gateway_latency` theo giờ trong tuần).
3. Mỗi checkout giữ 1 connection + transaction mở + **row lock trên inventory** suốt thời gian chờ HTTP → `idle in transaction` (104 phiên).
4. Các checkout khác cùng mặt hàng chờ row lock → thời gian giữ connection của chính chúng cũng tăng (16 phiên active đang chờ).
5. `λ × W` > 20 → pool cạn → 85 thread chờ, `connectionTimeout = 30s` → request treo 30s → p99 30s, lỗi 500 8%.

**3. Thiết kế lại**

```mermaid
sequenceDiagram
    participant API
    participant DB
    participant PG as Payment Gateway
    API->>DB: TX1 (ms): INSERT order status=PENDING_PAYMENT, idempotency_key#59; reserve inventory (UPDATE ... atomic)#59; COMMIT
    API->>PG: charge(order_id, idempotency_key) — KHÔNG giữ connection, timeout 5s
    alt thành công
        API->>DB: TX2 (ms): UPDATE order SET status=PAID WHERE id=? AND status='PENDING_PAYMENT'#59; INSERT receipt#59; COMMIT
    else timeout / không rõ kết quả
        API->>DB: TX2: UPDATE order SET status=PAYMENT_UNKNOWN
        Note over API,PG: job đối soát (DB-12 queue) hỏi lại cổng theo idempotency_key
    else thất bại rõ ràng
        API->>DB: TX2: status=PAYMENT_FAILED#59; release inventory
    end
```

- Idempotency key gửi kèm cổng thanh toán → retry không trừ tiền 2 lần ([idempotency.md](../../notes/idempotency.md)).
- **App chết sau khi thanh toán thành công nhưng trước TX2:** order kẹt ở `PENDING_PAYMENT` → job đối soát quét order `PENDING_PAYMENT` quá N phút, hỏi cổng theo idempotency key, chuyển sang `PAID` hoặc `PAYMENT_FAILED`.
- Reserve inventory bằng atomic `UPDATE stock SET qty = qty - ? WHERE id = ? AND qty >= ?` → row lock chỉ giữ vài ms.

**4. Tính lại:** `9 req/s × 0,006s ≈ 0,05` connection trung bình mỗi pod — pool 20 thừa rất nhiều; có thể giảm xuống 5–10/pod để tổng toàn hệ thống (6 pod) khoảng 30–60, phù hợp DB 16 core.

**5. Cấu hình & alert**
- Hikari: `maximumPoolSize = 10`, `minimumIdle = 10`, `connectionTimeout = 2000`, `leakDetectionThreshold = 10000` (bắt các transaction giữ > 10s như lỗi này).
- DB: `ALTER ROLE checkout_app SET idle_in_transaction_session_timeout = '30s'`.
- Alert: `hikaricp_connections_pending > 0` trong 1 phút; `hikaricp_connections_usage_seconds p99 > 1s`; số phiên `idle in transaction` > 5; latency cổng thanh toán p99 > 3s.

**Sai phổ biến:** chỉ đưa lời gọi HTTP ra sau `COMMIT` mà không có trạng thái trung gian/đối soát → mất dấu giao dịch khi app chết giữa chừng.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. TCP (+TLS) → startup → xác thực SCRAM (nhiều round-trip, băm) → postmaster tạo backend process → khởi tạo catalog cache. Trên Windows tạo process đắt hơn `fork()`. Mượn từ pool chỉ là lấy một đối tượng có sẵn khỏi `ConcurrentBag` (vài thao tác CAS) → µs. Lab: `26,3ms` vs `3,4µs`.
2. Pool ≥ 12 (số logical core) → CPU bận 100%; thêm connection chỉ chia CPU cho nhiều query hơn → mỗi query chậm theo tỉ lệ (p50 ∝ pool), tổng công việc/giây không đổi. Latency trung bình = `N_client / X` (Little's Law, hệ đóng 200 client) — không phụ thuộc pool; pool chỉ dời chỗ chờ (pool vs DB).
3. Context switch + cache CPU; tranh chấp LWLock (buffer mapping, WAL, lock manager); hàng đợi I/O; `work_mem × N` → spill/OOM; chi phí snapshot theo số backend. Pool lớn tốt hơn khi query chủ yếu **chờ** thứ không dùng CPU của DB (I/O đĩa với nhiều đĩa, network) — lab WAIT: tuyến tính tới 200.
4. App: `SQLTransientConnectionException ... (total, active, idle, waiting)`, `active == max`, `pending > 0`, acquire time tăng tới `connectionTimeout`, thread dump nhiều thread ở `ConcurrentBag.borrow`. DB: số phiên = pool (không tăng), CPU thấp, phiên `idle in transaction`/`active` lâu/`wait_event_type = Lock`. Kết luận: connection bị **giữ lâu** — tìm thứ đang giữ, đừng tăng pool.
5. Giải quyết: hàng nghìn client (nhiều instance/serverless) dùng chung vài chục backend PG → giới hạn tổng số process. Phá: `SET` cấp phiên, session advisory lock, server-side prepared statement (bản cũ), `LISTEN/NOTIFY`, temp table/cursor `WITH HOLD` qua nhiều transaction.
</details>
