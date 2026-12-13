---
id: PERF-04
title: "Micro-benchmark với JMH"
domain: 01-software-engineering/performance
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [PERF-03]
related_lessons: [PERF-01, PERF-06, JVM-05, JVM-06]
related_existing: []
last_updated: 2026-12-13
---

# PERF-04 · Micro-benchmark với JMH

> **TL;DR** — Đo một đoạn code cỡ nano/micro-giây bằng `System.nanoTime()` quanh vòng lặp gần như luôn sai, vì **JIT** biến đổi code bạn đo: chưa warmup thì đo interpreter (lab: lần đầu chậm hơn **~100 lần**), kết quả không ai dùng thì bị **xóa** (lab: **0,022 ns/op** — ít hơn 1 chu kỳ CPU, tức là không có gì chạy), input là hằng số thì bị **tính sẵn**. **JMH** giải quyết bằng: fork JVM riêng, warmup/measurement iteration, `@State` để input không thành hằng số, và `Blackhole` (hoặc `return`) để kết quả không bị xóa. JMH thật trên máy soạn: `mixWrong` = **0,41ns** = bằng `baseline` (bị xóa), `mixRight` = **2,28ns**. Còn `Math.log` thì **không** bị xóa trên JDK 21 — bạn không thể đoán JIT sẽ làm gì, phải đo đúng cách. Kết quả nối chuỗi 1.000 phần tử: `+=` trong vòng lặp **1.049µs**, `StringBuilder` **7,5µs** (140 lần), `String.join` 9,5µs, `Collectors.joining` 15,4µs — và ở 10 phần tử, khác biệt chỉ vài trăm ns, không đáng tối ưu.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Performance Optimization |
| **Tiên quyết** | [PERF-03](../03-littles-law-queueing/README.md) |

**Phạm vi bắt buộc**
- vì sao benchmark tự viết sai (JIT, dead code, warmup)
- @State, @Benchmark, Blackhole
- đọc kết quả
- profilers trong JMH

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao System.nanoTime() quanh vòng lặp không đáng tin? → §3.1–§3.4, lab bước 1–2
- Dead-code elimination phá benchmark thế nào? → §3.3, lab bước 3

**Ý tưởng lab / demo**
- Benchmark String concat / StringBuilder / String.join đúng cách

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

Code review có comment: *"Dùng `String.format` chậm lắm, đổi sang `+` đi, mình đo rồi, nhanh hơn 40 lần."* Bằng chứng là đoạn code:

```java
long t0 = System.nanoTime();
for (int i = 0; i < 1_000_000; i++) { String s = "id=" + i; }
System.out.println((System.nanoTime() - t0) / 1_000_000 + " ns/op");
```

Kết quả có thể là 0,5 ns/op — nhanh hơn một phép cộng số nguyên. Lý do: `s` không được dùng, JIT xóa luôn việc tạo chuỗi. Con số đúng là số đo của **một vòng lặp rỗng**. Team đổi 200 chỗ trong codebase dựa trên số này.

Micro-benchmark sai nguy hiểm ở hai hướng: nó làm bạn **tối ưu thứ không cần** (lại là [PERF-01](../01-measure-first/README.md): đoạn code chiếm 0,1% thời gian request), và nó cho **kết luận ngược** (phương án A "nhanh hơn" chỉ vì JIT xóa được A mà không xóa được B). Bài này dạy cách đo đúng khi bạn *thật sự* cần biết chi phí của một đoạn code nhỏ — thường là sau khi profiler ([PERF-06](../06-profiling-flame-graph/README.md)) đã chỉ ra nó là hot spot.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: bấm giờ vận động viên khi họ biết bạn đang bấm giờ — và họ được phép đi tắt.** JIT là một vận động viên cực thông minh: lần đầu chạy chậm để quan sát đường (interpreter + profiling), sau đó tự vẽ lại đường đi tối ưu (C1, C2). Nếu nó thấy đích đến không ai kiểm tra (kết quả không được dùng), nó **không chạy luôn**. Nếu nó thấy đường lúc nào cũng giống nhau (input hằng số), nó **ghi sẵn kết quả**.

