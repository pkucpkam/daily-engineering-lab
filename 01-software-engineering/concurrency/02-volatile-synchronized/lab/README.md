# CONC-02 · Lab — volatile, synchronized & monitor

> **Mục tiêu:** đo tận mắt lỗi Lost Update của `volatile long count++` (`> 1,2 triệu` lần cộng biến mất dưới 8 luồng!), đối chứng với `synchronized` và `AtomicLong`, kiểm chứng `static synchronized` vs instance `synchronized`, và chạy Producer-Consumer chuẩn với `while` + `wait()` + `notifyAll()`.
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
├── pom.xml                                        # Maven project độc lập, Java 21
├── src/
│   ├── main/java/lab/concurrency/monitor/
│   │   ├── FourWayCounterBenchmark.java           # Counter 4 cách: plain, volatile, synchronized, AtomicLong
│   │   ├── StaticVsInstanceLockDemo.java          # Reentrancy & static Class lock vs instance this lock
│   │   ├── BoundedBufferWaitNotify.java           # Producer-Consumer dùng while + wait() + notifyAll()
│   │   └── MonitorLabRunner.java                  # Runner thực nghiệm
│   └── test/java/lab/concurrency/monitor/
│       └── MonitorLabTest.java                    # JUnit 5 kiểm chứng
└── solutions/
    └── PrivateLockSafeAccount.java                # Lời giải E7: dùng private final Object lock
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán và chạy Counter 4 cách + Lock Isolation
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Với `8 threads × 200.000 increments` (`1.600.000` kỳ vọng), `volatile long` có cho kết quả đúng `1.600.000` không?
  2. Nếu Thread 1 đang giữ `static synchronized` và chờ latch từ Thread 2 đang gọi instance `synchronized`, hai thread có deadlock nhau không?
- Làm gì:
  ```powershell
  mvn -o -B verify
  mvn -o -B compile exec:java
  ```

### Bước 2 — Chạy lời giải `PrivateLockSafeAccount` (E7)
```powershell
java solutions\PrivateLockSafeAccount.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **3/3 tests pass**, 0 failures, 0 errors (`0.203 s`).
> - Phần `[1]` Counter 4 cách (`8 threads × 200.000 = 1.600.000`):
>   - `plain long`: `387,645 / 1,600,000` | lost=`1,212,355` | `40 ms`
>   - `volatile long`: **`362,807 / 1,600,000`** | lost=**`1,237,193`** | `37 ms`
>   - `synchronized`: `1,600,000 / 1,600,000` | lost=`0` | `43 ms`
>   - `AtomicLong`: `1,600,000 / 1,600,000` | lost=`0` | **`29 ms`**
> - Phần `[2]` Reentrancy & Static vs Instance Lock:
>   - `Reentrant outer->inner(+42): 42`
>   - `static synchronized va instance synchronized chay SONG SONG (khac lock!): true`
> - Phần `[3]` `BoundedBuffer` (`3` producers × `3` consumers): `Total consumed = 1500 (expected=1500)`.
> - `PrivateLockSafeAccount.java`: `Withdraw 4000 ok=true | balance=8500`.

## 5. Giải thích kết quả
- `volatile long` vẫn mất `1.237.193` lượt tăng vì phép `++` thực chất là `getfield -> ladd -> putfield` không nguyên tử (chi tiết tại [README §3.1](../README.md)).
- `static synchronized` khóa `StaticVsInstanceLockDemo.class` còn instance `synchronized` khóa `this`, nên hai thread chạy song song không hề chờ nhau (`true`).

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```
