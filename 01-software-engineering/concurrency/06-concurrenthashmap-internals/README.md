---
id: CONC-06
title: "ConcurrentHashMap internals"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-05]
related_lessons: [CONC-02, CONC-03, CONC-05, CONC-09]
related_existing: []
last_updated: 2026-11-28
---

# CONC-06 · ConcurrentHashMap internals

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-05](../05-completablefuture/README.md) |

**Phạm vi bắt buộc**
- Java 7 segment vs Java 8+ CAS + synchronized per bin
- computeIfAbsent và bẫy
- size() đếm thế nào
- so với Collections.synchronizedMap

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- computeIfAbsent có thể deadlock khi nào?
- Vì sao CHM không cho null?

**Ý tưởng lab / demo**
- Benchmark CHM vs synchronizedMap; tái hiện bẫy recursive computeIfAbsent

**Tài liệu gốc gợi ý**
- Java Concurrency in Practice
- JSR-133 FAQ
- JEP 444 Virtual Threads
- Doug Lea's concurrency papers

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

`ConcurrentHashMap` (CHM) là cấu trúc dữ liệu chia sẻ phổ biến nhất trong mọi ứng dụng Java backend (làm cache cục bộ, registry, bộ đếm theo key). Dùng CHM sai bản chất vẫn gây ra 3 sự cố thực tế cực nặng trên production:

1. **Dùng `Collections.synchronizedMap(new HashMap<>())` hoặc `Hashtable` vì nghĩ *"cũng thread-safe"*: ** Mọi thao tác `get` và `put` đều tranh giành **1 monitor lock duy nhất trên cả bảng** (`189 ms` vs `37 ms` trên CHM trong lab — chậm hơn **~5.1x** ở 12 thread!), biến cache thành điểm nghẽn toàn hệ thống!
2. **Đưa lời gọi DB/HTTP chậm hoặc gọi đệ quy CHM vào trong lambda của `computeIfAbsent`:** `computeIfAbsent` **KHÓA CỨNG bucket/bin suốt thời gian lambda đang chạy!** Nhẹ thì làm treo hàng loạt request khác lỡ băm trùng bucket (hoặc dính bảng đang resize); nặng thì ném **`IllegalStateException: Recursive update`** hoặc **Deadlock thật sự trên `ReservationNode`** giữa 2 thread (tái hiện 100% trong lab ngay trên JDK 21!).
3. **Tin `size()` trả về số phần tử tuyệt đối hoặc dùng `map.put(k, null)` để xóa logic:** CHM ném **`NullPointerException`** ngay lập tức với cả `null` key lẫn `null` value!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung một **nhà kho lưu đồ** qua 3 thế hệ:

- **`Collections.synchronizedMap` (Kho 1 cửa duy nhất):** Dù chỉ có 1 người muốn ngó xem món hàng ở ngăn #500, anh ta vẫn phải **xếp hàng khóa hết cả nhà kho**, không một ai được đọc hay ghi cùng lúc.
- **CHM Java 7 (Kho chia 16 phân khu cố định — `Segment[]`):** Có `16` chìa khóa riêng (`ReentrantLock` trên từng `Segment`, mặc định `concurrencyLevel = 16`). Tối đa 16 người làm việc song song ở 16 phân khu, nếu cả ngàn bucket cùng nằm chung `Segment` #3 thì vẫn phải chờ nhau. Đọc phần lớn không cần lock nhờ `volatile` ở node.
- **CHM Java 8+ (Khóa từng ngăn tủ riêng lẻ + CAS không lock — `Node<K,V>[] table`):** Bỏ hẳn `Segment[]`!
  - Nếu ngăn trống (`table[i] == null`), bỏ đồ vào bằng **1 lệnh CAS (`casTabAt`)** — **0 lock**!
  - Nếu ngăn đã có đồ, chỉ **khóa đúng cái đầu ngăn `synchronized (headNode)`** (tức hàng vạn ngăn = hàng vạn khóa riêng biệt, xác suất va chạm siêu nhỏ), và tự chuyển danh sách liên kết thành **Cây Đỏ-Đen (`TreeBin`)** nếu 1 ngăn bị đụng hash $\ge 8$ phần tử (khi bảng đủ $\ge 64$).
  - Đọc (`get()`) **hoàn toàn lock-free (`volatile` read trên `table`, `val`, `next`)**!