```mermaid
flowchart LR
    A["Code Java"] --> B["Interpreter<br/>+ thu thập profile"]
    B -->|"~vài nghìn lần gọi"| C["C1<br/>(compile nhanh)"]
    C -->|"~10.000+ lần gọi / vòng lặp nóng"| D["C2<br/>inline, escape analysis,<br/>dead-code elimination,<br/>constant folding, loop unroll"]
    D -.->|"giả định sai (class mới, nhánh mới)"| B
    style D fill:#dfd
```

Benchmark tự viết không biết mình đang đo ở ô nào, và không biết C2 đã xóa gì. JMH là bộ khung kiểm soát những điều đó.

**Chỗ ẩn dụ không còn đúng:** JIT không "gian lận" — các tối ưu đó hoàn toàn hợp lệ và cũng xảy ra trong production. Vấn đề là benchmark của bạn tạo ra hoàn cảnh *khác* production (kết quả bị bỏ, input cố định), nên tối ưu áp dụng cho benchmark mà không áp dụng cho code thật.

---

## 3. Cơ chế bên trong

### 3.1 Warmup: bạn đang đo tầng compile nào?

HotSpot dùng **tiered compilation** ([JVM-05](../../java-jvm/05-jit-compilation/README.md)): method bắt đầu ở interpreter, đủ "nóng" thì C1 compile kèm profiling, nóng hơn nữa thì C2 compile tối ưu dựa trên profile thu được. Vòng lặp dài được thay giữa chừng bằng **OSR** (on-stack replacement).

Hệ quả cho đo đạc:
- Lần chạy đầu gồm class loading, interpreter, thời gian compile. Lab: `StringBuilder` nối 1.000 phần tử lần đầu **784µs**, sau 20.000 lần chạy **7,8µs** — chênh **~100 lần**.
- Code compile bằng OSR trong `main` có thể khác code compile khi method được gọi bình thường (OSR tối ưu kém hơn ở một số trường hợp).
- **Profile pollution:** nếu bạn đo phương án A rồi B *trong cùng JVM*, profile thu được từ A (ví dụ call site thấy nhiều kiểu `List` khác nhau → megamorphic) làm C2 compile B kém hơn. Thứ tự đo thay đổi kết quả.

JMH: `@Warmup(iterations = 3, time = 1)` chạy và bỏ số đo; `@Fork(1)` chạy mỗi benchmark trong **JVM mới** để không bị profile của benchmark khác làm bẩn.

### 3.2 `System.nanoTime()`: độ phân giải, chi phí, và cái nó không đo

`nanoTime()` đơn điệu (monotonic) và đúng để đo khoảng thời gian — nhưng:
- Bản thân lời gọi tốn khoảng chục–vài chục ns tùy OS/phần cứng và **độ phân giải** (granularity) cũng cỡ đó. Đo một thao tác 2ns bằng cách gọi `nanoTime` trước và sau là đo chính `nanoTime`. Phải đo **nhiều lần lặp** trong một khoảng thời gian rồi chia — nhưng khi đó vòng lặp lại trở thành đối tượng tối ưu của JIT (§3.3, §3.5).
- Nó đo **wall time của một thread**, gồm cả lúc thread bị OS tạm dừng, GC pause, safepoint. Không có thống kê: một lần chạy là một mẫu, không biết sai số.

JMH gọi timer **ngoài** vòng lặp do nó sinh ra, chạy nhiều iteration, báo **trung bình ± sai số** (khoảng tin cậy 99,9%) qua nhiều iteration/fork.

### 3.3 Dead-code elimination (DCE)

Nếu C2 chứng minh được kết quả một phép tính **không được dùng** và phép tính **không có side effect**, nó xóa phép tính. Sau khi inline `mix(i)` vào vòng lặp, C2 thấy giá trị trả về bị bỏ → xóa thân hàm → vòng lặp rỗng → có thể xóa cả vòng lặp.

