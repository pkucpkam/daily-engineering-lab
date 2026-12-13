---
id: PERF-06
title: "Profiling: async-profiler & flame graph"
domain: 01-software-engineering/performance
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [PERF-05]
related_lessons: [PERF-01, PERF-04, PERF-05, JVM-09, CONC-10, LNX-05]
related_existing: []
last_updated: 2026-12-13
---

# PERF-06 · Profiling: async-profiler & flame graph

> **TL;DR** — Profiler trả lời "thời gian đi đâu" mà không cần đoán trước. Ba câu hỏi khác nhau cần ba loại profile: **CPU** (thread *đang chạy* code nào), **wall-clock** (thread *đang ở đâu*, kể cả chờ lock/I/O/sleep), **allocation** (ai cấp phát bộ nhớ). Profiler cũ lấy stack qua API JVMTI `GetAllStackTraces` chỉ chụp được ở **safepoint** → mẫu dồn về các điểm safepoint (cuối vòng lặp, lời gọi method) thay vì chỗ thật sự nóng — **safepoint bias**. **async-profiler** (dùng `AsyncGetCallTrace` + perf events/signal) và **JFR** lấy mẫu không cần safepoint. **Flame graph**: trục x là *tỉ lệ mẫu* (không phải thời gian), trục y là độ sâu stack; đọc khung **rộng**, nhất là khung rộng ở **đỉnh** (self time). Lab (8 thread, đơn hàng có regex, Jackson và audit log trong `synchronized`): CPU profile chỉ ra Jackson **82%** (dựng `ObjectMapper` 15% + serialize 67%), regex 3%, audit **3%**; wall-clock profile cùng lúc chỉ ra audit **92%**. Sửa đúng những gì CPU profile chỉ: 531 → **521 đơn/s (không đổi)**. Sửa thứ wall-clock chỉ (bỏ I/O khỏi lock): **4.235 đơn/s (8×)**.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Performance Optimization |
| **Tiên quyết** | [PERF-05](../05-load-testing/README.md) |

**Phạm vi bắt buộc**
- CPU vs wall-clock vs allocation profiling
- safepoint bias
- đọc flame graph
- profiling trên prod an toàn

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao profiler cũ (safepoint-biased) chỉ sai chỗ nóng? → §3.2
- Wall-clock profile giúp tìm gì mà CPU profile không thấy? → §3.3, lab bước 2

**Ý tưởng lab / demo**
- Tìm hot spot trong app có regex và JSON serialization chậm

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

Service tạo đơn hàng xử lý được 900 đơn/giây trên 8 core, CPU chỉ 35%. Load test ([PERF-05](../05-load-testing/README.md)) cho thấy knee ở 900 — nhưng CPU còn dư gần 2/3. Team mở profiler CPU (VisualVM sampler), thấy top method là `Pattern.compile` và `ObjectMapper.<init>`. Một tuần tối ưu regex và Jackson: CPU giảm còn 20%, **throughput vẫn 900**.

Lý do: CPU profile chỉ cho biết thread làm gì *khi đang chạy trên CPU*. Nút cổ chai lại là một `synchronized` bao quanh việc ghi audit log — thread **chờ** lock, không tiêu CPU, nên vô hình trên CPU profile. Một **wall-clock profile** sẽ cho thấy ngay: 80% thời gian của thread worker nằm ở `audit()` → `BLOCKED`.

Bài này giúp bạn chọn đúng loại profile cho câu hỏi, hiểu vì sao một số profiler chỉ sai chỗ, đọc flame graph, và profile an toàn trên production.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: chụp ảnh văn phòng ngẫu nhiên 100 lần/giây.** Mỗi bức ảnh ghi lại mỗi nhân viên (thread) đang làm gì. Sau 10 giây có 1.000 bức. Nếu 400 bức chụp thấy anh A đang "viết báo cáo → định dạng bảng", thì "định dạng bảng" chiếm ~40% thời gian của anh A. Đó là **sampling profiler**: không đo từng việc, mà thống kê từ ảnh chụp.

