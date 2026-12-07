# DSA-06 · Lab — LRU Cache

> **Mục tiêu:** tự cài đặt LRU Cache $O(1)$ (`HashMap` + Doubly Linked List với 2 sentinel), đo chênh lệch throughput 8 threads giữa Global Lock vs `ShardedLruCache(16)`, và tận mắt chứng kiến **Scan Pattern Pollution** xóa sạch `100% -> 0%` hit-rate của Pure LRU (cùng cách khắc phục bằng `SegmentedTwoQueueCache`).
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
│   ├── main/java/lab/dsa/lru/
│   │   ├── HandcraftedLruCache.java               # LRU O(1) với HashMap + Doubly Linked List (head/tail sentinel)
│   │   ├── ShardedLruCache.java                   # GlobalLockedLruCache vs ShardedLruCache (16 shards)
│   │   ├── ScanPatternDemo.java                   # Tái hiện Scan Pattern: Pure LRU vs Segmented Two-Queue
│   │   └── LruLabRunner.java                      # Runner thực nghiệm
│   └── test/java/lab/dsa/lru/
│       └── LruLabTest.java                        # JUnit 5 kiểm chứng
└── solutions/
    └── LruAndLfuComparison.java                   # Lời giải E7: LinkedHashMap LRU vs LFU O(1)
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán và chạy Benchmark Đa luồng + Scan Pattern
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Cache dung lượng `3` chứa `[A, B, C]` (vừa nạp), gọi `get("A")`, sau đó `put("D", 4)`: key nào bị evict?
  2. Cache dung lượng `1.000` đang giữ `600` hot keys (`100%` hit-rate); khi quét qua `1.500` cold keys đọc 1 lần, hit-rate của Pure LRU và Segmented 2Q còn lại bao nhiêu phần trăm?
- Làm gì: chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.

### Bước 2 — Chạy lời giải `LruAndLfuComparison` (E7)
```powershell
java solutions\LruAndLfuComparison.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **3/3 tests pass**, 0 failures, 0 errors (`0.149 s`).
> - Phần `[1]` `HandcraftedLruCache(cap=3)`: `contains(A)=true | contains(B)=false | contains(C)=true | contains(D)=true`.
> - Phần `[2]` Benchmark `8 threads × 500.000 ops` (sau warmup):
>   - `GlobalLockedLruCache (1 lock)`: **`555 ms`**
>   - `ShardedLruCache (16 shards)`: **`404 ms`** (nhanh hơn **`1.37×`**)
> - Phần `[3]` Scan Pattern (`cap=1000`, `hot=600`, `cold scan=1500`):
>   - `Pure LRU`: Before = `100.0%` $\to$ After = **`0.0%`** (*bị xóa sạch!*)
>   - `Segmented 2Q`: Before = `100.0%` $\to$ After = **`100.0%`** (*giữ nguyên hot set!*)
> - `LruAndLfuComparison.java`: `LinkedHashMap LRU keys: [hot, new] | LFU kept 'hot': true | evicted 'scan-1': true`.

## 5. Giải thích kết quả
- Chia nhỏ khóa thành `16` shards giảm tranh chấp giữa 8 threads xuống `~1/16`, giúp rút ngắn thời gian chạy từ `555 ms` xuống `404 ms` (nhưng vẫn phải lấy lock cho từng `get()` — điểm mà Caffeine tiếp tục loại bỏ ở `READ-03`).
- `Pure LRU` đưa mọi key cold scan lên ngay đầu MRU nên đá bay sạch `600` key nóng; `Segmented 2Q` chỉ giữ cold keys ở tầng `Probation` nên không làm tổn hại `Protected` zone (chi tiết tại [README §3](../README.md)).

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```