Lab đo được trong vòng lặp tự viết:

```text
bỏ kết quả  = 0,022 ns/op     ← CPU 3–5 GHz: 1 chu kỳ ≈ 0,2–0,3ns. Dưới 1 chu kỳ = không có gì chạy.
dùng kết quả = 2,0 ns/op
```

Và trong JMH (`DeadCodeBenchmark`):

| Benchmark | ns/op | Diễn giải |
| :--- | ---: | :--- |
| `baseline` (thân rỗng) | 0,437 | chi phí khung đo |
| `mixWrong` (bỏ kết quả) | **0,407** | = baseline → **bị xóa** |
| `mixRight` (`return`) | **2,281** | số thật |
| `mixBlackhole` (`bh.consume`) | 2,212 | số thật |
| `mixConstantFolded` (input `static final`) | **0,428** | = baseline → **bị tính sẵn** |
| `logWrong` (bỏ kết quả `Math.log`) | 7,547 | **không** bị xóa |
| `logRight` | 6,815 | số thật |

Dòng `logWrong` đáng chú ý: JMH sample kinh điển (`JMHSample_08_DeadCode`) cho thấy `Math.log` bị xóa, nhưng trên JDK 21 máy soạn thì không — `Math.log` được thay bằng một **intrinsic stub** mà C2 không coi là loại bỏ được. Bài học không phải "Math.log không bị DCE" mà là: **bạn không đoán được JIT sẽ làm gì**; benchmark phải được viết để kết quả đúng *bất kể* JIT có xóa được hay không.

**Cách chống DCE:**
1. `return` kết quả từ method `@Benchmark` — JMH sẽ tiêu thụ nó bằng Blackhole.
2. `Blackhole.consume(x)` khi có nhiều giá trị cần giữ.
3. Từ JDK 17 (JMH 1.33+), JMH dùng **compiler blackholes** (`-XX:CompileCommand=blackhole,...`): JIT được báo "đây là điểm tiêu thụ, đừng xóa, nhưng cũng đừng tốn gì thêm" — chi phí ~0. Đó là dòng `NOTE: Current JVM experimentally supports Compiler Blackholes` bạn sẽ thấy khi chạy.

### 3.4 Constant folding và `@State`

Nếu input là hằng số biết lúc compile (`static final`, literal), C2 có thể tính kết quả **lúc compile** và thay phép tính bằng hằng số — `mixConstantFolded` = 0,43ns. Trong production input đến từ request, không phải hằng số.

`@State` là cách JMH đưa input vào benchmark: đối tượng state được tạo và `@Setup` bởi JMH, field của nó **không final** → JIT phải đọc giá trị mỗi lần. Phạm vi:
- `Scope.Thread` — mỗi thread benchmark một bản (mặc định cho dữ liệu riêng).
- `Scope.Benchmark` — dùng chung giữa các thread (để đo contention).
- `Scope.Group` — chung trong một nhóm thread (`@Group`, đo producer/consumer).

`@Setup(Level.Trial | Iteration | Invocation)` — chuẩn bị dữ liệu ngoài vùng đo. `Level.Invocation` (trước *mỗi* lời gọi) chỉ dùng khi thao tác dài hơn ~1ms, vì bản thân việc gọi setup tốn thời gian và làm sai số đo nhỏ.

### 3.5 Loop optimizations: vì sao không tự viết vòng lặp trong `@Benchmark`

Vòng lặp `for (i < N) sum += f(x)` trong benchmark cho JIT cơ hội: **unroll**, **vector hóa**, **hoist** phép tính bất biến ra ngoài vòng lặp, gộp các lần lặp. Số ns/op chia ra không còn là chi phí của một lần `f(x)` trong code thật. `JMHSample_11_Loops` minh họa chi phí "mỗi lần" giảm dần khi N tăng — không phải vì `f` nhanh hơn mà vì vòng lặp được tối ưu.

