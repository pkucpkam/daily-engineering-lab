---
id: DSA-04
title: "Heap & Priority Queue"
domain: 00-foundations/dsa
phase: Y1Q1
kind: lesson
status: draft
prerequisites: [DSA-03]
related_lessons: [CONC-04]
related_existing: []
last_updated: 2026-11-28
---

# DSA-04 · Heap & Priority Queue

> **TL;DR** — **Binary Heap** là một cây nhị phân hoàn chỉnh lưu gọn trên **1 mảng phẳng `Object[]`** (không tốn object node hay con trỏ `left`/`right`), cho phép `peek()` phần tử cực trị trong **$O(1)$**, `offer()` / `poll()` trong **$O(\log n)$**, và dựng heap từ mảng sẵn có trong **$O(n)$** (thuật toán Floyd). Để tìm **Top-K phần tử lớn nhất** trên stream `1 tỷ` sự kiện mà không cần giữ toàn bộ dữ liệu trong RAM, ta dùng **Min-Heap kích thước cố định `K`** (không phải Max-Heap!) với chi phí thời gian $O(n \log K)$ và bộ nhớ chỉ $O(K)$. Trong JDK, **`ScheduledThreadPoolExecutor`** chạy trên **`DelayedWorkQueue`** — một Min-Heap mảng lưu kèm `heapIndex` bên trong từng task để hủy hẹn giờ trong $O(\log n)$.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | DSA thực dụng |
| **Tiên quyết** | [DSA-03](../03-trees-btree/README.md) |

**Phạm vi bắt buộc**
- binary heap, sift up/down
- PriorityQueue Java
- top-K
- scheduler dùng heap (DelayQueue, timer wheel so sánh)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Top-K trên stream vô hạn làm thế nào?
- ScheduledThreadPoolExecutor dùng cấu trúc gì?

**Ý tưởng lab / demo**
- Top-10 URL từ file log 1 triệu dòng

**Tài liệu gốc gợi ý**
- CLRS (tham khảo)
- Grokking Algorithms
- NeetCode roadmap

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Ba tình huống thực tế cho thấy sự khác biệt giữa người hiểu Binary Heap và người cứ mặc định `Collections.sort()`:

1. **OutOfMemoryError khi gom log để tìm Top-10 endpoint chậm nhất:** Service ghi nhận `50 triệu` request/ngày (`~4 GB` log). Nếu đọc toàn bộ vào `ArrayList` rồi `sort()` để lấy 10 dòng cao nhất, bạn tốn **$O(n \log n)$** thời gian và **hàng GB heap RAM** dẫn tới Full GC / OOM — trong khi giữ **Min-Heap `10` phần tử** chỉ tốn vài trăm bytes RAM và hoàn tất trong **$O(n \log 10)$**!
2. **Memory leak âm thầm trên `ScheduledThreadPoolExecutor` khi hủy hàng triệu timeout:** Một hệ thống tạo timeout task `60s` cho mỗi request qua `executor.schedule(...)`, rồi gọi `future.cancel(false)` khi request xong sớm sau `20ms`. Trên cài đặt mặc định (`removeOnCancelPolicy = false`), task đã hủy vẫn nằm kẹt trong heap hàng đợi cho tới tận `60s` sau, làm **phình `Old Gen` và làm chậm `siftUp`/`siftDown`**.
3. **Chọn sai cấu trúc cho Timer quy mô lớn (100.000+ kết nối đồng thời):** Nếu mỗi socket/request trong Netty hay Kafka broker đều nhét vào một `DelayQueue` dùng `ReentrantLock` toàn cục và $O(\log n)$ heap, CPU tốn nhiều cho tranh chấp lock và tái cân bằng cây heap; đó là lý do các engine hiệu năng cao chuyển sang **Hashed Timing Wheel ($O(1)$)**.

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung **Min-Heap** như **sơ đồ thi đấu loại trực tiếp theo chiều ngược lại (người yếu nhất đứng bục cao nhất)**:

- Bục số `0` (đỉnh cây) luôn là **phần tử nhỏ nhất hiện tại** (`heap[0]`), nhưng những người đứng ở hai nhánh bên dưới **không hề được sắp xếp hoàn toàn** — ta chỉ đảm bảo **bất biến duy nhất: cha luôn $\le$ con** (*Heap Property*).
- Vì chỉ cần tìm *người nhỏ nhất tiếp theo*, khi người ở đỉnh rời đi (`poll`), ta nhấc **người cuối cùng ở đáy mảng** lên đứng tạm ở đỉnh rồi cho "trượt xuống" (**`siftDown`**) đổi chỗ với đứa con nhỏ hơn cho đến khi khôi phục trật tự cha $\le$ con.
- Toàn bộ cây được đánh số theo từng tầng từ trái sang phải trên **1 mảng phẳng `Object[]`**:

```text
Index:     0      1      2      3      4      5      6
Array:  [  3  |  10  |  15  |  20  |  12  |  18  |  30  ]
           ▲
       parent(i) = (i - 1) >>> 1
       left(i)   = 2*i + 1
       right(i)  = 2*i + 2
```

**Chỗ ẩn dụ không còn đúng:**
Trong bảng xếp hạng thể thao, bạn có thể hỏi ngay "ai đứng thứ 5?"; còn trong Binary Heap, bạn **chỉ biết chắc phần tử nhỏ nhất ở `heap[0]`** — phần tử lớn thứ 2 có thể nằm ở `heap[1]` hoặc `heap[2]`, và **duyệt `for (x : priorityQueue)` KHÔNG trả về thứ tự đã sắp xếp**!

