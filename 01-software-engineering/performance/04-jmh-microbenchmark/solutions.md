# PERF-04 · Đáp án — Micro-benchmark với JMH

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. **Không warmup** — 1.000 lần lặp chạy chủ yếu trong interpreter/C1; số đo là trạng thái lạnh.
2. **Kết quả bị bỏ (dead code)** — `s` không được dùng; C2 (nếu kịp compile) có thể xóa việc nối chuỗi.
3. **Input là hằng số** — `a`, `b` là `final` local với giá trị literal → `a + " " + b` là **compile-time constant**: `javac` đã gập thành `"hello world"` ngay trong bytecode. Vòng lặp không nối gì cả.
4. **`currentTimeMillis()`** — wall clock (có thể nhảy khi NTP chỉnh), độ phân giải ms (trên Windows có thể ~15ms) — đo 1.000 thao tác cỡ ns ra 0ms.
5. **Một lần đo, không thống kê** — không biết sai số, không fork, không lặp lại.
6. Đơn vị in sai: `(t1 − t0) / 1000.0` là ms/op chỉ khi đúng 1.000 lần — dễ nhầm khi đổi số vòng lặp.
</details>

### E2
<details><summary>Xem đáp án</summary>

**Jackson vs Gson:** `812,4 ± 95,1` → [717; 908]; `870,9 ± 120,3` → [751; 991]. Hai khoảng **chồng nhau** → không kết luận được cái nào nhanh hơn trên benchmark này. Cần thêm iteration/fork, hoặc chấp nhận "tương đương".

**`handWritten` 0,4 ns/op:** ≈ chi phí khung benchmark rỗng (máy soạn: `baseline` = 0,44ns). Không parser nào parse được gì trong 1–2 chu kỳ CPU → gần như chắc chắn benchmark hỏng: kết quả không được trả về (DCE) hoặc input là hằng số (constant folding). Phải sửa benchmark trước khi so sánh.
</details>

### E3
<details><summary>Xem đáp án</summary>

1. **Sai.** `forks(0)` chạy trong JVM của harness: profile JIT bị trộn với code của harness và các benchmark khác (profile pollution), không cô lập được flag JVM. Chấp nhận được để kiểm tra tương đối nhanh (E7), không phải để công bố số.
2. **Sai.** `static final` là hằng số với JIT → constant folding (`mixConstantFolded` = baseline). Dùng field của `@State`, không final.
3. **Gần đúng nhưng chưa đủ.** `return` chống DCE cho *giá trị trả về*; nếu benchmark tính nhiều giá trị trung gian mà chỉ trả một, các giá trị còn lại vẫn có thể bị xóa → dùng `Blackhole.consume` cho từng cái. Và vẫn phải tránh constant folding.
4. **Sai về thống kê.** Score trung bình của Throughput không đúng bằng nghịch đảo của AverageTime khi thời gian mỗi op dao động (trung bình của nghịch đảo ≠ nghịch đảo của trung bình); Error cũng khác. Kết luận thứ hạng thường giống nhau, nhưng với phương án có đuôi dài (GC) nên dùng `SampleTime`.
5. **Sai.** Laptop: CPU, bộ nhớ, turbo, JDK, cache đều khác; micro-benchmark đo đoạn code cô lập với cache nóng, không có contention, không có I/O. Dùng để so **tương đối** giữa phương án; latency production phải đo bằng load test/APM.
</details>

### E4
<details><summary>Xem đáp án</summary>

- (a) **`Level.Trial`** — tạo một lần cho cả lần chạy; input không bị benchmark thay đổi.
- (b) **`Level.Invocation`** về lý thuyết (mỗi lần sort cần mảng chưa sort) — nhưng với mảng nhỏ (sort mất µs), chi phí gọi setup và timestamp mỗi lần làm sai số đo. Thực tế: `Level.Iteration` tạo **nhiều** mảng chưa sort, benchmark lấy mảng kế tiếp và `clone()` — hoặc đo `clone + sort` và trừ benchmark `clone` riêng.
- (c) **`Level.Trial`** để mở/đọc file vào bộ nhớ (byte[]) một lần — benchmark parse từ `ByteArrayInputStream` mới mỗi lần. Thao tác ~200ms nên nếu cần setup mỗi lần, `Level.Invocation` chấp nhận được (chi phí setup ≪ 200ms) — JMH khuyến cáo `Invocation` chỉ cho thao tác ≥ 1ms.
</details>

### E5
<details><summary>Xem đáp án</summary>

Giả thuyết: A nhanh hơn trên một thread nhưng **cấp phát nhiều hơn** (hoặc dùng cấu trúc chia sẻ có lock/CAS). Trong production 32 thread, allocation rate gấp nhiều lần → young GC dày hơn → pause rơi vào request → p99 tệ hơn. Hoặc A có tranh chấp (cache dùng chung, `synchronized`) chỉ lộ ra khi đa luồng.

Kiểm chứng: `-prof gc` (so `gc.alloc.rate.norm` B/op); chạy với `-t 32` (`@Threads`) và `Mode.SampleTime` để thấy percentile; `-prof stack` để thấy thread `BLOCKED`.
</details>