Nguyên tắc: **để JMH lặp** (nó gọi method `@Benchmark` trong vòng lặp riêng được thiết kế để không bị tối ưu như vậy). Nếu thao tác *bản chất* là xử lý một tập dữ liệu (như nối 1.000 chuỗi), thì vòng lặp là một phần của thao tác — đo cả thao tác và báo theo đơn vị thao tác, không chia cho N.

### 3.6 Các chế độ đo và cách đọc kết quả

| `@BenchmarkMode` | Đo gì | Dùng khi |
| :--- | :--- | :--- |
| `Throughput` | ops/đơn vị thời gian | so sánh tốc độ xử lý |
| `AverageTime` | thời gian/op | thao tác có độ dài ổn định |
| `SampleTime` | phân phối (percentile) thời gian mỗi op | quan tâm đuôi (GC, lock) |
| `SingleShotTime` | một lần chạy, không warmup | cold start, chi phí khởi tạo |

Đọc dòng kết quả:

```text
Benchmark                     (size)  Mode  Cnt     Score     Error  Units
StringConcatBenchmark.builder   1000  avgt    5  7513.418 ± 1033.132  ns/op
```

- `Cnt` = số iteration đo (gộp qua các fork). `Error` = nửa độ rộng khoảng tin cậy 99,9%. Ở đây 7,5µs ± 1,0µs (±14%) — khá rộng; máy soạn đang chạy các việc khác. **Hai kết quả có khoảng `Score ± Error` chồng nhau thì không kết luận được cái nào nhanh hơn** (ví dụ `builder` 7.513 ± 1.033 và `builderPresized` 7.440 ± 1.018 ở size=1000: không phân biệt được).
- Đơn vị luôn đọc cùng `Mode`: `avgt` + `ns/op` = thấp hơn là tốt; `thrpt` + `ops/s` = cao hơn là tốt.
- Một con số tuyệt đối từ JMH là số **trên máy đó, JDK đó, flag đó**. Thứ chuyển được sang máy khác là **tỉ lệ** và **xu hướng theo `@Param`**.

### 3.7 Profilers trong JMH

JMH tích hợp profiler để trả lời *vì sao* một benchmark có số đó (`-prof <tên>`; `java -jar benchmarks.jar -lprof` để liệt kê):

| Profiler | Cho biết | Nền tảng |
| :--- | :--- | :--- |
| `gc` | **allocation rate** (`gc.alloc.rate.norm` = bytes/op), số lần GC | mọi nơi |
| `stack` | stack được lấy mẫu đơn giản — thread đang ở đâu | mọi nơi |
| `comp`, `cl` | thời gian JIT compile, class loading | mọi nơi |
| `jfr` | ghi Java Flight Recorder cho từng fork | mọi nơi (JDK 11+) |
| `perfnorm`, `perfasm` | hardware counter (cycles, instructions, cache-miss) chuẩn hóa theo op; assembly của vùng nóng | Linux (`perf`), `perfasm` cần hsdis |
| `async` | async-profiler (flame graph) | Linux/macOS |

`-prof gc` là profiler đáng dùng nhất cho Java hằng ngày: `plusInLoop` size=1000 cấp phát cỡ hàng MB mỗi op (mỗi `+=` copy toàn bộ chuỗi), còn `builder` chỉ vài chục KB. Allocation thường giải thích chênh lệch tốt hơn CPU (xem bài tập E6).

---

## 4. Code minh họa

### 4.1 Sai: benchmark tự viết

```java
// ❌ Ba lỗi: không warmup, kết quả bị bỏ (DCE), input là hằng số (constant folding)
static final String NAME = "alice";
long t0 = System.nanoTime();
for (int i = 0; i < 1_000_000; i++) {
    String s = String.format("Hello %s", NAME);
}
System.out.println((System.nanoTime() - t0) / 1_000_000.0 + " ns/op");
```

