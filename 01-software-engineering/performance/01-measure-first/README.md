---
id: PERF-01
title: "Phương pháp: đo trước, tối ưu sau"
domain: 01-software-engineering/performance
phase: Y1Q2
kind: lesson
status: draft
prerequisites: []
related_lessons: [PERF-02, PERF-03, PERF-06, LNX-05, DB-06]
related_existing: []
last_updated: 2026-12-13
---

# PERF-01 · Phương pháp: đo trước, tối ưu sau

> **TL;DR** — Tối ưu hiệu năng là **điều tra**, không phải đoán. Quy trình: (1) định nghĩa mục tiêu bằng số (`p99 < 300ms ở 200 req/s`), (2) đo **baseline** trong điều kiện lặp lại được, (3) chia request thành các giai đoạn và đo **thời gian của từng giai đoạn** — sửa giai đoạn chiếm phần lớn thời gian, (4) đổi **một** biến, đo lại, so với baseline. Ở mức ứng dụng dùng **RED** (Rate, Errors, Duration) cho request và **USE** (Utilization, Saturation, Errors) cho tài nguyên (CPU, pool, queue). **Trung bình gây hiểu nhầm** vì latency thường lưỡng đỉnh: trong lab, `avg` rơi vào vùng *không request nào thật sự có*, còn `p99` cao gấp nhiều lần `avg`. Lab đo được: baseline `avg = 2,84ms` nhưng `p50 = 0,04ms` và `p99 = 47,4ms` — avg cao gấp 70 lần request điển hình và thấp hơn đuôi 17 lần. Tối ưu "nghi phạm" (render JSON, chiếm 0,1% thời gian) cho `avg = 2,83ms` — không đổi; sửa giai đoạn đo được là thống trị (`loadCustomer` 98,5% — cache TTL cấu hình sai đơn vị) cho `avg = 0,04ms`, `p99 = 0,10ms`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Performance Optimization |

**Phạm vi bắt buộc**
- performance methodology
- baseline
- USE/RED ở mức ứng dụng
- tránh tối ưu sai chỗ
- định nghĩa mục tiêu có số

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Bắt đầu điều tra "API chậm" từ đâu? → §3.1, §3.4, §5
- Tại sao trung bình (avg) gây hiểu nhầm? → §3.3, lab bước 1

**Ý tưởng lab / demo**
- Điều tra 1 endpoint chậm có sẵn theo checklist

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

Ticket: *"API báo giá chậm, khách phàn nàn"*. Team họp 15 phút, ai cũng có giả thuyết: "JSON serialize chậm", "GC", "DB thiếu index". Một bạn dành 3 ngày viết lại phần render JSON bằng `StringBuilder`, micro-benchmark cho thấy nhanh hơn **8 lần**. Deploy xong: dashboard không nhúc nhích. Lý do: render chỉ chiếm **~1%** thời gian request. Nhanh hơn 8 lần của 1% là tiết kiệm 0,9%.

Đây là **Amdahl's law** áp dụng vào điều tra: lợi ích tối đa khi tăng tốc một phần chiếm tỉ lệ `p` thời gian, với hệ số `s`, là

```text
speedup_tổng = 1 / ((1 - p) + p / s)
p = 0.01, s = 8   →  1 / (0.99 + 0.00125) ≈ 1.009   (nhanh hơn 0,9%)
p = 0.70, s = 10  →  1 / (0.30 + 0.07)    ≈ 2.7     (nhanh hơn 2,7 lần)
```

Nếu không có phương pháp, bạn sẽ: tối ưu thứ dễ nhìn thay vì thứ tốn thời gian; không biết khi nào "đủ nhanh" để dừng; không chứng minh được thay đổi có tác dụng (vì không có baseline); và báo cáo bằng `avg` — con số che mất đúng những khách đang phàn nàn.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: bác sĩ khám bệnh.** Bác sĩ không kê thuốc ngay khi nghe "tôi mệt". Họ đo sinh hiệu (baseline), hỏi triệu chứng xuất hiện khi nào (điều kiện tái hiện), làm xét nghiệm khoanh vùng (phân rã), rồi mới điều trị **một** thứ và tái khám (đo lại). Đổi 5 loại thuốc cùng lúc thì khỏi cũng không biết nhờ thuốc nào.

