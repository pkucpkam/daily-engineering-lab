# PERF-05 · Lab — Tìm điểm gãy của một API bằng open model

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) knee point của API mẫu ở ~200 req/s — đúng như Little dự đoán từ `4 connection / 20ms`; (2) quá knee, open model cho p99 tăng từ 21ms lên 826ms rồi 2,4s, còn closed model cùng server báo 0 lỗi và latency tăng tuyến tính; (3) ghép số client với `db_pool_waiting` phía server; (4) từ chối sớm giữ latency cho người được phục vụ.
> **Thời lượng:** ~60 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| k6 (tùy chọn) | 0.50+ | `k6 version` — hoặc Docker image `grafana/k6` |

> Không có k6 vẫn làm được toàn bộ lab: `LoadGenerator.java` là load generator open/closed model viết bằng JDK `HttpClient`. k6 dùng cho bài E6/E7 và để quen công cụ thật. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml                                   # HdrHistogram, JUnit 5, AssertJ
├── scripts/
│   ├── find-knee.js                          # k6 ramping-arrival-rate theo bậc 50 → 260 req/s (open)
│   ├── closed-vus.js                         # k6 constant-vus (closed), VUS / THINK_SECONDS qua -e
│   ├── spike.js                              # nền 80 → 400 req/s trong 20s → nền
│   ├── soak.js                               # 140 req/s (70% knee) trong 2 giờ
│   └── watch-metrics.sh / .ps1               # in /metrics của server mỗi giây
├── src/main/java/lab/performance/load/
│   ├── SampleApi.java                        # JDK HttpServer: /api/quote, /metrics; DB pool = Semaphore(4), 20ms
│   ├── PreciseSleep.java                     # park + spin: "query 20ms" chính xác cả trên Windows
│   ├── LoadGenerator.java                    # open(rate, duration) / closed(users, duration)
│   └── LoadLabRunner.java                    # bậc open 50 → 260 req/s, rồi closed 1 → 32 VU
├── src/test/java/lab/performance/load/
│   └── LoadLabTest.java                      # 2 test
└── solutions/lab/performance/load/solutions/
    └── AdmissionControlSolutionTest.java     # E8
```

## 2. Chạy

```bash
mvn -B verify                                  # 3 test (~45 giây)
mvn -B -q -DskipTests verify exec:java         # toàn bộ bậc open + closed (~2 phút)
```

Với k6 (hai terminal):

```bash
# terminal 1 — chạy API trên cổng 8080
mvn -q compile exec:java -Dexec.mainClass=lab.performance.load.SampleApi
# terminal 2 — bắn tải + theo dõi server
k6 run -e BASE_URL=http://127.0.0.1:8080 scripts/find-knee.js
bash scripts/watch-metrics.sh          # hoặc: powershell -File scripts/watch-metrics.ps1
```

Docker Desktop (Windows/macOS): `docker run --rm -i -e BASE_URL=http://host.docker.internal:8080 grafana/k6 run - < scripts/find-knee.js`. Lưu ý `SampleApi` bind `127.0.0.1`; khi chạy k6 trong Docker hãy đổi thành `0.0.0.0` trong `SampleApi` (chỉ trên máy cá nhân).

## 3. Các bước thí nghiệm