### E6
<details><summary>Xem đáp án</summary>

**Kết quả của người soạn** (`-p size=1000 -prof gc`, JDK 21):

| Phương án | `gc.alloc.rate.norm` |
| :--- | ---: |
| `plusInLoop` | **8.875.848 B/op** (~8,9 MB) |
| `builder` | 27.512 B/op |
| `builderPresized` | 17.848 B/op |
| `join` | 17.224 B/op |
| `streamJoining` | 17.440 B/op |

**Ước lượng tay cho `plusInLoop`:** chuỗi cuối dài ≈ `10×6 + 90×7 + 900×8 + 999` (dấu phẩy) ≈ **8.889 byte** (Latin-1, 1 byte/ký tự nhờ Compact Strings). Mỗi vòng có **hai** phép `+=` (dấu phẩy, rồi phần tử), mỗi phép tạo String mới dài bằng chuỗi hiện tại. Độ dài trung bình qua 1.000 vòng ≈ một nửa chuỗi cuối → tổng ≈ `2 × 1.000 × 8.889 / 2 ≈ 8,9 MB`. Khớp số đo tới 0,2% — phần còn lại là header object (16–24 byte mỗi String/byte[]).

**`builder` 27,5KB:** mảng nội bộ bắt đầu 16 byte, mỗi lần đầy tăng ~gấp đôi (`newCapacity = old × 2 + 2`) → tổng các mảng đã cấp ≈ 2 × 9KB = 18KB, cộng `toString()` copy 9KB ≈ 27KB. **`presized` 17,8KB** = một mảng 9KB + `toString()` 9KB — không resize. `join` (JDK 17+ `StringJoiner`) cũng tính tổng độ dài trước rồi copy một lần.

Bài học: thời gian `plusInLoop` gấp ~140 lần `builder`, allocation gấp ~320 lần — allocation O(n²) giải thích thời gian O(n²), và trong production còn kéo theo GC.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../ConcatRelativeSolutionTest.java`](./lab/solutions/lab/performance/jmh/solutions/ConcatRelativeSolutionTest.java).

**Kết quả của người soạn:** `plusInLoop = 1.411.057 ns/op`, `builder = 8.731 ns/op` → tỉ lệ ~160 (ngưỡng assert 10).

- **Assert tương đối** vì số tuyệt đối phụ thuộc máy (CI runner chậm hơn laptop 2–3 lần là bình thường) — test sẽ chập chờn. Tỉ lệ giữa hai phương án trên *cùng* máy, *cùng* lần chạy thì ổn định. Ngưỡng 10 (thấp hơn nhiều so với 160 thực tế) để chịu được nhiễu mà vẫn bắt được regression thật (ai đó đổi `builder` thành `+=` → tỉ lệ ≈ 1).
- **`forks(0)` chấp nhận được** vì chênh lệch 2 bậc độ lớn — profile pollution hay nhiễu JIT không thể lật ngược nó. Với chênh lệch 5–20%, `forks(0)` không đủ tin cậy.
</details>

### E8
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/src/main/java/lab/performance/jmh/solutions/CounterContentionBenchmark.java`](./lab/src/main/java/lab/performance/jmh/solutions/CounterContentionBenchmark.java).

**Kết quả của người soạn** (`-wi 2 -i 3`, máy 12 logical CPU — dùng `-t 12` thay cho 16; `avgt` với nhiều thread là thời gian mỗi op **của một thread**):

| Thread | `AtomicLong` (ns/op) | `LongAdder` (ns/op) |
| ---: | ---: | ---: |
| 1 | 5,4 ± 5,9 | 9,8 ± 11,5 |
| 4 | 45,8 ± 30,1 | 10,9 ± 17,1 |
| 12 | **154,5** ± 30,5 | **13,0** ± 5,7 |

Dự đoán đúng hướng: một thread hai cái tương đương (sai số chồng nhau — `LongAdder` không lợi gì khi không tranh chấp); `AtomicLong` tăng ~28 lần từ 1 lên 12 thread, `LongAdder` gần như phẳng. Sai số lớn vì chạy ngắn trên laptop — tăng `-i`, `-f` khi cần số chính xác.

Cơ chế ([CONC-03](../../concurrency/03-cas-atomics/README.md)): `AtomicLong.incrementAndGet` là một lệnh atomic (`LOCK XADD` trên x86) trên **một** cache line. Một thread: cache line nằm sẵn trong L1, rất rẻ. Nhiều thread: cache line phải chuyển qua lại giữa các core (cache coherence) cho *mỗi* lần tăng — các lệnh bị tuần tự hóa, ns/op tăng theo số thread. `LongAdder` khi phát hiện tranh chấp tách thành mảng `Cell` (mỗi cell padding để nằm trên cache line riêng — `@Contended`), mỗi thread băm vào một cell → gần như không tranh chấp; `sum()` cộng các cell.