### 4.2 Đúng: JMH

```java
// ✅ Rút gọn từ lab/src/main/java/lab/performance/jmh/StringConcatBenchmark.java
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 1, jvmArgsAppend = {"-Xms1g", "-Xmx1g"})
public class StringConcatBenchmark {

    @Param({"10", "100", "1000"})        // câu trả lời phụ thuộc kích thước → quét
    public int size;

    private List<String> items;           // không final → không bị constant-fold

    @Setup
    public void setup() {                 // ngoài vùng đo
        items = new ArrayList<>(size);
        for (int i = 0; i < size; i++) items.add("item-" + i);
    }

    @Benchmark
    public String plusInLoop() { return Concat.plusInLoop(items); }   // return → không bị DCE

    @Benchmark
    public String builder() { return Concat.builder(items); }

    @Benchmark
    public String join() { return Concat.join(items); }
}
```

Chạy: `mvn -q -DskipTests package && java -jar target/benchmarks.jar StringConcat -prof gc`.

Kết quả trên máy soạn (ns/op, JDK 21.0.10, Windows 11, 1 fork × 5 iteration):

| size | `+=` trong vòng lặp | `StringBuilder` | `StringBuilder` presized | `String.join` | `Collectors.joining` |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 10 | 304 ± 284 | 85 ± 18 | 84 ± 8 | 103 ± 13 | 218 ± 49 |
| 100 | 12.203 ± 6.230 | 684 ± 120 | 641 ± 117 | 993 ± 251 | 1.677 ± 151 |
| 1.000 | **1.049.154** ± 77.388 | **7.513** ± 1.033 | 7.440 ± 1.018 | 9.460 ± 1.645 | 15.353 ± 2.617 |

Đọc: `+=` tăng **bậc hai** (×10 kích thước → ×40–90 thời gian) vì mỗi lần nối copy toàn bộ phần đã có; các cách còn lại tăng tuyến tính. `presized` không phân biệt được với `builder` (sai số chồng nhau). Và quan trọng nhất: ở size = 10, chọn cách nào cũng chỉ chênh **~200ns** — với một request 20ms, đó là 0,001%. Viết cái nào dễ đọc nhất.

Lưu ý: `a + b + c` trong **một biểu thức** (không phải `+=` trong vòng lặp) từ Java 9 được compile thành `invokedynamic` tới `StringConcatFactory` (JEP 280) — thường nhanh ngang hoặc hơn `StringBuilder` viết tay. Lời khuyên "đừng dùng `+`" chỉ đúng cho vòng lặp.

### 4.3 Legacy corner (Java 7 / JBoss)

- JMH 1.37 yêu cầu JDK 8+ để **chạy**. Trên máy chỉ có Java 7: chạy benchmark trên JDK 8 với cùng code — JIT của 8 gần với 7 hơn là 21; ghi rõ JDK trong kết quả.
- Java 7/8: `a + b + c` compile thành `new StringBuilder().append(a)...` (chưa có `StringConcatFactory`), nên kết quả nối chuỗi khác Java 21. **Benchmark phải chạy trên JDK của môi trường đích.**
- Không có JMH: tối thiểu phải (1) warmup ≥ 10.000 lần gọi, (2) dùng kết quả (cộng vào biến rồi in ra), (3) input đọc từ mảng/field không final, (4) lặp lại cả phép đo ≥ 5 lần và báo dao động. Vẫn không thay được JMH, nhưng tránh được 3 lỗi lớn.
- Thường bạn **không cần** micro-benchmark cho app JBoss: thời gian nằm ở DB/HTTP ([PERF-01](../01-measure-first/README.md)). Dùng JMH khi profiler chỉ rõ một hàm CPU thuần là hot spot (parser, formatter, regex).

---

## 5. Quan sát & đo đạc

