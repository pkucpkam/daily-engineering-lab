# PERF-03 · Đáp án — Little's Law & queueing theory cơ bản

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

a) `L = 300 × 0,12 = 36` request đồng thời.
b) `λ_max = L / W = 30 / 0,015 = 2.000` query/s.
c) `W = L / λ = 8 / 400 = 0,02s = 20ms`.
d) Coi topic + consumer là "hệ": `W = L / λ = 60.000 / 2.000 = 30 giây`. (Xấp xỉ: lag là số message chờ, chưa tính message đang xử lý; và chỉ đúng khi lag ổn định — lag đang tăng thì λ_vào > λ_ra, hệ không ổn định.)
</details>

### E2
<details><summary>Xem đáp án</summary>

`W = 20 / (1 − ρ)`: ρ = 0,5 → **40ms**; 0,75 → **80ms**; 0,9 → **200ms**; 0,95 → **400ms**.

SLO W < 100ms: `20 / (1 − ρ) < 100` → `ρ < 0,8`. Trong thực tế đặt thấp hơn (~0,7) vì tải dồn cục hơn Poisson và SLO thường là p99 (≈ 4,6 × W trong M/M/1: p99 < 100ms cần `ρ < 0,08` với S = 20ms — tức là SLO p99 = 100ms với S = 20ms gần như không đạt được bằng một server; cần nhiều server hoặc giảm S).
</details>

### E3
<details><summary>Xem đáp án</summary>

1. **Sai.** Little đúng cho mọi hệ ổn định, mọi phân phối, mọi thứ tự phục vụ. Poisson chỉ cần cho công thức M/M/1.
2. **Sai.** Chỉ đúng nếu thread là nút cổ chai. Nếu DB pool hay lock là nút cổ chai, thêm thread chỉ thêm người xếp hàng (lab: 200 → 1.000 thread, throughput vẫn 1.999 req/s).
3. **Sai.** M/M/1 ở ρ = 0,5: `Wq = ρS/(1−ρ) = S` — request trung bình chờ bằng đúng thời gian phục vụ. "Bận một nửa thời gian" không có nghĩa "không ai phải chờ", vì request đến ngẫu nhiên và hay đến khi server đang bận.
4. **Sai.** λ > μ → hệ **không ổn định**: hàng đợi tăng tuyến tính theo thời gian, latency tăng không giới hạn cho tới khi timeout/OOM/reject. Không có "latency trung bình" ổn định.
5. **Sai.** Phụ thuộc biến thiên (Kingman: Ca, Cs) và số server. Hệ đều đặn (D/D/1) ở ρ = 0,8 không có hàng đợi; tải dồn cục thì tệ hơn M/M/1. 1 server vs 2 server ở cùng ρ cũng khác (E7).
</details>

### E4
<details><summary>Xem đáp án</summary>

Little cho tầng app: muốn 1.200 req/s với 250ms mỗi request cần `L = 1.200 × 0,25 = 300` thread bận — nhưng chỉ có 200. Throughput trần của app: `200 / 0,25 = 800 req/s` < 1.200.

Vậy hệ **không ổn định**: 400 req/s dư thừa đang tích lũy ở hàng đợi trước Tomcat (accept queue / backlog / hàng đợi LB). Little ở LB: `1.200 × 1,1 ≈ 1.320` request trong hệ, chỉ ~200 trong thread → **~1.100 request chờ ngoài app**, không hiện trên bất kỳ metric app nào. Latency LB sẽ tiếp tục tăng theo thời gian, hoặc một phần request đang timeout (504) — kiểm tra error rate ở LB, `ss -lnt` Recv-Q, ListenOverflows.

Sai phổ biến: "tăng `maxThreads`". Phải hỏi trước: 250ms trong app gồm gì? Nếu phần lớn là chờ DB pool → nút cổ chai ở DB, tăng thread vô ích (§3.5).
</details>

### E5
<details><summary>Xem đáp án</summary>

