# CONC-06 · Lab — ConcurrentHashMap internals

> **Mục tiêu:** Đo thực tế độ chênh tốc độ giữa **`ConcurrentHashMap`** và **`Collections.synchronizedMap`**, tái hiện **lỗi đệ quy `computeIfAbsent`** (`"Aa"` vs `"BB"`), bắt tận tay **Deadlock chéo trên `ReservationNode` ngay ở JDK 21**, và chạy mẫu **Single-Flight Async Cache**.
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
│   │   ├── ChmBenchmarkAndPitfalls.java           # Benchmark CHM vs synchronizedMap + 2 kiểu bẫy computeIfAbsent
│   │   └── ChmLabRunner.java                      # Runner thực nghiệm + forked cyclic deadlock probe
│   └── test/java/com/lab/conc/
│       └── ChmLabTest.java                        # JUnit 5 kiểm chứng đệ quy, null rejection & benchmark
└── solutions/
    └── SingleFlightCachePattern.java              # Lời giải E8: Single-flight CompletableFuture tránh giữ bin lock
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\SingleFlightCachePattern.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`ChmLabTest`)
- Đảm bảo **3/3 test pass**:
  - `"Aa"` và `"BB"` có cùng `hashCode = 2112`, gọi lồng nhau trong `computeIfAbsent` ném `IllegalStateException: Recursive update`.
  - `put(null, v)`, `put(k, null)`, `get(null)` đều ném `NullPointerException`.

### Bước 2 — Benchmark `ConcurrentHashMap` vs `Collections.synchronizedMap` (`[1]`)
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Ở kịch bản **100% Read** (12 threads x 250k = `3,000,000` ops), bạn đoán CHM nhanh hơn `synchronizedMap` khoảng mấy lần?
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `100% Read` (12T): `synchronizedMap = 168 ms` vs `ConcurrentHashMap = 52 ms` (**~3.2x nhanh hơn**)
  - `90% Read / 10% Write` (12T): `synchronizedMap = 189 ms` vs `ConcurrentHashMap = 37 ms` (**~5.1x nhanh hơn**)

### Bước 3 — Tái hiện 2 bẫy `computeIfAbsent` & Null Semantics (`[2]`, `[3]`, `[4]`)
- Kết quả tham chiếu:
  - `[2]` Same-thread `"Aa"` $\to$ `"BB"`: `hash("Aa")=2112, hash("BB")=2112 -> IllegalStateException: Recursive update`
  - `[3]` Cross-thread `"KEY-ALPHA"` $\leftrightarrow$ `"KEY-BETA"` (forked JVM):
    `Deadlocked threads detected: 2 | chm-dl-1 [BLOCKED] lock=java.util.concurrent.ConcurrentHashMap$ReservationNode@... | chm-dl-2 [BLOCKED] lock=java.util.concurrent.ConcurrentHashMap$ReservationNode@...`
  - `[4]` Null checks: `put(null, v)->NullPointerException | put(k, null)->NullPointerException | size=1 | mappingCount=1`

### Bước 4 — Chạy Single-Flight Async Cache Solution (`solutions/`)
- Chạy `java .\solutions\SingleFlightCachePattern.java`:
  `Resolved value: value(RATE-USD)#1 | Concurrent callers=12 | Upstream DB calls executed=1`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích được vì sao ngay cả `100% Read`, `synchronizedMap` vẫn chậm hơn hẳn `ConcurrentHashMap`.
- [ ] Chỉ ra được sự khác nhau giữa lỗi đệ quy 1 thread (`IllegalStateException`) và Deadlock chéo 2 thread trên `ReservationNode`.
- [ ] Lý giải trôi chảy vì sao CHM cấm tuyệt đối `null` key/value.