### Bước 1 — Open model, tìm knee
- Đọc `SampleApi`: 4 permit × 20ms giữ. Tính trần bằng Little.
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`): ở 100, 190, 220, 260 req/s — achieved rate, p99, `pool chờ` là bao nhiêu?
- Chạy `LoadLabRunner`. Tìm bậc đầu tiên mà achieved < offered **và** p99 tăng vọt.

### Bước 2 — Closed model, cùng server
- **Dự đoán:** 8, 16, 32 VU không think time → throughput và p50? Có lỗi không?
- Đọc khối `Closed model`. Kiểm tra `p50 ≈ VU / throughput` (Little).

### Bước 3 — Hàng đợi ẩn
- Ở 220 và 260 req/s, `pool chờ (đỉnh)` = 60 dù có hàng nghìn request đang chờ. Chúng ở đâu? (Gợi ý: `Executors.newFixedThreadPool(64)` và [PERF-03 §3.4](../../03-littles-law-queueing/README.md).)

### Bước 4 — Từ chối sớm (bài E8)
- `mvn -B verify` in hai dòng `260 req/s — ...` của `AdmissionControlSolutionTest`. So p99 request thành công.

### Bước 5 (tùy chọn) — k6: spike và hồi phục
- Chạy `scripts/spike.js` + `watch-metrics`. Sau khi spike kết thúc, bao lâu `db_pool_waiting` về 0 và p99 về mức nền? Tính bằng tay: dồn bao nhiêu request trong 20 giây spike, xả với tốc độ dư `200 − 80 = 120 req/s` mất bao lâu?

## 4. Kết quả của bạn

| Offered (req/s) | Achieved | p50 | p99 | lỗi | pool chờ |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | | | | | |
| 190 | | | | | |
| 220 | | | | | |
| 260 | | | | | |

> Số tham khảo của người soạn (JDK 21.0.10, Windows 11, 12 logical CPU; generator và API cùng máy, mỗi bậc 8 giây):
>
> ```text
> == Open model, tăng dần arrival rate (mỗi bậc 8s). Trần lý thuyết: 4 conn / 20ms = 200 req/s
> open 50 req/s      đạt   50.0 req/s  ok=   400  lỗi=    0  p50=    21.7ms  p99=    22.9ms  pool chờ (đỉnh)=  0
> open 100 req/s     đạt   99.9 req/s  ok=   800  lỗi=    0  p50=    21.3ms  p99=    21.9ms  pool chờ (đỉnh)=  0
> open 150 req/s     đạt  149.7 req/s  ok=  1201  lỗi=    0  p50=    21.0ms  p99=    21.4ms  pool chờ (đỉnh)=  0
> open 175 req/s     đạt  174.7 req/s  ok=  1401  lỗi=    0  p50=    20.8ms  p99=    21.3ms  pool chờ (đỉnh)=  0
> open 190 req/s     đạt  189.6 req/s  ok=  1521  lỗi=    0  p50=    20.8ms  p99=    21.2ms  pool chờ (đỉnh)=  0
> open 200 req/s     đạt  199.3 req/s  ok=  1600  lỗi=    0  p50=    26.4ms  p99=    32.7ms  pool chờ (đỉnh)=  2
> open 220 req/s     đạt  199.3 req/s  ok=  1761  lỗi=    0  p50=   427.3ms  p99=   825.9ms  pool chờ (đỉnh)= 60
> open 260 req/s     đạt  199.1 req/s  ok=  2081  lỗi=    0  p50=  1228.8ms  p99=  2422.8ms  pool chờ (đỉnh)= 60
>
> == Closed model, tăng số VU (không think time)
> closed 1 VU        đạt   47.6 req/s  lỗi=0  p50=  21.0ms  p99=  21.9ms
> closed 4 VU        đạt  191.0 req/s  lỗi=0  p50=  20.9ms  p99=  22.1ms
> closed 8 VU        đạt  199.5 req/s  lỗi=0  p50=  40.1ms  p99=  40.9ms  pool chờ (đỉnh)=  3
> closed 16 VU       đạt  199.5 req/s  lỗi=0  p50=  80.2ms  p99=  80.6ms  pool chờ (đỉnh)= 10
> closed 32 VU       đạt  199.5 req/s  lỗi=0  p50= 160.4ms  p99= 160.8ms  pool chờ (đỉnh)= 24
>
> E8 — 260 req/s, 5 giây:
>   không giới hạn:   đạt 199 req/s, lỗi 0,   p99 thành công 1525ms
>   maxInflight 44:   đạt 199 req/s, lỗi 263, p99 thành công 221ms
> ```
>
> Ghi chú trung thực: bản đầu của lab dùng `parkNanos(20ms)` và trên Windows nó ngủ **~31ms** (timer hệ điều hành 15,6ms) → trần thật chỉ ~129 req/s, knee tụt về ~130. `PreciseSleep` sửa điều đó. Bài học: trần tính bằng Little chỉ đúng khi bạn **đo** service time thật, không giả định.

## 5. Giải thích kết quả

- **Knee ≈ 200 req/s** đúng bằng `4 / 20ms` (README §3.4). Ở 190 req/s (ρ = 0,95) p99 vẫn 21ms vì arrival rate của generator **đều đặn** (không Poisson) và service time gần như hằng số — hệ D/D/c gần như không xếp hàng (Kingman: `Ca ≈ Cs ≈ 0`, [PERF-03 §3.3](../../03-littles-law-queueing/README.md)). Tải thật dồn cục hơn nên knee "mềm" và sớm hơn.
- **Quá knee:** dư `220 − 200 = 20 req/s` → hàng đợi tăng 20 request mỗi giây → sau 8 giây ~160 request chờ, mỗi request chờ `160 / 200 = 0,8s` — khớp p99 826ms. Ở 260: dư 60/s × 8s = 480 → ~2,4s. Latency phụ thuộc **thời gian test** — bậc dài hơn, số còn tệ hơn.
- **Closed model:** p50 = `VU / 199,5` gần như tuyệt đối; 0 lỗi ở mọi mức. Nó đo đúng trần throughput, nhưng không bao giờ tạo ra hàng đợi vô hạn như người dùng thật.
- **Pool chờ kẹt ở 60:** chỉ có 64 worker thread; 4 đang dùng DB, 60 chờ semaphore. Hàng nghìn request còn lại nằm trong `LinkedBlockingQueue` vô hạn của executor — **không có trên `/metrics`**. Đó là "hàng đợi ẩn" trong thực tế.

## 6. Biến thể để tự khám phá

- Đổi DB pool thành 8 permit: knee dời tới đâu? Rồi đổi worker thread thành 8 (bằng số permit): chuyện gì xảy ra với knee? (Gợi ý: CPU 0,2ms + chờ.)
- Chạy `closed-vus.js` với `THINK_SECONDS=1` và `VUS=200`: throughput dự đoán bằng `X = N/(R+Z)`?
- Thêm `dropped_iterations: ['count==0']` vào thresholds của `find-knee.js`, giảm `maxVUs` xuống 20 và chạy lại — k6 báo gì?

## 7. Dọn dẹp

```bash
mvn -q clean
# dừng SampleApi: Ctrl+C
```
