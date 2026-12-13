# PERF-04 · Lab — Benchmark tự viết vs JMH, và nối chuỗi đúng cách

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) vòng lặp tự viết bị JIT xóa (0,022 ns/op), (2) lần chạy đầu chậm hơn sau warmup ~100 lần, (3) JMH phân biệt được benchmark hỏng (`mixWrong` = `baseline`) với benchmark đúng, (4) chi phí thật của 5 cách nối chuỗi theo kích thước, kèm allocation.
> **Thời lượng:** ~60 phút (phần lớn là chờ JMH) · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Không cần Docker. Trước khi đo: cắm sạc laptop, chọn chế độ hiệu năng cao, đóng IDE/trình duyệt nặng. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml                                     # JMH 1.37 + annotation processor + shade → target/benchmarks.jar
├── src/main/java/lab/performance/jmh/
│   ├── Concat.java                             # 5 cách nối chuỗi
│   ├── NaiveTiming.java                        # benchmark tự viết (sai có chủ đích)
│   ├── JmhLabRunner.java                       # in kết quả benchmark tự viết
│   ├── DeadCodeBenchmark.java                  # baseline / mixWrong / mixRight / mixBlackhole / mixConstantFolded / logWrong / logRight
│   ├── StringConcatBenchmark.java              # @Param size = 10, 100, 1000
│   └── solutions/CounterContentionBenchmark.java   # E8 (phải nằm trong src/main để vào benchmarks.jar)
├── src/test/java/lab/performance/jmh/
│   └── ConcatTest.java                         # 5 cách cho cùng kết quả — kiểm tra TRƯỚC khi đo
└── solutions/lab/performance/jmh/solutions/
    └── ConcatRelativeSolutionTest.java         # E7: JMH chạy trong JUnit, assert tương đối
```

## 2. Chạy

```bash
mvn -B package                                              # build + 2 test (~15 giây) → target/benchmarks.jar
java -cp target/benchmarks.jar lab.performance.jmh.JmhLabRunner   # phần 1: benchmark tự viết (~10 giây)
java -jar target/benchmarks.jar DeadCode                    # ~1 phút
java -jar target/benchmarks.jar StringConcat                # ~2,5 phút
java -jar target/benchmarks.jar StringConcat -p size=1000 -prof gc   # E6
java -jar target/benchmarks.jar -h                          # mọi tùy chọn
```

## 3. Các bước thí nghiệm

### Bước 1 — Benchmark tự viết: dead code
- Đọc `NaiveTiming.deadLoopNsPerOp` và `liveLoopNsPerOp`: cùng gọi `mix(i)`, một cái bỏ kết quả.
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`): `mix` gồm 12 phép shift/xor/nhân. Mỗi lần mất khoảng bao nhiêu ns? Hai vòng lặp có cho cùng số không?
- Chạy `JmhLabRunner`. CPU của bạn chạy ở ~3–5 GHz → 1 chu kỳ ≈ 0,2–0,3ns. Con số nào là bất khả thi?

### Bước 2 — Warmup
- Cùng output: "lần đầu" vs "sau warmup". Chênh bao nhiêu lần? Giải thích bằng tiered compilation (README §3.1).

### Bước 3 — JMH: phân biệt benchmark hỏng
- **Dự đoán:** trong `DeadCodeBenchmark`, cái nào sẽ bằng `baseline`? `logWrong` có bằng `baseline` không?
- Chạy `java -jar target/benchmarks.jar DeadCode`. Đọc cột `Score ± Error`.

### Bước 4 — Nối chuỗi
- **Dự đoán:** với size 10 / 100 / 1000, xếp hạng 5 cách. `plusInLoop` tăng theo n thế nào?
- Chạy `StringConcat`. Vẽ (Excel) ns/op theo size, trục log.
- Chạy thêm `-prof gc` cho size=1000 (bài E6).

## 4. Kết quả của bạn

| Benchmark | Score (ns/op) | Error | Ghi chú |
| :--- | ---: | ---: | :--- |
| baseline | | | |
| mixWrong | | | |
| mixRight | | | |
| mixConstantFolded | | | |
| logWrong / logRight | | | |