```mermaid
flowchart TB
    subgraph "Binary Min-Heap (Cha <= Con)"
        N0["[0]: 3"] --> N1["[1]: 10"]
        N0 --> N2["[2]: 15"]
        N1 --> N3["[3]: 20"]
        N1 --> N4["[4]: 12"]
        N2 --> N5["[5]: 18"]
        N2 --> N6["[6]: 30"]
    end

    subgraph "Top-K Lớn Nhất (Min-Heap size K=3)"
        S["Stream số mới x"] --> CMP{"x > heap.peek()?"}
        CMP -->|"Không (x <= 3)"| DROP["Bỏ qua ngay O(1)!"]
        CMP -->|"Có (vd x = 25)"| SWAP["Thay root = 25 -> siftDown O(log K)"]
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Binary Heap, `siftUp`, `siftDown` và Floyd `heapify` $O(N)$

1. **Cách lưu trên mảng (Implicit Tree):**
   Vì Binary Heap luôn là **cây nhị phân đầy đủ** (lấp đầy từ trái sang phải ở tầng cuối), ta không cần con trỏ `left`/`right`/`parent`. Từ chỉ số `i`:
   - `parent(i) = (i - 1) >>> 1` (dịch phải không dấu tránh tràn số âm khi `i = 0`)
   - `left(i) = (i << 1) + 1`, `right(i) = (i << 1) + 2`.
   - **Lợi thế lớn:** Cực kỳ thân thiện với **CPU L1/L2 Cache** vì toàn bộ nút nằm liền kề trên 1 mảng, không tốn `32–40 bytes` object header cho từng node như `TreeMap`.
2. **`offer(x)` — `siftUp` ($O(\log n)$):**
   Đặt phần tử mới vào cuối mảng `heap[size]`, rồi so sánh ngược lên `parent`: nếu `x < parent`, kéo `parent` xuống và tiếp tục leo lên tới khi gặp `parent <= x` hoặc chạm `0`.
3. **`poll()` — `siftDown` ($O(\log n)$):**
   Lấy `heap[0]` trả về, bốc phần tử cuối `heap[size - 1]` đặt tạm lên `0` rồi đẩy xuống (`siftDown`): ở mỗi bước chọn **đứa con nhỏ hơn** trong 2 con; nếu `x <= minChild` thì dừng, ngược lại đẩy `minChild` lên và đi tiếp.
4. **Dựng heap từ mảng $N$ phần tử — Floyd `heapify` ($O(N)$ thay vì $O(N \log N)$!):**
   - Nếu `offer()` từng phần tử từ `0..N-1`: có $N/2$ lá nằm ở đáy, mỗi lá có thể leo tối đa $\log N$ tầng $\implies O(N \log N)$.
   - **Thuật toán Floyd (dùng trong `new PriorityQueue<>(collection)` của OpenJDK):** Nửa sau của mảng (`i >= N/2`) đều là **nút lá** (tự nó đã là heap hợp lệ chiều cao 0!). Ta chỉ chạy `siftDown` ngược từ `i = (N / 2) - 1` về `0`. Đa phần nút nằm gần đáy chỉ tụt `1–2` bước; tổng số bước toán học hội tụ chặt về **$\le 2N = O(N)$**!

### 3.2 `java.util.PriorityQueue` — Bên trong OpenJDK

Những chi tiết bạn cần nắm thuộc lòng từ source code `java.util.PriorityQueue`:
- Mặc định là **Min-Heap** (dùng `Comparable` hoặc `Comparator`; muốn Max-Heap truyền `Comparator.reverseOrder()`).
- **Không cho phép `null`** (vứt `NullPointerException` vì không so sánh được).
- **Không thread-safe:** dùng đa luồng sẽ làm hỏng mảng nội bộ; bản thread-safe trong JDK là **`PriorityBlockingQueue`** (dùng 1 `ReentrantLock`) hoặc **`DelayQueue`** (chuyên biệt cho phần tử `Delayed`).
- **`iterator()` không theo thứ tự ưu tiên:** Nó chỉ duyệt tuyến tính `queue[0..size-1]`. Muốn lấy đúng thứ tự phải `while (!pq.isEmpty()) pq.poll()`.
- **`remove(Object)` và `contains(Object)` chạy $O(n)$:** Vì heap không phải BST, muốn xóa 1 phần tử bất kỳ `PriorityQueue` phải quét tuần tự mảng tìm vị trí rồi mới `siftDown`/`siftUp`.
- **Chiến lược mở rộng mảng:** `newCap = oldCap + (oldCap < 64 ? oldCap + 2 : oldCap >> 1)` (tăng `2×` khi nhỏ, `1.5×` khi $\ge 64$).

### 3.3 Trả lời câu hỏi sâu #1: Top-K trên stream vô hạn làm thế nào?

Với stream vô hạn (không biết trước độ dài $N$, không thể `Arrays.sort()`), có **2 biến thể bài toán** phổ biến ngoài thực tế:

#### Trường hợp A — Tìm Top-K phần tử có giá trị lớn nhất (ví dụ: Top-10 request latency chậm nhất từ đầu ngày)
- Dùng **Min-Heap (KHÔNG phải Max-Heap!)** có dung lượng tối đa **`K`**:
  1. Đọc phần tử `x` từ stream.
  2. Nếu `heap.size() < K`: `heap.offer(x)` ($O(\log K)$).
  3. Ngược lại (`heap.size() == K`): đỉnh `heap.peek()` chính là **giá trị nhỏ nhất trong Top-K hiện tại** ("ngưỡng gác cổng").
     - Nếu `x <= heap.peek()`: loại bỏ `x` ngay lập tức ($O(1)$).
     - Nếu `x > heap.peek()`: thay thế đỉnh (`replaceRoot(x)` chỉ 1 lần `siftDown` — nhanh hơn `poll()` + `offer()`!) với chi phí **$O(\log K)$**.
- **Độ phức tạp:** Thời gian $O(N \log K)$, **bộ nhớ cố định $O(K)$** bất kể stream dài `1 triệu` hay `1.000 tỷ` phần tử!
- *(Tương tự: muốn tìm Top-K phần tử **nhỏ nhất**, ta lật ngược lại dùng **Max-Heap** kích thước `K`!)*

#### Trường hợp B — Tìm Top-K phần tử xuất hiện nhiều nhất (Heavy Hitters, vd Top-10 URL từ stream log vô hạn)
- Nếu số lượng URL phân biệt $U$ còn vừa trong RAM (như `10.000`–`500.000` URL trên file log `1 triệu` dòng ở lab bài này): đếm tần suất bằng `HashMap<String, Long>` ($O(N)$), rồi chạy **Min-Heap kích thước `K`** trên `U` entries của `HashMap` ($O(U \log K)$).
- Nếu **số URL/IP phân biệt là vô hạn** (vd DDoS hàng chục triệu IP ngẫu nhiên làm nổ `HashMap`): kết hợp **sketch xác suất** như **Count-Min Sketch** (mảng 2D cố định $w \times d$ đếm xấp xỉ tần suất trong vài MB RAM) hoặc thuật toán **Space-Saving** giữ bảng cố định $M \gg K$ bộ đếm + **Min-Heap** (không bao giờ tràn Heap RAM!).

### 3.4 Trả lời câu hỏi sâu #2: `ScheduledThreadPoolExecutor` dùng cấu trúc gì?

Khi bạn gọi `scheduler.schedule(task, 30, TimeUnit.SECONDS)` trong Java:

1. **`ScheduledThreadPoolExecutor` sử dụng `DelayedWorkQueue`** — một lớp nội bộ thiết kế riêng cho scheduler, bản chất là **Binary Min-Heap dựa trên mảng `RunnableScheduledFuture<?>[] queue`** (sắp xếp theo thời điểm kích hoạt `time` tăng dần, task nào sắp tới hạn nhất nằm ở `queue[0]`).
2. **Tại sao không dùng thẳng `java.util.concurrent.DelayQueue` có sẵn?**
   - `DelayQueue` bọc `PriorityQueue` bên trong `ReentrantLock`: khi gọi `remove(task)` (lúc `future.cancel(...)`), `PriorityQueue` phải quét tuyến tính **$O(N)$** để tìm xem task nằm ở ô thứ mấy trong mảng!
   - Ngược lại, `ScheduledThreadPoolExecutor.ScheduledFutureTask` giữ thêm một trường **`int heapIndex`** ghi nhớ chính xác vị trí hiện tại của nó trong mảng `DelayedWorkQueue`! Mỗi lần `siftUp` / `siftDown` đổi chỗ phần tử, `setIndex()` cập nhật lại `heapIndex`. Nhờ đó khi bạn bật `executor.setRemoveOnCancelPolicy(true)` và gọi `future.cancel(false)`, `DelayedWorkQueue.remove(task)` nhảy thẳng tới `heapIndex` và xóa trong **$O(\log N)$**!
3. **Cơ chế chờ thông minh (Leader-Follower Pattern):**
   Để tránh 10 worker thread cùng thức dậy tranh nhau task sắp tới hạn (`thundering herd`), `DelayedWorkQueue` giữ 1 con trỏ `Thread leader`: chỉ đúng **1 thread `leader`** chờ có thời hạn `available.awaitNanos(delay)` trên đỉnh `queue[0]`; các worker khác ngủ vô thời hạn `available.await()` cho đến khi có task đến hạn hoặc có task mới sớm hơn chen lên `queue[0]` báo hiệu qua `available.signal()`.

#### So sánh: Heap (`DelayQueue` / `DelayedWorkQueue`) vs `Hashed Timing Wheel`

| Tiêu chí | Min-Heap (`DelayedWorkQueue` / `DelayQueue`) | Hashed Timing Wheel (Netty / Kafka) |
| :--- | :--- | :--- |
| **Chèn / Hủy timer** | $O(\log N)$ | **$O(1)$** (băm vào bucket theo tick) |
| **Độ phân giải thời gian** | Chính xác tới nanosecond (`System.nanoTime()`) | Làm tròn theo `tickDuration` (vd `10ms` / `100ms`) |
| **Chi phí khi không có task** | Thread ngủ đúng tới lúc cần thức | Vẫn phải quay tick định kỳ (tốn CPU nếu tick quá nhỏ, trừ Hierarchical wheel) |
| **Phù hợp khi nào** | Vài chục đến vài nghìn cron/scheduled job trong JVM (`ScheduledExecutorService`) | **Hàng trăm nghìn tới hàng triệu timeout ngắn hạn** (RPC timeout Netty, Kafka `Purgatory`) |

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/lab/dsa/heap/](./lab/src/main/java/lab/dsa/heap/):

```java
// ❌ SAI: Tìm Top-10 trên 1 triệu mẫu bằng cách gom tất cả vào List rồi sort()
List<Long> allLatencies = new ArrayList<>(); // Tốn O(N) RAM -> OOM nếu stream vô hạn!
// stream.forEach(allLatencies::add);
// allLatencies.sort(Comparator.reverseOrder()); // Tốn O(N log N)