| Hàng đợi | Thấy bằng |
| :--- | :--- |
| Hàng đợi/kết nối ở LB/reverse proxy | metric LB (active connections, queue time), `$upstream_connect_time` |
| SYN/accept backlog của kernel | `ss -lnt` (Recv-Q/Send-Q), `nstat TcpExtListenOverflows` — **không có trong app metric** |
| Connector queue của Tomcat (`acceptCount`) | **không có metric mặc định** (chỉ suy ra từ LB latency − app latency) |
| Worker thread pool | `tomcat_threads_busy_threads` vs `config_max` |
| `@Async`/executor nội bộ | `executor_queued_tasks` (Micrometer ExecutorServiceMetrics) nếu đã đăng ký |
| Chờ Hikari connection | `hikaricp_connections_pending`, `hikaricp_connections_acquire_seconds` |
| Lock trong JVM | thread dump (`BLOCKED`); JFR `jdk.JavaMonitorEnter` |
| Lock/row lock trong PostgreSQL | `pg_locks`, `pg_stat_activity.wait_event_type = 'Lock'` |
| CPU run queue của DB/app | `vmstat` cột `r`, load average |
</details>

### E6
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../ThreadSizingSolutionTest.java`](./lab/solutions/lab/performance/queueing/solutions/ThreadSizingSolutionTest.java).

`λ_max = 20 / 10ms = 2.000 req/s`; mỗi thread bị giữ `2 + 10 = 12ms` → `L_thread = 2.000 × 0,012 = 24`.

**Kết quả của người soạn:** 20 thread → **1.667** req/s; 24 thread → **1.996** req/s; 200 thread → **1.999** req/s.

Với 20 thread: mỗi thread dành 2/12 thời gian cho CPU không cầm connection → chỉ `20 × 10/12 ≈ 16,7` connection bận trung bình → `16,7 / 10ms = 1.667`. Từ 24 lên 200 thread: +0,15% throughput, +176 thread chờ.

Trong thực tế thêm một biên (×1,5–2) cho dao động của S, nhưng thứ tự độ lớn là "vài chục", không phải "vài trăm".
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../SharedQueueSolutionTest.java`](./lab/solutions/lab/performance/queueing/solutions/SharedQueueSolutionTest.java).

**Kết quả của người soạn:** hàng chung **W = 28,1ms** (lý thuyết M/M/2: `S / (1 − ρ²) = 27,8ms`); hai hàng riêng **W = 50,5ms** (lý thuyết M/M/1: `S / (1 − ρ) = 50ms`). Gần gấp đôi, cùng phần cứng, cùng tải.

Vì sao: với hàng riêng, có những lúc server A rảnh trong khi server B có 3 việc chờ — năng lực bị lãng phí đúng lúc cần. Hàng chung không bao giờ để server rảnh khi có việc chờ.

Liên hệ:
- `ThreadPoolExecutor` N thread chung một queue = M/M/N — tốt. Load balancer **random/round-robin** tới N instance đơn luồng (hoặc partition Kafka gắn cứng consumer) ≈ N × M/M/1 — tệ hơn. Đó là lý do LB "least connections"/"power of two choices" cho đuôi ngắn hơn random.
- Quầy siêu thị mỗi quầy một hàng vs ngân hàng một hàng chung lấy số.
</details>

### E8
<details><summary>Xem đáp án</summary>

**CPU:** `3.000 × 6ms = 18` core bận. Mỗi pod ở 70%: `4 × 0,7 = 2,8` core → `18 / 2,8 = 6,4` → **7 pod**, +1 (N+1) = **8 pod**.

**Thread/pod:** khi một pod chết, 7 pod gánh `3.000 / 7 ≈ 430` req/s/pod. Thread giữ `6 + 4 + 30 = 40ms` (+ chờ) → `L = 430 × 0,04 ≈ 17` thread bận trung bình. Đặt 50–100 thread là thừa biên; 200 mặc định của Tomcat vẫn ổn nhưng không cần.

**DB connection:** bận trung bình `3.000 × 4ms = 12` connection toàn cụm. Nhưng số **mở** = `8 × 20 = 160` ≤ 200 — chỉ còn 40 cho các service khác, migration, admin; rolling update với `maxSurge` thêm 2 pod → 200 → **chạm `max_connections`**. Đề xuất: pool 8–10/pod (Little: mỗi pod chỉ cần ~2 connection bận trung bình).

**Gấp đôi traffic (6.000 req/s):** CPU 36 core → 13 + 1 = **14 pod**; pool 20 → 280 connection > 200 → **nút cổ chai kế tiếp là `max_connections`**, không phải CPU DB (mới 24 connection bận). Sửa: giảm pool/pod hoặc PgBouncer. Ngoài ra service gợi ý phải chịu 6.000 req/s — kiểm tra năng lực của nó.