```mermaid
flowchart TB
    subgraph "Java 7 CHM: Coarse Segment Locks"
        S0["Segment[0] (ReentrantLock)"] --> B0["HashEntry buckets 0..k"]
        S1["Segment[1..15] (ReentrantLock)"] --> B1["HashEntry buckets ..."]
    end

    subgraph "Java 8+ CHM: Per-Bin CAS + synchronized"
        T["volatile Node[] table (N bins)"]
        T -->|"Bin trống"| CAS["CAS tabAt == null -> chèn không lock!"]
        T -->|"Bin có node"| SYNC["synchronized(binHead)<br/>List (<8) hoặc Red-Black TreeBin (>=8)"]
        T -->|"Đang migrate Resize"| FWD["ForwardingNode -> Hỗ trợ copy phụ!"]
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 So sánh `Collections.synchronizedMap` vs CHM Java 7 vs CHM Java 8+

| Tiêu chí | `Collections.synchronizedMap` | CHM Java 7 | CHM Java 8+ (tới Java 21) |
| :--- | :--- | :--- | :--- |
| **Cơ chế khóa khi ghi** | 1 monitor lock duy nhất trên toàn `Map` | Mảng `Segment[]` kế thừa `ReentrantLock` (mặc định `16` đoạn) | **CAS** khi bin trống + **`synchronized(firstNode)`** cho từng bin |
| **Đọc `get()`** | **BẮT BUỘC chiếm monitor lock** (chặn nhau!) | Không lock (`volatile value/next`, rất ít khi fallback lock) | **100% Lock-free** (`volatile` read trên mảng `table`, `val`, `next`) |
| **Xử lý collision dài** | Danh sách liên kết $O(n)$ | Danh sách liên kết $O(n)$ | Tự nâng cấp **Red-Black Tree (`TreeBin`)** $O(\log n)$ khi bin $\ge 8$ (table $\ge 64$) |
| **`size()` / Đếm** | `return m.size()` bên trong `synchronized` | Thử 2 lần đọc không lock check `modCount`; bất ổn $\to$ **khóa cả 16 Segment!** | Dựa trên kiến trúc **`Striped64`** (`baseCount` + `CounterCell[]` + `@Contended`) |
| **Iterator** | **Fail-fast** (ném `ConcurrentModificationException` nếu sửa khi lặp) | **Weakly consistent** (không bao giờ ném CME) | **Weakly consistent** (phản ánh dữ liệu tại hoặc sau lúc tạo Iterator) |
| **`null` key / value** | Cho phép nếu underlying `HashMap` cho | **CẤM (`NullPointerException`)** | **CẤM (`NullPointerException`)** |

*(Lưu ý về Resize ở Java 8+: Khi bảng đầy `loadFactor = 0.75`, CHM dùng cơ chế **Multi-threaded Cooperative Resizing** — đặt `ForwardingNode` tại các bin đã chuyển xong; thread khác tình cờ gọi `put` đụng `ForwardingNode` sẽ **xắn tay vào phụ chuyển `helpTransfer` từng đoạn 16 bins** cùng lúc thay vì đứng chờ 1 thread làm hết!)*

### 3.2 `size()` và `mappingCount()` đếm thế nào trong Java 8+?

CHM Java 8+ **không giữ 1 biến `int size` chung** (nếu giữ sẽ bị cache-line ping-pong hệt `AtomicLong` ở `CONC-03`!). Thay vào đó, Doug Lea nhúng thẳng cơ chế **`baseCount` + `@Contended CounterCell[]`** (tương đồng hoàn toàn với `LongAdder` trong [CONC-03](../03-cas-atomics/README.md)):
- Mỗi lần `put`/`remove` thành công gọi `addCount(...)`: cộng CAS vào `baseCount`; nếu va chạm CAS sẽ băm thread sang mảng `CounterCell[]`.
- Khi gọi **`mappingCount()`** (khuyên dùng thay `size()` từ Java 8 vì trả `long`, không bị tràn `Integer.MAX_VALUE`!): cộng `baseCount + sum(CounterCell[])`. Giá trị này là **ước lượng tức thời** (*transient snapshot* khi đang có thread sửa song song), đổi lại `put()` mở rộng tuyến tính nhiều core cực nhanh!

### 3.3 `computeIfAbsent` và bẫy — Trả lời câu hỏi sâu #1: "`computeIfAbsent` có thể deadlock khi nào?"

Nhiều dev tưởng `computeIfAbsent` chỉ chạy nhẹ giống `if (!contains) put()`. Thực tế bên trong Java 8+ CHM, để đảm bảo atomic *"chỉ tính đúng 1 lần cho key K"*:
1. Nếu `table[i]` trống, CHM tạo một **`ReservationNode`** tạm thời đặt vào `table[i]`, rồi **`synchronized (reservationNode)`** khóa toàn bộ bucket đó lại **TRƯỚC KHI** gọi hàm `mappingFunction.apply(key)`!
2. Nếu bucket đã có node đầu `f`, CHM khóa **`synchronized (f)`** suốt lúc chạy `mappingFunction`.

**Do đó `computeIfAbsent` có thể DEADLOCK hoặc sập lỗi trong 3 kịch bản sau:**

1. **Kịch bản 1 — Tự gọi đệ quy CHM trên chính thread đó khi trùng Bin (`Same-bin recursion`):**
   Nếu bên trong `map.computeIfAbsent("Aa", ...)` bạn gọi lại `map.computeIfAbsent("BB", ...)` — hai chuỗi khác nhau nhưng có cùng `hashCode() == 2112`, rơi vào **cùng 1 bin đang bị khóa** (hoặc resize chuyển bin)!
   - **Trên Java 8 (trước/tùy case lồng):** Vì `ReservationNode` / vòng lặp node lock không tái nhập được trạng thái đang khởi tạo, thread bị **TỰ DEADLOCK VĨNH VIỄN (`hung`)** hoặc rơi vào vòng lặp vô tận!
   - **Trên Java 9–21:** CHM kiểm tra phát hiện `ReservationNode` đang bận trên cùng thread và ném thẳng **`IllegalStateException: Recursive update`** (tái hiện 100% trong lab phần `[2]`!).
2. **Kịch bản 2 — Cross-Thread Cyclic `computeIfAbsent` (Deadlock THẬT vẫn sống khỏe trên Java 21!):**
   - **Thread 1** gọi `map.computeIfAbsent("KEY-ALPHA", ...)` $\implies$ giữ monitor **`ReservationNode` của Alpha**, rồi bên trong lambda lại gọi `map.computeIfAbsent("KEY-BETA", ...)`.
   - **Thread 2** cùng lúc gọi `map.computeIfAbsent("KEY-BETA", ...)` $\implies$ giữ monitor **`ReservationNode` của Beta**, rồi bên trong gọi `map.computeIfAbsent("KEY-ALPHA", ...)`.
   - Cả hai khóa chéo vào `ReservationNode` của nhau $\implies$ **DEADLOCK VĨNH VIỄN 100% NGAY CẢ TRÊN JDK 21** (chứng minh trong lab `[3]` với `ThreadMXBean.findDeadlockedThreads()` báo 2 thread `BLOCKED` trên `ConcurrentHashMap$ReservationNode`!).
3. **Kịch bản 3 — Gọi I/O chậm (HTTP/DB) hoặc Virtual Thread Pinning bên trong `computeIfAbsent`:**
   - Gọi DB 5 giây trong `computeIfAbsent` không deadlock hai khóa, nhưng **khóa chết toàn bộ bucket `i`** $\to$ hàng trăm key vô tội khác tình cờ chia dư `% table.length` trùng vào bin `i` (hoặc kích hoạt resize!) cũng bị `BLOCKED` đứng hình theo! Hơn nữa trên Java 21 Virtual Threads (`CONC-08`), `synchronized (bin)` bên trong `computeIfAbsent` còn gây **pin carrier thread** nếu bên trong thực hiện blocking I/O!

*(Giải pháp chuẩn xem tại [SingleFlightCachePattern.java](./lab/solutions/SingleFlightCachePattern.java): **KHÔNG** gọi I/O hay lồng `computeIfAbsent` trong bin lock — chỉ đưa 1 `CompletableFuture` chưa hoàn thành vào map bằng `putIfAbsent`/`computeIfAbsent` trong vài nanosecond rồi chạy I/O ở ngoài!)*

### 3.4 Trả lời câu hỏi sâu #2: Vì sao `ConcurrentHashMap` KHÔNG cho phép `null` key hoặc `null` value?

Doug Lea (tác giả CHM) trả lời rất rõ câu hỏi kinh điển này: **bởi vì sự nhập nhằng (*ambiguity*) không thể giải quyết được trong môi trường đa luồng!**

- Ở **`HashMap` đơn luồng:** Nếu `String val = map.get(key);` trả về `null`, bạn không biết key đó *"không tồn tại"* hay *"tồn tại với giá trị là `null`"*, nhưng bạn giải quyết dễ dàng bằng cách hỏi thêm 1 câu:
  ```java
  if (map.containsKey(key)) { // OK ở 1 thread vì map KHÔNG thể bị sửa giữa 2 dòng!
      val = map.get(key);
  }
  ```
- **Trong `ConcurrentHashMap` đa luồng:** Cặp câu lệnh `containsKey(key)` rồi `get(key)` là **Time-of-Check to Time-of-Use (TOCTOU) race condition**! Giữa lúc `get(key)` trả về `null` và lúc bạn kịp gọi `containsKey(key)`, một thread khác hoàn toàn có thể `put(key, null)` hoặc `remove(key)` $\implies$ **không thể phân biệt được *"chưa có key"* với *"có key nhưng mang giá trị `null`"***!
- Ngoài ra, ở mức cài đặt nội bộ (`Node.val`), giá trị `val == null` được CHM dùng làm cờ tín hiệu đặc biệt (đánh dấu **`ReservationNode`** đang tính toán trong `computeIfAbsent` hoặc node đang bị khóa/xóa). Vì thế CHM **cấm tuyệt đối** `null` key và `null` value để đảm bảo `get(k) == null` luôn mang duy nhất 1 nghĩa rõ ràng: **key không có trong map**!

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/ChmBenchmarkAndPitfalls.java](./lab/src/main/java/com/lab/conc/ChmBenchmarkAndPitfalls.java) và [SingleFlightCachePattern.java](./lab/solutions/SingleFlightCachePattern.java):

```java
// ❌ NGUY HIỂM: Vừa khóa bin CHM lâu vừa dễ recursive update / deadlock / Virtual Thread pinning!
UserProfile profile = cache.computeIfAbsent(userId, id -> {
    if (cache.computeIfAbsent("CONFIG:" + id, ...) != null) { ... } // Nguy cơ Recursive update / Deadlock!
    return httpClient.fetchUserBlocking(id); // Giữ bin synchronized lock suốt thời gian gọi mạng!
});

