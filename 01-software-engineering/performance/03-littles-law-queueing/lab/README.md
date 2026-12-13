# PERF-03 · Lab — Đường cong utilization–latency và hàng đợi ẩn

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) latency M/M/1 tăng phi tuyến theo utilization (ρ 0,7 → 0,9: W gấp 3); (2) Little's Law khớp với `L` đo độc lập; (3) 10.000 request qua thread pool 200 + DB pool 20 xếp hàng ở đâu, và vì sao tăng thread không giúp gì.
> **Thời lượng:** ~40 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Không cần Docker, không thư viện ngoài JUnit/AssertJ. Mô phỏng bằng **thời gian ảo**, seed cố định → kết quả tất định trên mọi máy, chạy trong vài giây. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001` trước.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml
├── src/main/java/lab/performance/queueing/
│   ├── MM1Simulator.java            # M/M/1: W, p99, L đo bằng tích phân, λ·W
│   ├── HiddenQueues.java            # 10.000 request → T thread → C connection
│   └── QueueingLabRunner.java       # in hai bảng
├── src/test/java/lab/performance/queueing/
│   └── QueueingLabTest.java         # 3 test
└── solutions/lab/performance/queueing/solutions/
    ├── ThreadSizingSolutionTest.java   # E6
    └── SharedQueueSolutionTest.java    # E7
```

## 2. Chạy

```bash
mvn -B verify                              # 5 test, vài giây
mvn -B -q -DskipTests verify exec:java     # in bảng
```

## 3. Các bước thí nghiệm

### Bước 1 — Đường cong utilization–latency
- `MM1Simulator.simulate(ρ, S=10ms, n, seed)`: đến Poisson, phục vụ mũ, FIFO một server. Bỏ 10% mẫu đầu (hệ chưa ổn định).
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`): W ở ρ = 0,7 và 0,9 là bao nhiêu ms? p99 ở 0,9?
- Quan sát cột `W đo` vs `W lý thuyết`, và cột `p99`. Copy bảng vào Excel, vẽ W theo ρ.

### Bước 2 — Little's Law
- `L đo` được tính bằng **tích phân** số request có mặt theo thời gian — không dùng công thức. `λ·W` tính từ λ và W đo riêng.
- **Dự đoán:** hai cột khớp đến đâu ở ρ = 0,99 (hệ rất dao động)?

### Bước 3 — 10.000 request: hàng đợi nằm ở đâu
- `HiddenQueues.simulate(10_000, threads, conns, cpu=2ms, db=10ms)`. Tất cả request đến lúc t = 0.
- **Dự đoán** cho từng cấu hình (200/20, 1000/20, 200/40, 20/20): thời gian xong hết, req/s, đỉnh chờ thread, đỉnh chờ connection.
- Quan sát: cấu hình nào đổi throughput? Cấu hình nào chỉ dời hàng đợi?

### Bước 4 — Đổi một biến
- Đổi `db` từ 10ms thành 5ms (tối ưu query) với 200/20. Dự đoán trước: throughput? (Gợi ý: Little cho DB pool.)

## 4. Kết quả của bạn

| ρ | W đo | W lý thuyết | p99 | L đo | λ·W |
| :--- | ---: | ---: | ---: | ---: | ---: |
| 0,7 | | | | | |
| 0,9 | | | | | |

| threads / conns | xong hết | req/s | đỉnh chờ thread | đỉnh chờ conn |
| :--- | ---: | ---: | ---: | ---: |
| 200 / 20 | | | | |
| 1000 / 20 | | | | |

> Số tham khảo của người soạn (JDK 21.0.10, Windows 11; thời gian ảo nên máy không ảnh hưởng):
>
> ```text
>    ρ     W đo (ms)  W lý thuyết  W/S    p99 (ms)   L đo     λ·W
>   0.30       14.3         14.3    1.4       66.2     0.43     0.43
>   0.50       20.1         20.0    2.0       93.6     1.00     1.00
>   0.70       33.6         33.4    3.4      156.8     2.35     2.35
>   0.80       50.1         50.1    5.0      231.7     4.00     4.00
>   0.90       98.7        100.1    9.9      449.6     8.87     8.87
>   0.95      202.4        200.0   20.2      973.9    19.23    19.23
>   0.99      985.5       1000.0   98.5     4945.1    97.58    97.57
>
>    threads  conns   chờ thread(avg)  chờ conn(avg)  resp(avg)  xong hết   đỉnh chờ thread  đỉnh chờ conn  req/s
>        200     20            2408ms           87ms     2507ms     5002ms              9800            180   1999
>       1000     20            2031ms          464ms     2507ms     5002ms              9000            980   1999
>        200     40            1207ms           38ms     1257ms     2502ms              9800            160   3997
>         20     20            2994ms            0ms     3006ms     6000ms              9980              0   1667
> ```
>
> Lời giải: E6 `20 thread: 1667 req/s, 24 thread: 1996 req/s, 200 thread: 1999 req/s`; E7 `hàng chung W = 28,1ms, hai hàng riêng W = 50,5ms`.

## 5. Giải thích kết quả

- **Phi tuyến:** W/S bám sát `1/(1−ρ)` (README §3.3). p99 ≈ 4,6 × W vì thời gian trong hệ M/M/1 phân phối mũ.
- **Little khớp hoàn hảo** vì nó là đẳng thức về diện tích (README §3.1) — sai lệch chỉ do cắt cửa sổ đo. Đây là lý do bạn có thể tin nó cho mọi hệ, kể cả khi không biết phân phối.
- **Hàng đợi ẩn:** throughput = trần của DB pool `20/10ms = 2.000 req/s` ở mọi cấu hình có ≥ 24 thread. Thêm thread chỉ đổi *nơi* chờ: 180 → 980 thread chờ connection, response trung bình y nguyên 2.507ms. Chỉ thêm connection (nút cổ chai) mới tăng throughput. 20 thread < 24 cần thiết → DB pool không được dùng hết (README §3.5).
- **Resp avg ≈ 2,5 giây** dù mỗi request chỉ cần 12ms — gần như toàn bộ là chờ. Metric "thời gian xử lý trong app" sẽ chỉ thấy ~100ms (12ms + chờ connection).

## 6. Biến thể để tự khám phá

- Thay phân phối phục vụ mũ bằng hằng số (M/D/1) — W giảm bao nhiêu? So với công thức Kingman (`Cs = 0`).
- Cho request đến theo cụm (10 request cùng lúc mỗi 10 khoảng) ở cùng λ — đuôi tệ hơn bao nhiêu?
- `HiddenQueues` với request đến đều 2.500 req/s thay vì burst — hệ không ổn định: in độ dài hàng đợi theo thời gian.

## 7. Dọn dẹp

```bash
mvn -q clean
```
