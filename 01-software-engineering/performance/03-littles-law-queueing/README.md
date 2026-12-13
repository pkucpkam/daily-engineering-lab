---
id: PERF-03
title: "Little's Law & queueing theory cơ bản"
domain: 01-software-engineering/performance
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [PERF-02]
related_lessons: [PERF-01, PERF-02, PERF-05, CONC-04, DB-14]
related_existing: [01-software-engineering/concept-decisions/connection-pool-sizing.md]
last_updated: 2026-12-13
---

# PERF-03 · Little's Law & queueing theory cơ bản

> **TL;DR** — **Little's Law `L = λW`**: số việc trung bình trong hệ thống = tốc độ đến × thời gian trung bình ở trong hệ thống. Nó đúng cho *mọi* hệ ổn định, không cần giả định phân phối — dùng để định cỡ thread pool, connection pool, và phát hiện số liệu vô lý. **Latency tăng phi tuyến theo utilization**: với M/M/1, `W = S / (1 − ρ)`. Lab đo được: ρ = 0,7 → W = **3,4×S**; ρ = 0,9 → **9,9×S**; ρ = 0,99 → **98,5×S**. Từ 70% lên 90% tải chỉ tăng 29% nhưng latency gấp **3 lần**, p99 từ 157ms lên 450ms. **Hàng đợi ẩn**: 10.000 request qua thread pool 200 + DB pool 20 → throughput bị chặn ở `20 / 10ms = 2.000 req/s`; 9.800 request chờ ở **accept queue** (không hiện trên metric app), 180 chờ connection. Tăng thread lên 1.000 **không nhanh hơn chút nào** (vẫn 5,0 giây) — chỉ dời hàng đợi từ accept queue sang pool.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Performance Optimization |
| **Tiên quyết** | [PERF-02](../02-latency-percentiles/README.md) |

**Phạm vi bắt buộc**
- L = λW
- utilization và latency tăng phi tuyến
- hàng đợi ẩn trong hệ thống
- capacity planning thô

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Utilization 90% vs 70% latency khác nhau thế nào? → §3.3, lab bước 1
- 10.000 request đồng thời qua thread pool 200 + DB pool 20 xếp hàng ở đâu? → §3.5, lab bước 2

**Ý tưởng lab / demo**
- Mô phỏng hàng đợi M/M/1, vẽ latency theo utilization

**Tài liệu gốc gợi ý**
- Systems Performance (Gregg)
- brendangregg.com
- JMH samples
- k6 docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Hệ thống đặt vé chạy ổn ở 600 req/s với CPU 60%, p99 = 80ms. Marketing dự báo đợt mở bán sẽ là 900 req/s. Team tính tuyến tính: "CPU sẽ lên 90%, vẫn dưới 100%, p99 chắc khoảng 120ms". Ngày mở bán: p99 = 1,4 giây, timeout hàng loạt, retry làm tải tăng thêm → sập.

Sai lầm: coi latency tỉ lệ với tải. Khi một tài nguyên tiến gần 100% bận, thời gian **chờ** — không phải thời gian **xử lý** — bùng nổ. Ở 60% việc mới đến thường gặp server rảnh; ở 90% hầu như luôn phải xếp hàng sau vài việc khác, và hàng đợi dao động mạnh.

Cái sai thứ hai cùng ngày: khi thấy chậm, team tăng thread pool Tomcat từ 200 lên 800. Không cải thiện gì, vì nút cổ chai là DB pool 30 connection. 600 thread mới chỉ chuyển sang chờ connection, tốn thêm 600 MB stack và làm GC nặng hơn.

Bài này cho bạn hai công cụ để không mắc hai lỗi đó: **Little's Law** (đếm được việc đang nằm ở đâu) và **đường cong utilization–latency** (biết khi nào đường cong dốc lên).

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: quầy check-in sân bay.** `λ` = số khách đến mỗi phút. `S` = thời gian check-in một khách. `ρ = λS` = tỉ lệ thời gian nhân viên bận. `W` = thời gian khách ở trong khu (chờ + check-in). `L` = số khách đang có mặt.