```mermaid
flowchart TD
    A["Triệu chứng: 'API chậm'"] --> B["1. Mục tiêu có số<br/>p99 &lt; 300ms @ 200 req/s, lỗi &lt; 0,1%"]
    B --> C["2. Baseline lặp lại được<br/>cùng tải, cùng dữ liệu, warmup"]
    C --> D{"Đạt mục tiêu?"}
    D -- "có" --> Z["Dừng. Ghi lại baseline"]
    D -- "không" --> E["3. RED theo endpoint<br/>endpoint nào, lúc nào, với ai?"]
    E --> F["4. Phân rã request theo giai đoạn<br/>(time budget)"]
    F --> G["5. USE cho tài nguyên của giai đoạn lớn nhất<br/>CPU? pool? lock? downstream?"]
    G --> H["6. Giả thuyết → đổi MỘT biến"]
    H --> C
```

**Chỗ ẩn dụ không còn đúng:** cơ thể người không đổi mỗi lần deploy, còn hệ thống thì có — baseline của tuần trước có thể không còn hợp lệ sau khi dữ liệu tăng gấp đôi. Và khác bệnh nhân, hệ thống cho phép bạn **tái hiện** tình trạng trong môi trường thử: tận dụng điều đó.

---

## 3. Cơ chế bên trong

### 3.1 Bắt đầu từ đâu: biến "chậm" thành câu hỏi có số

