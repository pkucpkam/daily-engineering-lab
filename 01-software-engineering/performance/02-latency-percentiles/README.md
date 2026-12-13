---
id: PERF-02
title: "Latency percentiles & coordinated omission"
domain: 01-software-engineering/performance
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [PERF-01]
related_lessons: [PERF-01, PERF-03, PERF-05, JVM-06]
related_existing: []
last_updated: 2026-12-13
---

# PERF-02 · Latency percentiles & coordinated omission

> **TL;DR** — Latency phải mô tả bằng **phân phối**: p50, p99, p99.9, max — đo bằng histogram (HdrHistogram), không phải bằng avg hay "avg của các p99". **Coordinated omission** (CO): load generator kiểu "đợi xong mới gửi tiếp" dừng gửi khi server đứng hình, nên chỉ một request ghi nhận cú đứng hình đó. Lab đo cùng một service (1ms/request, đứng hình 500ms mỗi 10s, tải 100 req/s): closed loop báo **p99 = 1,00ms**; open loop đo từ *thời điểm lẽ ra phải gửi* báo **p99 = 411ms** — sai lệch 400 lần, dù server y hệt. **Tail latency khi fan-out**: gọi song song 10 backend mỗi cái p99 = 100ms, xác suất ít nhất một cái chậm là `1 − 0,99¹⁰ ≈ 9,6%`, nên p99 tổng thể ≈ **p99.9 của từng backend** — lab đo được 459ms, gấp 4,6 lần.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Performance Optimization |
| **Tiên quyết** | [PERF-01](../01-measure-first/README.md) |

**Phạm vi bắt buộc**
- p50/p95/p99/p999
- histogram (HdrHistogram)
- coordinated omission
- tail latency khi fan-out

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Gọi song song 10 service, mỗi cái p99=100ms, p99 tổng thể là bao nhiêu? → §3.5, lab bước 3
- Coordinated omission làm số đo đẹp giả thế nào? → §3.3, §3.4, lab bước 1–2

**Ý tưởng lab / demo**
- Đo cùng 1 service bằng 2 load generator (có/không sửa coordinated omission)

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

Team chạy load test trước đợt khuyến mãi: JMeter 50 thread, kết quả p99 = 85ms, đạt SLO `p99 < 200ms`. Ngày khuyến mãi, khách phàn nàn trang treo vài giây; APM ở LB cho thấy p99 = 1,8 giây. Cùng một hệ thống, hai con số chênh 20 lần.

Hai nguyên nhân cộng dồn, cả hai là chủ đề bài này:

1. **Coordinated omission.** Mỗi thread JMeter gửi request rồi *chờ* trả lời mới gửi tiếp. Khi server GC pause 1,5 giây, 50 thread cùng chờ — trong 1,5 giây đó không có request mới nào được gửi, nên không có mẫu nào ghi nhận "người dùng đến lúc pause và phải chờ". Ngoài đời, người dùng **không phối hợp** với server: họ vẫn đến.
2. **Fan-out.** Trang chủ gọi 12 API song song. Mỗi API có p99 = 85ms, nhưng trang phải chờ cái chậm nhất. Xác suất trang dính ít nhất một request ở đuôi là `1 − 0,99¹² ≈ 11%`.

Nếu không hiểu bài này, bạn sẽ ký duyệt load test sai, đặt SLO cho backend mà không suy ra được trải nghiệm người dùng, và cộng/trung bình các percentile — một phép tính vô nghĩa.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: quầy cà phê và người khảo sát.** Quầy pha mỗi ly 1 phút; thỉnh thoảng máy hỏng 30 phút. Khách đến đều đặn 1 người/phút.

- **Người khảo sát "đúng cách"** đứng ở cửa, ghi giờ mỗi khách *bước vào* và giờ *nhận ly*. Khi máy hỏng, 30 khách xếp hàng — người khảo sát ghi được 30 thời gian chờ dài.
- **Người khảo sát "lười"** tự đóng vai khách: mua một ly, cầm ly rồi mới xếp hàng mua ly tiếp. Khi máy hỏng, anh ta đứng chờ 30 phút — **một** mẫu xấu. Rồi anh ta mua ly kế ngay, 1 phút, rất nhanh. Báo cáo: 99% ly mất 1 phút.