// ✅ ĐÚNG: Chỉ dùng CHM putIfAbsent một CompletableFuture rỗng (0 blocking), chạy I/O ngoài lock!
CompletableFuture<String> promise = new CompletableFuture<>();
CompletableFuture<String> existing = cache.putIfAbsent(key, promise);
if (existing != null) return existing;
CompletableFuture.supplyAsync(() -> loadFromDbOrPartner(key), ioPool) ...
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên hệ thống **Java 7 / JBoss AS 7.1.1**:
1. **Kiến trúc `Segment[]`:** `ConcurrentHashMap` trên Java 7 sử dụng tối đa `concurrencyLevel` (mặc định `16`) đoạn khóa `Segment`. Nếu cache có tỷ lệ ghi đồng thời cực cao từ `64` worker HTTP threads trên máy 32 core, nên truyền tham số khởi tạo `new ConcurrentHashMap<>(initialCap, 0.75f, 64)` để mở rộng số Segment ngay từ đầu (sau lúc `new` không thể đổi lại số Segment!).
2. **Chưa có `computeIfAbsent` trên Java 7:** Code Java 7 chỉ có **`putIfAbsent(key, value)`**. Cạm bẫy kinh điển: nếu viết `cache.putIfAbsent(k, expensiveLoad(k))`, mọi thread đều phải **chạy `expensiveLoad(k)` trước** rồi thread thua mới ném bỏ kết quả vừa tốn công gọi DB! Để giải quyết *"chỉ load 1 lần"* (*memoizer* kinh điển trong *Java Concurrency in Practice* Ch. 5) trên Java 7, hãy lưu **`FutureTask<V>`** vào `ConcurrentHashMap<K, FutureTask<V>>` bằng `putIfAbsent`, rồi **chỉ thread nào thắng `putIfAbsent == null` mới gọi `futureTask.run()`**, các thread kia gọi `.get()` chờ cùng một `FutureTask` đó!
3. **Cẩn trọng khi gọi `size()` trong vòng lặp / hot-path Java 7:** Vì Java 7 có thể rơi vào nhánh **lock toàn bộ 16 `Segment`** nếu bảng đang có thay đổi liên tục qua 2 lượt đếm thử, tuyệt đối không gọi `chm.size()` trong log ở mỗi request!

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo đạc thực tế:
1. **Unit Tests (`ChmLabTest`):** **3/3 tests pass** (`0.262 s`).
2. **Benchmark Throughput (`12 threads x 250,000 ops = 3,000,000 ops`, 4,096 keys):**
   - `100% Read`: `Collections.synchronizedMap` = **`168 ms`** vs `ConcurrentHashMap` = **`52 ms`** (**nhanh hơn ~3.2x**).
   - `90% Read / 10% Write`: `Collections.synchronizedMap` = **`189 ms`** vs `ConcurrentHashMap` = **`37 ms`** (**nhanh hơn ~5.1x** — hoàn toàn tránh được cổ chai global monitor!).