- Little: nếu 2 khách/phút đến và mỗi người ở 15 phút, trung bình có **30 người** trong khu. Không cần biết họ đến đều hay dồn cục.
- Phi tuyến: khi nhân viên bận 95%, chỉ cần một nhóm 5 khách đến cùng lúc là hàng dài ra và **mất rất lâu mới xả hết** — vì nhân viên chỉ có 5% thời gian "dư" để bắt kịp.

```mermaid
flowchart LR
    A["Request đến<br/>λ = 1.000 req/s"] --> Q1["Accept queue / backlog<br/>(ẩn với app)"]
    Q1 --> T["HTTP thread pool<br/>200 thread"]
    T --> Q2["Chờ DB connection<br/>(Hikari pending)"]
    Q2 --> P["DB pool<br/>20 connection"]
    P --> DB[("PostgreSQL")]
    DB --> R["Response"]
    style Q1 fill:#fdd
    style Q2 fill:#fdd
```

Mỗi ô màu đỏ là một hàng đợi. Little's Law áp dụng cho **từng ô riêng** và **cho cả hệ thống**.

**Chỗ ẩn dụ không còn đúng:** khách ở sân bay không bỏ về giữa chừng còn request thì có (timeout, client hủy) — và khi bỏ về họ thường **thử lại**, làm λ tăng đúng lúc hệ thống đang quá tải. M/M/1 cũng giả định khách đến độc lập; tải web thực tế dồn cục (bursty) hơn, nên đuôi còn tệ hơn công thức.

---

## 3. Cơ chế bên trong

### 3.1 Little's Law: `L = λW`

- `L` — số việc trung bình **trong hệ** (đang chờ + đang xử lý)
- `λ` — tốc độ đến (= tốc độ ra, nếu hệ ổn định)
- `W` — thời gian trung bình một việc ở trong hệ

John Little chứng minh năm 1961 rằng quan hệ này đúng với **mọi** hệ ổn định (đầu vào = đầu ra trong dài hạn), không phụ thuộc phân phối đến, phân phối phục vụ, số server, hay thứ tự phục vụ. Trực giác: vẽ số việc trong hệ theo thời gian; diện tích dưới đường cong có thể tính theo hai cách — *theo thời gian* (L trung bình × T) hoặc *theo từng việc* (tổng thời gian mỗi việc ở trong hệ = N × W). Hai cách cho cùng diện tích, và `N/T = λ`.

Lab đo `L` bằng đúng cách thứ nhất (tích phân số request theo thời gian) và so với `λ × W` đo riêng: khớp tới hai chữ số thập phân ở mọi mức tải.

Ba cách dùng hằng ngày:

| Biết | Suy ra | Ví dụ |
| :--- | :--- | :--- |
| λ, W | L = **concurrency cần có** | 500 req/s × 80ms = **40** request đồng thời → cần ≥ 40 thread/connection *đang bận* |
| L (giới hạn), W | λ tối đa = **throughput trần** | pool 20 connection, mỗi query giữ 10ms → tối đa `20 / 0,01 = 2.000` query/s |
| L, λ | W | Hikari báo trung bình 15 connection active, 1.500 query/s → mỗi query giữ connection `15 / 1.500 = 10ms` |

Áp cho **từng tầng**: `L_pool = λ × thời_gian_giữ_connection`. Đây là nền tảng của công thức định cỡ pool ở [DB-14](../../database/14-connection-pool-sizing/README.md) và [concept decision về pool sizing](../../concept-decisions/connection-pool-sizing.md).

**Kiểm tra sự vô lý:** dashboard báo 2.000 req/s, p50 = 300ms, nhưng thread pool chỉ có 200 thread. Little: cần trung bình `2.000 × 0,3 ≈ 600` request đồng thời (avg ≥ p50 ở đây vì latency lệch phải) > 200 thread. Hoặc latency đo sai, hoặc throughput đo sai, hoặc có hàng đợi trước thread pool mà bạn không đo.