// ❌ SAI NỮA: Dùng Max-Heap kích thước không giới hạn cho Top-K lớn nhất -> vẫn tốn O(N) RAM!
```

```java
// ✅ ĐÚNG: Dùng Min-Heap kích thước K = 10 -> chỉ giữ đúng 10 phần tử trong RAM!
BinaryMinHeap<Long> minHeap = new BinaryMinHeap<>(10, Long::compare);
for (long latency : streamValues) {
    if (minHeap.size() < 10) {
        minHeap.offer(latency);
    } else if (latency > minHeap.peek()) {
        minHeap.replaceRoot(latency); // Đẩy phần tử nhỏ nhất trong Top-10 ra, siftDown 1 lần O(log K)
    }
}
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên hệ thống **Java 7 / JBoss AS 7.1.1**:
1. **Bẫy `java.util.Timer` vs `ScheduledThreadPoolExecutor`:** Code legacy hay dùng `java.util.Timer` (bên trong cũng là Binary Min-Heap `TaskQueue`), nhưng `Timer` chỉ có **đúng 1 thread duy nhất**! Nếu một `TimerTask` bị chậm (chờ DB/HTTP) hoặc ném `RuntimeException` chưa catch, **toàn bộ các `TimerTask` khác đứng hình hoặc chết luôn cả `Timer` thread**! Luôn thay bằng `ScheduledThreadPoolExecutor` (có `try/catch` bọc ngoài thân `run()` vì scheduler sẽ nuốt exception và im lặng ngừng chạy định kỳ task đó!).
2. **Bẫy `setRemoveOnCancelPolicy` có từ Java 7 (`1.7.0`):** Trước Java 7, `ScheduledThreadPoolExecutor` không có `setRemoveOnCancelPolicy(true)`, nên nếu code cũ dùng để đặt timeout cho từng HTTP request trên JBoss mà hủy sớm, bạn buộc phải tự gọi `executor.purge()` định kỳ hoặc nâng/chuyển sang timer wheel nếu số timer quá lớn.
3. **Bẫy `Comparator` trừ trực tiếp `(a, b) -> a.score - b.score`:** Trên Java 7 không có `Integer.compare` lambda gọn như Java 8+, dev hay viết `return a.getTime() - b.getTime();` → bị **tràn số `int` (integer overflow)** khi hiệu vượt quá `Integer.MAX_VALUE`, làm đảo ngược thứ tự heap! Luôn dùng `Long.compare(a, b)` / `Integer.compare(a, b)` (có sẵn từ Java 7!).