3. **Bẫy đệ quy `computeIfAbsent` (`"Aa"` vs `"BB"` cùng `hashCode == 2112`):**
   - Output thực tế trên JDK 21: **`IllegalStateException: Recursive update`** *(trên JDK 8 rơi vào deadlock treo vĩnh viễn)*.
4. **Deadlock chéo 2 thread `computeIfAbsent` (`"KEY-ALPHA"` $\leftrightarrow$ `"KEY-BETA"` trên JDK 21):**
   - Đo từ forked JVM qua `ThreadMXBean.findDeadlockedThreads()`:
     **`Deadlocked threads detected: 2 | chm-dl-1 [BLOCKED] lock=ConcurrentHashMap$ReservationNode@... | chm-dl-2 [BLOCKED] lock=ConcurrentHashMap$ReservationNode@...`**
5. **Null semantics & Single-Flight Solution:**
   - `put(null, v)` $\to$ `NullPointerException`; `put(k, null)` $\to$ `NullPointerException`.
   - `SingleFlightCachePattern`: `12` caller cùng gọi đồng thời key `"RATE-USD"` chỉ kích hoạt đúng **`1` lần gọi Upstream DB**!

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cấu trúc | Điểm mạnh | Điểm yếu / Chi phí | Khi nào **KHÔNG** dùng |
| :--- | :--- | :--- | :--- |
| **`ConcurrentHashMap`** | Đọc lock-free, ghi theo bin siêu mượt (`37 ms vs 189 ms` ở 12T), có `mappingCount()` chống tranh chấp đếm | Tốn thêm bộ nhớ (`CounterCell[]`, `Node` volatile), không giữ thứ tự insertion, không cho `null`, thao tác phức hợp nhiều bước vẫn có race | Cần thứ tự LRU/Insertion (`LinkedHashMap` bọc lock hoặc Caffeine), hoặc logic đọc+sửa nguyên tử phụ thuộc qua **nhiều key khác nhau** |
| **`Collections.synchronizedMap`** | Có thể bọc `LinkedHashMap` / `TreeMap` để giữ thứ tự; cho phép `null` | **1 khóa chung cho cả đọc lẫn ghi**, nghẽn nặng dưới đa luồng | Mọi cache/registry truy cập từ nhiều HTTP thread |
| **`ConcurrentSkipListMap`** | Duy trì khóa **được sắp xếp (`SortedMap`)** bằng lock-free skip list ($O(\log n)$), hỗ trợ `subMap`/`ceilingKey` | Chậm hơn CHM ở `get`/`put` đơn lẻ ($O(\log n)$ vs $O(1)$) | Không cần truy vấn theo dải thứ tự (*range query*) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Làm tác vụ blocking I/O (JDBC/HTTP) hoặc Virtual Thread pinning ngay bên trong `computeIfAbsent`** — *Triệu chứng:* Một API bị đối tác chậm, tự dưng hàng loạt key khác (có % hash trùng bucket hoặc khi map resize) cũng treo đồng loạt, hoặc Virtual Thread bị ghim cứng carrier! *Cách tránh:* Không bao giờ làm I/O giữ bin lock trong `computeIfAbsent`; dùng mẫu **Single-Flight `CompletableFuture`** hoặc **Caffeine `AsyncLoadingCache`**!
2. **Tưởng dùng `ConcurrentHashMap` là hết sạch Race Condition với logic 2 bước (*Compound Actions*)** — *Triệu chứng:* Viết `if (!map.containsKey(k)) map.put(k, new AtomicLong());` hoặc `Integer c = map.get(k); map.put(k, c + 1);` vẫn bị mất dữ liệu dưới tải cao! *Nguyên nhân:* CHM chỉ bảo vệ **từng lời gọi đơn lẻ (`get`, `put`)**, không khóa gộp 2 lời gọi rời rạc! *Cách tránh:* Dùng **atomic compound methods** (`computeIfAbsent`, `merge(k, 1L, Long::sum)`, `compute`, `replace(k, oldV, newV)`).
3. **Nhớ sai về `keySet()` / `forEach` snapshot hoặc lạm dụng `size() == 0` để dọn dẹp** — *Triệu chứng:* Đếm `size()` bị trễ nhỏ lúc cao điểm hoặc `map.values()` có thêm phần tử vừa được thêm ngay trong lúc đang duyệt; ngoài ra dùng key là **mutable object đổi `hashCode()` sau khi put** làm mất luôn entry khỏi bin! *Cách tránh:* Key phải bất biến (`String`, `Long`, immutable `record`), dùng `isEmpty()` kiểm tra rỗng, `mappingCount()` cho kích thước `long`.

