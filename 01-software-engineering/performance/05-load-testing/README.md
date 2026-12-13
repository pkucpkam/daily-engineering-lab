---
id: PERF-05
title: "Load testing với k6 / Gatling"
domain: 01-software-engineering/performance
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [PERF-04]
related_lessons: [PERF-01, PERF-02, PERF-03, PERF-06, DB-14]
related_existing: []
last_updated: 2026-12-13
---

# PERF-05 · Load testing với k6 / Gatling

> **TL;DR** — Load test trả lời câu hỏi về **hệ thống**, không phải về đoạn code: chịu được bao nhiêu, ở tải đó latency bao nhiêu, quá tải thì hỏng kiểu gì. Có 5 loại theo profile tải: **load** (tải mục tiêu), **stress** (vượt mục tiêu), **spike** (nhảy đột ngột), **soak** (nhiều giờ), **breakpoint** (tăng dần tới khi gãy). Mô hình tải quyết định câu trả lời: **open model** (arrival rate cố định — k6 `constant/ramping-arrival-rate`, Gatling `constantUsersPerSec`) cho thấy hàng đợi bùng nổ khi vượt năng lực; **closed model** (N VU gửi–chờ–gửi — k6 `constant-vus`, JMeter thread group) **tự hãm tải** nên không bao giờ thấy điểm gãy, latency chỉ tăng tuyến tính theo Little. **Knee point** là nơi throughput ngừng tăng theo tải còn latency bắt đầu dựng đứng; tìm bằng cách tăng arrival rate theo bậc và đặt số client cạnh metric server (USE của tài nguyên nghẽn). Lab (API mẫu: 4 "DB connection" × 20ms → Little dự đoán trần 200 req/s): open model đạt đủ tải tới 190 req/s với p99 = **21ms**; ở 200 req/s p99 = 33ms; ở **220 req/s** throughput kẹt ở 199 và p99 nhảy lên **826ms**; ở 260 req/s p99 = **2,4 giây** và còn tăng theo thời gian. Cùng server, closed model 32 VU báo **0 lỗi, p99 = 161ms** — không bao giờ thấy điểm gãy. Từ chối sớm (admission control, giới hạn 44 request trong hệ) ở 260 req/s giữ p99 request thành công **221ms** thay vì 1.525ms, cùng throughput.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Performance Optimization |
| **Tiên quyết** | [PERF-04](../04-jmh-microbenchmark/README.md) |

**Phạm vi bắt buộc**
- load vs stress vs soak vs spike test
- open vs closed model
- ramp-up
- xác định điểm gãy
- kết hợp với metric server

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Open model khác closed model ra sao và vì sao quan trọng? → §3.2, lab bước 1–2
- Tìm "knee point" của hệ thống thế nào? → §3.4, §5, lab bước 1

**Ý tưởng lab / demo**
- Kịch bản k6 tăng tải dần lên API mẫu, tìm điểm gãy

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

Trước đợt tuyển sinh, hệ thống đăng ký được load test bằng JMeter: 200 thread, kết quả "1.500 req/s, p99 = 250ms, 0% lỗi — đạt". Ngày mở cổng, ở **700 req/s** hệ thống trả lỗi 30%, p99 = 12 giây.

Ba lỗi trong cách làm, mỗi lỗi là một mục của bài này:

1. **Sai mô hình tải.** 200 thread closed loop: khi server chậm, JMeter cũng gửi chậm lại. Server không bao giờ thấy quá 200 request đồng thời. Ngoài đời 700 người/giây vẫn bấm, bất kể server — và bấm lại khi lâu.
2. **Không tìm điểm gãy, chỉ "chạy thử một mức".** Không biết hệ thống gãy ở 800 hay 1.600; không biết gãy kiểu gì (từ chối gọn hay sập dây chuyền).
3. **Chỉ nhìn số phía client.** Không ai xem pool DB, CPU DB, GC trong lúc test — nên không biết tài nguyên nào sẽ nghẽn đầu tiên, không biết số "1.500" bị giới hạn bởi server hay bởi chính máy chạy JMeter (CPU 100%).

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: thử tải một cây cầu.** Bạn không lái một chiếc xe qua cầu rồi kết luận "cầu chịu được". Bạn tăng tải theo từng nấc, ở mỗi nấc **đợi ổn định** và đo độ võng (latency) — đồng thời gắn cảm biến vào từng dầm (metric server) để biết dầm nào gánh nhiều nhất. Độ võng tăng tuyến tính cho tới một điểm, sau đó tăng vọt: đó là điểm bạn không được vận hành gần.

