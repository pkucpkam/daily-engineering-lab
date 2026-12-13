# PERF-04 · Bài tập — Micro-benchmark với JMH

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 15' |
| 🟡 L2 — Apply | Viết code / phân tích tình huống cụ thể | 3 | 60–90' |
| 🔴 L3 — Deep | Debug, thiết kế, đo đạc, tình huống mở | 1 | 2–3h |
| 🏆 Challenge | Mini-project gắn với capstone | 1 | cuối tuần |

---

## 🟢 L1 — Recall

### E1. Tìm lỗi
Đoạn benchmark sau có ít nhất 4 lỗi. Liệt kê và giải thích từng cái.

```java
public static void main(String[] args) {
    final String a = "hello", b = "world";
    long t0 = System.currentTimeMillis();
    for (int i = 0; i < 1000; i++) {
        String s = a + " " + b;
    }
    long t1 = System.currentTimeMillis();
    System.out.println("concat: " + (t1 - t0) / 1000.0 + " ms/op");
}
```

### E2. Đọc kết quả
```text
Benchmark          Mode  Cnt    Score    Error  Units
Parse.jackson      avgt   10  812.4 ±  95.1  ns/op
Parse.gson         avgt   10  870.9 ± 120.3  ns/op
Parse.handWritten  avgt   10    0.4 ±   0.1  ns/op
```
Bạn kết luận được gì về Jackson vs Gson? Về `handWritten`?

### E3. Đúng hay sai? Giải thích.
1. `@Fork(0)` cho kết quả giống `@Fork(1)` nhưng nhanh hơn.
2. Field `static final` là cách tốt để đưa input vào benchmark.
3. Trả về kết quả từ method `@Benchmark` là đủ để chống dead-code elimination.
4. `Mode.Throughput` và `Mode.AverageTime` là nghịch đảo nhau nên luôn cho cùng kết luận.
5. Kết quả JMH trên laptop của bạn dùng được để ước lượng latency production.

### E4. Chọn `Level` cho `@Setup`
Với mỗi trường hợp, chọn `Level.Trial`, `Iteration` hay `Invocation` và giải thích: (a) tạo danh sách 1.000 chuỗi đầu vào; (b) benchmark `Collections.sort` — mỗi lần đo cần một mảng **chưa sort**; (c) mở file 50MB để benchmark parser đọc toàn bộ file (~200ms/lần).

### E5. Profile nào?
Bạn có hai cách parse CSV: A nhanh hơn B 15% trong JMH. Trong production (32 thread), p99 của B lại tốt hơn. Đưa ra một giả thuyết và profiler JMH nào giúp kiểm chứng.

---

## 🟡 L2 — Apply

### E6. Allocation giải thích tốc độ
**Bối cảnh:** `StringConcatBenchmark` trong lab.
**Yêu cầu:** Chạy `java -jar target/benchmarks.jar StringConcat -p size=1000 -prof gc`. Ghi `gc.alloc.rate.norm` (bytes/op) của từng phương án. Tính tay số byte lý thuyết mà `plusInLoop` phải copy với 1.000 phần tử (mỗi phần tử ~8 ký tự Latin-1, 1 byte/ký tự — Compact Strings, JEP 254) và so với số đo.
**Tiêu chí hoàn thành:**
- [ ] Bảng bytes/op 5 phương án.
- [ ] Công thức ước lượng cho `plusInLoop` sai lệch không quá 3 lần so với số đo, và giải thích phần chênh.

<details><summary>💡 Hint</summary>

Lần nối thứ k copy độ dài hiện tại ≈ 9k byte (8 ký tự + dấu phẩy). Tổng ≈ 9 × n²/2. Mỗi `+=` qua `StringConcatFactory` còn tạo mảng tạm.
</details>