### 3.2 Utilization và service time

`ρ = λ × S` với `S` là thời gian *phục vụ* (không gồm chờ). Với `c` server: `ρ = λS / c`. Ví dụ: 80 req/s, mỗi request 10ms CPU trên 1 core → ρ = 0,8.

`W = thời gian chờ (Wq) + S`. Toàn bộ phần tăng khi tải tăng nằm trong `Wq`. `S` gần như không đổi (cho tới khi tranh chấp cache CPU, lock, GC làm nó tăng theo).

### 3.3 Vì sao latency tăng phi tuyến: M/M/1

M/M/1 = khách đến theo Poisson (Markov), thời gian phục vụ phân phối mũ (Markov), 1 server. Mô hình đơn giản nhất có lời giải đóng:

```text
W  = S / (1 − ρ)            thời gian trong hệ trung bình
Wq = ρ·S / (1 − ρ)          thời gian chờ trung bình
L  = ρ / (1 − ρ)            số việc trong hệ trung bình
p99(W) = S·ln(100) / (1 − ρ) ≈ 4,6 · W     (thời gian trong hệ M/M/1 phân phối mũ)
```

| ρ | W / S (lý thuyết) | W / S (lab) | p99 (lab, S = 10ms) |
| :--- | ---: | ---: | ---: |
| 0,30 | 1,4 | 1,4 | 66ms |
| 0,50 | 2,0 | 2,0 | 94ms |
| 0,70 | 3,3 | 3,4 | 157ms |
| 0,80 | 5,0 | 5,0 | 232ms |
| 0,90 | 10 | 9,9 | 450ms |
| 0,95 | 20 | 20,2 | 974ms |
| 0,99 | 100 | 98,5 | 4.945ms |

**Trả lời câu hỏi brief — 90% so với 70%:** `W(0,9) / W(0,7) = (1 − 0,7) / (1 − 0,9) = 3`. Tải tăng 29%, latency trung bình **gấp 3**, p99 gấp 2,9 (157 → 450ms). Và từ 90% lên 95% — chỉ thêm 5,6% tải — latency lại **gấp đôi**.

Vì sao: hàng đợi xả bằng phần "dư" `1 − ρ`. Khi có một cụm đến dồn tạo hàng 10 việc, thời gian xả tỉ lệ với `1 / (1 − ρ)`: ở ρ = 0,7 xả nhanh gấp 3 lần ở ρ = 0,9. Biến thiên (variability) là kẻ thù: hệ thống *hoàn toàn đều* (D/D/1 — đến đúng giờ, phục vụ đúng S) không bao giờ có hàng đợi cho tới ρ = 1. Công thức Kingman (xấp xỉ cho G/G/1) cho thấy rõ:

```text
Wq ≈ (ρ / (1 − ρ)) × ((Ca² + Cs²) / 2) × S
       └ utilization ┘   └ biến thiên ┘
```

`Ca`, `Cs` là hệ số biến thiên của khoảng cách đến và thời gian phục vụ (M/M/1: cả hai = 1). Tải web dồn cục (Ca > 1) hoặc vài request rất nặng (Cs > 1) làm hàng đợi tệ hơn M/M/1.

**Nhiều server (M/M/c)** ở cùng ρ có Wq nhỏ hơn nhiều so với 1 server (một hàng chung, ai rảnh phục vụ) — nhưng đường cong vẫn dựng đứng khi ρ → 1, chỉ là "đầu gối" muộn hơn (8 core có thể chạy ổn ở 80–85%). Bài tập E7 so sánh một hàng chung với nhiều hàng riêng.

Quy tắc thực dụng: **giữ utilization tài nguyên nút cổ chai ở 60–75%** cho hệ nhạy latency; cao hơn chỉ khi nhiều server song song và tải đều; batch job (không ai chờ từng việc) thì chạy 95%+ là tốt.

### 3.4 Hàng đợi ẩn trong một app Java

Một request đi qua nhiều hàng đợi, nhiều cái **không có metric** mặc định:

| Hàng đợi | Ở đâu | Thấy bằng |
| :--- | :--- | :--- |
| TCP SYN/accept backlog | kernel, trước khi app `accept()` | `ss -lnt` (Recv-Q), `nstat` ListenOverflows ([LNX-08](../../../02-devops-and-cloud/linux-networking/08-tcp-handshake-states/README.md)) |
| Connector queue | Tomcat `acceptCount`, Undertow/JBoss worker queue | JMX của connector; thường **không** có trên dashboard |
| Executor queue | `ThreadPoolExecutor` với `LinkedBlockingQueue` vô hạn | `executor.getQueue().size()` ([CONC-04](../../concurrency/04-thread-pool-internals/README.md)) |
| Chờ DB connection | Hikari | `hikaricp_connections_pending` |
| Lock | `synchronized`, `ReentrantLock`, row lock DB | thread dump (`BLOCKED`), `pg_locks` |
| Downstream | HTTP client pool (max per route) | metric của client pool |
| Run queue CPU | kernel scheduler | `vmstat` cột `r`, load average |

Nguyên tắc: **hàng đợi luôn hình thành trước tài nguyên nút cổ chai**, và mọi tầng phía trước sẽ đầy dần theo. Đo latency trong app (từ khi thread nhận request) thì mù với hai tầng đầu — đó là coordinated omission phía server ([PERF-02](../02-latency-percentiles/README.md)).

### 3.5 10.000 request qua thread pool 200 + DB pool 20 xếp hàng ở đâu?

Giả định: 10.000 request đến gần như cùng lúc. Mỗi request: CPU 2ms trên worker thread, rồi giữ 1 DB connection 10ms. Thread được giữ suốt request (blocking JDBC).

**Bước 1 — tìm nút cổ chai bằng Little (throughput trần của từng tầng):**

```text
DB pool:     L = 20,  W_giữ = 10ms          → λ_max = 20 / 0,010 = 2.000 req/s
Thread pool: L = 200, W_giữ ≥ 12ms          → λ_max ≤ 200 / 0,012 ≈ 16.700 req/s
→ Nút cổ chai: DB pool. 10.000 request cần ≥ 10.000 / 2.000 = 5 giây.
```

**Bước 2 — ai đang chờ ở đâu (lab đo):**

| Cấu hình | Chờ thread (avg) | Chờ connection (avg) | Xong hết | Đỉnh chờ thread | Đỉnh chờ conn | req/s |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 200 thread, 20 conn | 2.408ms | 87ms | 5.002ms | **9.800** | 180 | 1.999 |
| 1.000 thread, 20 conn | 2.031ms | 464ms | 5.002ms | 9.000 | **980** | 1.999 |
| 200 thread, 40 conn | 1.207ms | 38ms | 2.502ms | 9.800 | 160 | 3.997 |
| 20 thread, 20 conn | 2.994ms | 0ms | 6.000ms | 9.980 | 0 | 1.667 |

Đọc bảng:

- **9.800 request nằm ở accept queue / connector queue** — ngoài tầm nhìn của app metric. 200 thread đều bận: 20 đang dùng DB, 180 đang **chờ connection** (Hikari báo `pending = 180`). Dashboard app chỉ thấy "pool pending 180, latency trong app ~100ms" — trong khi người dùng chờ trung bình 2,5 giây.
- **Tăng thread lên 1.000: không nhanh hơn 1ms.** Throughput vẫn 2.000 req/s vì DB pool không đổi. Hàng đợi chỉ dời chỗ: 980 thread chờ connection thay vì 180 — trông như "pool có vấn đề", thực chất pool đang làm đúng việc. Giá: 800 thread × ~1MB stack, context switch, GC root nhiều hơn.
- **Tăng connection lên 40 (nếu DB chịu được):** throughput gấp đôi, xong trong 2,5 giây. Chỉ sửa nút cổ chai mới thay đổi throughput — bài học Amdahl từ [PERF-01](../01-measure-first/README.md), ở dạng hàng đợi.
- **20 thread, 20 connection: *chậm hơn*** (1.667 req/s). Thread phải ≥ `20 × (2 + 10) / 10 = 24` để giữ DB pool luôn bận, vì mỗi thread dành 2ms cho CPU khi không cầm connection. Đây là Little áp cho tầng thread: `L_thread = λ × 12ms = 2.000 × 0,012 = 24`.