```mermaid
flowchart LR
    subgraph Client["Load generator"]
      O["Open model<br/>λ cố định: k6 arrival-rate"]
      C["Closed model<br/>N VU: gửi → chờ → gửi"]
    end
    O -->|"request đến bất kể server"| S["Hệ thống cần test"]
    C -->|"chỉ gửi khi request trước xong"| S
    S -.->|"chậm lại → C tự giảm tải<br/>→ O vẫn đổ thêm, hàng đợi mọc"| C
    S --> M["Metric server: RED + USE<br/>pool, CPU, GC, queue"]
    M --> K["Knee point:<br/>throughput phẳng + latency dựng đứng<br/>+ tài nguyên nào bão hòa"]
```

**Chỗ ẩn dụ không còn đúng:** cầu không thay đổi hành vi khi bị đè, còn hệ thống phần mềm thì có — timeout, retry, circuit breaker, autoscaling, cache nóng dần. Một load test 5 phút có thể "đạt" chỉ vì chưa tới lúc cache đầy, heap đầy, hay connection bị rò cạn. Vì vậy cần nhiều loại test khác nhau (§3.1).

---

## 3. Cơ chế bên trong

### 3.1 Năm loại test theo profile tải

| Loại | Profile tải | Trả lời câu hỏi | Thời lượng điển hình |
| :--- | :--- | :--- | :--- |
| **Load** (average/peak load) | ramp lên tải mục tiêu, giữ | "Ở tải dự kiến có đạt SLO không?" | 15–60 phút |
| **Stress** | ramp vượt tải mục tiêu (1,5–2×), giữ | "Quá tải thì hỏng kiểu gì? Có hồi phục không?" | 15–30 phút |
| **Spike** | nền thấp → nhảy rất nhanh lên cao → về nền | "Chịu được đột biến? Bao lâu thì hồi phục?" | 10–20 phút |
| **Soak** (endurance) | ~70–80% năng lực, giữ rất lâu | "Có rò rỉ (memory, connection, FD), GC old gen, đĩa đầy, hiệu năng xuống dần?" | 2–24 giờ |
| **Breakpoint** (capacity) | tăng dần theo bậc tới khi gãy | "Năng lực tối đa? Tài nguyên nào nghẽn trước?" | tới khi gãy |

Ghi chú:
- **Smoke test** (vài VU, 1 phút) chạy trước mọi loại để chắc kịch bản đúng — tránh phí 2 giờ soak test để phát hiện script sai URL.
- **Ramp-up** cần thiết vì: (1) JIT, cache, connection pool cần thời gian ấm — tải đầy ngay lập tức đo trạng thái lạnh; (2) autoscaling cần thời gian phản ứng; (3) ramp cho thấy *diễn biến* khi tải tăng, không chỉ trạng thái cuối. Ngoại lệ: spike test cố ý ramp rất nhanh.
- **Chỉ dùng số đo của phần "giữ" (steady state)**, bỏ phần ramp. k6 cho phép tag theo stage hoặc tách scenario.

### 3.2 Open model vs closed model — cơ chế và vì sao quan trọng

**Closed model:** hệ thống có N "người dùng"; mỗi người gửi request, **chờ** trả lời, (tùy chọn) nghỉ think time Z, rồi gửi tiếp. Số request trong hệ ≤ N. Throughput bị ràng buộc bởi Little ([PERF-03](../03-littles-law-queueing/README.md)) áp cho vòng lặp của N user:

```text
X = N / (R + Z)        X: throughput, R: response time, Z: think time
```

Khi server chậm đi (R tăng), X **tự giảm** — load generator "nhường" server. Đây là **phản hồi âm**: hệ không bao giờ bị ngập. Sau điểm bão hòa (server ở trần X_max), tăng N chỉ làm `R = N / X_max − Z` tăng **tuyến tính**.

**Open model:** request đến theo tốc độ λ do bên ngoài quyết định, **độc lập** với trạng thái server. Nếu λ < năng lực μ, hệ ổn định. Nếu λ > μ, hàng đợi tăng `(λ − μ)` request mỗi giây **không giới hạn** → latency tăng theo thời gian cho tới khi timeout/lỗi. Không có phản hồi âm.