- **CPU profile** = chỉ giữ ảnh những lúc nhân viên *đang làm việc tại bàn*. Người đang xếp hàng chờ máy photocopy không xuất hiện.
- **Wall-clock profile** = giữ mọi ảnh, kể cả lúc chờ máy photocopy, chờ họp, ngủ gật.
- **Allocation profile** = chụp mỗi lần ai đó lấy giấy mới, ghi lại họ đang làm việc gì.
- **Safepoint bias** = nhiếp ảnh gia chỉ được chụp khi nhân viên **đứng dậy** (giữa hai việc). Người cặm cụi viết liền 2 tiếng không đứng dậy sẽ được ghi nhận ở lần đứng dậy tiếp theo — gán nhầm thời gian cho việc *sau đó*.

```mermaid
flowchart TD
    Q{"Câu hỏi của bạn?"} -->|"CPU cao, cái gì đốt CPU?"| CPU["CPU profile<br/>async-profiler -e cpu / JFR ExecutionSample"]
    Q -->|"Latency cao mà CPU thấp?<br/>Throughput kẹt?"| WALL["Wall-clock profile<br/>async-profiler -e wall / thread dump định kỳ"]
    Q -->|"GC nhiều, allocation rate cao?"| ALLOC["Allocation profile<br/>async-profiler -e alloc / JFR ObjectAllocationSample"]
    Q -->|"Thread chờ lock?"| LOCK["Lock profile<br/>async-profiler -e lock / JFR JavaMonitorEnter"]
    CPU --> FG["Flame graph"]
    WALL --> FG
    ALLOC --> FG
    LOCK --> FG
```

**Chỗ ẩn dụ không còn đúng:** "chụp ảnh" không miễn phí — mỗi mẫu tốn thời gian của chính thread bị chụp (dừng, duyệt stack). Ở tần số mặc định (~100 Hz/thread với async-profiler, 20ms/10ms với JFR) chi phí ~1–3%; tăng tần số quá cao thì profiler làm méo chính thứ nó đo.

---

## 3. Cơ chế bên trong

### 3.1 Sampling vs instrumentation

| | Sampling | Instrumentation (tracing) |
| :--- | :--- | :--- |
| Cách làm | ngắt định kỳ, chụp stack | chèn code vào đầu/cuối mỗi method |
| Overhead | thấp, cố định theo tần số (~1–3%) | cao, tỉ lệ với số lời gọi — method nhỏ bị phóng đại |
| Cho ra | tỉ lệ thời gian (thống kê) | số lần gọi chính xác, thời gian mỗi lần |
| Méo | sai số thống kê; bias (§3.2) | thay đổi inlining/JIT → đo một chương trình khác |
| Dùng | production, tìm hot spot | dev, đếm số lời gọi (N+1) |

Profiler production gần như luôn là sampling.

### 3.2 Safepoint bias — vì sao profiler cũ chỉ sai chỗ

**Safepoint** là trạng thái mà mọi thread Java đều dừng ở một điểm "biết rõ" (stack, register, object map đều nhất quán) để JVM làm việc toàn cục: GC stop-the-world, deoptimization, lấy thread dump, thu hồi biased lock (JDK cũ). JIT không đặt điểm kiểm tra safepoint (safepoint poll) ở mọi lệnh — chỉ ở **cuối vòng lặp** (back-edge, trừ *counted loop* có số lần lặp kiểu `int` mà C2 có thể bỏ poll) và **khi return từ method**/tại một số lời gọi.

Profiler cổ điển (VisualVM sampler, JProfiler/YourKit chế độ sampling cũ, `jstack` định kỳ, `Thread.getAllStackTraces()`) dùng JVMTI `GetAllStackTraces`/`GetStackTrace` — API này **yêu cầu safepoint**. Hệ quả từng bước:

1. Profiler muốn chụp lúc t. JVM yêu cầu mọi thread về safepoint.
2. Thread đang chạy một đoạn code dài không có poll (ví dụ một counted loop nóng đã được C2 tối ưu, hoặc chuỗi method đã inline) **tiếp tục chạy** cho tới poll kế tiếp.
3. Stack được chụp **tại poll** — tức là ở cuối vòng lặp hoặc ở method *sau* đoạn nóng, không phải ở đoạn nóng.
4. Kết quả: thời gian bị gán cho các điểm có poll. Đoạn code thật sự nóng có thể **không bao giờ xuất hiện** trên đỉnh stack; method "vô tội" ngay sau nó bị chỉ là hot spot.