---

## 5. Quan sát & đo đạc

Chạy lab thực nghiệm trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế:
1. **`BinaryMinHeap` & Floyd Heapify ($O(N)$):** `4/4` test trong `HeapLabTest` pass.
2. **Top-10 URL từ file log `1.000.000` dòng (~`46 MB` trên đĩa):**
   - Đọc streaming qua `BufferedReader` + `HashMap` + `BinaryMinHeap(10)`: hoàn thành phân tích toàn bộ 1 triệu dòng chỉ trong **`240 ms`** (không nạp cả file vào heap).
   - URL đứng `#1` (`/api/v1/orders`: `152,766 hits`) tới `#10` (`/api/v1/notifications/unread`: `31,216 hits`) khớp 100% thứ tự giảm dần.
3. **Top-10 latency lớn nhất trên stream `1.000.000` số:**
   - **Min-Heap `K=10` (`O(N log K)`, giữ `10` phần tử RAM):** **`15,043 us (15.04 ms)`**
   - **Full `Arrays.sort` (`O(N log N)`, giữ `1.000.000` phần tử RAM):** **`137,329 us (137.33 ms)`** (Min-Heap nhanh hơn **`~9.1×`** và tốn ít RAM hơn **`100.000×`**!)
4. **`ScheduledThreadPoolExecutor` & Min-Heap vs Timing Wheel (`100.000` timers):**
   - `executor.getQueue().getClass().getName()` = `java.util.concurrent.ScheduledThreadPoolExecutor$DelayedWorkQueue`.
   - `100.000` timers: `PriorityQueue (O(log N))` = **`33.55 ms`** vs `MiniTimingWheel (O(1))` = **`7.38 ms`** (Timing Wheel nhanh hơn **`~4.5×`**).