| Muốn biết | Lệnh |
| :--- | :--- |
| Chạy một nhóm benchmark | `java -jar target/benchmarks.jar StringConcat` (regex theo tên) |
| Chỉ một giá trị param | `... -p size=1000` |
| Giảm thời gian khi thử nghiệm | `... -wi 2 -i 3 -f 1 -w 500ms -r 500ms` |
| Allocation / op | `... -prof gc` → cột `gc.alloc.rate.norm` |
| JFR cho từng fork | `... -prof jfr` |
| Xuất kết quả để so sánh | `... -rf csv -rff result.csv` |
| JIT đã làm gì | `-jvmArgsAppend -XX:+UnlockDiagnosticVMOptions -XX:+PrintCompilation` (đọc thô), hoặc `-prof perfasm` (Linux) |

Dấu hiệu benchmark hỏng:
- Kết quả ≈ `baseline` hoặc < 1 ns → nghi DCE / constant folding.
- `Error` > 20–30% `Score` → nhiễu: máy đang bận, CPU đổi xung nhịp (turbo/tiết kiệm pin), quá ít iteration.
- Kết quả khác hẳn giữa các fork → profile pollution hoặc JIT chọn đường compile khác nhau — tăng `@Fork`.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| JMH micro-benchmark | chi phí chính xác của đoạn code nhỏ, cô lập | xa thực tế: cache nóng, không contention, dữ liệu nhỏ | đã biết đoạn code là hot spot; so sánh thuật toán/thư viện |
| Load test end-to-end ([PERF-05](../05-load-testing/README.md)) | số thật của hệ thống | không chỉ ra đoạn code nào | quyết định capacity, xác nhận cải thiện |
| Profiler ([PERF-06](../06-profiling-flame-graph/README.md)) | biết thời gian đi đâu | không cho chi phí tuyệt đối của một phương án chưa viết | trước khi quyết định benchmark gì |
| Benchmark tự viết | nhanh, không phụ thuộc | thường sai (§3) | thao tác ≥ vài ms (I/O, query) — nơi JIT không còn quan trọng |

**Không dùng micro-benchmark** để quyết định thứ chiếm 0,1% thời gian request, để so sánh code chạy trên JDK khác môi trường đích, hay để đo thứ phụ thuộc I/O/mạng (dùng load test).

---

## 7. Cạm bẫy production

1. **Tối ưu theo benchmark bị DCE** — đổi hàng trăm chỗ theo số "nhanh hơn 40 lần" của vòng lặp tự viết → kết quả là đo vòng lặp rỗng → luôn `return`/`Blackhole`, so với `baseline`, nghi ngờ mọi kết quả < 1ns.
2. **Benchmark trên dữ liệu không giống production** — đo parser với JSON 200 byte, production là 2MB; đo `HashMap` với 100 key, production 10 triệu key (cache miss CPU) → `@Param` theo phân phối thật; lấy mẫu dữ liệu thật đã ẩn danh.
3. **Kết luận từ chênh lệch trong sai số** — "A nhanh hơn B 3%" khi `Error` 10% → không có kết luận; tăng iteration/fork hoặc chấp nhận "không phân biệt được".
4. **Bỏ qua allocation** — phương án nhanh hơn 10% trong JMH nhưng cấp phát gấp 5 → trong production 64 thread, GC chạy dày hơn, p99 tệ hơn → luôn xem `-prof gc`.
5. **Benchmark đơn luồng cho code đa luồng** — `AtomicLong` nhanh khi một thread, chậm hẳn khi 16 thread tranh chấp → `@Threads(N)`, `Scope.Benchmark`, so với `LongAdder`.
6. **Laptop + chế độ tiết kiệm pin** — CPU giảm xung giữa chừng, số dao động 30% → cắm sạc, chế độ hiệu năng cao, tắt app nặng, ghi lại cấu hình.

---

## 8. Liên hệ thực tế công việc

