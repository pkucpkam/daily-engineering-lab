# CONC-08 · Lab — Virtual Threads vs Platform Threads

> **Mục tiêu:** Đo thực tế tốc độ vượt trội của **Virtual Threads** trên **2,000 request I/O đồng thời**, kiểm chứng giới hạn thực tế khi **bị kẹt sau DB Pool = 20**, quan sát phép nhân **`ThreadLocal` gấp 10 lần**, và bắt tận mắt **stack trace Pinning** trên JDK 21 bằng **`-Djdk.tracePinnedThreads=short`**.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | **21+** | `java -version` |
| Maven | 3.9+ | `mvn -v` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven độc lập (Java 21 + JUnit 5 + AssertJ)
├── src/
│   ├── main/java/com/lab/conc/
│   │   ├── VirtualThreadBenchmarks.java           # IO 2,000 req vs DB pool(20) + CPU + ThreadLocal + Pinning
│   │   └── VtLabRunner.java                       # Runner + forked JVM chạy -Djdk.tracePinnedThreads=short
│   └── test/java/com/lab/conc/
│       └── VtLabTest.java                         # JUnit 5 kiểm chứng IO speedup, DB bottleneck & ThreadLocal x10
└── solutions/
    └── DbRateLimitedVirtualThreadService.java     # Lời giải E8: Virtual Threads + Semaphore(20) + ReentrantLock
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\DbRateLimitedVirtualThreadService.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`VtLabTest`)
- Đảm bảo **2/2 test pass**:
  - `1,000` IO request trên Virtual Threads hoàn tất nhanh hơn hẳn `Platform Pool(100)`, đồng thời số object `ThreadLocal` được tạo ra đạt đủ `1,000` vs `<= 100`.
  - Với `DB pool = 10` và `100` request x `25 ms`, Virtual Threads không vượt qua được giới hạn vật lý `200+ ms`.

### Bước 2 — Đối chiếu IO không chặn vs kẹt DB Pool (`[1]`, `[2]`, `[3]`)
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `[1] 2,000 reqs x 40ms wait (unbounded)`:
    - `Platform Pool(200)`: `432 ms` | `distinctThreads=200` | `threadLocals=200`
    - `Virtual Threads`: **`59 ms`** | `distinctThreads=2,000` | `threadLocals=2,000` (**nhanh ~7.3x!**)
  - `[2] 1,000 reqs x 20ms SQL inside DB Pool=20`:
    - `Platform(200) + DB(20)`: `1,035 ms`
    - `VirtualThreads + DB(20)`: **`1,049 ms`** *(không hề nhanh hơn khi downstream DB pool giữ trần 20!)*

### Bước 3 — Bắt Pinning bằng `-Djdk.tracePinnedThreads=short` (`[4]`)
- `VtLabRunner` tự fork một JVM con truyền cờ `-Djdk.tracePinnedThreads=short` chạy cả `synchronized` lẫn `ReentrantLock`:
  ```text
  VirtualThread[#21,vt-pinned]/runnable@ForkJoinPool-1-worker-1 reason:MONITOR
      com.lab.conc.VirtualThreadBenchmarks.lambda$triggerSynchronizedPinningVsReentrantLock$3(VirtualThreadBenchmarks.java:127) <== monitors:1
  Carrier starvation victim delay while 12 VTs pinned inside synchronized(120ms): 118 ms
  ```
- Nhánh `vt-reentrant` (dùng `ReentrantLock`) hoàn toàn không bị in log pinning!

### Bước 4 — Chạy Backpressure Solution (`solutions/`)
- Chạy `java .\solutions\DbRateLimitedVirtualThreadService.java`:
  `Handled 200 VT requests via Semaphore(20) in 176 ms | sample=ok-0@vt=true | auditedCount=200`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích được tại sao `DB Pool = 20` san bằng tốc độ của `Virtual Threads` về ngang `Platform Pool`.
- [ ] Đọc hiểu log `-Djdk.tracePinnedThreads=short` và biết cách đổi `synchronized` sang `ReentrantLock` để gỡ pinning trên JDK 21.
- [ ] Chứng minh được vì sao không tạo fixed pool cho VT và phải dè chừng `ThreadLocal`.
