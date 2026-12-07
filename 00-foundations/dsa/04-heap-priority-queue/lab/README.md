# DSA-04 · Lab — Heap & Priority Queue

> **Mục tiêu:** thực nghiệm `BinaryMinHeap` tự cài đặt (Floyd heapify $O(N)$ + `replaceRoot`), tìm **Top-10 URL** trên file log `1.000.000` dòng theo kiểu streaming không làm tràn RAM, đo chênh lệch tốc độ Top-10 Min-Heap vs `Arrays.sort` trên 1 triệu mẫu, và kiểm chứng `DelayedWorkQueue` của `ScheduledThreadPoolExecutor` vs `MiniTimingWheel`.
> **Thời lượng:** ~30 phút · **Cấp:** L2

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
│   ├── main/java/lab/dsa/heap/
│   │   ├── BinaryMinHeap.java                     # Min-Heap mảng phẳng, Floyd heapify O(N), replaceRoot
│   │   ├── LogTopKAnalyzer.java                   # Tạo log 1M dòng, tìm Top-10 URL & benchmark Top-K stream
│   │   ├── SchedulerHeapVsWheelDemo.java          # Soi DelayedWorkQueue & so sánh PQ vs MiniTimingWheel
│   │   └── HeapLabRunner.java                     # Runner thực nghiệm
│   └── test/java/lab/dsa/heap/
│       └── HeapLabTest.java                       # JUnit 5 kiểm chứng
└── solutions/
    └── IndexedTimerHeap.java                      # Lời giải E8: Min-Heap giữ heapIndex để cancel O(log N)
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán và chạy Benchmark Top-K + Timer Wheel
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Tìm Top-10 giá trị lớn nhất trên `1.000.000` số: Min-Heap size `10` sẽ nhanh hơn `Arrays.sort` khoảng bao nhiêu lần, và tiết kiệm RAM ra sao?
  2. `ScheduledThreadPoolExecutor.getQueue()` trả về class nào?
  3. Với `100.000` timers, `PriorityQueue` ($O(\log N)$) và `MiniTimingWheel` ($O(1)$) chênh nhau bao nhiêu?
- Làm gì: chạy `mvn -o -B verify` và `mvn -o -B compile exec:java` (file log tạm ~46 MB được tạo và tự xóa sạch trong `finally`).

### Bước 2 — Chạy lời giải `IndexedTimerHeap` (E8)
```powershell
java solutions\IndexedTimerHeap.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **4/4 tests pass**, 0 failures, 0 errors.
> - Phần `[1]` Floyd Heapify poll order: `1 -> 3 -> 9 -> 12 -> 19 -> 27 -> 45 -> 64 -> 88`.
> - Phần `[2A]` Top-10 URL từ file log `1.000.000` dòng (`~46 MB`):
>   - Tạo file trong `290 ms` · Phân tích streaming + Min-Heap trong **`240 ms`**.
>   - `#1 /api/v1/orders` (`152,766 hits`) ... `#10 /api/v1/notifications/unread` (`31,216 hits`).
> - Phần `[2B]` Top-10 trên stream `1.000.000` số:
>   - `Min-Heap (RAM = 10 items)`: **`15,043 us (15.04 ms)`**
>   - `Full Arrays.sort (RAM = 1M items)`: **`137,329 us (137.33 ms)`** (**Min-Heap nhanh hơn `~9.1×`**)
> - Phần `[3]` Scheduler & Timing Wheel (`100.000` timers):
>   - Queue class: `java.util.concurrent.ScheduledThreadPoolExecutor$DelayedWorkQueue`
>   - `PriorityQueue (O(log N))`: **`33,546 us (33.55 ms)`** vs `TimingWheel (O(1))`: **`7,382 us (7.38 ms)`** (**Timing Wheel nhanh hơn `~4.5×`**).
> - `IndexedTimerHeap.java`: `Cancel timeout-order-99 in O(log N): true | Next due at 150ms: heartbeat | remaining=1`.

## 5. Giải thích kết quả
- Min-Heap `K=10` chỉ giữ 10 phần tử và bỏ qua ~99.9% phần tử nhỏ hơn đỉnh trong $O(1)$ — chi tiết tại [README §3](../README.md).
- `MiniTimingWheel` tránh thao tác nhảy cây $O(\log N)$ nên vượt trội khi số lượng timer lớn (`100.000`).

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```