Kết luận thiết kế: **chọn nơi bạn muốn hàng đợi nằm** — tốt nhất là ở cửa vào, có giới hạn, và có metric (bounded queue + reject nhanh / 503), thay vì để nó mọc ở kernel backlog không ai thấy. Đó cũng là ý tưởng của bulkhead và load shedding.

### 3.6 Capacity planning thô

Quy trình 5 bước, đủ cho ước lượng "cần bao nhiêu":

1. **Đo service demand** của mỗi tài nguyên trên một request ở tải thấp: CPU ms/request, DB ms/request (thời gian giữ connection), số lời gọi downstream.
2. **Tính utilization ở tải mục tiêu**: `ρ = λ × S / c` cho từng tài nguyên.
3. **Tìm nút cổ chai** — tài nguyên có ρ lớn nhất. Throughput trần = `c / S` của nó.
4. **Đặt ngưỡng utilization** theo SLO (ví dụ ≤ 70%) → `λ_an_toàn = 0,7 × c / S`.
5. **Thêm headroom** cho đỉnh (thường 1,5–2× trung bình giờ cao điểm) và cho mất một node (N+1).

Ví dụ: mỗi request 8ms CPU, 4 core/pod → trần `4 / 0,008 = 500 req/s/pod`; ở 70% → 350 req/s/pod. Đỉnh dự kiến 2.400 req/s → 7 pod, +1 dự phòng = **8 pod**. Rồi kiểm tra DB: 2.400 req/s × 5ms giữ connection = 12 connection bận trung bình (Little) → pool 20/pod × 8 pod = 160 connection tới DB — có vượt `max_connections` hay không?

Giới hạn: mô hình thô giả định S không đổi theo tải. Thực tế S tăng khi tranh chấp (lock, cache CPU, GC), nên **phải xác nhận bằng load test** ([PERF-05](../05-load-testing/README.md)).

---

## 4. Code minh họa

### 4.1 Mô phỏng M/M/1 trong 10 dòng (cốt lõi của lab)

```java
// Một server FIFO: departure_i = max(arrival_i, departure_{i-1}) + service_i
double t = 0, prevDeparture = 0;
for (int i = 0; i < n; i++) {
    t += exp(r, 1 / lambda);                     // khoảng cách đến ~ mũ → Poisson
    double s = exp(r, serviceMs);                // thời gian phục vụ ~ mũ
    double start = Math.max(t, prevDeparture);   // server bận → chờ
    prevDeparture = start + s;
    response[i] = prevDeparture - t;             // W = chờ + phục vụ
}
```

### 4.2 Sai và đúng: executor với hàng đợi vô hạn

```java
// ❌ Hàng đợi vô hạn: khi tải > năng lực, queue mọc mãi, latency → vô cùng, rồi OOM.
//    Little: L tăng không giới hạn vì λ > μ — hệ KHÔNG ổn định, không có W "trung bình".
ExecutorService ex = Executors.newFixedThreadPool(20);   // LinkedBlockingQueue(Integer.MAX_VALUE)

// ✅ Hàng đợi có giới hạn + từ chối sớm: chọn nơi hàng đợi nằm và đặt trần cho W.
//    Queue 100 với throughput 2.000/s → chờ tối đa ~50ms trước khi bị từ chối.
ExecutorService ex2 = new ThreadPoolExecutor(20, 20, 0, TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(100), new ThreadPoolExecutor.AbortPolicy());
```

Kích thước queue tính bằng Little: `queue = λ × W_chờ_tối_đa_chấp_nhận`.

### 4.3 Legacy corner (Java 7 / JBoss)

