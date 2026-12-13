# PERF-02 · Lab — Hai load generator, một service

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) cùng một service, closed-loop generator báo p99 = **1ms** còn open-loop báo p99 = **411ms**; (2) `recordValueWithExpectedInterval` kéo số closed loop về gần sự thật; (3) fan-out 10 backend biến p99.9 của backend thành p99 của request.
> **Thời lượng:** ~30 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Không cần Docker. Lab dùng **thời gian ảo** (µs) để mô phỏng server và load generator — kết quả tất định, giống nhau trên mọi máy, chạy xong trong < 1 giây. Trên Windows nếu tiếng Việt hiện thành `?`, chạy `chcp 65001` trước (PowerShell/cmd) — chỉ là hiển thị, không ảnh hưởng số đo.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml                                        # HdrHistogram 2.2.2, JUnit 5, AssertJ
├── src/main/java/lab/performance/latency/
│   ├── StallingService.java                       # server FIFO 1ms/request, đứng hình 500ms mỗi 10s
│   ├── LoadGenerators.java                        # closedLoop / closedLoopCorrected / openLoop
│   ├── FanOut.java                                # max của N backend độc lập
│   └── LatencyLabRunner.java                      # in bảng so sánh
├── src/test/java/lab/performance/latency/
│   └── LatencyLabTest.java                        # 4 test
└── solutions/lab/performance/latency/solutions/
    ├── PercentileMergeSolutionTest.java           # E6
    └── HedgedRequestSolutionTest.java             # E7
```

## 2. Chạy

```bash
mvn -B verify                              # 6 test (lab + solutions), vài giây
mvn -B -q -DskipTests verify exec:java     # in bảng kết quả
```

## 3. Các bước thí nghiệm

### Bước 1 — Closed loop
- Đọc `LoadGenerators.closedLoop`: `actualSend = max(scheduled, prevDone)`, latency đo từ `actualSend`.
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`): server đứng hình 5% thời gian. p99 mà closed loop báo là bao nhiêu? Max?
- Quan sát dòng `closed loop (CO)`.

### Bước 2 — Open loop và bản sửa
- Đọc `openLoop`: latency đo từ `intended = i × interval`, bất kể server.
- **Dự đoán:** p99 của open loop nằm trong khoảng nào? Bản `closedLoopCorrected` sẽ gần cái nào hơn?
- So ba dòng: max giống nhau, p99 khác nhau — đó là chữ ký CO.

### Bước 3 — Fan-out
- Backend: 99% request 10–100ms, 1% request 100–500ms → p99 ≈ 100ms.
- **Dự đoán:** fan-out 10 có p99 bao nhiêu? p50 của fan-out 100 có vượt 100ms không?
- So dòng `1 backend` (cột p99.9) với dòng `fan-out N=10` (cột p99).

### Bước 4 — Đổi một biến (bài E8)
- Đổi `STALL_US` thành `2_000_000`, rồi đổi `INTERVAL_US` thành `50_000`. Dự đoán trước, chạy, ghi bảng.

## 4. Kết quả của bạn

| Generator | n | p50 | p99 | p99.9 | max |
| :--- | ---: | ---: | ---: | ---: | ---: |
| closed loop | | | | | |
| closed + correction | | | | | |
| open loop | | | | | |

> Số tham khảo của người soạn (JDK 21.0.10, Windows 11; mô phỏng thời gian ảo nên máy không ảnh hưởng):
>
> ```text
> closed loop (CO)             n= 12000  avg=  1.46  p50= 1.00  p90= 1.00  p99=   1.00  p99.9=   1.00  max= 501.25 (ms)
> closed loop + CO correction  n= 12539  avg= 12.18  p50= 1.00  p90= 1.00  p99= 391.17  p99.9= 491.01  max= 501.25
> open loop (intended start)   n= 12000  avg= 13.96  p50= 1.00  p90= 1.00  p99= 411.14  p99.9= 492.03  max= 501.25
>
> 1 backend (tham chiếu)       n=100000  avg= 57.44  p50= 55.49  p90=  91.90  p99=  99.97  p99.9= 462.34  max= 499.97
> fan-out N=10                 n=100000  avg=112.30  p50= 94.91  p90= 100.03  p99= 458.75  p99.9= 496.90  max= 499.97
> fan-out N=100                n= 20000  avg=247.79  p50=226.56  p90= 456.96  p99= 496.13  p99.9= 499.71  max= 499.97
> ```
>
> Lời giải: E6 `avg(p99 từng pod) = 215,0ms`, `p99 gộp = 800,3ms`; E7 fan-out 10 p99 `463ms → 189ms` với `1,00%` lời gọi thêm.

## 5. Giải thích kết quả

- **Closed loop p99 = 1ms:** 11 pause × 1 mẫu = 11 mẫu xấu / 12.000 = 0,09% < 1%. Các request "bù" sau pause đều nhanh (README §3.3).
- **Open loop p99 = 411ms:** mỗi pause có ~50 request đến trong lúc dừng + vài request xả hàng → ~5% request chậm, latency trải đều 0–500ms → p99 ở khoảng `500 × (1 − 1/5) ≈ 400ms`.
- **Correction ≈ open:** HdrHistogram bù 49 mẫu cho mỗi mẫu 500ms; `n` tăng thêm 539 mẫu (≈ 11 × 49).
- **Fan-out 10:** p99 = 459ms ≈ p99.9 của backend (462ms); p90 = 100ms ≈ p99 của backend (README §3.5). Fan-out 100: p50 = 227ms — hơn nửa số request dính đuôi.

## 6. Biến thể để tự khám phá

- Thêm `stallEveryUs` ngẫu nhiên (pause không đều) — correction còn chính xác không?
- Closed loop với **nhiều** thread (mô phỏng 20 thread đồng thời): CO giảm bao nhiêu? (Gợi ý: mỗi thread ghi tối đa 1 mẫu/pause.)
- Fan-out với đuôi **tương quan**: tất cả backend cùng chậm khi một biến ngẫu nhiên chung "GC" xảy ra — p99 fan-out thay đổi thế nào?

## 7. Dọn dẹp

```bash
mvn -q clean
```