| | Closed (N VU) | Open (arrival rate) |
| :--- | :--- | :--- |
| Bạn điều khiển | số user đồng thời | số request/giây |
| Khi server chậm | tải tự giảm | tải giữ nguyên, hàng đợi mọc |
| Quá năng lực | latency tăng tuyến tính, 0 lỗi | latency → ∞, timeout, lỗi |
| Coordinated omission | **có** ([PERF-02](../02-latency-percentiles/README.md)) | không (đo từ thời điểm lẽ ra gửi) |
| Mô tả đúng | batch worker, connection pool cố định, app nội bộ ít người dùng có think time | website/API công khai, mobile, webhook, consumer theo tốc độ upstream |

**Vì sao quan trọng:** hầu hết hệ thống hướng người dùng internet là **open** — người dùng không phối hợp với nhau và không chờ server rảnh mới đến. Test bằng closed model cho bức tranh lạc quan có hệ thống: không thấy điểm gãy, không thấy lỗi, latency đẹp. Schroeder, Wierman, Harchol-Balter (*Open Versus Closed: A Cautionary Tale*, NSDI 2006) cho thấy hai mô hình cho kết quả khác nhau hàng bậc về latency ở cùng throughput, và các kỹ thuật tối ưu (ví dụ scheduling) có tác dụng rất khác nhau giữa hai mô hình.

Lưu ý thực tế với k6: executor arrival-rate cần **đủ VU** để giữ lịch. Nếu server chậm và mọi VU đều đang chờ, k6 không thể gửi đúng lịch — nó in cảnh báo *"Insufficient VUs, reached N active VUs and cannot initialize more"* và ghi metric `dropped_iterations`. Khi đó bạn đã quay về closed model mà không biết. Đặt `maxVUs` đủ lớn (theo Little: `λ × R_max`) và **luôn kiểm tra `dropped_iterations = 0`**.

### 3.3 Đo cái gì, ở đâu

Phía client (k6) cho bạn **RED nhìn từ người dùng**: `http_reqs` (rate), `http_req_failed` (errors), `http_req_duration` (duration — p50/p90/p99/max). Thresholds biến chúng thành pass/fail tự động:

```javascript
thresholds: {
  http_req_failed: ['rate<0.01'],          // < 1% lỗi
  http_req_duration: ['p(99)<300'],        // p99 < 300ms
  dropped_iterations: ['count==0'],        // load generator không bị tụt lịch
}
```

Phía server cho bạn **nguyên nhân** — USE của từng tài nguyên ([PERF-01](../01-measure-first/README.md)):

| Tài nguyên | U | S | Lệnh/metric |
| :--- | :--- | :--- | :--- |
| CPU app/DB | `%CPU` | run queue (`vmstat r`) | `node_cpu_seconds_total`, `process_cpu_usage` |
| Thread pool HTTP | busy/max | hàng đợi connector | `tomcat_threads_busy_threads` |
| DB pool | active/max | pending | `hikaricp_connections_active`, `_pending` |
| DB | active sessions, CPU | lock wait | `pg_stat_activity`, `pg_locks` |
| JVM heap/GC | heap sau GC | GC pause, allocation stall | GC log, `jvm_gc_pause_seconds` |
| Load generator | CPU của máy k6 | `dropped_iterations` | `top` trên máy chạy k6 |

Quy tắc: **đặt số client và server trên cùng trục thời gian**. Knee point được *nhìn thấy* ở client (latency) nhưng được *giải thích* ở server (tài nguyên nào bão hòa đúng thời điểm đó).

### 3.4 Tìm knee point

Knee point (điểm gãy, "đầu gối") là mức tải mà sau đó **tăng tải không còn tăng throughput** và **latency tăng nhanh hơn hẳn**. Về lý thuyết đó là khi utilization tài nguyên nút cổ chai tiến tới 1 (đường cong `S/(1−ρ)` của [PERF-03](../03-littles-law-queueing/README.md)).

Quy trình (breakpoint test, open model):

1. **Ước lượng trước bằng Little** để chọn dải bậc: tài nguyên nghẽn có `c` đơn vị, mỗi request giữ `S` → trần ≈ `c / S`.
2. **Tăng arrival rate theo bậc** (ví dụ 25%, 50%, 75%, 90%, 100%, 110%, 130% trần ước lượng). Mỗi bậc: ramp ngắn rồi **giữ đủ lâu** (≥ 30 giây, hoặc ≥ vài lần chu kỳ GC) để thấy trạng thái ổn định — hoặc thấy hàng đợi đang mọc.
3. **Ở mỗi bậc ghi:** offered rate, achieved rate (request thành công/giây), p50/p99, % lỗi, `dropped_iterations`, và USE của các tài nguyên nghi ngờ.
4. **Xác định knee** bằng ít nhất hai dấu hiệu cùng lúc:
   - `achieved < offered` (throughput phẳng) — dấu hiệu chắc chắn nhất;
   - p99 vượt 2–3× giá trị ở tải thấp, hoặc **p99 tăng theo thời gian trong cùng một bậc** (hàng đợi đang mọc — hệ không ổn định);
   - một tài nguyên chạm U ≈ 100% và S > 0 (pool pending, run queue).