- JBoss AS 7: worker thread của connector HTTP cấu hình ở subsystem `threads`/`web` (`max-threads`, queue); datasource pool ở `min-pool-size`/`max-pool-size`. Đọc `ActiveCount`, `MaxWaitCount`, `AverageBlockingTime` qua `jboss-cli` (`/subsystem=datasources/data-source=X/statistics=pool:read-resource(include-runtime=true)`).
- `AverageBlockingTime` × số lần lấy connection/giây = số thread trung bình đang chờ connection (Little) — đó là "pending" mà JBoss không hiện trực tiếp.
- Tăng `max-threads` khi DB pool là nút cổ chai cũng vô ích y như §3.5 — và trên JVM 32-bit/heap nhỏ của hệ thống cũ, thêm thread còn rủi ro hết bộ nhớ native.
- Không có Python để vẽ đồ thị: chạy lab (Java), copy bảng ra Excel để vẽ W theo ρ.

---

## 5. Quan sát & đo đạc

| Đại lượng | Lấy ở đâu | Little dùng thế nào |
| :--- | :--- | :--- |
| λ | `rate(http_server_requests_seconds_count[1m])` | tốc độ đến |
| W | `rate(..._sum[1m]) / rate(..._count[1m])` (avg) | thời gian trong hệ (tầng app) |
| L (app) | Tomcat `busyThreads` / `tomcat_threads_busy` | kiểm tra: L ≈ λ × W? |
| L (pool) | `hikaricp_connections_active` + `pending` | `active ≈ λ_query × thời_gian_giữ` |
| ρ CPU | `process_cpu_usage`, `mpstat` | so với ngưỡng 70% |
| Hàng đợi kernel | `ss -lnt` Recv-Q, `nstat -az TcpExtListenOverflows` | thấy hàng đợi trước app |
| Run queue | `vmstat 1` cột `r` > số core | CPU bão hòa |

Phép thử nhanh: nếu `busyThreads` ≫ `λ × W_app`, có thời gian bị tính thiếu (ví dụ W đo không gồm streaming response). Nếu `busyThreads` chạm max và latency LB ≫ latency app → hàng đợi nằm ở connector/backlog.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Utilization thấp (≤ 60%) | đuôi latency ngắn, chịu được đỉnh | tốn tiền phần cứng | API tương tác, SLO chặt |
| Utilization cao (≥ 90%) | rẻ | latency cao, dao động lớn | batch, xử lý offline |
| Queue vô hạn | không bao giờ từ chối | latency vô hạn, OOM | gần như không bao giờ |
| Queue có giới hạn + reject | trần cho W, fail fast | một phần request bị 503 | dịch vụ tương tác |
| Tăng thread | thêm concurrency cho chỗ chờ I/O | không tăng throughput nếu nút cổ chai ở chỗ khác | thread là nút cổ chai thật (L_thread ≈ max) |
| M/M/1 làm mô hình | công thức đơn giản, trực giác | sai về lượng với tải dồn cục, nhiều server | ước lượng xu hướng, không phải con số cuối |

---

## 7. Cạm bẫy production

1. **Tăng pool phía trước nút cổ chai** — tăng Tomcat threads 200→800, không đổi throughput, GC và memory tệ hơn → tìm tầng có `L = max` và `pending > 0` trước; Little cho throughput trần từng tầng.
2. **Lên kế hoạch tuyến tính** — "60% → 90% CPU là còn dư" → latency gấp 4 (W/S từ 2,5 lên 10) → đặt ngưỡng utilization theo SLO, load test ở tải đỉnh.
3. **Hàng đợi vô hạn ẩn** — `Executors.newFixedThreadPool` (queue `Integer.MAX_VALUE`), `acceptCount` lớn, Kafka consumer lag → latency tăng không giới hạn mà không lỗi → bounded queue + metric độ dài queue + alert.
4. **Retry khuếch đại khi quá tải** — ρ gần 1, timeout → client retry 3 lần → λ hiệu dụng gấp 3–4 → sập hẳn → retry có backoff + jitter, retry budget, circuit breaker.
5. **Đo latency sau hàng đợi** — app metric đẹp, người dùng chờ ở backlog → đo ở LB, theo dõi Recv-Q/ListenOverflows.