Người lười không nói dối — mọi số anh ghi đều đúng. Anh chỉ **bỏ sót** (omission) những khách lẽ ra đã đến, và sự bỏ sót **phối hợp** (coordinated) đúng với lúc hệ thống tệ nhất.

```mermaid
sequenceDiagram
    participant G as Closed-loop generator
    participant S as Server
    participant U as Người dùng thật (open)
    Note over S: t=0..500ms: GC pause
    G->>S: req#1 (gửi t=0)
    U->>S: req A (t=0)
    U->>S: req B (t=10ms)
    U->>S: ... 48 request khác
    S-->>G: req#1 xong t=501ms → ghi 501ms (1 mẫu)
    S-->>U: A xong 501ms, B 492ms, ... (50 mẫu chậm)
    G->>S: req#2..#50 gửi dồn, mỗi cái 1ms → ghi 49 mẫu "1ms"
```

**Chỗ ẩn dụ không còn đúng:** người dùng thật cũng không hoàn toàn "open" — người đã bấm và đang chờ thì không bấm thêm (hoặc bấm *lại*, tạo thêm tải). Hệ thống thật nằm giữa hai mô hình; [PERF-05](../05-load-testing/README.md) bàn cách chọn mô hình tải.

---

## 3. Cơ chế bên trong

### 3.1 Percentile là gì, chính xác

Percentile thứ `q` (`pq`) là giá trị mà `q%` mẫu nhỏ hơn hoặc bằng. Với `n` mẫu đã sort tăng dần, cách đơn giản nhất (nearest-rank): `pq = v[ceil(q/100 × n)]`.

| Percentile | Nghĩa với 1.000.000 request/ngày | Dùng cho |
| :--- | :--- | :--- |
| p50 (median) | 500.000 request nhanh hơn | trải nghiệm "điển hình" |
| p90 / p95 | 50.000–100.000 request chậm hơn | phần lớn người dùng |
| p99 | **10.000** request chậm hơn | SLO phổ biến |
| p99.9 | **1.000** request chậm hơn | backend được gọi nhiều lần mỗi trang |
| max | 1 request | phát hiện pause, timeout; luôn nên hiện |

Ba điều hay bị quên:

- **"Chỉ 1%" là rất nhiều.** p99 không phải "trường hợp hiếm"; ở 1.000 req/s là 10 người mỗi giây.
- **Percentile không cộng được.** p99(A + B) ≠ p99(A) + p99(B). p99 của một request đi qua A rồi B có thể nhỏ hơn tổng (đuôi hiếm khi trùng nhau) hoặc lớn hơn (nếu đuôi tương quan, ví dụ cùng chịu GC).
- **Percentile không trung bình được.** "p99 trung bình của 10 server" hay "p99 trung bình theo phút trong 1 giờ" **không phải** p99 của toàn bộ. Ví dụ: 59 phút p99 = 50ms, 1 phút p99 = 5s → avg các p99 ≈ 132ms, còn p99 thật của cả giờ có thể là vài giây nếu phút đó nhiều traffic. Phải **gộp histogram** rồi mới tính percentile.

### 3.2 Histogram — vì sao HdrHistogram

Lưu mọi mẫu để sort thì tốn bộ nhớ và chậm. Lưu avg/min/max thì mất phân phối. Giải pháp: **histogram** — đếm số mẫu rơi vào từng bucket.

Vấn đề của bucket tuyến tính: muốn phân giải 1µs từ 1µs đến 1 giờ cần 3,6 tỉ bucket. Bucket theo lũy thừa 2 (log) thì rẻ nhưng sai số tới 50%.