### E7. Benchmark thành test hồi quy
**Bối cảnh:** muốn CI cảnh báo khi ai đó đổi `Concat.builder` thành `+=`.
**Yêu cầu:** Viết JUnit test chạy JMH bằng API (`Runner`, `OptionsBuilder`) cho `plusInLoop` và `builder` ở size=1000, assert **tương đối** (`builder` nhanh hơn ít nhất 10 lần).
**Tiêu chí hoàn thành:**
- [ ] Test trong `lab/solutions/`, chạy được bằng `mvn verify`, < 15 giây.
- [ ] Giải thích vì sao assert tương đối thay vì "builder < 10µs", và vì sao `forks(0)` chấp nhận được ở đây nhưng không chấp nhận cho số đo nghiêm túc.

<details><summary>💡 Hint</summary>

`include()` nhận regex. `RunResult.getPrimaryResult().getScore()`. Rút ngắn: `warmupTime(TimeValue.milliseconds(300))`.
</details>

### E8. Contention: `AtomicLong` vs `LongAdder`
**Bối cảnh:** một counter được 16 thread tăng liên tục (đếm request).
**Yêu cầu:** Viết benchmark `@State(Scope.Benchmark)` với `@Threads` = 1, 4, 16 (chạy 3 lần với `-t`), so `AtomicLong.incrementAndGet()` với `LongAdder.increment()`. Dự đoán trước, rồi đo.
**Tiêu chí hoàn thành:**
- [ ] Bảng ns/op theo số thread cho cả hai.
- [ ] Giải thích bằng cơ chế CAS ([CONC-03](../../concurrency/03-cas-atomics/README.md)) vì sao đường cong khác nhau, và khi nào `AtomicLong` vẫn đúng lựa chọn.

<details><summary>💡 Hint</summary>

`Scope.Benchmark` = một instance dùng chung → tranh chấp thật. `Scope.Thread` sẽ không có tranh chấp. `LongAdder.sum()` không phải snapshot nguyên tử.
</details>

---

## 🔴 L3 — Deep

### E9. PR: "Tối ưu formatter, nhanh hơn 35 lần"
**Tình huống:** PR thay `String.format("%s-%05d", prefix, seq)` trong `InvoiceNumberGenerator` bằng code nối chuỗi thủ công, kèm benchmark:

```java
@State(Scope.Thread)
public class InvoiceBench {
    static final String PREFIX = "INV2026";
    @Benchmark public void oldWay() { String.format("%s-%05d", PREFIX, 42); }
    @Benchmark public void newWay() { InvoiceNumberGenerator.fast(PREFIX, 42); }
}
```
Kết quả trong PR: `oldWay 412 ns/op`, `newWay 11 ns/op`. `InvoiceNumberGenerator` được gọi 1 lần mỗi đơn hàng; tạo đơn hàng có p50 = 180ms.

**Yêu cầu:**
1. Chỉ ra mọi vấn đề của benchmark (≥ 3), kèm cơ chế JIT tương ứng.
2. Viết lại benchmark đúng (code).
3. Dự đoán kết quả benchmark mới (thứ tự độ lớn) và giải thích.
4. Bằng Amdahl, đánh giá giá trị của PR với hệ thống. Bạn sẽ comment gì trên PR?

**Tiêu chí hoàn thành:** benchmark mới có `@State` không hằng số, `return`, `@Param` hoặc input thay đổi; có phép tính Amdahl; comment review có số.

<details><summary>💡 Hint</summary>

`newWay` có `void` và input hằng số — nếu `fast()` là Java thuần, C2 có thể vừa gập hằng vừa xóa. 400ns trên 180ms là bao nhiêu phần trăm?
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** [Project 1 — Distributed backend system](../../../04-projects/01-distributed-backend-system/MILESTONES.md)
**Mô tả:** Sau khi profiler ([PERF-06](../06-profiling-flame-graph/README.md)) chỉ ra một hàm CPU thuần là hot spot trong project (serializer, mapper, validator…), viết JMH so sánh ít nhất hai cách cài đặt với `@Param` theo kích thước dữ liệu thật và `-prof gc`. Quyết định có đổi hay không, ghi lý do bằng Amdahl.
**Definition of Done:** kết quả `-rf csv` commit cùng code; quyết định có số đo cả JMH lẫn end-to-end trước/sau.