> Số tham khảo của người soạn (JDK 21.0.10 HotSpot, Windows 11, laptop đang chạy việc khác — sai số khá rộng):
>
> ```text
> == 1. Dead-code: hàm mix() trong vòng lặp tự viết (5 lần, 50 triệu vòng mỗi lần)
>    lần 1: bỏ kết quả =  0.055 ns/op   dùng kết quả =  2.182 ns/op
>    lần 3: bỏ kết quả =  0.023 ns/op   dùng kết quả =  1.995 ns/op
>    lần 5: bỏ kết quả =  0.022 ns/op   dùng kết quả =  2.002 ns/op
> == 2. Warmup: StringBuilder nối 1.000 phần tử
>    lần đầu: 784.2 µs   sau warmup: 7.8 µs   (chênh 101 lần)
>
> Benchmark                            Mode  Cnt  Score   Error  Units
> DeadCodeBenchmark.baseline           avgt    5  0.437 ± 0.090  ns/op
> DeadCodeBenchmark.mixWrong           avgt    5  0.407 ± 0.058  ns/op
> DeadCodeBenchmark.mixConstantFolded  avgt    5  0.428 ± 0.045  ns/op
> DeadCodeBenchmark.mixRight           avgt    5  2.281 ± 0.302  ns/op
> DeadCodeBenchmark.mixBlackhole       avgt    5  2.212 ± 0.406  ns/op
> DeadCodeBenchmark.logWrong           avgt    5  7.547 ± 0.526  ns/op
> DeadCodeBenchmark.logRight           avgt    5  6.815 ± 0.907  ns/op
>
> StringConcatBenchmark.builder                10  avgt    5       84.574 ±    18.124  ns/op
> StringConcatBenchmark.builder               100  avgt    5      684.135 ±   119.880  ns/op
> StringConcatBenchmark.builder              1000  avgt    5     7513.418 ±  1033.132  ns/op
> StringConcatBenchmark.builderPresized      1000  avgt    5     7439.818 ±  1017.532  ns/op
> StringConcatBenchmark.join                 1000  avgt    5     9460.120 ±  1645.280  ns/op
> StringConcatBenchmark.plusInLoop             10  avgt    5      304.159 ±   283.685  ns/op
> StringConcatBenchmark.plusInLoop            100  avgt    5    12202.914 ±  6229.925  ns/op
> StringConcatBenchmark.plusInLoop           1000  avgt    5  1049154.377 ± 77388.466  ns/op
> StringConcatBenchmark.streamJoining        1000  avgt    5    15353.211 ±  2616.966  ns/op
> ```
>
> Bảng đầy đủ ở README §4.2. Lời giải E7 (forks=0, trong JUnit): `plusInLoop = 1.411.057 ns/op, builder = 8.731 ns/op`.

## 5. Giải thích kết quả

- **0,022 ns/op** là ~1/10 chu kỳ CPU: vòng lặp đã bị xóa (README §3.3). Vòng lặp "dùng kết quả" 2,0ns gần với JMH `mixRight` 2,28ns — nhưng bạn chỉ biết điều đó vì đã có JMH để so.
- **`mixWrong` ≈ `mixConstantFolded` ≈ `baseline`**: một cái bị DCE, một cái bị tính sẵn. **`logWrong` ≠ `baseline`**: `Math.log` là intrinsic stub nên C2 không xóa — kết quả phụ thuộc JIT; JMH sample gốc trên JDK cũ cho kết quả khác. Không đoán, phải đo.
- **`plusInLoop` bậc hai:** ×10 size → ×40 (10→100) và ×86 (100→1000). Mỗi `+=` copy toàn bộ chuỗi hiện có.
- **Sai số rộng** (`plusInLoop` size 10: ±93%) là dấu hiệu máy nhiễu — đừng kết luận từ những dòng đó. Chạy lại với `-f 3` trên máy yên tĩnh.

## 6. Biến thể để tự khám phá

- `-p size=1000 -f 3`: sai số giảm bao nhiêu khi thêm fork?
- Thêm benchmark `plusExpression`: `return a + "," + b + "," + c;` với 3 field — so với `StringBuilder` viết tay (JEP 280).
- Chạy `StringConcat` với `-jvmArgsAppend -XX:-UseCompactStrings`: allocation đổi thế nào? (Mỗi ký tự thành 2 byte.)
- Chạy `CounterContention -t 1`, `-t 4`, `-t 16` (bài E8).

## 7. Dọn dẹp

```bash
mvn -q clean
```