Thêm hai hệ quả: (a) chính việc đưa mọi thread về safepoint mỗi lần chụp gây **pause** cho ứng dụng (time-to-safepoint), overhead tăng theo số thread; (b) thread trong code native/JNI được coi là "ở safepoint" → hiện ra như đang ở frame Java gần nhất.

Nitsan Wakart và Evaluating the Accuracy of Java Profilers (Mytkowicz et al., PLDI 2010) cho thấy các profiler phổ biến khi đó **không đồng ý với nhau** về hot method trên cùng chương trình — một phần lớn do safepoint bias.

**Cách profiler hiện đại tránh bias:**
- **async-profiler**: dùng tín hiệu (`perf_events` timer hoặc `SIGPROF`/`itimer`) để ngắt thread **tại bất kỳ lệnh nào**, rồi gọi `AsyncGetCallTrace` (API nội bộ HotSpot, không cần safepoint) để duyệt stack Java, kết hợp stack native/kernel từ perf. Có cả khung JIT/GC/native.
- **JFR** (Java Flight Recorder, có sẵn trong JDK 11+): sampler riêng tạm dừng thread và duyệt stack **không** chờ safepoint (event `jdk.ExecutionSample`, mặc định 20ms với `settings=default`, 10ms với `profile`); chỉ có frame Java (thread đang trong native được ghi bằng `jdk.NativeMethodSample`).

Bias vẫn còn ở mức nhỏ hơn (debug info của JIT không đầy đủ ở mọi lệnh → frame được gán về điểm gần nhất có debug info), nhưng không còn dồn về safepoint.

### 3.3 CPU vs wall-clock vs allocation

| Loại | Lấy mẫu thread nào | Thấy | Không thấy |
| :--- | :--- | :--- | :--- |
| **CPU** (`-e cpu`, `-e itimer`, JFR ExecutionSample) | chỉ thread **đang chạy trên CPU** | code đốt CPU: regex, serialize, thuật toán, GC thread | chờ lock, I/O, sleep, chờ pool, chờ DB |
| **Wall-clock** (`-e wall`) | **mọi** thread theo khoảng thời gian, bất kể trạng thái | *thread đang ở đâu*: `BLOCKED` trên monitor, `park` chờ pool, socket read chờ DB/HTTP | phân biệt "đang chạy" với "đang chờ" chỉ qua frame trên cùng |
| **Allocation** (`-e alloc`, JFR ObjectAllocationSample) | tại sự kiện cấp phát (TLAB mới / ngoài TLAB), có trọng số byte | ai tạo áp lực GC | thời gian CPU |
| **Lock** (`-e lock`, JFR JavaMonitorEnter/ThreadPark) | tại sự kiện chờ lock, trọng số thời gian chờ | lock nào gây tranh chấp, ai chờ | — |

**Trả lời câu hỏi brief — wall-clock thấy gì mà CPU không thấy:** mọi thời gian **không ở trên CPU**: chờ `synchronized`/`ReentrantLock`, chờ connection pool (`HikariPool.getConnection` → `park`), chờ socket (DB, HTTP downstream), `Thread.sleep`, chờ `Future.get()`. Với request-oriented service, latency = CPU + chờ; nếu phần chờ chiếm đa số, CPU profile chỉ giải thích phần nhỏ. Quy tắc: **latency cao mà CPU thấp → wall-clock**. Lọc wall-clock theo thread worker (`-t` tách theo thread, hoặc `--filter`) — nếu không, hàng trăm thread idle (đang `park` chờ việc) lấn át biểu đồ.

Allocation profile quan trọng với Java vì allocation rate cao → GC dày → pause rơi vào request ([JVM-06](../../java-jvm/06-gc-fundamentals-g1/README.md)). Hot spot CPU và hot spot allocation thường trùng nhau (`new ObjectMapper()` vừa đốt CPU vừa cấp phát nhiều), nhưng không phải luôn luôn.

### 3.4 Đọc flame graph

Flame graph (Brendan Gregg, 2011) gộp hàng nghìn stack mẫu thành một hình:

- **Mỗi hình chữ nhật** là một frame (method). **Trục y** là độ sâu stack: gốc (`Thread.run`, `main`) ở **dưới**, lá ở **trên** (icicle graph thì ngược lại).
- **Độ rộng** = **tỉ lệ số mẫu** có chứa frame đó (inclusive / "total"). Rộng 40% = frame đó (hoặc thứ nó gọi) có mặt trong 40% mẫu.
- **Trục x không phải thời gian.** Các frame cùng cha được **sắp xếp theo alphabet** để gộp stack giống nhau; vị trí trái/phải không có nghĩa. (Biểu đồ theo thời gian là *flame chart* — khác.)
- **Self time** = phần rộng của frame **không có con nào đè lên** — thời gian ở *chính* method đó. Khung rộng ở **đỉnh** = hot spot thật (thứ đang đốt CPU).
- Màu thường chỉ phân loại (Java xanh lá, native vàng/đỏ, kernel cam, JIT/inlined xanh dương nhạt trong async-profiler) — **không** biểu thị độ nóng.

Quy trình đọc:
1. Nhìn **"plateau"** — khung rộng, phẳng ở đỉnh: đó là self time lớn.
2. Đi **xuống** từ plateau để biết *ai gọi* nó (code của bạn ở tầng nào).
3. Tìm **khung rộng trong code của bạn** có nhiều con nhỏ: tổng chi phí lớn nhưng chia nhỏ — tối ưu ở tầng đó (ví dụ không gọi cả nhánh đó nữa).
4. Dùng **search** (Ctrl+F trong HTML của async-profiler) để tô sáng frame và đọc % tổng.
5. So sánh trước/sau bằng **differential flame graph** hoặc so % của cùng frame.

Định dạng trung gian phổ biến là **collapsed stacks**: mỗi dòng `frame1;frame2;...;frameN count`. Lab ghi ra định dạng này; `flamegraph.pl`, speedscope, và async-profiler (`--collapsed`) đều đọc/ghi được.

### 3.5 Profiling trên production an toàn

| Công cụ | Overhead điển hình | Ghi chú an toàn |
| :--- | :--- | :--- |
| **JFR** `settings=default` | < 1% | Oracle/OpenJDK thiết kế để bật liên tục trên production; `profile` ~2% |
| **async-profiler** `-e cpu`, 100 Hz | ~1–3% | attach động vào JVM đang chạy (`asprof`), không cần restart; Linux/macOS |
| **async-profiler** `-e wall` | phụ thuộc số thread | mặc định lấy mẫu số thread giới hạn mỗi tick; lọc theo thread |
| **async-profiler** `-e alloc` | thấp (lấy mẫu theo TLAB) | |
| Instrumenting profiler (JProfiler/YourKit full tracing) | 2–10× chậm hơn | **không** dùng trên production |
| `jstack` định kỳ | mỗi lần = safepoint pause toàn JVM | thỉnh thoảng thì được; mỗi 100ms thì không |

Quy tắc:
- **Giới hạn thời gian** (`-d 30`, `JFR.start duration=60s`) và **giới hạn dung lượng** (`maxsize`, `maxage`).
- Ưu tiên **một instance** (canary) thay vì toàn bộ fleet; báo cho on-call.
- Kiểm tra quyền: async-profiler cần `perf_event_paranoid ≤ 1` (hoặc fallback `itimer`/`ctimer`), trong container cần `SYS_ADMIN`/seccomp cho perf — nếu không có, dùng `-e itimer` hoặc JFR.
- **Dữ liệu nhạy cảm:** JFR ghi system properties, environment variables, tham số dòng lệnh (có thể chứa mật khẩu), và nội dung một số event. Coi file `.jfr` như log nhạy cảm; lọc trước khi chia sẻ (`jfr scrub`, JDK 19+).
- Bật JFR liên tục với buffer vòng (`-XX:StartFlightRecording=disk=true,maxage=1h,settings=default`) để có dữ liệu **ngay lúc sự cố**, dump bằng `jcmd <pid> JFR.dump`.

---

## 4. Code minh họa

### 4.1 Ba vấn đề trong lab