`AtomicLong` vẫn đúng lựa chọn khi: cần giá trị **chính xác ngay tại thời điểm đọc** (sinh id tuần tự, `compareAndSet` theo điều kiện), hoặc ít tranh chấp và đọc nhiều (`LongAdder.sum()` duyệt mọi cell, không phải snapshot nguyên tử).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Vấn đề của benchmark:**
- **`void` + kết quả bị bỏ** ở cả hai method → DCE. `String.format` phức tạp (Formatter, regex parse format string, locale) nên C2 khó chứng minh không side effect → *không bị xóa*; `fast()` là Java thuần, ngắn, inline được → **có thể bị xóa** gần hết. So sánh một cái bị xóa với một cái không bị xóa (giống `mixWrong` vs `logWrong` trong lab).
- **Input hằng số**: `PREFIX` là `static final`, `42` là literal → constant folding cho `fast()`; kết quả có thể được tính lúc compile.
- **Không `@Param`/dữ liệu thật**: `seq` thật thay đổi (và có thể > 99.999, ảnh hưởng `%05d`).
- **Không kiểm tra tương đương**: `fast(PREFIX, 42)` có cho đúng `"INV2026-00042"` không? Với `seq` âm, > 5 chữ số?
- Thiếu thông tin `@Warmup/@Measurement/@Fork`, `Error`.

**2. Benchmark đúng:**

```java
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime) @OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1) @Measurement(iterations = 5, time = 1) @Fork(2)
public class InvoiceBench {
    String prefix = "INV2026";          // field, không final
    int[] seqs; int i;

    @Setup public void setup() {
        seqs = new Random(1).ints(1024, 0, 100_000).toArray();
    }
    private int next() { return seqs[i++ & 1023]; }

    @Benchmark public String oldWay() { return String.format("%s-%05d", prefix, next()); }
    @Benchmark public String newWay() { return InvoiceNumberGenerator.fast(prefix, next()); }
}
```
+ một JUnit test assert `fast(p, s).equals(String.format(...))` cho nhiều `s`, kể cả biên.

**3. Dự đoán:** `String.format` cỡ **vài trăm ns** (parse format string mỗi lần, tạo `Formatter`); nối thủ công + đệm số cỡ **vài chục ns**. Tỉ lệ thật có thể 5–15 lần, không phải 35 — và `newWay` sẽ không còn ≈ 11ns nếu trước đó bị DCE một phần.

**4. Amdahl:** tiết kiệm tối đa ~400ns trên request 180ms: `p = 0,4µs / 180.000µs ≈ 2,2 × 10⁻⁶` → speedup ≈ **1,000002**. Không đo được ở mức hệ thống.

Comment review gợi ý: *"Benchmark hiện tại có DCE + constant folding (method `void`, input `static final`) nên số 11ns không tin được — mình viết lại theo mẫu kèm test tương đương. Nhưng kể cả nếu nhanh hơn 35 lần thật, phần này chiếm ~0,0002% thời gian tạo đơn (400ns / 180ms), nên không cải thiện được gì đo được. Đề xuất giữ `String.format` cho dễ đọc, trừ khi profiler cho thấy nó là hot spot."*
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. (a) Warmup: lần đầu chạy interpreter/C1 + class loading → đo trạng thái lạnh (lab: chênh ~100 lần). (b) Dead-code elimination: kết quả không dùng → C2 xóa phép tính (lab: 0,022 ns/op). (c) Constant folding / loop optimizations: input hằng số được tính sẵn, vòng lặp bị unroll/hoist → chi phí "mỗi lần" không phải chi phí thật. Thêm: độ phân giải/chi phí của chính `nanoTime`, profile pollution giữa các phương án trong cùng JVM, không có thống kê sai số.
2. DCE: C2 xóa phép tính mà kết quả không được dùng và không có side effect. `mix` là Java thuần, inline được → C2 thấy toàn bộ và xóa; `Math.log` được thay bằng intrinsic stub, C2 không coi là loại bỏ được (trên JDK 21 máy soạn). Bài học: không đoán được JIT xóa gì → benchmark luôn phải tiêu thụ kết quả (`return`/`Blackhole`) và so với `baseline`.
3. `@State`: đưa input vào qua field không final (chống constant folding), quản lý vòng đời và phạm vi chia sẻ giữa thread. `@Setup`: chuẩn bị dữ liệu ngoài vùng đo. `@Param`: quét kích thước/cấu hình vì kết luận phụ thuộc chúng. `Blackhole`: tiêu thụ giá trị để chống DCE với chi phí gần 0.
4. Khoảng [6.480; 8.547] và [6.422; 8.457] chồng nhau gần hoàn toàn → **không phân biệt được** presize hay không ở size 1.000 trên máy này. (Allocation thì khác rõ: 27,5KB vs 17,8KB — `-prof gc`.)
5. `-prof gc`: kỳ vọng `gc.alloc.rate.norm` của `plusInLoop` ở size 1.000 cỡ **MB/op** (đo được 8,9MB) so với vài chục KB của `builder` — allocation O(n²) do mỗi `+=` copy toàn bộ chuỗi.
</details>
