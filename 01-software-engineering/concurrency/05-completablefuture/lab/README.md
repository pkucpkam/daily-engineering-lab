# CONC-05 · Lab — CompletableFuture & async composition

> **Mục tiêu:** Tự tay chạy pipeline **gọi song song 3 microservice** bằng `CompletableFuture` (`thenCompose`, `thenApply`, `thenCombine`, `allOf`, `anyOf`) có **timeout & fallback**, đo thực tế cảnh báo **`ForkJoinPool.commonPool()` bị tắc vì IO**, chứng kiến **exception bị nuốt im lặng**, và đối chiếu với cách viết **Java 7 `Future` + `ExecutorCompletionService`**.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven độc lập (Java 21 + JUnit 5 + AssertJ)
├── src/
│   ├── main/java/com/lab/conc/
│   │   ├── ParallelOrderAggregator.java           # 3-service fan-out + timeout/fallback + anyOf race
│   │   ├── CommonPoolStarvationAndSwallowDemo.java # commonPool IO starvation + silent exception swallow
│   │   └── CfLabRunner.java                       # Runner thực nghiệm
│   └── test/java/com/lab/conc/
│       └── CfLabTest.java                         # JUnit 5 kiểm chứng pipeline, starvation & exception
└── solutions/
    └── Java7CompletionServiceComparison.java      # Legacy Corner (E8): Java 7 Future budget + CompletionService
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy mẫu so sánh Java 7 độc lập:
java .\solutions\Java7CompletionServiceComparison.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`CfLabTest`)
- Đảm bảo **4/4 test pass** xác nhận:
  - Pipeline song song 3 service chạy nhanh hơn tổng tuần tự và fallback chính xác khi Pricing fail / Fraud quá hạn `80 ms`.
  - `anyOf` lấy ngay kết quả replica nhanh hơn (`replica-vn`).
  - Blocking IO trên `commonPool` kéo chậm tác vụ nhanh kế tiếp, còn dedicated IO pool giữ `0 ms`.
  - Fire-and-forget exception không chạm `UncaughtExceptionHandler`.

### Bước 2 — Quan sát Fan-out 3 Service & Degradation (`[1a]`, `[1b]`, `[1c]`)
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Tổng độ trễ tuần tự 3 service là `60 + 70 + 50 = 180 ms`. Nếu chạy song song trên `ioPool` và đặt `completeOnTimeout(80 ms)` khi Fraud bị treo `220 ms`, tổng thời gian tối đa sẽ quanh mức bao nhiêu ms?
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `[1a] Healthy parallel 3-service (seq=180ms)` -> `wallClockMs=84`
  - `[1b] Degraded (Pricing 503 + Fraud >80ms)` -> `wallClockMs=80`, `source=cached-fallback:Pricing upstream HTTP 503`, `fraud=REVIEW_FALLBACK` (`fromFallback=true`)
  - `[1c] anyOf replica race (90ms vs 20ms)` -> `winner: replica-vn`

### Bước 3 — Chứng kiến `commonPool` Starvation & Silent Exception Swallow (`[2]`, `[3]`)
- Kết quả tham chiếu:
  - `[2]`: `commonPool parallelism=11 | fast task on dedicated IO pool=0 ms | fast task on STARVED commonPool=155 ms`
  - `[3]`: `fireAndForgetReachedUncaughtHandler=false, fireAndForgetCompletedExceptionally=true, whenCompletePreservedException=true, exceptionallyFallbackValue=fallback:downstream-down`

### Bước 4 — So sánh với Legacy Java 7 (`solutions/`)
- Chạy `java .\solutions\Java7CompletionServiceComparison.java`:
  - `Java 7 Future result -> INV:OK | PRICE:240 | FRAUD:TIMEOUT_FALLBACK`
  - `Java 7 ExecutorCompletionService first-done -> region-vn`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích rõ khi nào dùng `thenApply` vs `thenCompose` vs `thenCombine`.
- [ ] Chỉ ra đủ 3 rủi ro khi đẩy blocking IO vào `ForkJoinPool.commonPool()`.
- [ ] Kiểm tra được mọi chuỗi `CompletableFuture` xem đã gắn executor riêng và xử lý/log ngoại lệ ở điểm cuối chưa.