- Tìm trong codebase legacy các "tối ưu hiệu năng" có comment kiểu "nhanh hơn" mà không có số đo — với mỗi cái, hỏi: nó có nằm trên đường nóng không (profiler)? Có benchmark nào chứng minh không?
- Khi cần quyết định giữa hai thư viện (ví dụ hai thư viện JSON/CSV để xử lý file import lớn), viết JMH với `@Param` kích thước file theo dữ liệu thật, chạy trên **JDK của môi trường đích**, kèm `-prof gc`.
- Thêm vào checklist review: "Đoạn tối ưu này có số đo không? Đo bằng gì? Phần đó chiếm bao nhiêu % request?"

---

## 9. Self-check — Explain-back

1. Kể ba lý do `System.nanoTime()` quanh một vòng lặp tự viết cho số sai, mỗi lý do kèm một cơ chế của JIT/JVM.
2. Dead-code elimination là gì? Vì sao `mixWrong` đo được bằng `baseline` còn `logWrong` thì không? Bài học rút ra?
3. `@State`, `@Setup`, `@Param`, `Blackhole` mỗi cái giải quyết vấn đề gì?
4. Đọc dòng `builder 1000 avgt 5 7513.418 ± 1033.132 ns/op` và `builderPresized ... 7439.818 ± 1017.532`. Kết luận được gì?
5. Bạn sẽ dùng profiler nào trong JMH để giải thích vì sao `+=` trong vòng lặp chậm? Kỳ vọng thấy gì?

---

## 10. Cheatsheet 1 trang

- **JIT thay đổi code bạn đo**: warmup (interpreter → C1 → C2), DCE, constant folding, loop unroll/hoist, profile pollution.
- **JMH chống lại bằng:** `@Fork` (JVM sạch), `@Warmup` + `@Measurement`, `@State` (input không hằng), `return`/`Blackhole` (không DCE), vòng lặp do JMH quản lý.
- Mode: `avgt` (ns/op, thấp tốt) · `thrpt` (ops/s, cao tốt) · `sample` (percentile) · `ss` (cold).
- Đọc `Score ± Error`: khoảng chồng nhau → **không kết luận**. Tin tỉ lệ & xu hướng, không tin số tuyệt đối khi đổi máy.
- Nghi ngờ khi: ≈ baseline, < 1 ns, Error > 20%.
- Profilers: `-prof gc` (bytes/op) luôn chạy; `stack`, `jfr`; Linux: `perfnorm`, `perfasm`, `async`.
- Chạy: `mvn package` → `java -jar target/benchmarks.jar <regex> -p k=v -prof gc -rf csv`.
- Micro-benchmark chỉ sau khi profiler chỉ ra hot spot. Chạy trên JDK môi trường đích.

---

## 11. Tài liệu tham khảo

- [JMH — OpenJDK Code Tools](https://github.com/openjdk/jmh) và [JMH Samples](https://github.com/openjdk/jmh/tree/master/jmh-samples/src/main/java/org/openjdk/jmh/samples) — đặc biệt `_01_HelloWorld`, `_03_States`, `_08_DeadCode`, `_09_Blackholes`, `_10_ConstantFold`, `_11_Loops`, `_35_Profilers`.
- Aleksey Shipilëv — [JMH: The Lesser of Two Evils](https://shipilev.net/talks/devoxx-Nov2013-benchmarking.pdf) và [Nanotrusting the Nanotime](https://shipilev.net/blog/2014/nanotrusting-nanotime/) — độ phân giải và chi phí của `nanoTime`.
- [JEP 280: Indify String Concatenation](https://openjdk.org/jeps/280) — `+` trong một biểu thức từ Java 9.
- [JDK-8259316 — C1/C2 compiler support for blackhole intrinsics](https://bugs.openjdk.org/browse/JDK-8259316) — cơ chế compiler blackhole mà JMH dùng trên JDK 17+.
- Brendan Gregg — *Systems Performance*, 2nd ed., ch.12 "Benchmarking" — active benchmarking, các lỗi benchmark phổ biến.
- Scott Oaks — *Java Performance*, 2nd ed., ch.2 "An Approach to Performance Testing" — microbenchmark, warmup.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
