# CONC-04 · Lab — Thread Pool Internals

> **Mục tiêu:** Trực quan hóa từng bước chuyển trạng thái của **`ThreadPoolExecutor`** (`core -> queue -> max -> reject`), chứng minh tận mắt vì sao `core=10, max=100, LinkedBlockingQueue` không bao giờ tạo thread #11, test đủ 4 **Rejection Policies**, và đo hiệu năng sizing **CPU-bound** vs **IO-bound bị chặn bởi DB Pool**.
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
│   │   ├── ThreadPoolBehaviorVisualizer.java      # Trace queue/pool transition & 4 Rejection Policies
│   │   ├── PoolSizingSimulator.java               # Benchmark CPU-bound vs IO-bound (DB pool capped)
│   │   └── ThreadPoolLabRunner.java               # Runner thực nghiệm
│   └── test/java/com/lab/conc/
│       └── ThreadPoolLabTest.java                 # JUnit 5 kiểm chứng queue/scale/reject behavior
└── solutions/
    └── BoundedGracefulShutdownExecutor.java       # Lời giải E8: Bounded Pool + CallerRuns metric + 2-phase shutdown
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\BoundedGracefulShutdownExecutor.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`ThreadPoolLabTest`)
- Đảm bảo **3/3 test pass** kiểm tra:
  - Unbounded `LinkedBlockingQueue` (`core=10, max=100`) chỉ dừng ở `largestPoolSize=10`.
  - Bounded `ArrayBlockingQueue(4)` (`core=2, max=5`) lấp đầy queue trước khi tăng lên `5`, rồi reject từ task `#10`.
  - `CallerRunsPolicy` chạy trên caller thread và `Discard`/`DiscardOldest` làm `submit().get()` timeout!

### Bước 2 — Quan sát Timeline Trạng thái & 4 Rejection Policies (`[1]`, `[2]`, `[3]`)
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Ở thí nghiệm `[2]` (`core=2, max=5, queue=4`), task số mấy làm `poolSize` bắt đầu tăng lên `3`?
  2. Khi dùng `DiscardOldestPolicy`, task nào bị mất — task `#2` đang chờ trong queue hay task `#3` mới gọi `submit()`?
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `[1]`: `after task #35 -> poolSize=10, active=10, queue=25, largestPool=10 [ACCEPTED]`
  - `[2]`: `#01..#02 -> pool=1..2, queue=0` | `#03..#06 -> pool=2, queue=1..4` | `#07..#09 -> pool=3..5, queue=4` | `#10..#12 -> [REJECTED]`
  - `[3]`: `CallerRunsPolicy` thực thi trên `com.lab.conc.ThreadPoolLabRunner.main()`; `DiscardPolicy` & `DiscardOldestPolicy` đều kích hoạt timeout hang trap ở `.get(80ms)`!

### Bước 3 — Đối chiếu Sizing CPU-bound & IO-bound bị DB Pool chặn (`[4]`, `[5]`)
- Kết quả tham chiếu:
  - **CPU-bound (48 tasks):** `2T: 112ms` · `6T: 37ms` · **`12T: 22ms`** · `48T: 23ms` · `96T: 27ms`.
  - **IO-bound (60 tasks x 20ms, DB pool=10):** `4T: 311ms` · **`10T: 124ms`** · `30T: 123ms` · `60T: 125ms` *(vượt quá kích thước DB pool = 0% tăng tốc!)*.

### Bước 4 — Chạy Production Pool Solution (`solutions/`)
- Chạy `java .\solutions\BoundedGracefulShutdownExecutor.java`:
  `Completed tasks=14 | largestPoolSize=4 | backpressureHits=2 | ranOnMainThread=2`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Đọc ngay được cấu hình sai khi thấy `core < max` đi cùng `new LinkedBlockingQueue<>()`.
- [ ] Giải thích được tại sao không dùng `CallerRunsPolicy` trên Tomcat NIO / Netty EventLoop.
- [ ] Định cỡ đúng app worker pool dựa theo cả $W/C$ lẫn giới hạn HikariCP pool ở downstream DB.