---

## 8. Liên hệ thực tế công việc

Áp dụng trực tiếp trên codebase **Java 7 / JBoss AS 7.1.1**:
1. Tìm mọi `Collections.synchronizedMap(...)` hoặc `Hashtable` trong code legacy đang đóng vai trò lookup cache/session map $\to$ chuyển sang `ConcurrentHashMap` (trừ khi thực sự cần `null` hoặc thứ tự `LinkedHashMap`).
2. Kiểm tra các hàm lazy-load kiểu `if (cache.get(k) == null) { v = load(k); cache.put(k, v); }` trong codebase Java 7: nếu `load(k)` tốn tài nguyên (gọi DB, parse XML, tạo `JAXBContext` / `Pattern`), hãy thay bằng mẫu `FutureTask` + `putIfAbsent` để nhiều request tới cùng lúc không dẫm chân chạy `load(k)` nhiều lần!

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Trình bày khác biệt kiến trúc cốt lõi giữa **`ConcurrentHashMap` Java 7** (`Segment[]`) và **Java 8+** (`Node[]` + CAS + `synchronized` per bin + `TreeBin`).
2. Cơ chế **`get()`** trong CHM Java 8+ làm sao đảm bảo thấy được giá trị mới nhất mà **không cần dùng bất kỳ lock nào**?
3. **`size()` / `mappingCount()`** trong CHM Java 8+ đếm bằng cách nào để tránh tụt tốc độ ghi dưới nhiều thread? So sánh với Java 7!
4. Khi nào **`computeIfAbsent` gây ra lỗi đệ quy hoặc Deadlock thật** (nêu cả 1-thread lẫn 2-thread cyclic), và tại sao không được chạy HTTP/DB bên trong nó?
5. Tại sao **`ConcurrentHashMap` cấm hoàn toàn `null` key và `null` value**, trong khi `HashMap` thông thường lại cho phép?