```java
// ❌ 1. Regex compile lại mỗi lần: String.matches = Pattern.compile(regex).matcher(s).matches()
boolean ok = email.matches("^[\\w.+-]+@([\\w-]+\\.)+[a-zA-Z]{2,}$");

// ❌ 2. Dựng ObjectMapper mỗi request: khởi tạo factory, introspection, cache serializer — rồi vứt đi
String json = new ObjectMapper().writeValueAsString(order);

// ❌ 3. I/O trong vùng khóa toàn cục: mọi thread xếp hàng qua một lock
synchronized (AUDIT_LOCK) { writeAuditLine(...); }        // ~0,3ms I/O
```

```java
// ✅ Sửa
private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@([\\w-]+\\.)+[a-zA-Z]{2,}$");
private static final ObjectMapper MAPPER = new ObjectMapper();   // thread-safe sau khi cấu hình xong
boolean ok = EMAIL.matcher(email).matches();
String json = MAPPER.writeValueAsString(order);
auditQueue.offer(line);                    // ghi bất đồng bộ / không giữ lock khi làm I/O
```

Vấn đề 1 và 2 hiện trên **CPU và allocation profile**. Vấn đề 3 **chỉ** hiện trên **wall-clock / lock profile**. Lab đo tác động lên throughput của từng cách sửa.

### 4.2 Lệnh profile

```bash
# JFR — có sẵn trong JDK, chạy được trên Windows
java -XX:StartFlightRecording=duration=60s,settings=profile,filename=rec.jfr -jar app.jar
jcmd <pid> JFR.start duration=60s settings=profile filename=rec.jfr    # attach vào JVM đang chạy
jfr view hot-methods rec.jfr              # JDK 21: top method theo CPU sample
jfr view allocation-by-site rec.jfr
jfr view contention-by-site rec.jfr       # monitor contention (ngưỡng mặc định 10–20ms!)

# async-profiler — Linux/macOS
asprof -d 30 -e cpu   -f cpu.html   <pid>
asprof -d 30 -e wall  -t -f wall.html <pid>     # -t: tách theo thread
asprof -d 30 -e alloc -f alloc.html <pid>
asprof -d 30 -e lock  -f lock.html  <pid>
```

### 4.3 Legacy corner (Java 7 / JBoss)

- **JFR trên Java 7:** chỉ có trong Oracle JDK 7u40+ dưới dạng tính năng thương mại (`-XX:+UnlockCommercialFeatures -XX:+FlightRecorder`) — cần license Oracle cho production. OpenJDK/JFR miễn phí từ JDK 11 (JEP 328).
- **async-profiler** hỗ trợ JDK 6+ trên Linux — nếu JBoss chạy trên Linux, đây là lựa chọn tốt nhất; trên Windows thì không.
- **Không có gì cả (Windows + Java 7):** "poor man's profiler" — `jstack <pid>` mỗi 1–2 giây trong 1 phút, gộp các frame trên cùng của thread worker (như `PoorMansSampler` trong lab). Có safepoint bias và mỗi lần là một pause, nhưng là **wall-clock** profile hợp lệ để tìm lock/chờ DB — thường đủ cho app JBoss, nơi thời gian chủ yếu là chờ.
- **VisualVM** (chạy được với Java 7) — Sampler tab là safepoint-biased; tin nó cho "thread đang chờ ở đâu", nghi ngờ nó cho "hàm nào đốt CPU".

---

## 5. Quan sát & đo đạc

Output lab (chi tiết [lab/README.md](./lab/README.md)):

```text
== SLOW: 531 đơn/s (8 thread)
   khung (inclusive)              CPU profile   wall-clock profile
   regex (Pattern.compile)              3.0%         0.1%
   Jackson: new ObjectMapper()         15.2%         0.4%
   Jackson: serialize                  66.7%         6.9%
   audit (lock + I/O)                   3.0%        92.2%
   collapsed stacks: target/profile-slow-{cpu,wall}.collapsed
== chỉ sửa CPU (regex + ObjectMapper): 521 đơn/s (8 thread)
== chỉ sửa lock audit: 4,235 đơn/s (8 thread)
== FIXED (cả ba): 4,175 đơn/s (8 thread)
```