5. **Vận hành ở 60–75% knee** (headroom cho đỉnh và mất node). Ghi lại tài nguyên nghẽn — đó là việc cần làm nếu muốn tăng năng lực.

Dấu hiệu bạn đang đo **load generator** chứ không phải hệ thống: máy k6 CPU > 80%, `dropped_iterations > 0`, achieved < offered nhưng server CPU/pool còn rảnh.

### 3.5 Kịch bản đại diện: dữ liệu, mix, môi trường

Một load test chỉ có giá trị khi tải *giống* production ở những điểm ảnh hưởng tới hiệu năng:

- **Mix endpoint** theo tỉ lệ thật (từ access log): 60% đọc chi tiết, 25% tìm kiếm, 15% ghi. Một endpoint duy nhất thường là endpoint rẻ nhất.
- **Phân phối dữ liệu:** id ngẫu nhiên trên tập đủ lớn (không phải 50 id — cache/buffer pool trúng 100%); có cả "khách hàng lớn" (đơn hàng 5.000 dòng).
- **Dữ liệu DB cỡ production** (ít nhất cùng bậc): plan query thay đổi theo kích thước bảng ([DB-07](../../database/07-statistics-bad-plans/README.md)).
- **Think time** hợp lý nếu dùng closed model cho app có người dùng tương tác.
- **Môi trường:** cùng cấu hình (số pod, CPU limit, pool size, JVM flag). Load generator đặt **gần** hệ thống (cùng region) nhưng **không cùng máy**; đủ mạnh (theo dõi CPU của nó).
- **Không test vào production** trừ khi đã chuẩn bị (traffic đánh dấu, dữ liệu test cô lập, kill switch) — và không bao giờ bắn vào dịch vụ bên thứ ba thật (cổng thanh toán, SMS).

### 3.6 Công cụ: k6, Gatling, JMeter

| | k6 | Gatling | JMeter |
| :--- | :--- | :--- | :--- |
| Kịch bản | JavaScript (chạy trong Go runtime, không phải Node) | Java/Kotlin/Scala DSL | GUI/XML |
| Open model | `constant-arrival-rate`, `ramping-arrival-rate` | `constantUsersPerSec`, `rampUsersPerSec` (mặc định open) | cần plugin (Arrivals/Concurrency Thread Group) |
| Closed model | `constant-vus`, `ramping-vus` | `constantConcurrentUsers` | Thread Group (mặc định) |
| Hiệu năng generator | cao (Go) | cao (Netty, async) | thấp hơn (thread/VU) |
| Hợp với | CI, dev viết test như code | team Java, báo cáo HTML đẹp | team đã quen, giao thức đa dạng (JDBC, JMS) |

Gatling tương đương `find-knee.js`:

```java
// Gatling Java DSL — open model: số user MỚI mỗi giây, mỗi user gửi 1 request
setUp(
  scn.injectOpen(
    incrementUsersPerSec(25).times(8).eachLevelLasting(30).separatedByRampsLasting(10).startingFrom(50)
  )
).protocols(http.baseUrl("http://127.0.0.1:8080"))
 .assertions(global().responseTime().percentile(99.0).lt(200), global().failedRequests().percent().lt(1.0));
```

---

## 4. Code minh họa

### 4.1 Sai: closed model ngụy trang thành "tải 500 req/s"

```javascript
// ❌ 500 VU, không think time — trông như "nhiều tải", thực chất là closed model:
//    khi server chậm, số request/giây giảm; không bao giờ thấy điểm gãy; latency bị CO.
export const options = { vus: 500, duration: '5m' };
export default function () { http.get(`${BASE}/api/quote`); }
```

### 4.2 Đúng: open model, tăng theo bậc, có thresholds

```javascript
// ✅ Rút gọn từ lab/scripts/find-knee.js
export const options = {
  scenarios: {
    knee: {
      executor: 'ramping-arrival-rate',
      startRate: 10, timeUnit: '1s',
      preAllocatedVUs: 50, maxVUs: 2000,        // đủ VU để giữ lịch kể cả khi server chậm
      stages: [ { target: 50, duration: '10s' }, { target: 50, duration: '30s' },
                { target: 100, duration: '10s' }, { target: 100, duration: '30s' }, /* ... */ ],
    },
  },
  thresholds: { http_req_failed: ['rate<0.01'], http_req_duration: ['p(99)<200'] },
};
```

