# CONC-09 · Lab — Deadlock, Livelock, Starvation

> **Mục tiêu:** Tự tay tái hiện **Deadlock chuyển tiền `A <-> B`** và chụp bằng chứng thật bằng **`jstack`**, áp dụng **Canonical Lock Ordering** sửa triệt để trong `6 ms`, tái hiện **Livelock 0% tiến triển (`jmxDeadlocked == null`)** rồi phá vỡ bằng **Random Jitter**, và đo ảnh hưởng của `fair = true/false`.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ (có `jstack`) | `jstack -h` |
| Maven | 3.9+ | `mvn -v` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven độc lập (Java 21 + JUnit 5 + AssertJ)
├── src/
│   ├── main/java/com/lab/conc/
│   │   ├── AccountTransferAndHazards.java         # Deadlock probe + Lock Ordering + Jitter + Livelock + Starvation
│   │   └── DeadlockLabRunner.java                 # Fork JVM bắt jstack deadlock + chạy đủ 4 bài thử
│   └── test/java/com/lab/conc/
│       └── DeadlockLabTest.java                   # JUnit 5 kiểm chứng Lock Ordering, Tie-breaker, Livelock, Jitter
└── solutions/
    └── BankTransferOrderedAndTimed.java           # Lời giải E8: Lock Ordering 3 lớp + tryLock Jitter
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\BankTransferOrderedAndTimed.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`DeadlockLabTest`)
- Đảm bảo **4/4 test pass** chứng minh `Lock Ordering` bảo toàn tổng tiền qua 10,000 giao dịch chéo, `Tie-breaker` xử lý an toàn trường hợp trùng ID, `Lockstep Livelock` đạt `0` thành công với `findDeadlockedThreads == null`, và `tryLock + Jitter` không deadlock.

### Bước 2 — Bắt Deadlock thật bằng `jstack` (`[1]`) & Sửa bằng Lock Ordering (`[2]`)
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `[1] jstack` trên forked JVM bắt trọn chu trình `transfer-A-to-B` $\leftrightarrow$ `transfer-B-to-A`: **`Found 1 deadlock.`**.
  - `[2] Lock Ordering Fix`: `20,000 mutual A<->B transfers in 6 ms | A=100000, B=100000, Sum=200000`.

### Bước 3 — Tái hiện Livelock & Phá đối xứng bằng Random Jitter (`[3]`, `[4]`)
- Kết quả tham chiếu:
  - `[3a] Naive Lockstep tryLock() Livelock (250 rounds)`: `completed=0, failedCollisions=500, jmxDeadlocked=null (threads active!)`
  - `[3b] tryLock + Random Jitter Backoff`: `transferSucceeded=true`
  - `[4] Waiter Lock Acquisitions in 120ms`: `nonFair=460941 | fair(FIFO)=44205`

### Bước 4 — Chạy Transfer Solution (`solutions/`)
- Chạy `java .\solutions\BankTransferOrderedAndTimed.java`:
  `Ordered + Timed Jitter result: A=9000, B=11000, sum=20000, timedOk=true`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Đọc đúng vòng tròn chờ `<0x...>` trong đoạn `jstack` của deadlock `A <-> B`.
- [ ] Cài được chính xác Lock Ordering 3 tầng (`id` $\to$ `identityHashCode` $\to$ `TIE_LOCK`).
- [ ] Phân biệt được Livelock với Deadlock khi nhìn Thread Dump và chỉ số CPU.