Sai phổ biến: tính connection cần = "số pod × pool" như thể mọi connection đều bận; hoặc quên rằng pool size nhân với số pod.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Little tại DB.** Session active = `λ_request × W_DB_mỗi_request`.
- Trước: `120 / 850 ≈ 141ms` DB/request — gấp ~12 lần 12ms lúc tải thấp. Pool tổng `6 × 20 = 120` = đúng số session active → pool **đầy**, phần chờ còn lại nằm ở Hikari pending (trong app). DB đã bão hòa (CPU 85%, query chậm vì chờ CPU/lock), nhưng số việc đồng thời bị pool chặn.
- Sau: pool `6 × 60 = 360`. Session active `300 / 900 ≈ 333ms` DB/request. Tăng pool không tăng năng lực DB (16 core), chỉ **dời hàng đợi vào trong DB**: 300 query tranh 16 core, tranh LWLock (buffer, WAL), row lock → mỗi query chậm hơn → W_DB tăng → L tăng (Little) → càng tranh chấp: vòng xoáy. Hàng đợi trong Hikari có thứ tự và rẻ; hàng đợi trong DB là context switch, lock contention, cache thrash.

**2. Số connection "đủ":** `900 × 12ms ≈ 10,8` connection bận nếu DB không bị nghẽn. Theo kinh nghiệm HikariCP/PostgreSQL, tổng connection active hiệu quả cỡ `(2–3) × số core` ≈ 32–48 cho DB 16 core — đã dư nhiều so với 11.

**3. Đề xuất:**
- Hikari `maximumPoolSize = 8` mỗi pod (48 tổng), `connectionTimeout` ngắn (ví dụ 500ms–1s, theo timeout chain [DB-15](../../database/15-timeout-chain/README.md)).
- Tomcat `maxThreads` về ~100–200; hàng đợi đặt ở **Hikari pending** (có metric, có timeout) thay vì trong DB.
- Dự đoán: DB CPU giảm (ít context switch, ít lock contention), W_DB về gần 12–25ms/request; ở 900 req/s DB bận ~11–20 connection trung bình, pool 48 còn dư → p99 phần DB về cỡ vài chục–trăm ms thay vì giây.
- Song song: tìm query tốn nhất trong 5 query (`pg_stat_statements`) — giảm S mới tăng năng lực thật.

**4. Kiểm chứng:** load test staging ở 900 và 1.200 req/s, quét pool 5/8/12/20/60 mỗi pod; đo DB CPU, `pg_stat_activity` active, `wait_event`, p99 ở LB, Hikari pending. Kỳ vọng: throughput phẳng hoặc tăng nhẹ khi pool giảm tới ~8, p99 giảm; nếu không, giả thuyết sai — quay lại phân rã ([PERF-01](../01-measure-first/README.md)).
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. `L = λW`: số việc trung bình trong hệ = tốc độ đến × thời gian trung bình trong hệ. Không cần giả định phân phối vì nó là một đẳng thức về diện tích dưới đường "số việc trong hệ theo thời gian": tính theo thời gian ra `L × T`, tính theo từng việc ra `N × W`, và `N/T = λ`. Chỉ cần hệ ổn định (vào = ra).
2. `W = S/(1−ρ)`: 0,7 → 3,3S; 0,9 → 10S → **gấp 3**. Phi tuyến vì hàng đợi được xả bằng năng lực dư `1 − ρ`; dư càng ít, mỗi cụm việc đến dồn càng mất lâu để xả, và cụm mới đến trước khi cụm cũ xả xong.
3. Trần = `20 / 10ms = 2.000 req/s` → 10.000 request mất ~5 giây. Đa số (~9.800 lúc đỉnh) chờ ở accept queue/connector — ngoài metric app; 180 thread chờ connection. 1.000 thread: vẫn 5 giây; hàng đợi dời sang pool pending (~980).
4. `W = 12 / 800 = 15ms`. 2.000 query/s × 15ms = **30** connection bận (nếu DB không chậm đi khi tải tăng — cần kiểm chứng).
5. Accept backlog TCP (không có metric app), connector queue Tomcat (không có metric mặc định), executor queue nội bộ, Hikari pending, lock JVM, lock DB, CPU run queue.
</details>