*(Chi tiết bảng số đo & hướng dẫn tự chạy xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cấu trúc | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`Binary Heap` (`PriorityQueue`)** | `peek()` $O(1)$, `offer`/`poll` $O(\log n)$, mảng phẳng cache-friendly | **Không** tìm kiếm/xóa phần tử giữa nhanh ($O(n)$ nếu không có `heapIndex`), duyệt iterator **không** theo thứ tự | Cần rút cực trị liên tục: Top-K, Dijkstra/A*, merge $K$ file đã sort ([DSA-07](../07-sorting-searching/README.md)) |
| **`TreeMap` / `TreeSet`** | Mọi phần tử **được sắp xếp toàn phần**, hỗ trợ `subMap`, `ceilingKey`, xóa bất kỳ trong $O(\log n)$ | Tốn object node + con trỏ (kém cache hơn mảng heap ~2–3×), `heapify` mất $O(n \log n)$ | Cần vừa lấy min/max vừa **tìm kiếm/range query/xóa** phần tử theo key |
| **`DelayedWorkQueue` (`ScheduledExecutor`)** | Chính xác tới nanosecond, thread-safe sẵn, hủy $O(\log n)$ nhờ `heapIndex` | Có 1 `ReentrantLock` tranh chấp khi hàng trăm nghìn timer ngắn hạn | Scheduled jobs định kỳ, timeout mức vài trăm → vài nghìn task/s |
| **Hashed Timing Wheel** | `schedule` / `cancel` **$O(1)$**, lock tối thiểu | Độ chính xác theo bước `tickDuration`, cần 1 ticker chạy nền | Hệ thống mạng/RPC hàng trăm nghìn timer ngắn hạn (Netty, Kafka) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Quên `setRemoveOnCancelPolicy(true)` khi schedule timeout cho từng request** — *Triệu chứng:* `Old Gen` phình to sau vài giờ cao điểm dù mọi request chỉ mất `50ms` và đã gọi `future.cancel(false)`. *Nguyên nhân:* `ScheduledFutureTask` vẫn bị giữ trong `DelayedWorkQueue` cho đến khi hết hạn `delay` (vd `30–60s` hoặc `24h`) mới được dọn. *Cách tránh:* Bật `executor.setRemoveOnCancelPolicy(true)` ngay khi khởi tạo `ScheduledThreadPoolExecutor`, hoặc dùng Timing Wheel cho timeout ngắn hạn số lượng lớn.
2. **Dùng `for (T x : priorityQueue)` hoặc `pq.toArray()` và tưởng nó đã sắp xếp** — *Triệu chứng:* Logic xuất Top-K ra UI/report bị sai thứ tự lộn xộn ở các phần tử sau phần tử đầu! *Nguyên nhân:* Mảng heap chỉ đảm bảo `parent <= child`, phần tử ở index `2` hoàn toàn có thể nhỏ hơn phần tử ở index `3`. *Cách tránh:* Luôn rút tuần tự bằng `while (!pq.isEmpty()) pq.poll()` hoặc sort list kết quả `K` phần tử cuối cùng.
3. **Uncaught `RuntimeException` làm tắt ngấm `scheduleAtFixedRate` mãi mãi** — *Triệu chứng:* Job đồng bộ chạy mỗi 5 phút bỗng im bặt không chạy nữa từ tối qua mà không có lỗi ở đâu (vì exception bị kẹt trong `Future` chưa từng gọi `.get()`). *Nguyên nhân:* Theo đặc tả của `ScheduledThreadPoolExecutor`, nếu 1 lần chạy ném exception chưa bắt, scheduler **hủy mọi lần chạy kế tiếp** của task định kỳ đó! *Cách tránh:* Luôn bọc toàn bộ thân `Runnable` trong `try { ... } catch (Throwable t) { log.error(...); }`.
4. **Dùng Max-Heap cho bài toán Top-K lớn nhất trên dữ liệu lớn** — *Triệu chứng:* Phải nạp toàn bộ $N$ phần tử vào heap ($O(N)$ RAM) rồi mới `poll()` $K$ lần. *Nguyên nhân:* Nhầm lẫn: Max-Heap giúp lấy phần tử lớn nhất, nhưng muốn **loại bỏ phần tử nhỏ dư thừa** khỏi tập giữ lại kích thước $K$, bạn cần thấy ngay phần tử **nhỏ nhất** trong nhóm Top-K (`Min-Heap`). *Cách tránh:* Nhớ quy tắc ngược: *Top-K lớn nhất $\to$ Min-Heap size `K`*; *Top-K nhỏ nhất $\to$ Max-Heap size `K`*.

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1**:
1. Kiểm tra các chỗ dùng `new java.util.Timer()` hoặc `ScheduledExecutorService` trong module nền: đảm bảo thay `Timer` bằng `ScheduledThreadPoolExecutor` (có `try/catch (Throwable)` trong thân task) và đặt `setRemoveOnCancelPolicy(true)` nếu có hủy task động.
2. Khi cần tìm Top-N bản ghi nặng nhất hoặc top khách hàng khi xử lý báo cáo lớn bằng JDBC stream (`ResultSet` set `fetchSize`), dùng `PriorityQueue` (Min-Heap size `N`) thay vì đổ cả trăm nghìn row vào `Collections.sort()`.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Cho biết công thức tính `parent(i)`, `left(i)`, `right(i)` trên mảng 0-indexed của Binary Heap, và mô tả từng bước thao tác `offer()` (`siftUp`) vs `poll()` (`siftDown`).
2. Tại sao thuật toán Floyd `heapify` (dựng heap từ mảng $N$ phần tử có sẵn) chỉ tốn $O(N)$ thay vì $O(N \log N)$?
3. Giải thích cách tìm **Top-K lớn nhất** trên một **stream vô hạn** (cả trường hợp phần tử có sẵn score lẫn trường hợp đếm tần suất Heavy Hitters). Vì sao phải dùng **Min-Heap** chứ không phải Max-Heap?
4. `ScheduledThreadPoolExecutor` dùng cấu trúc dữ liệu gì bên trong, và tại sao nó phải lưu `heapIndex` ngay bên trong `ScheduledFutureTask`?
5. Khi nào nên chuyển từ Min-Heap (`DelayQueue` / `DelayedWorkQueue`) sang **Hashed Timing Wheel**?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Chỉ số mảng 0-based** | `parent = (i - 1) >>> 1` · `left = 2*i + 1` · `right = 2*i + 2` |
| **Độ phức tạp Heap** | `peek`: $O(1)$ · `offer`/`poll`: $O(\log n)$ · Floyd `heapify`: **$O(n)$** · `contains`/`remove`: $O(n)$ |
| **Top-K trên stream** | Top-K **lớn nhất** $\implies$ **Min-Heap size `K`** ($O(N \log K)$, RAM $O(K)$) |
| **`PriorityQueue` Java** | Min-Heap, không `null`, **không thread-safe**, `iterator()` **không sorted**! |
| **`ScheduledThreadPoolExecutor`** | **`DelayedWorkQueue`** (Min-Heap mảng + `heapIndex` $\implies$ `cancel` $O(\log n)$) |
| **Timer quy mô cực lớn** | **Hashed Timing Wheel**: $O(1)$ insert/cancel theo slot tick (Netty, Kafka) |

---

## 11. Tài liệu tham khảo

- Cormen, Leiserson, Rivest, Stein (*CLRS*), *Introduction to Algorithms* — Chapter 6 (*Heapsort* & *Priority Queues*).
- OpenJDK Source Code, [`java.util.PriorityQueue`](https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/PriorityQueue.java) & [`java.util.concurrent.ScheduledThreadPoolExecutor`](https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/concurrent/ScheduledThreadPoolExecutor.java).
- George Varghese & Anthony Lauck, [*Hashed and Hierarchical Timing Wheels: Data Structures for the Efficient Implementation of a Timer Facility*](https://cseweb.ucsd.edu/users/varghese/PAPERS/twheel.ps.Z) (IEEE/ACM ToN).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DSA-05 · Graph, BFS, DFS, Topological sort](../05-graph-bfs-dfs/README.md)