### 4.3 Legacy corner (Java 7 / JBoss)

- Máy công ty không cài được k6/Python: **k6 là một file `.exe` duy nhất** (không cần cài đặt, không cần quyền admin) nếu chính sách cho phép copy; nếu không, lab có load generator **thuần Java** (`LoadGenerator.java`, JDK 11+ `HttpClient`) chạy được bằng JDK có sẵn.
- **JMeter** thường có sẵn trong môi trường doanh nghiệp: dùng *Arrivals Thread Group* hoặc *Concurrency Thread Group* (JMeter Plugins) + *Throughput Shaping Timer* để có open model. Thread Group thường = closed model.
- JBoss AS 7: theo dõi trong lúc test bằng `jboss-cli.sh` vòng lặp (datasource `ActiveCount`, `MaxWaitCount`; thread pool của connector) và GC log — ghi kèm timestamp để ghép với kết quả JMeter.
- Không bao giờ load test môi trường dùng chung (UAT) giờ hành chính mà không báo trước — bạn đang làm "spike test" lên đồng nghiệp.

---

## 5. Quan sát & đo đạc

Trong lúc chạy k6:

```bash
k6 run -e BASE_URL=http://127.0.0.1:8080 scripts/find-knee.js      # client
bash scripts/watch-metrics.sh                                       # server, mỗi giây
```

Đọc summary của k6:

```text
http_req_duration..............: avg=…  p(50)=…  p(90)=…  p(99)=…  max=…
http_req_failed................: x.xx%
http_reqs......................: N   r/s      ← achieved throughput
dropped_iterations.............: 0            ← phải bằng 0, nếu không bạn đang đo k6
vus_max........................: …            ← tiến gần maxVUs = cảnh báo
```

Mẹo: xuất từng request ra file (`k6 run --out csv=result.csv` hoặc `--out json=...`) rồi tính p99 **theo từng bậc** trong Excel — summary cuối gộp tất cả bậc và che knee point.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Open model | thấy điểm gãy, latency thật | có thể làm sập hệ thống test; cần nhiều VU | API công khai, tìm capacity |
| Closed model | an toàn, tự giới hạn | che điểm gãy, CO | client thật là số cố định (worker, pool) |
| Test ngắn (≤ 15 phút) | nhanh, chạy trong CI | không thấy rò rỉ, GC old gen | regression hiệu năng mỗi PR/đêm |
| Soak (giờ) | thấy rò rỉ, suy giảm dần | tốn môi trường, chậm phản hồi | trước release lớn, sau thay đổi pool/cache |
| Test trên môi trường nhỏ hơn prod | rẻ | không ngoại suy tuyến tính được (nút cổ chai khác) | tìm regression tương đối |
| Mô phỏng ([PERF-03](../03-littles-law-queueing/README.md)) | rẻ, nhanh | không thấy hành vi thật (GC, lock, plan DB) | ước lượng trước khi test |

**Không nên** dùng load test để tìm hot spot trong code (dùng profiler — [PERF-06](../06-profiling-flame-graph/README.md) — *trong lúc* load test) hay để so hai cách viết một hàm (JMH — [PERF-04](../04-jmh-microbenchmark/README.md)).

---

## 7. Cạm bẫy production

1. **Closed model báo "đạt"** — 200 thread JMeter, 0 lỗi; production open model sập → dùng arrival-rate; kiểm tra `dropped_iterations`.
2. **Load generator là nút cổ chai** — máy k6/JMeter 2 vCPU chạy 100%, achieved rate "phẳng" do client → theo dõi CPU máy test, phân tán generator, chạy thử bắn vào endpoint rỗng để biết trần của generator.
3. **Dữ liệu quá nóng** — 50 id lặp lại → cache trúng 100%, DB không làm gì → id ngẫu nhiên trên tập cỡ production, phân phối giống thật (Zipf).
4. **Đọc summary gộp** — p99 cả bài test che mất knee và phần hồi phục → tách theo bậc/thời gian; xem đồ thị theo thời gian.
5. **Timeout dài che lỗi** — Hikari `connectionTimeout = 30s`: request chờ 30 giây rồi mới lỗi; trong 10 phút test chỉ thấy "latency cao" → timeout theo chain hợp lý ([DB-15](../../database/15-timeout-chain/README.md)); đếm cả request bị client hủy.
6. **Hàng đợi vô hạn ẩn** — server dùng executor queue vô hạn: quá knee, latency tăng theo thời gian không giới hạn, không có lỗi để alert → bounded queue + từ chối sớm (bài E8).

