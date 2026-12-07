# CONC-03 · Lab — CAS, Atomic* & LongAdder

> **Mục tiêu:** Đo bằng **JMH thật** sự đảo chiều ngoạn mục giữa `AtomicLong` và `LongAdder` ở **1 / 8 / 32 thread**, đếm số lượt **CAS spin retry** thực tế dưới contention, và tận mắt chứng kiến **ABA corruption** trên Treiber Stack được vá triệt để bằng `AtomicStampedReference`.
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
├── pom.xml                                        # Maven độc lập (Java 21 + JMH 1.37)
├── src/
│   ├── main/java/com/lab/conc/
│   │   ├── CasCounterAndStackDemo.java            # CAS spin counter + Treiber Stack ABA vs Stamped fix
│   │   ├── CounterJmhBenchmark.java               # JMH @Benchmark: AtomicLong vs LongAdder vs synchronized
│   │   └── CasLabRunner.java                      # Chạy toàn bộ demo & JMH với 1, 8, 32 thread
│   └── test/java/com/lab/conc/
│       └── CasLabTest.java                        # JUnit 5 kiểm chứng CAS, ABA & Stamped fix
└── solutions/
    └── AtomicReferenceCacheAndCasRetry.java       # Lời giải E8: Snapshot bất biến + đo CAS lambda retry
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
# Lần đầu cần mạng để tải JMH 1.37 (nếu chưa có trong ~/.m2), sau đó dùng -o offline:
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập bằng Java 21 source launcher:
java .\solutions\AtomicReferenceCacheAndCasRetry.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`CasLabTest`)
- Kiểm tra `mvn -o -B verify` chạy đủ **3/3 test pass** (`casSpinCounterIsExactUnderHighContention`, `naiveTreiberStackCorruptsUnderAbaWhileStampedStackPreventsIt`, `longAdderAndAtomicReferenceStateSwapRemainExactConcurrently`).

### Bước 2 — Quan sát số CAS retries & lỗi ABA (`[1]` và `[2]`)
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Để cộng đủ `400,000` trên 8 thread bằng CAS spin-loop, ước chừng tổng số lần CAS trượt (`retries`) khoảng bao nhiêu?
  2. Sau khi `T2` pop cả `A` và `B` rồi push lại `A`, vì sao `NaiveTreiberStack` lại kết thúc bằng `[B]`?
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - `[1] CAS Spin Counter (8 threads x 50,000): final=400,000 | retries=610,360 | 38 ms`
  - `[2] Naive CAS remaining nodes after ABA  : [B]  <-- BUG: popped node B resurrected!`
  - `[2] Stamped CAS remaining nodes after ABA: []  (stale stamp rejected; CAS retries=1)`

### Bước 3 — Đối chiếu JMH 1 / 8 / 32 threads (`[3]`)
- Kết quả JMH đo thực tế (`ops/us`, cao hơn là tốt hơn):

| Threads | `atomicLongIncrement` | `longAdderIncrement` | `synchronizedIncrement` |
| :---: | :---: | :---: | :---: |
| `1` | `197.17/us (±24.20)` | `112.55/us (±29.33)` | `54.11/us (±14.70)` |
| `8` | `79.57/us (±12.36)` | `779.66/us (±477.59)` | `44.61/us (±3.41)` |
| `32` | `79.14/us (±8.62)` | `889.77/us (±729.03)` | `47.47/us (±4.23)` |

*(Chú ý sự đảo chiều ở `1 thread`: `AtomicLong` nhanh hơn `LongAdder`; nhưng ở `8–32 threads`, `LongAdder` bỏ xa `AtomicLong` tới **~9.8x – 11.2x**!)*

### Bước 4 — Chứng minh lambda trong `updateAndGet` chạy lại khi retry (`solutions/`)
- Chạy `java .\solutions\AtomicReferenceCacheAndCasRetry.java`:
  `Final snapshot: RateTableSnapshot[version=9, ...]`
  `Worker completions: 8 | Lambda total invocations (including CAS retries): 15`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích được vì sao ở **1 thread** `AtomicLong` thắng `LongAdder`, nhưng ở **8–32 thread** `LongAdder` lại nhanh hơn ~10x.
- [ ] Vẽ lại được lịch trình `T1`/`T2` gây ra `[B]` ở `NaiveTreiberStack` và giải thích cách `stamp` chặn đứng lỗi này.
- [ ] Trình bày được quy tắc **"Pure function only"** bên trong `AtomicReference.updateAndGet`.