"Chậm" không phải là vấn đề, nó là cảm nhận. Câu hỏi đầu tiên luôn là **chậm so với cái gì, đo bằng gì, ai bị ảnh hưởng**. Gregg gọi đây là bước *problem statement* trong phương pháp luận ([Systems Performance, ch.2 — Methodologies](https://www.brendangregg.com/methodology.html)). Năm câu hỏi chuẩn:

1. Vì sao bạn nghĩ có vấn đề hiệu năng? (khách báo / alert / dashboard?)
2. Hệ thống có từng nhanh không? Nhanh khi nào? (→ tìm baseline cũ)
3. Gần đây có gì thay đổi? (deploy, dữ liệu, cấu hình, traffic, hạ tầng)
4. Có thể diễn đạt bằng latency/throughput không? Endpoint nào?
5. Ảnh hưởng ai, bao nhiêu? (mọi request hay chỉ 1% — khách GOLD — giờ cao điểm?)

Sau 5 câu này, "API chậm" thành: *"`GET /quote` p99 tăng từ 120ms lên 900ms từ thứ Ba, sau deploy 2.14; p50 không đổi; ảnh hưởng ~3% request"*. Câu này đã loại trừ nửa số giả thuyết: p50 không đổi → không phải toàn bộ code chậm đều; chỉ đuôi → thứ gì đó **thỉnh thoảng** xảy ra (cache miss, GC, lock, retry).

### 3.2 Mục tiêu có số: SLI, SLO, và "đủ nhanh"

Không có mục tiêu thì không có điểm dừng. Mục tiêu tốt gồm **4 thành phần**:

| Thành phần | Ví dụ | Vì sao cần |
| :--- | :--- | :--- |
| Chỉ số (SLI) | latency p99 của `GET /quote`, đo ở server | avg/p50/p99 cho kết luận khác nhau |
| Ngưỡng | `< 300ms` | để biết dừng |
| Điều kiện tải | `ở 200 req/s`, dữ liệu 2 triệu khách | latency phụ thuộc tải (→ [PERF-03](../03-littles-law-queueing/README.md)) |
| Ràng buộc khác | lỗi `< 0,1%`, CPU `< 70%` | tránh "nhanh vì trả lỗi sớm" |

Mục tiêu sai phổ biến: *"giảm latency càng nhiều càng tốt"* (không có điểm dừng), *"avg < 100ms"* (avg giấu đuôi — §3.3), *"chạy nhanh trên máy dev"* (không có điều kiện tải).

### 3.3 Vì sao trung bình gây hiểu nhầm

Latency của hệ thống thật **hiếm khi có phân phối chuẩn**. Nó thường:

- **Lưỡng đỉnh (bimodal):** cache hit ~1ms, cache miss ~40ms. Trung bình 5ms — **không request nào mất 5ms**. Trung bình mô tả một request không tồn tại.
- **Lệch phải, đuôi dài:** chặn dưới bởi thời gian tối thiểu, nhưng không có chặn trên (GC pause, retry, lock wait, queue).

Toán học của sự hiểu nhầm, với 95% hit 1ms và 5% miss 40ms:

```text
avg = 0.95 × 1 + 0.05 × 40 = 2.95ms
p50 = 1ms     (nửa số request nhanh hơn avg 3 lần)
p99 = 40ms    (đuôi chậm hơn avg ~14 lần)
```

Ba hệ quả thực tế:

1. **Avg bị kéo bởi outlier nhưng không cho biết có bao nhiêu outlier.** 1 request 10 giây trong 10.000 request làm avg tăng 1ms — trông như "toàn hệ thống chậm thêm 1ms", thực tế là 1 người chờ 10 giây.
2. **Avg không cộng/trừ được theo cảm giác.** Cải thiện avg 20% có thể chỉ do cải thiện phần đông đã nhanh, còn đuôi nguyên vẹn.
3. **Người dùng cảm nhận đuôi, không cảm nhận avg.** Một trang gọi 20 request; xác suất ít nhất 1 request rơi vào p99 là `1 − 0.99^20 ≈ 18%` (chi tiết ở [PERF-02](../02-latency-percentiles/README.md)).

Báo cáo đúng: **p50 + p90/p99 + max + số mẫu**, kèm histogram nếu có thể. Lab bước 1 cho bạn tự thấy avg rơi vào "khoảng trống" giữa hai đỉnh.

### 3.4 Baseline: đo cái gì, trong điều kiện nào

Baseline là số đo **lặp lại được** mà mọi thay đổi sau sẽ được so sánh. Một baseline không lặp lại được thì vô dụng: bạn không phân biệt được "nhanh hơn" với "nhiễu".

Điều kiện để baseline có nghĩa:

- **Cùng tải và cùng mix request.** Đo 10 req/s rồi so với 200 req/s là so táo với cam.
- **Cùng dữ liệu.** Bảng 1.000 dòng và 10 triệu dòng cho plan khác nhau ([DB-06](../../database/06-explain-analyze-planner/README.md)).
- **Warmup.** JVM chạy interpreter trước, JIT compile sau vài nghìn lần gọi ([JVM-05](../../java-jvm/05-jit-compilation/README.md)). Đo trong 5 giây đầu là đo interpreter + class loading. Cache cũng cần được làm nóng — hoặc cố ý đo lạnh, nhưng phải *nói rõ*.
- **Lặp lại nhiều lần, ghi độ dao động.** Chạy 3 lần; nếu khác nhau 15% thì cải thiện 10% là không chứng minh được.
- **Ghi môi trường:** CPU, số core, JDK, heap, flag GC, phiên bản build.

### 3.5 RED và USE ở mức ứng dụng

Hai checklist bổ sung cho nhau — một nhìn từ **request**, một nhìn từ **tài nguyên**:

| | RED (Tom Wilkie) | USE (Brendan Gregg) |
| :--- | :--- | :--- |
| Nhìn vào | dịch vụ / endpoint | tài nguyên |
| Chỉ số | **R**ate (req/s), **E**rrors (lỗi/s hoặc %), **D**uration (phân phối latency) | **U**tilization (% thời gian bận), **S**aturation (việc đang chờ), **E**rrors |
| Trả lời | *triệu chứng* ở đâu, ai bị | *nguyên nhân* nằm ở tài nguyên nào |

Điểm quan trọng: USE **không chỉ cho phần cứng**. Trong một app Java, "tài nguyên" bao gồm:

| Tài nguyên phần mềm | Utilization | Saturation | Errors |
| :--- | :--- | :--- | :--- |
| Thread pool HTTP (Tomcat/Undertow) | active / max threads | độ dài accept queue / request chờ | rejected |
| Connection pool (Hikari) | `active / maximumPoolSize` | `pending` threads chờ connection | `connectionTimeout` |
| Executor nội bộ | active / pool size | `queue.size()` | `RejectedExecutionException` |
| Lock / `synchronized` | thời gian giữ lock | số thread `BLOCKED` (thread dump) | — |
| Downstream service | in-flight / limit | in-flight chờ | timeout, 5xx |
| Heap / GC | % thời gian GC | allocation stall, Full GC | OOM |

**Saturation là tín hiệu sớm nhất.** Utilization 100% chưa chắc là vấn đề; *có việc phải chờ* mới là vấn đề. Pool 20 connection, `active=20` mà `pending=0` là đang tận dụng tốt; `pending=50` là hàng đợi — và hàng đợi là nơi latency sinh ra ([PERF-03](../03-littles-law-queueing/README.md)).

### 3.6 Phân rã: time budget của một request

Đây là kỹ thuật cốt lõi để **không tối ưu sai chỗ**. Chia request thành các giai đoạn, đo tổng thời gian mỗi giai đoạn trên nhiều request, rồi tính **tỉ trọng**:

```text
request GET /quote — số đo thật từ lab, 10.000 request (avg 2,84ms)
├── validate       0,0%
├── loadCustomer  98,5%   ← giai đoạn thống trị (6% request gọi customer-service, 47ms mỗi lần)
├── price          1,5%
└── render         0,1%   ← "nghi phạm" của team
```

Có ba cách để có bảng này, từ rẻ đến đắt:

1. **Log thời gian từng giai đoạn** (như lab): `System.nanoTime()` quanh từng bước, gom vào histogram. Rẻ, chính xác cho những gì bạn *nghĩ ra* để đo — nhưng mù với những gì bạn không đặt timer.
2. **Distributed tracing** (span cho mỗi DB call, HTTP call): như trên nhưng tự động hơn và xuyên service.
3. **Profiler** ([PERF-06](../06-profiling-flame-graph/README.md)): không cần đoán trước, thấy cả những thứ bạn không ngờ (regex, lock, log). CPU profile cho thời gian *trên CPU*; wall-clock profile cho cả thời gian *chờ*.

Quy tắc: **tỉ trọng cần tính theo tổng thời gian, nhưng quyết định cần nhìn cả phân phối.** Một giai đoạn chiếm 70% *tổng* có thể là "mọi request tốn 2ms" hoặc "5% request tốn 40ms" — hai cách sửa khác hẳn nhau (tăng tốc code vs. bỏ cache miss).

### 3.7 Vòng lặp thí nghiệm và các phản-phương-pháp

Gregg liệt kê các **anti-method** — cách điều tra phổ biến nhưng sai ([brendangregg.com/methodology.html](https://www.brendangregg.com/methodology.html)):

| Anti-method | Mô tả | Vì sao sai |
| :--- | :--- | :--- |
| **Streetlight** | Dùng công cụ quen tay / xem chỗ dễ nhìn | Tìm chìa khóa dưới cột đèn vì ở đó sáng, không phải vì làm rơi ở đó |
| **Random change** | Đổi tham số ngẫu nhiên, xem có tốt hơn không | Tốn thời gian, dễ để lại cấu hình "ma" không ai hiểu |
| **Blame-someone-else** | "Chắc tại DB / mạng" | Đẩy việc mà không có bằng chứng |

Vòng lặp đúng là phương pháp khoa học: **giả thuyết → dự đoán có số → thí nghiệm đổi một biến → so với baseline → kết luận**. Ví dụ: *"Nếu nguyên nhân là cache TTL quá ngắn thì tăng TTL lên 10 phút sẽ giảm tỉ trọng `loadCustomer` từ 70% xuống < 5% và p99 từ 40ms xuống < 1ms."* Nếu kết quả không khớp dự đoán, giả thuyết sai — đó cũng là thông tin.

---

## 4. Code minh họa

### 4.1 Sai: đo một lần, báo avg, không warmup

```java
// ❌ Một lần đo, có cả class loading + interpreter, một con số trung bình
long start = System.currentTimeMillis();       // độ phân giải ~1-15ms trên Windows
for (int i = 0; i < 100; i++) endpoint.handle(...);
System.out.println("avg = " + (System.currentTimeMillis() - start) / 100.0 + "ms");
```

Vấn đề: `currentTimeMillis` là wall clock (có thể nhảy khi NTP chỉnh) và độ phân giải thô; 100 lần chưa qua JIT; một con số avg không cho biết phân phối.

### 4.2 Đúng: warmup, nanoTime, histogram, phân rã theo giai đoạn

```java
// ✅ Rút gọn từ lab/src/main/java/lab/performance/measure/OrderQuoteEndpoint.java
public String handle(String customerId, String sku, StageTimer t) {
    long s = System.nanoTime();                 // monotonic, dùng để đo khoảng
    validate(customerId, sku);
    long a = System.nanoTime();
    Customer c = loadCustomer(customerId);
    long b = System.nanoTime();
    long price = price(c, sku);
    long d = System.nanoTime();
    String json = render(c, sku, price);
    long e = System.nanoTime();
    t.record("validate", a - s);                // tổng theo giai đoạn → tỉ trọng
    t.record("loadCustomer", b - a);
    t.record("price", d - b);
    t.record("render", e - d);
    t.recordTotal(e - s);                       // HdrHistogram → p50/p99/max
    return json;
}
```

Và runner luôn chạy một vòng warmup không ghi số trước khi đo. Lưu ý: cách đo này hợp lệ cho thao tác **cỡ micro- tới milli-giây trở lên**; để so hai đoạn code cỡ nano-giây phải dùng JMH ([PERF-04](../04-jmh-microbenchmark/README.md)).

### 4.3 Legacy corner (Java 7 / JBoss)

- Java 7 có `System.nanoTime()` — dùng nó, không dùng `currentTimeMillis()` để đo khoảng thời gian.
- Không có Micrometer? Một `Filter` servlet ghi `nanoTime` đầu/cuối + URI vào log access là đủ để có RED cơ bản. JBoss AS 7 có access log của Undertow/JBossWeb: bật pattern `%D` (thời gian xử lý ms) hoặc `%T`.
- HdrHistogram 2.1.x chạy được trên Java 7 — có thể nhúng vào app legacy để có percentile thật thay vì avg.
- Phân rã giai đoạn trong app JDBC thuần: bọc `DataSource`/`Connection` bằng proxy đo thời gian `executeQuery` (giống ý tưởng P6Spy) để biết bao nhiêu % thời gian request nằm trong DB.
- USE cho JBoss: thread pool HTTP và datasource pool xem qua JMX (`jboss-cli.sh` → `/subsystem=datasources/data-source=X/statistics=pool:read-resource(include-runtime=true)` cho `ActiveCount`, `AvailableCount`, `MaxWaitCount`).

---

## 5. Quan sát & đo đạc — checklist điều tra "API chậm"

| Bước | Câu hỏi | Công cụ / chỉ số |
| :--- | :--- | :--- |
| 1 | Chậm thế nào, từ khi nào, ai bị? | 5 câu hỏi §3.1; dashboard RED theo endpoint (p50/p99, req/s, lỗi) |
| 2 | Có thay đổi gì? | lịch deploy, thay đổi cấu hình, tăng dữ liệu, traffic |
| 3 | Đuôi hay toàn bộ? | so p50 với p99: p50 tăng → mọi request chậm (CPU, plan DB); chỉ p99 tăng → sự kiện thỉnh thoảng |
| 4 | Thời gian nằm ở giai đoạn nào? | span/timer theo giai đoạn; % thời gian trong DB/HTTP downstream |
| 5 | Tài nguyên nào bão hòa? | USE: CPU (`top`, `pidstat`), pool (`pending`), executor queue, thread `BLOCKED`, GC log |
| 6 | Trên CPU hay đang chờ? | CPU time vs wall time của request; profiler CPU vs wall ([PERF-06](../06-profiling-flame-graph/README.md)) |
| 7 | Giả thuyết + dự đoán số | ghi ra trước khi sửa |
| 8 | Đổi một biến, so baseline | cùng tải, cùng dữ liệu, ≥ 3 lần chạy |

Output mẫu của lab (đọc chi tiết ở [lab/README.md](./lab/README.md)):

```text
== baseline
   n=10000  avg=2.84ms  p50=0.04ms  p90=0.07ms  p99=47.39ms  p99.9=48.19ms  max=52.26ms
   thời gian theo giai đoạn: validate 0.0%  loadCustomer 98.5%  price 1.5%  render 0.1%
   gọi customer-service: 600 lần (6.0% request)
```

Cách đọc: nhìn **tỉ trọng** trước để chọn chỗ sửa, rồi nhìn **p50 vs p99** để biết sửa kiểu gì (code nhanh hơn hay loại sự kiện hiếm).

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Timer thủ công theo giai đoạn | rẻ, chính xác, chạy được trên prod | chỉ thấy cái bạn đã nghĩ tới; làm bẩn code | đã có giả thuyết, muốn số liên tục |
| Tracing (OpenTelemetry) | tự động cho I/O, xuyên service | overhead, cần hạ tầng, sampling che đuôi | hệ thống nhiều service |
| Profiler | không cần đoán trước | chỉ chụp một khoảng thời gian; cần quyền | chưa biết thời gian đi đâu, nhất là CPU |
| Đo trên môi trường test | tái hiện được, an toàn | dữ liệu/tải khác prod | thí nghiệm A/B một biến |
| Đo trên prod | số thật | nhiễu, rủi ro | xác nhận baseline và kết quả cuối |

**Khi nào KHÔNG cần quy trình đầy đủ:** lỗi hiển nhiên đã có bằng chứng (N+1 query 500 lần trong log — [INC-01](../../../03-production-troubleshooting/incident-labs/01-n-plus-1-latency-spike/)), hay code chạy một lần mỗi đêm và không ai chờ. Nhưng **vẫn đo trước-sau** để xác nhận.

---

## 7. Cạm bẫy production

1. **Báo cáo bằng avg** — dashboard xanh trong khi 2% khách chờ 5 giây → avg giấu đuôi lưỡng đỉnh → luôn đặt p99 (và max) cạnh p50.
2. **Tối ưu nghi phạm, không tối ưu số đo** — 3 ngày làm render nhanh 8 lần, latency không đổi → không phân rã trước → làm bảng time budget, áp Amdahl trước khi code.
3. **So sánh với baseline không cùng điều kiện** — "sau fix nhanh hơn 40%" nhưng lần đo sau chạy lúc 2 giờ sáng ít tải, cache nóng → ghi điều kiện tải/dữ liệu/warmup; so trong cùng phiên.
4. **Đổi nhiều biến cùng lúc** — tăng pool, đổi GC, thêm index trong một lần deploy; khá hơn nhưng không biết nhờ gì, và một trong ba có thể đang làm tệ hơn → một biến mỗi lần.
5. **Đo bằng chính cái bị ảnh hưởng** — đo latency trong code ứng dụng thì không thấy thời gian request **chờ trong accept queue** trước khi tới code; đo ở client/LB để thấy latency người dùng cảm nhận ([PERF-02](../02-latency-percentiles/README.md) — coordinated omission).
6. **Utilization trung bình 1 phút** — CPU 50% trung bình nhưng thực tế là 100% trong 30 giây và 0% trong 30 giây; saturation bị che bởi cửa sổ lấy mẫu dài.

---

## 8. Liên hệ thực tế công việc

- **Tuần này:** chọn endpoint bị phàn nàn nhiều nhất của hệ thống legacy. Viết ra 5 câu trả lời §3.1 và một mục tiêu có đủ 4 thành phần §3.2.
- Thêm một servlet `Filter` ghi `uri`, `status`, `durationMicros` vào log; sau 1 ngày tính p50/p99 theo endpoint (bằng `sort` + đếm dòng trong Git Bash, không cần Python).
- Bọc `DataSource` để đếm số query và tổng thời gian DB theo request — tỉ lệ `thời gian DB / thời gian request` là câu trả lời đầu tiên cho câu "chậm ở app hay ở DB?".
- Khi review PR "tối ưu hiệu năng" của đồng nghiệp: hỏi **baseline đâu, tỉ trọng của phần được tối ưu là bao nhiêu, đo sau ra sao.**

---

## 9. Self-check — Explain-back

1. Ticket "API chậm" tới tay bạn. Kể theo thứ tự 5 việc bạn làm trong 30 phút đầu, trước khi đọc dòng code nào.
2. Vì sao avg của latency lưỡng đỉnh mô tả một request "không tồn tại"? Cho ví dụ số.
3. RED khác USE thế nào? Cho 3 "tài nguyên phần mềm" trong app Java và chỉ số Saturation của từng cái.
4. Một giai đoạn chiếm 1% thời gian. Tăng tốc nó 100 lần thì request nhanh hơn tối đa bao nhiêu? Tính bằng Amdahl.
5. Baseline cần thỏa những điều kiện gì để so sánh trước/sau có nghĩa?

---

## 10. Cheatsheet 1 trang

- **Mục tiêu = SLI + ngưỡng + điều kiện tải + ràng buộc.** `p99 < 300ms @ 200 req/s, lỗi < 0,1%`.
- **5 câu hỏi:** vì sao nghĩ chậm · từng nhanh không · thay đổi gì · đo bằng latency/throughput nào · ảnh hưởng ai.
- **Baseline:** cùng tải, cùng dữ liệu, warmup, ≥ 3 lần, ghi môi trường.
- **RED** cho request (rate, errors, duration-phân-phối). **USE** cho tài nguyên (utilization, saturation, errors) — gồm pool, queue, lock.
- **Saturation** = có việc phải chờ = nơi latency sinh ra.
- **Phân rã → tỉ trọng → Amdahl** trước khi code: `1 / ((1−p) + p/s)`.
- **Không dùng avg một mình.** p50 + p99 + max + n.
- p50 tăng → mọi request chậm; chỉ p99 tăng → sự kiện hiếm (miss, GC, lock, retry).
- Một biến mỗi lần. Dự đoán có số trước khi chạy.
- Anti-method: streetlight, random change, blame-someone-else.

---

## 11. Tài liệu tham khảo

- Brendan Gregg — *Systems Performance*, 2nd ed., ch.2 "Methodologies" — problem statement, scientific method, USE, anti-methods.
- [The USE Method — brendangregg.com](https://www.brendangregg.com/usemethod.html) — định nghĩa U/S/E, checklist tài nguyên.
- [Performance Analysis Methodology — brendangregg.com](https://www.brendangregg.com/methodology.html) — danh sách methodology và anti-method.
- [The RED Method — Tom Wilkie, Grafana Labs](https://grafana.com/blog/2018/08/02/the-red-method-how-to-instrument-your-services/) — RED cho service.
- [Google SRE Book — ch.4 Service Level Objectives](https://sre.google/sre-book/service-level-objectives/) — SLI/SLO, vì sao dùng percentile.
- [Gil Tene — How NOT to Measure Latency](https://www.youtube.com/watch?v=lJ8ydIuPFeU) — avg và percentile (sâu hơn ở PERF-02).
- [HdrHistogram](http://hdrhistogram.org/) — histogram dùng trong lab.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