Cách đọc: cột CPU chỉ ra Jackson (82%); cột wall-clock chỉ ra `audit` chiếm 92% thời gian của thread worker — 7 trong 8 thread lúc nào cũng đang chờ lock. Throughput chỉ thay đổi khi sửa thứ mà **wall-clock** chỉ ra. Sửa CPU vẫn có giá trị (giảm CPU cho cùng tải — sau khi bỏ lock, CPU mới thành giới hạn), nhưng nó không phải nút cổ chai *lúc này*. FIXED thấp hơn "chỉ sửa lock" 1% là nhiễu: khi lock không còn, mỗi đơn chủ yếu là `parkNanos(300µs)` (trên Windows thực tế dài hơn do timer), CPU không còn là giới hạn.

| Câu hỏi | Lệnh |
| :--- | :--- |
| Thread đang ở trạng thái nào? | `jcmd <pid> Thread.print` / `jstack` ([CONC-10](../../concurrency/10-thread-dump-analysis/README.md)) |
| CPU per thread | `top -H -p <pid>` → đổi TID sang hex, tìm `nid=0x..` trong thread dump ([LNX-05](../../../02-devops-and-cloud/linux-networking/05-linux-perf-tools/README.md)) |
| Hot method | `jfr view hot-methods`, flame graph CPU |
| Lock | `jfr view contention-by-site` (hạ threshold), `asprof -e lock` |
| Allocation | `jfr view allocation-by-site`, `asprof -e alloc` |
| GC | GC log, `jfr view gc-pauses` ([JVM-08](../../java-jvm/08-gc-log-analysis/README.md)) |

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| async-profiler | không safepoint bias, có native/kernel, flame graph sẵn | Linux/macOS, cần quyền perf | hot spot CPU, alloc, lock, wall trên Linux |
| JFR | có sẵn, mọi OS, overhead rất thấp, nhiều loại event (GC, I/O, lock) | chỉ frame Java; sample interval ≥ 10ms; cần JMC để xem đồ họa | production liên tục, Windows, điều tra sau sự cố |
| Thread dump định kỳ | không cần công cụ | safepoint bias, pause, thô | Java 7/không có quyền gì khác; tìm chờ/lock |
| Instrumenting profiler | số lời gọi chính xác | overhead lớn, méo JIT | dev: đếm N+1, call graph |
| Tracing (OpenTelemetry) | thời gian theo request, xuyên service | không thấy bên trong method | phân rã latency theo span ([PERF-01](../01-measure-first/README.md)) |

**Không** dùng profiler để so hai cách cài đặt một hàm (dùng JMH — [PERF-04](../04-jmh-microbenchmark/README.md)); profiler chỉ ra *chỗ*, JMH đo *phương án*.

---

## 7. Cạm bẫy production

1. **CPU profile cho bài toán chờ** — tối ưu regex/JSON một tuần, throughput không đổi vì nút cổ chai là lock → latency cao mà CPU thấp thì wall-clock/lock profile trước.
2. **Tin profiler safepoint-biased** — VisualVM chỉ hot spot ở method "vô tội" ngay sau vòng lặp nóng → dùng async-profiler/JFR; nghi ngờ khi hot spot là method tầm thường.
3. **Wall-clock không lọc thread** — 200 thread idle `park` trong pool chiếm 95% biểu đồ → lọc theo tên thread worker / `-t`.
4. **Ngưỡng event JFR che lock ngắn** — `JavaMonitorEnter` chỉ ghi khi chờ > 20ms (`default`) / 10ms (`profile`); nhiều lần chờ 2ms không hiện → `jfr configure ... threshold=1 ms` (lab làm vậy).
5. **Profile lúc không có tải** — profile app idle ra GC thread và timer → profile **trong** load test ([PERF-05](../05-load-testing/README.md)) hoặc lúc production đang bị.
6. **Chia sẻ file JFR chứa secret** — env vars, system properties có mật khẩu DB → `jfr scrub` hoặc chỉ chia sẻ flame graph.

---

## 8. Liên hệ thực tế công việc