**HdrHistogram** (Gil Tene) dùng cấu trúc lai: bucket theo lũy thừa 2, trong mỗi bucket chia đều thành các sub-bucket đủ để giữ **số chữ số có nghĩa cố định** (ví dụ 3 chữ số → sai số tương đối ≤ 0,1% ở mọi độ lớn). Kết quả: phạm vi 1µs–1 giờ với 3 chữ số có nghĩa chỉ tốn cỡ ~200KB, ghi một giá trị là O(1) (vài phép shift — không cấp phát), và **gộp được** (cộng các mảng đếm) — đúng điều §3.1 yêu cầu.

```java
Histogram h = new Histogram(3_600_000_000L, 3);   // giá trị max (µs), 3 chữ số có nghĩa
h.recordValue(latencyMicros);
h.getValueAtPercentile(99.0);
total.add(hFromAnotherServer);                    // gộp đúng cách
```

Micrometer `Timer` với `publishPercentileHistogram()` và Prometheus `histogram_quantile()` dùng cùng ý tưởng (bucket cố định), nhưng với số bucket ít hơn → percentile là **ước lượng nội suy**, sai số phụ thuộc biên bucket. Đừng đọc p99 ở chữ số thập phân thứ hai từ Prometheus.

### 3.3 Coordinated omission — cơ chế từng bước

CO xảy ra khi **thời điểm gửi request bị phụ thuộc vào thời điểm hoàn thành request trước**, và ta đo latency từ thời điểm *thực sự gửi*.

Xét service: 1ms/request, cứ 10 giây đứng hình 500ms, tải mong muốn 100 req/s (mỗi 10ms). Một pause:

| | Closed loop (đợi xong mới gửi) | Open loop (gửi theo lịch) |
| :--- | :--- | :--- |
| t = 0 | gửi req#1, chờ | req đến t=0 |
| t = 10, 20, …, 490ms | **không gửi gì** (đang chờ req#1) | 49 request đến, xếp hàng |
| t = 501ms | req#1 xong → ghi **501ms** | req t=0 xong: 501ms; t=10: 492ms; … |
| t = 501–550ms | gửi dồn 49 request "bù", mỗi cái **1ms** | xử lý nốt hàng đợi |
| Mẫu xấu / pause | **1** | **~50** |

Trong 2 phút có 11 pause. Closed loop: 11 mẫu xấu trên 12.000 = 0,09% → **p99 = 1ms**, p99.9 = 1ms. Open loop: ~600 mẫu xấu = 5% → **p99 ≈ 411ms**. Đúng bằng trực giác: server đứng hình 5% thời gian, nên một người dùng đến ngẫu nhiên có 5% khả năng gặp pause — p99 *phải* nằm trong vùng pause.

Điều nguy hiểm: closed loop vẫn đúng **max** (501ms) và vẫn đạt **throughput** mong muốn (12.000 request, nhờ gửi dồn). Mọi thứ trông bình thường; chỉ percentile bị sai, theo hướng **đẹp hơn thật**. Càng pause dài, sai càng nhiều — ngược hẳn với điều bạn cần.

Nguồn CO không chỉ ở load generator:
- **Đo trong app** (filter servlet, Micrometer `@Timed`) cũng bị CO: request nằm trong accept queue / backlog TCP của connector khi mọi worker thread bận thì *chưa vào code của bạn*, đồng hồ chưa chạy.
- **Client có connection pool cố định**: N connection = closed loop N thread.
- **Monitoring lấy mẫu** "gửi health check mỗi giây, đợi trả lời": pause 30 giây chỉ thành 1 mẫu.

### 3.4 Sửa coordinated omission

1. **Đo từ intended start (open model).** Lịch gửi cố định (`start_i = t0 + i × interval`), latency = `done − start_i`. Nếu generator bị chậm, nó vẫn tính thời gian từ lúc *lẽ ra* phải gửi. Công cụ: **wrk2** (`-R` rate), **k6** executor `constant-arrival-rate`, **Gatling** open injection (`constantUsersPerSec`), Vegeta.
2. **Sửa hậu kỳ** khi buộc phải dùng closed loop: `histogram.recordValueWithExpectedInterval(value, expectedInterval)`. Với mỗi `value > interval`, HdrHistogram tự thêm các mẫu `value − interval`, `value − 2·interval`, … — tức là "điền vào" những request lẽ ra đã được gửi. Lab cho thấy cách này cho p99 = 391ms, gần với 411ms của open loop. Đây là xấp xỉ: nó giả định tải đều.
3. **Đo ở biên ngoài cùng** (LB, client thật) thay vì trong app, để thời gian chờ trong queue được tính.
4. **Kiểm tra chéo bằng max và throughput thực tế.** Nếu max ≫ p99.9 nhiều bậc mà số mẫu lớn → nghi CO.

### 3.5 Tail latency khi fan-out

Request gọi song song `N` backend và chờ **tất cả**: latency = `max(L₁, …, L_N)`. Nếu các backend độc lập:

```text
P(request nhanh hơn x) = P(L ≤ x)^N
P(ít nhất 1 backend chậm hơn p99 của nó) = 1 − 0,99^N
N = 1    →  1%
N = 10   →  9,6%
N = 100  →  63,4%
```

**Trả lời câu hỏi brief:** p99 tổng thể là giá trị `x` sao cho `P(L ≤ x)^10 = 0,99` → `P(L ≤ x) = 0,99^(1/10) ≈ 0,999`. Tức là **p99 tổng thể = p99.9 của từng backend** — không phải 100ms. Con số cụ thể phụ thuộc đuôi của backend: lab với backend có p99 = 100ms và p99.9 = 462ms cho p99 fan-out = **459ms**. Còn **p90 tổng thể ≈ p99 từng backend** (100ms). Với N = 100, ngay **p50** của request (227ms) đã vượt p99 của backend (100ms).

Hệ quả thiết kế (Dean & Barroso, *The Tail at Scale*):

- Backend được fan-out phải có SLO theo **p99.9 hoặc p99.99**, không phải p99.
- **Hedged request:** nếu sau p95 chưa có trả lời, gửi bản sao tới replica khác, lấy cái về trước — đuôi giảm mạnh với vài % tải thêm.
- **Giảm N**: gộp lời gọi, cache, hoặc trả kết quả một phần (partial result) khi quá deadline.
- Giả định "độc lập" thường sai theo hướng xấu hơn: các backend chung GC, chung DB, chung mạng → đuôi trùng nhau.

---

## 4. Code minh họa

### 4.1 Sai: vòng lặp đo tự viết (closed loop + avg)

```java
// ❌ CO + avg: số đẹp giả
long total = 0;
for (int i = 0; i < 10_000; i++) {
    long t0 = System.nanoTime();
    client.call();                       // server pause 500ms → vòng lặp cũng dừng 500ms
    total += System.nanoTime() - t0;     // chỉ MỘT mẫu xấu cho mỗi pause
}
System.out.println("avg = " + total / 10_000 / 1_000 + "µs");
```

### 4.2 Đúng: lịch cố định + đo từ intended start + histogram

```java
// ✅ Rút gọn từ lab/.../LoadGenerators.java (bản chạy thật cần nhiều thread/async để không chặn lịch)
Histogram h = new Histogram(3_600_000_000L, 3);
long t0 = System.nanoTime();
for (long i = 0; i < n; i++) {
    long intended = t0 + i * intervalNanos;
    long now;
    while ((now = System.nanoTime()) < intended) Thread.onSpinWait();   // chờ đúng lịch
    client.callAsync().whenComplete((r, e) ->
        h.recordValue((System.nanoTime() - intended) / 1_000));       // đo từ intended, không từ now
}
```

Nếu phải giữ closed loop: `h.recordValueWithExpectedInterval(latencyMicros, intervalMicros)`.

### 4.3 Legacy corner (Java 7 / JBoss)

- HdrHistogram hỗ trợ Java 7 (bản 2.1.x) — nhúng vào app legacy, gộp histogram theo phút, log ra dạng nén (`HistogramLogWriter`) để phân tích sau bằng `HistogramLogAnalyzer` (Java GUI, chạy được không cần Python).
- JMeter trên máy công ty: Thread Group thường là closed loop. Dùng **Constant Throughput Timer** *không* đủ để sửa CO — nó chỉ giới hạn tốc độ, vẫn đo từ lúc gửi thực. Muốn open model với JMeter cần plugin *Concurrency/Arrivals Thread Group* (có trong JMeter Plugins); hoặc đọc kết quả với nghi ngờ và kiểm tra max.
- Access log JBoss (`%D`) đo từ khi request được worker nhận — không thấy thời gian chờ trong backlog của connector khi `max-connections`/worker pool cạn.

---

## 5. Quan sát & đo đạc

| Muốn thấy | Cách |
| :--- | :--- |
| Phân phối thật | HdrHistogram trong app; `histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))` trong Prometheus |
| CO trong load test | so p99 của closed loop với open loop cùng rate; dấu hiệu: max ≫ p99.9 |
| Latency người dùng thấy | log ở LB/Nginx (`$request_time`) hoặc RUM ở browser |
| Đuôi do GC | ghép thời điểm request chậm với GC log ([JVM-08](../../java-jvm/08-gc-log-analysis/README.md)) |
| Fan-out | tracing: span cha = max của span con; đếm số span con mỗi request |

Output lab (chi tiết [lab/README.md](./lab/README.md)):

```text
closed loop (CO)             n= 12000  avg=  1.46  p50= 1.00  p99=   1.00  p99.9=   1.00  max= 501.25 (ms)
closed loop + CO correction  n= 12539  avg= 12.18  p50= 1.00  p99= 391.17  p99.9= 491.01  max= 501.25
open loop (intended start)   n= 12000  avg= 13.96  p50= 1.00  p99= 411.14  p99.9= 492.03  max= 501.25
```

Cách đọc: **max bằng nhau, p99 khác 400 lần**. Đó là chữ ký của CO.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Open model (arrival rate) | latency đúng như người dùng thấy | dễ làm sập hệ thống (request dồn vô hạn) | đo latency ở tải xác định; hệ thống có người dùng độc lập |
| Closed model (N user) | tự giới hạn tải, an toàn | CO, latency đẹp giả | hệ thống thật có số client cố định (batch worker, pool) |
| Sửa CO hậu kỳ | dùng lại công cụ cũ | xấp xỉ, giả định tải đều | không đổi được generator |
| HdrHistogram trong app | chính xác, gộp được | vài trăm KB/histogram; vẫn mù với queue trước app | đo nội bộ, benchmark |
| Prometheus histogram | rẻ, chuẩn hóa | percentile nội suy, sai theo biên bucket | dashboard, alert |
| SLO theo p99.9 | bảo vệ fan-out | cần nhiều mẫu (≥ 100.000 để p99.9 ổn định) | backend dùng chung, được gọi nhiều |

---

## 7. Cạm bẫy production

1. **Trung bình các percentile** — dashboard "p99" là avg của p99 từng pod → thấp hơn thật, mất pod tệ nhất → gộp bucket (`sum by (le)`) rồi mới `histogram_quantile`.
2. **Load test closed loop báo đạt SLO** — p99 85ms trong test, 1,8s ngày thật → CO + thiếu pause trong test ngắn → dùng arrival-rate executor, test đủ dài để có GC/compaction, so max với p99.9.
3. **Đặt SLO backend p99 trong hệ fan-out** — mỗi service đạt SLO, trang vẫn chậm → SLO người dùng phải được *phân bổ ngược* xuống backend theo N (p99.9 cho N ~ 10).
4. **p99 trên quá ít mẫu** — 200 request/phút thì p99 là 2 mẫu cao nhất; nhảy loạn → cửa sổ dài hơn hoặc dùng p95, ghi `n` cạnh percentile.
5. **Timeout cắt đuôi rồi tưởng đuôi đẹp** — client timeout 1s → latency không bao giờ > 1s trong histogram, nhưng các request đó là lỗi → luôn đọc latency cùng error rate (RED).

---

## 8. Liên hệ thực tế công việc

- Kiểm tra dashboard hiện tại: percentile được tính thế nào — avg của percentile, hay gộp histogram? Có hiện `max` và `n` không?
- Lần load test kế tiếp bằng JMeter: chạy thêm một lần với Arrivals Thread Group cùng rate, so p99 — ghi lại chênh lệch.
- Liệt kê một trang có fan-out lớn nhất trong hệ thống (bao nhiêu lời gọi backend?), tính `1 − 0,99^N` để ước lượng tỉ lệ người dùng dính đuôi.

---

## 9. Self-check — Explain-back

1. Vì sao không thể lấy trung bình p99 của 10 pod để ra p99 của dịch vụ? Cách đúng là gì?
2. Giải thích coordinated omission bằng một ví dụ có số, chỉ ra chính xác mẫu nào bị "bỏ sót".
3. `recordValueWithExpectedInterval` làm gì với giá trị 500ms khi interval là 10ms?
4. Fan-out 10 backend độc lập, mỗi backend p99 = 100ms. p99 tổng thể bằng percentile nào của backend? Vì sao?
5. HdrHistogram giữ "3 chữ số có nghĩa" trên phạm vi 1µs–1 giờ mà không tốn hàng tỉ bucket bằng cách nào?

---

## 10. Cheatsheet 1 trang

- Báo cáo: **p50, p99, p99.9, max, n** + error rate.
- Percentile **không cộng, không trung bình** → gộp histogram rồi tính.
- HdrHistogram: bucket log₂ + sub-bucket tuyến tính → sai số tương đối cố định, ghi O(1), gộp được.
- **CO** = thời điểm gửi phụ thuộc vào thời điểm xong → bỏ sót mẫu xấu. Chữ ký: max đúng, p99 đẹp bất thường.
- Sửa: open model (wrk2, k6 `constant-arrival-rate`, Gatling open), đo từ **intended start**; hoặc `recordValueWithExpectedInterval`.
- Đo trong app cũng có CO (queue trước app). Đo ở LB/client.
- Fan-out N: `P(dính đuôi p99) = 1 − 0,99^N` (N=10 → 9,6%; N=100 → 63%). p99 tổng ≈ p(1 − 0,01/N) từng backend → N=10: **p99.9**.
- Giảm đuôi: hedged request, giảm N, partial result, SLO backend theo p99.9.

---

## 11. Tài liệu tham khảo

- [Gil Tene — How NOT to Measure Latency (talk)](https://www.youtube.com/watch?v=lJ8ydIuPFeU) — nguồn gốc khái niệm coordinated omission.
- [HdrHistogram — hdrhistogram.org](http://hdrhistogram.org/) và [Javadoc `recordValueWithExpectedInterval`](https://hdrhistogram.github.io/HdrHistogram/JavaDoc/org/HdrHistogram/AbstractHistogram.html) — cấu trúc và API sửa CO.
- [wrk2 README](https://github.com/giltene/wrk2) — giải thích CO và cách wrk2 đo từ intended start.
- [k6 — Open and closed models](https://grafana.com/docs/k6/latest/using-k6/scenarios/concepts/open-vs-closed/) — executor và CO trong k6.
- Jeffrey Dean, Luiz André Barroso — [*The Tail at Scale*, CACM 2013](https://research.google/pubs/the-tail-at-scale/) — fan-out, hedged request.
- [Prometheus — Histograms and summaries](https://prometheus.io/docs/practices/histograms/) — vì sao summary không gộp được, sai số của `histogram_quantile`.
- Brendan Gregg — *Systems Performance*, 2nd ed., §2.8 "Statistics" — percentile, phân phối đa đỉnh.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