---

## 10. Cheatsheet 1 trang

| Hạng mục | Ghi nhớ nhanh |
| :--- | :--- |
| **Java 7 vs Java 8+** | J7: `Segment[]` (`16` `ReentrantLock`); J8+: **CAS trên bin rỗng + `synchronized(binHead)` từng bucket** + Red-Black Tree (`>=8` & table `>=64`) |
| **So với `synchronizedMap`** | `synchronizedMap` khóa toàn cục cả `get()` lẫn `put()` (`189 ms` vs **`37 ms`** ở 90R/10W 12 threads) |
| **`size()` / `mappingCount()`** | J8+ dùng `baseCount` + `@Contended CounterCell[]` giống `LongAdder` (ước lượng gần đúng, không lock!) |
| **`computeIfAbsent` traps** | Giữ **`synchronized (ReservationNode/binHead)`** suốt lúc chạy lambda! Đệ quy cùng bin $\to$ `IllegalStateException` (J9+) / treo (J8); **chéo 2 thread A $\leftrightarrow$ B vẫn Deadlock 100% trên J21!** |
| **Tại sao cấm `null`?** | Đa luồng tạo ra **TOCTOU ambiguity**: `get(k) == null` không phân biệt được *"chưa có"* hay *"value = null"* vì `containsKey(k)` gọi sau có thể đã bị thread khác sửa! |
| **Compound Ops & Legacy J7** | Tránh `if (!containsKey) put()`; dùng `merge` / `compute`; trên **Java 7** dùng `putIfAbsent` + `FutureTask` thay cho `computeIfAbsent` |

---

## 11. Tài liệu tham khảo

- OpenJDK `ConcurrentHashMap` Source & Javadoc, [*Java SE 21 API Specification*](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ConcurrentHashMap.html).
- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 5 (*Building Blocks*: `ConcurrentHashMap`, Memoizer với `FutureTask`).
- Doug Lea, [*Concurrency JSR-166 Interest Site & Striped64/ConcurrentHashMap v8 Design*](https://gee.cs.oswego.edu/dl/concurrency-interest/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-07 · ReentrantLock, ReadWriteLock, StampedLock](../07-locks-reentrant-stamped/README.md)