- Trên app JBoss (Windows, Java 7): viết script lấy `jstack` 30 lần cách nhau 2 giây lúc giờ cao điểm, gộp frame trên cùng của thread HTTP worker — bạn vừa làm wall-clock profile thô. Thread đang chờ ở đâu nhiều nhất: DB? lock? HTTP?
- Với service JDK 17/21: bật JFR liên tục (`maxage=1h`) để lần sự cố tới có sẵn dữ liệu; tập lệnh `jcmd <pid> JFR.dump` vào runbook.
- Kết hợp quy trình: RED cho thấy endpoint chậm → phân rã ([PERF-01](../01-measure-first/README.md)) → profile (CPU hay wall tùy CPU cao/thấp) **trong lúc** load test → JMH cho phương án sửa → load test xác nhận.

---

## 9. Self-check — Explain-back

1. Safepoint là gì, và vì sao profiler dùng `GetAllStackTraces` lại gán thời gian sai chỗ? async-profiler tránh điều đó bằng cơ chế nào?
2. Service latency cao, CPU 30%. Bạn chọn loại profile nào trước? Bạn kỳ vọng thấy những frame nào trên cùng stack?
3. Trên flame graph, trục x biểu diễn gì? "Self time" đọc ở đâu? Vì sao vị trí trái/phải không có nghĩa?
4. Kể 3 điều phải làm để profiling trên production an toàn.
5. Vì sao `jfr view contention-by-site` có thể trống dù 8 thread đang tranh một lock? Sửa thế nào?

---

## 10. Cheatsheet 1 trang

- **CPU** = thread đang chạy (thuật toán, serialize, regex). **Wall** = thread ở đâu kể cả chờ (lock, pool, I/O, sleep). **Alloc** = ai cấp phát. **Lock** = ai chờ lock nào.
- Latency cao + CPU thấp → **wall/lock**. CPU cao → **cpu**. GC nhiều → **alloc**.
- **Safepoint bias:** API cũ chỉ chụp stack ở safepoint poll (cuối vòng lặp, return) → thời gian bị gán cho điểm poll, không phải chỗ nóng. async-profiler (`AsyncGetCallTrace` + signal/perf) và JFR không cần safepoint.
- **Flame graph:** y = độ sâu (gốc dưới), x = % mẫu (không phải thời gian, sắp alphabet), khung rộng ở đỉnh = self time. Tìm plateau → đi xuống tìm code của mình.
- Collapsed stacks: `a;b;c 42`.
- JFR: `-XX:StartFlightRecording=...` / `jcmd JFR.start|dump`, `jfr view hot-methods|allocation-by-site|contention-by-site`, `jfr configure` để hạ threshold.
- async-profiler: `asprof -d 30 -e cpu|wall|alloc|lock [-t] -f out.html <pid>`.
- Production: giới hạn thời gian, một instance, overhead ~1–3%, coi `.jfr` là dữ liệu nhạy cảm.

---

## 11. Tài liệu tham khảo

- [async-profiler — README và docs](https://github.com/async-profiler/async-profiler) — chế độ cpu/wall/alloc/lock, `AsyncGetCallTrace`, yêu cầu perf_events.
- Brendan Gregg — [Flame Graphs](https://www.brendangregg.com/flamegraphs.html) và [CPU Flame Graphs](https://www.brendangregg.com/FlameGraphs/cpuflamegraphs.html); *Systems Performance*, 2nd ed., §6.5 (CPU profiling), §5.5 (Applications).
- Nitsan Wakart — [Why (Most) Sampling Java Profilers Are Fucking Terrible](http://psy-lob-saw.blogspot.com/2016/02/why-most-sampling-java-profilers-are.html) và [Safepoints: Meaning, Side Effects and Overheads](http://psy-lob-saw.blogspot.com/2015/12/safepoints.html).
- Todd Mytkowicz, Amer Diwan, Matthias Hauswirth, Peter Sweeney — *Evaluating the Accuracy of Java Profilers*, PLDI 2010.
- [JEP 328: Flight Recorder](https://openjdk.org/jeps/328) và [`jfr` tool docs (JDK 21)](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jfr.html) — `view`, `configure`, `scrub`.
- [Andrei Pangin — Java Profiling from the Ground Up (async-profiler talk)](https://www.youtube.com/watch?v=d0fgLv0Wnv4) — vì sao AsyncGetCallTrace, wall-clock mode.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