---

## 8. Liên hệ thực tế công việc

- Lấy số từ JBoss: request/s, thời gian xử lý trung bình, `max-threads`, datasource `max-pool-size`, thời gian query trung bình. Tính throughput trần từng tầng bằng Little — tầng nào là nút cổ chai?
- Tìm trong code mọi `Executors.newFixedThreadPool`/`newCachedThreadPool` — mỗi cái là một hàng đợi vô hạn hoặc một nguồn thread vô hạn. Ghi lại để đề xuất bounded queue.
- Lần tới có đề xuất "tăng thread pool": yêu cầu số `pending` và utilization của tầng phía sau trước khi đồng ý.

---

## 9. Self-check — Explain-back

1. Phát biểu Little's Law và giải thích vì sao nó không cần giả định phân phối.
2. Utilization 70% và 90%: latency trung bình M/M/1 chênh bao nhiêu lần? Vì sao phi tuyến?
3. 10.000 request, thread pool 200, DB pool 20, DB 10ms/request: throughput trần? Đa số request đang chờ ở đâu? Tăng thread lên 1.000 thì sao?
4. Pool Hikari báo trung bình 12 connection active ở 800 query/s. Mỗi query giữ connection bao lâu? Nếu muốn 2.000 query/s thì cần bao nhiêu?
5. Kể 4 hàng đợi mà một request HTTP có thể đi qua trong app Java, và cái nào không có trên metric mặc định.

---

## 10. Cheatsheet 1 trang

- **`L = λW`** — mọi hệ ổn định. Dùng: concurrency cần = λ × W; throughput trần = L_max / W_giữ.
- **`ρ = λS / c`**. **M/M/1: `W = S/(1−ρ)`**, p99 ≈ 4,6 × W.
- W/S: 50% → 2 · 70% → 3,3 · 80% → 5 · 90% → 10 · 95% → 20 · 99% → 100.
- Biến thiên (Kingman): `Wq ∝ ρ/(1−ρ) × (Ca² + Cs²)/2` — tải dồn cục và request nặng làm tệ hơn.
- Giữ nút cổ chai ở **60–75%** cho hệ tương tác.
- Hàng đợi mọc **trước** nút cổ chai; tăng tài nguyên phía trước chỉ dời hàng đợi.
- Hàng đợi ẩn: backlog TCP, connector queue, executor queue vô hạn, pool pending, lock, run queue.
- Bounded queue: `size = λ × W_chờ_tối_đa`; reject sớm tốt hơn chờ vô hạn.
- Capacity: service demand → ρ từng tài nguyên → nút cổ chai → ngưỡng → headroom + N+1 → xác nhận bằng load test.

---

## 11. Tài liệu tham khảo

- John D.C. Little — *A Proof for the Queuing Formula: L = λW*, Operations Research 9(3), 1961.
- Brendan Gregg — *Systems Performance*, 2nd ed., §2.6 "Modeling" (queueing theory, M/M/1, M/M/c) và §2.3.7 "Saturation".
- Mor Harchol-Balter — *Performance Modeling and Design of Computer Systems: Queueing Theory in Action* (2013), ch.6 (Little's Law), ch.13–14 (M/M/1, M/M/k).
- J.F.C. Kingman — *The single server queue in heavy traffic* (1961) — xấp xỉ G/G/1.
- [HikariCP — About Pool Sizing](https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing) — vì sao pool nhỏ thường nhanh hơn.
- [Apache Tomcat — HTTP Connector (`maxThreads`, `acceptCount`)](https://tomcat.apache.org/tomcat-10.1-doc/config/http.html) — hàng đợi ở connector.
- [Marc Brooker — Exponential Backoff And Jitter (AWS Architecture Blog)](https://aws.amazon.com/blogs/architecture/exponential-backoff-and-jitter/) — retry khuếch đại tải khi hệ gần bão hòa.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
