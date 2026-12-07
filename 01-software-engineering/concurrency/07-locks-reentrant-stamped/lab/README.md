# CONC-07 · Lab — ReentrantLock, ReadWriteLock, StampedLock

> **Mục tiêu:** Tự tay đo tốc độ thực tế của **3 cơ chế khóa trên Cache đọc nhiều ghi ít** (`synchronized` vs `ReentrantReadWriteLock` vs `StampedLock` optimistic read), đo **"thuế" Fairness FIFO** của `ReentrantLock`, thử `tryLock(timeout)` và mẫu **Lock Upgrade** với `StampedLock`.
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
│   │   ├── ReadHeavyCacheBenchmark.java           # So sánh synchronized/RWLock/StampedLock + Fairness + DualCondition
│   │   └── LocksLabRunner.java                      # Runner thực nghiệm toàn bộ các bài đo
│   └── test/java/com/lab/conc/
│       └── LocksLabTest.java                      # JUnit 5 kiểm chứng Stamped, tryLock, Non-reentrancy, Condition
└── solutions/
    └── StampedGeoPointCache.java                  # Lời giải E8: StampedLock optimistic read + tryConvertToWriteLock
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\StampedGeoPointCache.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`LocksLabTest`)
- Đảm bảo **4/4 test pass** chứng minh `StampedOptimisticCache` không bao giờ đọc rách giá trị `(a != b)` dưới tranh chấp ghi, `tryWriteLock()` trả `0L` khi đang giữ `writeLock`, `tryLock(25ms)` thoát an toàn, và `DualConditionBoundedQueue` chạy thông suốt.

### Bước 2 — Benchmark 3 cơ chế khóa trên Cache đọc nhiều ghi ít (`[1]`, `[2]`)
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Ở kịch bản `12 readers` chỉ đọc 2 biến `long`, `ReentrantReadWriteLock` sẽ nhanh hơn hay **chậm hơn** `synchronized`? Tại sao?
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `[1] 11 readers x 300k + 1 writer x 20k`:
    - `synchronized`: `75 ms`
    - `ReentrantReadWriteLock`: `589 ms`
    - `StampedLock (optimistic)`: **`27 ms`** (`optimisticHits=3,298,481`, `fallbacks=1,519` — **99.95% hits**)
  - `[2] 12 readers x 400k (0 writers)`:
    - `synchronized`: `95 ms`
    - `ReentrantReadWriteLock`: `897 ms`
    - `StampedLock (optimistic)`: **`6 ms`** (`optimisticHits=4,800,000`, `fallbacks=0`)

### Bước 3 — Đo thuế Fairness, `tryLock` & Non-Reentrant Check (`[3]`, `[4]`, `[5]`)
- Kết quả tham chiếu:
  - `[3] Fairness Tax (8T x 25k)`: `nonFair = 27 ms` vs **`fair(FIFO) = 968 ms`**
  - `[4] tryLock(30ms)` khi đang bị chiếm lock: `acquired=false`
  - `[5] StampedLock non-reentrant write`: `true`

### Bước 4 — Chạy Solution Lock Upgrade (`solutions/`)
- Chạy `java .\solutions\StampedGeoPointCache.java`:
  `Initial distance: 5.0`
  `Conditional upgrade moved=true | New distance: 10.0`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích được vì sao `ReentrantReadWriteLock` chậm ở tác vụ đọc siêu ngắn (`897 ms` vs `6 ms`).
- [ ] Vẽ lại được đủ 4 bước của Optimistic Read và chứng minh lý do phải copy sang local var trước `validate()`.
- [ ] Ghi nhớ quy tắc bất biến: `StampedLock` **không reentrant** và không hỗ trợ `Condition`.