---

## 8. Liên hệ thực tế công việc

- Lấy access log 1 ngày cao điểm: tính tỉ lệ endpoint và req/s đỉnh theo phút → đó là input cho kịch bản và mục tiêu tải.
- Viết `find-knee.js` cho 1 endpoint quan trọng, chạy trên môi trường test vào giờ thấp điểm, kèm `jboss-cli`/Hikari metric. Ghi knee point và tài nguyên nghẽn vào wiki — lần sau ai hỏi "chịu được bao nhiêu" đã có số.
- Thêm một smoke + load test ngắn (5 phút, threshold p99) vào pipeline đêm: phát hiện regression hiệu năng trước khi lên production.

---

## 9. Self-check — Explain-back

1. Phân biệt load, stress, spike, soak, breakpoint test — mỗi loại trả lời câu hỏi gì và profile tải ra sao?
2. Open model khác closed model ở cơ chế nào? Vì sao closed model không bao giờ cho thấy điểm gãy? Liên hệ coordinated omission.
3. Closed model 32 VU, server trần 130 req/s, không think time: latency trung bình là bao nhiêu? Vì sao?
4. Mô tả quy trình tìm knee point, gồm những số nào phải ghi ở mỗi bậc và hai dấu hiệu xác nhận knee.
5. `dropped_iterations > 0` trong k6 nghĩa là gì và ảnh hưởng thế nào tới kết luận?

---

## 10. Cheatsheet 1 trang

- **Loại test:** smoke (kịch bản đúng?) · load (đạt SLO ở tải mục tiêu?) · stress (quá tải hỏng ra sao?) · spike (đột biến + hồi phục) · soak (rò rỉ, suy giảm theo giờ) · breakpoint (trần ở đâu?).
- **Closed:** `X = N/(R+Z)`, tự hãm tải, CO, latency tăng tuyến tính sau bão hòa. **Open:** λ cố định, quá năng lực → hàng đợi mọc vô hạn. API công khai = **open**.
- k6: `constant-arrival-rate` / `ramping-arrival-rate` (open), `constant-vus` / `ramping-vus` (closed). Kiểm tra `dropped_iterations == 0`, đặt `maxVUs ≥ λ × R_max`.
- Gatling: `injectOpen(constantUsersPerSec…)` vs `injectClosed(constantConcurrentUsers…)`.
- **Knee:** tăng bậc + giữ ổn định; knee = achieved < offered **và** p99 dựng đứng / tăng theo thời gian **và** một tài nguyên U≈100%, S>0. Vận hành ở 60–75% knee.
- Ghép client (RED) với server (USE) cùng trục thời gian. Theo dõi cả CPU máy load generator.
- Kịch bản đại diện: mix endpoint thật, dữ liệu đủ lớn & phân phối thật, môi trường giống prod, chỉ đo steady state.

---

## 11. Tài liệu tham khảo

- [k6 — Load test types](https://grafana.com/docs/k6/latest/testing-guides/test-types/) — định nghĩa smoke/average-load/stress/soak/spike/breakpoint.
- [k6 — Open and closed models](https://grafana.com/docs/k6/latest/using-k6/scenarios/concepts/open-vs-closed/) và [Executors](https://grafana.com/docs/k6/latest/using-k6/scenarios/executors/) — `ramping-arrival-rate`, `dropped_iterations`.
- [k6 — Thresholds](https://grafana.com/docs/k6/latest/using-k6/thresholds/) — pass/fail tự động.
- [Gatling — Injection profiles](https://docs.gatling.io/reference/script/core/injection/) — open vs closed injection.
- Bianca Schroeder, Adam Wierman, Mor Harchol-Balter — [*Open Versus Closed: A Cautionary Tale*, NSDI 2006](https://www.usenix.org/conference/nsdi-06/open-versus-closed-cautionary-tale).
- Brendan Gregg — *Systems Performance*, 2nd ed., ch.12 "Benchmarking" — active benchmarking, ramp, theo dõi tài nguyên trong lúc test.
- Neil J. Gunther — *Guerrilla Capacity Planning* (2007) — Universal Scalability Law, vì sao throughput có thể *giảm* khi quá tải.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
