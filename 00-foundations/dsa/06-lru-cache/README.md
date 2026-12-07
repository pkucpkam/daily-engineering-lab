---
id: DSA-06
title: "LRU Cache"
domain: 00-foundations/dsa
phase: Y1Q1
kind: lesson
status: draft
prerequisites: [DSA-05]
related_lessons: [READ-03, CONC-06]
related_existing: []
last_updated: 2026-11-28
---

# DSA-06 · LRU Cache

> **TL;DR** — Một **LRU (Least Recently Used) Cache** đạt cả `get()` và `put()` trong **$O(1)$** nhờ ghép đôi **`HashMap<K, Node>`** (tra cứu vị trí trong $O(1)$) với **Doubly Linked List** (rút một node ở bất kỳ đâu và đẩy lên đầu MRU trong $O(1)$ mà không cần dịch mảng). Trong Java chuẩn, `new LinkedHashMap<>(cap, 0.75f, true)` kết hợp `removeEldestEntry()` đã cài sẵn cơ chế này — nhưng **KHÔNG thread-safe kể cả khi chỉ gọi `get()`** vì mỗi lần đọc đều sửa con trỏ danh sách liên kết! Để chịu tải đa luồng mà không lock toàn bảng, ta dùng **Lock Striping (Sharded LRU)** hoặc hiện đại hơn là **`ConcurrentHashMap` + Ring Buffer bất đồng bộ** (như **Caffeine**, xem [READ-03](../../code-reading/03-guava-cache-walkthrough/README.md)). Đặc biệt, LRU thuần rất yếu trước **scan pattern** (một đợt đọc tuần tự dữ liệu lạnh có thể quét sạch toàn bộ cache nóng!).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | DSA thực dụng |
| **Tiên quyết** | [DSA-05](../05-graph-bfs-dfs/README.md) |

**Phạm vi bắt buộc**
- HashMap + doubly linked list
- LinkedHashMap accessOrder
- thread-safe LRU
- LRU vs LFU

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Làm LRU thread-safe mà không lock toàn bộ?
- Khi nào LRU tệ (scan pattern)?

**Ý tưởng lab / demo**
- Cài LRU O(1) + test đồng thời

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

Ba sự cố hay gặp khi tự cài hoặc dùng cache trong backend Java:

1. **Dùng `LinkedHashMap(accessOrder = true)` không đồng bộ hóa cho cache chia sẻ giữa các HTTP request → sập thread với `ConcurrentModificationException` hoặc vòng lặp con trỏ:** Nhiều người nghĩ "chỉ gọi `get()` lúc đọc cấu hình thôi, không sao" — nhưng `accessOrder = true` biến `get()` thành **thao tác GHI** (sửa `before`/`after` pointer trên danh sách liên kết đôi)!
2. **Dùng `Collections.synchronizedMap(linkedHashMap)` để chữa cháy → nghẽn cổ chai `100%` lock contention:** Mọi thread đọc song song trên `8–16` CPU cores đều phải xếp hàng qua **1 khóa duy nhất** để di chuyển node lên đầu danh sách.
3. **Cache hit-rate rớt từ `95%` xuống `0%` mỗi khi chạy batch export cuối ngày (Scan Pattern Pollution):** Một batch job quét 1 lượt `50.000` mã sản phẩm cũ ít người xem qua chính LRU Cache của web app — toàn bộ `10.000` sản phẩm đang hot bị đá văng khỏi cache, làm `SELECT` đổ ập xuống PostgreSQL gây latency spike!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung **LRU Cache** như **một giá sách xếp theo thứ tự vừa chạm gần nhất + cuốn sổ mục lục đặt bên cạnh**:

- **Cuốn sổ mục lục (`HashMap<K, Node>`):** Ghi chính xác cuốn sách `K` đang đứng ở vị trí `Node` nào trên giá sách (tìm tới ngay lập tức trong **$O(1)$**, không phải đi rà từ đầu giá).
- **Giá sách móc nối hai chiều (`Doubly Linked List` giữa 2 chốt giả `head` và `tail`):**
  - Ngay sát `head` là **MRU (Most Recently Used)** — cuốn sách vừa mới mở đọc hoặc mới mua về.
  - Ngay sát `tail` là **LRU (Least Recently Used)** — cuốn sách bị bỏ quên lâu nhất.
  - Mỗi lần đọc trúng (`get(k)`): nhờ sổ mục lục rút cuốn sách đó ra giữa giá (**unlink $O(1)$** nhờ biết cả `prev` và `next`) và đặt lên ngay sát `head`.
  - Khi giá đầy (`size == capacity`) mà có sách mới: vứt thẳng cuốn sát `tail` (`tail.prev`) trong **$O(1)$**!

**Chỗ ẩn dụ không còn đúng:**
Trên giá sách thật, việc nhấc 1 cuốn sách lên đầu đòi hỏi một mình bạn cầm và không đụng chạm ai; còn trong cache đa luồng, nếu hai người cùng đọc 2 cuốn sách khác nhau mà giá chỉ có **1 cái khóa cửa (`synchronized`)**, người thứ hai vẫn phải đứng chờ! Và nếu một người dọn kho mang `1.000` cuốn sách rác đi qua giá sách đúng một lần (scan pattern), giá sách LRU sẽ vứt hết toàn bộ sách hay của bạn vào thùng rác!

```mermaid
flowchart LR
    subgraph "HashMap O(1)"
        M1["key='A'"] --> NA
        M2["key='B'"] --> NB
        M3["key='C'"] --> NC
    end

    subgraph "Doubly Linked List (MRU -> LRU)"
        HEAD["head (sentinel)"] <--> NA["A (MRU)"]
        NA <--> NC["C"]
        NC <--> NB["B (LRU - sắp bị evict!)"]
        NB <--> TAIL["tail (sentinel)"]
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Kết hợp `HashMap` + Doubly Linked List & 2 Sentinel Nodes

Tại sao phải dùng **Doubly Linked List** (2 con trỏ `prev` và `next`) thay vì Singly Linked List?
- Khi `get(k)` tìm thấy `Node` từ `HashMap` trong $O(1)$, bạn muốn **gỡ `Node` đó ra khỏi giữa danh sách**. Nếu chỉ có `next` (Singly Linked List), bạn không biết nút đứng liền trước (`prev`) là ai nên buộc phải duyệt từ `head` tốn **$O(n)$**! Có `prev` + `next` thì `node.prev.next = node.next; node.next.prev = node.prev;` chỉ tốn đúng **$O(1)$**.
- **Mẹo dùng 2 Sentinel Nodes (`head` & `tail` rỗng):** Luôn giữ sẵn 2 node giả cố định ở hai đầu (`head.next == tail` lúc rỗng). Mọi node dữ liệu thật đều luôn nằm **kẹp giữa** 2 node khác (`node.prev != null` và `node.next != null`), xóa sạch mọi câu lệnh `if (node == head)` / `if (tail == null)` dễ sinh bug con trỏ null!

### 3.2 `java.util.LinkedHashMap` (`accessOrder = true`)

Trong JDK, `LinkedHashMap` kế thừa trực tiếp từ `HashMap` và gắn thêm 2 con trỏ `before`, `after` vào mỗi `Entry`:
```java
Map<String, String> lru = new LinkedHashMap<>(16, 0.75f, true) { // tham số thứ 3: accessOrder = true!
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
        return size() > maxEntries;
    }
};
```
- Khi `accessOrder = false` (mặc định): duy trì thứ tự **chèn (`insertion-order`)** — `get()` không đổi vị trí.
- Khi `accessOrder = true`: duy trì thứ tự **truy cập (`access-order`)** — cả `get()` và `put()` (ghi đè key cũ) đều gọi `afterNodeAccess(e)` đẩy entry xuống cuối danh sách (tức `head` là **eldest / LRU**, `tail` là **MRU** — ngược đầu với quy ước của mình nhưng logic hệt nhau!).
- **Cảnh báo:** `LinkedHashMap` **KHÔNG thread-safe**. Dù chỉ gọi `get()`, `afterNodeAccess()` vẫn sửa cấu trúc con trỏ đôi, dễ gây mất node hoặc vòng lặp hỏng danh sách nếu 2 thread cùng gọi `get()`.

### 3.3 Trả lời câu hỏi sâu #1: Làm LRU thread-safe mà không lock toàn bộ?

Nếu bọc `Collections.synchronizedMap(linkedHashMap)`, toàn bộ thao tác đọc/ghi chạy nối đuôi nhau trên **1 mutex duy nhất**. Để tăng khả năng chịu tải đa luồng, có `2` kiến trúc chính ngoài thực tế:

1. **Lock Striping / Sharded LRU (Kiểu Guava `Cache` — `LocalCache$Segment`):**
   - Chia cache tổng dung lượng `C` thành $S = 2^k$ phân vùng độc lập (**Shards / Segments**, vd `16` hoặc `32` segments), mỗi shard chứa một `HandcraftedLruCache(C / S)` được bảo vệ bởi **`ReentrantLock` riêng**!
   - Khi `get(key)` hoặc `put(key, val)`: băm `h = key.hashCode(); h ^= (h >>> 16);` và lấy shard `segments[h & (S - 1)]`.
   - **Được gì:** `16` luồng truy cập vào các key khác nhau có thể chạy song song trên 16 khóa độc lập, giảm tranh chấp lock xuống **$\sim 1/S$**.
   - **Đánh đổi:** (a) Độ chính xác LRU chỉ là **cục bộ trong từng shard** (nếu 1 shard bị lệch hash hoặc 1 hot key cực nóng tập trung toàn bộ vào đúng shard số `3`, shard đó vẫn bị contention và có thể evict sớm hơn shard khác); (b) mỗi lần `get()` vẫn phải lấy `lock()` của shard đó!
2. **Reads Lock-Free + Asynchronous Ring Buffer (Kiểu Caffeine — `READ-03`):**
   - Lưu trữ dữ liệu bằng **`ConcurrentHashMap`** (đọc `get()` hoàn toàn **không lock**, không sửa linked list ngay lập tức!).
   - Mỗi lần đọc trúng (`read hit`), ghi sự kiện nhẹ vào một **Lossy Striped Ring Buffer** theo thread; khi buffer đầy hoặc có thao tác ghi, chỉ **1 thread thắng `tryLock()`** mới drain buffer sang danh sách eviction (W-TinyLFU) theo batch!
   - Xem phân tích mã nguồn chi tiết sự tiến hóa từ Guava Segment sang Caffeine ở bài [READ-03](../../code-reading/03-guava-cache-walkthrough/README.md).

### 3.4 Trả lời câu hỏi sâu #2: Khi nào LRU tệ (Scan Pattern) & LRU vs LFU?

**Tình huống chết người của LRU thuần — Scan Pattern Pollution:**
- Giả sử cache có dung lượng **`1.000`** entries và đang giữ **`600` sản phẩm cực nóng** (tỷ lệ trúng cache **100%**).
- Bỗng có một batch job hoặc crawler đọc tuần tự `1.500` sản phẩm cũ (chỉ đọc **đúng 1 lần** rồi thôi — *one-hit wonders*).
- Vì LRU thuần luôn đưa bất kỳ key nào mới đụng vào lên đầu MRU không phân biệt "đã dùng `500` lần" hay "mới dùng `1` lần", `1.500` key lạnh đi qua sẽ **đẩy sạch `100%` tập `600` sản phẩm nóng ra khỏi cache** (`hit-rate` rớt từ `100%` xuống **`0%`** ngay trong lab bên dưới!).

#### So sánh các chiến lược Eviction: LRU vs LFU vs Segmented 2Q / W-TinyLFU

| Thuật toán | Tiêu chí giữ lại | Điểm mạnh | Điểm yếu chí mạng | Cách thực tế khắc phục |
| :--- | :--- | :--- | :--- | :--- |
| **LRU** | Thời gian dùng **gần nhất** (*Recency*) | Đơn giản $O(1)$, thích nghi nhanh với xu hướng mới | **Scan Pattern:** 1 đợt đọc lạnh phá sạch hot set! | Segmented 2Q (InnoDB Midpoint), Clock-Sweep + Ring Buffer (PostgreSQL) |
| **LFU** | Số lần dùng **nhiều nhất** (*Frequency*) | Miễn nhiễm hoàn toàn với scan 1 lần! | **Cache Pollution theo lịch sử:** key hot tháng trước (`count=100.000`) chiếm chỗ mãi dù không ai xem nữa; tốn cấu trúc đếm tần suất | **W-TinyLFU (Caffeine):** kết hợp *Count-Min Sketch* tự chia đôi tần suất định kỳ (**aging/reset**) + cửa sổ **Window LRU** |
| **Segmented 2Q / W-TinyLFU** | Kết hợp *Recency + Frequency* (vào Probation trước, hit lần 2 mới vào Protected) | Chống được Scan Pattern lẫn stale hot keys | Phức tạp hơn LRU thuần | Chuẩn thực tế cho Java (**Caffeine**), Database Buffer Pool |

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/lab/dsa/lru/](./lab/src/main/java/lab/dsa/lru/):

```java
// ❌ SAI: Dùng LinkedHashMap(accessOrder=true) trực tiếp trong web server đa luồng!
private static final Map<String, Object> BROKEN_LRU =
        new LinkedHashMap<>(100, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Object> e) {
                return size() > 1000;
            }
        };
// Dù thread chỉ gọi BROKEN_LRU.get(key), afterNodeAccess() bên trong vẫn sửa con trỏ đôi -> race condition!
```

```java
// ✅ ĐÚNG (tự cài / học cơ chế): ShardedLruCache chia S=16 shards độc lập với ReentrantLock riêng
ShardedLruCache<Integer, String> sharded = new ShardedLruCache<>(4096, 16);
// ✅ ĐÚNG (production Java 8–21): Dùng Caffeine (W-TinyLFU + lock-free ConcurrentHashMap reads)!
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Không có Caffeine 3.x (yêu cầu Java 11+) hay `HashMap.newHashMap(cap)` (Java 19+):** Nếu bạn đang duy trì hệ thống **Java 7** và cần cache in-memory thread-safe có giới hạn dung lượng + TTL, **đừng** tự viết `synchronized LinkedHashMap` nếu concurrency cao — hãy dùng **Guava `CacheBuilder`** (`guava` bản hỗ trợ Java 7 dùng mô hình Segment Locking tương tự `ShardedLruCache` trong lab này), hoặc nâng cấp lên `ConcurrentHashMap` + giới hạn / dọn định kỳ.
2. **Nếu buộc dùng `LinkedHashMap` trên Java 7 cho cache nhỏ ít ghi hoặc đơn luồng (vd cache theo request trong `ThreadLocal`):** Đừng quên `HashMap` / `LinkedHashMap` không thread-safe, và nếu nhét vào `ThreadLocal` trên JBoss thì bắt buộc gọi `.remove()` trong `finally` ([JVM-10](../../../01-software-engineering/java-jvm/10-metaspace-classloader-leak/README.md))!

---

## 5. Quan sát & đo đạc

Chạy lab kiểm chứng trực tiếp trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế:
1. **JUnit (`LruLabTest`):** **3/3 tests pass** (`0.149 s`), kiểm chứng eviction $O(1)$, an toàn đa luồng trên `ShardedLruCache`, và sụp đổ hit-rate dưới scan pattern.
2. **Benchmark đa luồng (`8 threads × 500.000 ops`, sau warmup JIT):**
   - `GlobalLockedLruCache (1 lock)`: **`555 ms`**
   - `ShardedLruCache (16 shards)`: **`404 ms`** (nhanh hơn **`1.37×`** do giảm tranh chấp lock xuống 16 phân vùng). *(Lưu ý: bản `ShardedLruCache` vẫn phải lấy `ReentrantLock` cho mỗi `get()`; để tăng gấp nhiều lần hơn nữa cần thiết kế lock-free read như Caffeine ở `READ-03`!)*
3. **Scan Pattern Pollution (`cache cap = 1.000`, `600` hot keys, quét `1.500` cold keys):**
   - **Pure LRU:** Before scan = **`100.0%`** $\to$ After cold scan = **`0.0%`** (*bị xóa sạch hoàn toàn!*)
   - **Segmented Two-Queue (`Probation 30% + Protected 70%`):** Before scan = **`100.0%`** $\to$ After cold scan = **`100.0%`** (*giữ nguyên toàn bộ 600 hot keys!*)

*(Chi tiết hướng dẫn & bài toán LFU $O(1)$ xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Giải pháp | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`HandcraftedLruCache` / `LinkedHashMap`** | Cực nhẹ, $O(1)$ chuẩn | **KHÔNG thread-safe**, dễ chết dưới scan pattern | Cache cục bộ trong 1 thread hoặc thuật toán single-thread |
| **`Collections.synchronizedMap(LinkedHashMap)`** | Đơn giản 1 dòng code trên JDK chuẩn | 1 lock toàn cục cho cả `get()` và `put()`, nghẽn CPU khi > 4 threads | Cache rất ít traffic (< vài trăm req/s) |
| **`ShardedLruCache` / Guava `Cache`** | Chia lock theo $S$ shards, thread-safe, cài được trên Java 7 | Vẫn cần lock ở từng `get()`, LRU chỉ chuẩn trong phạm vi từng shard | Hệ thống Java 7 / JBoss hoặc cần kiểm soát lock đơn giản không phụ thuộc thư viện lớn |
| **Caffeine (`W-TinyLFU`)** | Đọc lock-free hoàn toàn, **kháng scan pattern** gần như tuyệt đối | Tốn thêm chút bộ nhớ buffer & FrequencySketch | **Mọi cache in-memory production trên Java 8–21+** |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng `LinkedHashMap(accessOrder = true)` không đồng bộ cho cache đa luồng** — *Triệu chứng:* `ConcurrentModificationException`, mất entry ngẫu nhiên, hoặc `NullPointerException` bên trong `afterNodeAccess` dù code chỉ gọi `map.get(k)`! *Nguyên nhân:* `accessOrder = true` sửa con trỏ `before`/`after` ngay trong `get()`. *Cách tránh:* Không bao giờ chia sẻ `LinkedHashMap` trần giữa nhiều thread.
2. **Dùng `LRU` thuần chung cho cả truy vấn online và batch export / crawler** — *Triệu chứng:* Cứ đúng 01:00 sáng hoặc khi nhân viên xuất Excel 50.000 dòng, cache hit-rate tụt về `0%`, DB CPU nhảy lên `100%`. *Nguyên nhân:* Scan pattern đẩy sạch tập nóng ra khỏi LRU. *Cách tránh:* Dùng **W-TinyLFU (Caffeine)**, hoặc tách bypass cache cho batch job (`cache.getIfPresent` chứ không nạp vào cache khi chạy scan!).
3. **Cache có LRU nhưng KHÔNG đặt giới hạn kích thước (`maximumSize`) hoặc ước lượng theo số entry thay vì dung lượng byte** — *Triệu chứng:* Server đặt `maximumSize = 10_000` an toàn cho String nhỏ, nhưng một ngày có user lưu danh sách 10.000 report DTO mỗi cái nặng `2 MB` $\implies$ `10.000 × 2 MB = 20 GB` gây **`OutOfMemoryError: Java heap space`**. *Nguyên nhân:* Đếm số lượng entry mà quên trọng số kích thước mỗi value (`weigher`). *Cách tránh:* Đặt giới hạn theo **tổng byte ước lượng (`maximumWeight`)** hoặc giới hạn cứng kích thước object được phép cache.

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1**:
1. Kiểm tra lại toàn bộ chỗ đang dùng `LinkedHashMap` hoặc `HashMap` làm cache ở biến `static` / `@Singleton` EJB: nếu chưa có lock hoặc đang dùng `Collections.synchronizedMap`, cân nhắc chuyển sang Guava `CacheBuilder.newBuilder().maximumSize(...).expireAfterWrite(...)` (hoặc cài đặt `ShardedLruCache` có kích thước tối đa rõ ràng).
2. Khi chạy các batch export báo cáo Excel lớn (nhiều ngàn hợp đồng/chứng từ nối tiếp), **đừng** gọi qua hàm service có ghi cache LRU dùng chung với API online — hãy đọc trực tiếp qua JDBC streaming (`ResultSet`) để không phá sạch cache nóng của người dùng thật!

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Tại sao cài đặt LRU Cache $O(1)$ cần ghép đúng **HashMap + Doubly Linked List** (mà không dùng Singly Linked List hay `ArrayList`)? Hai sentinel node `head` / `tail` giải quyết điều gì?
2. Tại sao `new LinkedHashMap<>(16, 0.75f, true)` lại **không an toàn cho đa luồng ngay cả khi chỉ gọi `get()`**?
3. Trình bày `2` cách làm LRU Cache thread-safe mà không dùng 1 global lock (`Sharded LRU` vs kiến trúc `Ring Buffer` kiểu Caffeine) và đánh đổi của từng cách.
4. Giải thích hiện tượng **Scan Pattern Pollution**: khi nào LRU thuần bị sụp đổ hit-rate, và **Segmented 2Q / W-TinyLFU** khắc phục nó bằng cơ chế gì?
5. So sánh **LRU** vs **LFU**: ưu nhược điểm của mỗi loại và tại sao ngoài thực tế ít ai dùng LFU nguyên thủy không có cơ chế giảm tần suất (*aging*)?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Cấu trúc LRU $O(1)$** | `HashMap<K, Node>` (tìm $O(1)$) + **Doubly Linked List** có `head`/`tail` sentinel (unlink & moveToHead $O(1)$) |
| **`LinkedHashMap`** | `new LinkedHashMap<>(cap, 0.75f, true)` + override `removeEldestEntry`; **KHÔNG thread-safe kể cả `get()`** |
| **Thread-safe không global lock** | **Sharded LRU** (chia $2^k$ segments + `ReentrantLock` mỗi shard) hoặc **Caffeine** (`ConcurrentHashMap` + async ring buffer) |
| **Điểm yếu LRU (Scan Pattern)** | 1 lượt quét lạnh $\ge \text{capacity}$ xóa sạch hot keys (`hit-rate -> 0%`)! |
| **Kháng Scan Pattern** | **Segmented 2Q** (`Probation` + `Protected`), **InnoDB Midpoint**, **W-TinyLFU (Caffeine)** |
| **Điểm yếu LFU nguyên thủy** | Key cũ tích lũy tần suất quá lớn ở lại mãi dù hết hot (*stale pollution*) nếu không có aging/reset |

---

## 11. Tài liệu tham khảo

- OpenJDK Source Code, [`java.util.LinkedHashMap`](https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/LinkedHashMap.java) (`accessOrder`, `afterNodeAccess`, `removeEldestEntry`).
- Ben Manes, [*Caffeine High Performance Caching Library & W-TinyLFU Design*](https://github.com/ben-manes/caffeine/wiki/Efficiency).
- Gil Einziger, Roy Friedman, Ben Manes, [*TinyLFU: A Highly Efficient Cache Admission Policy*](https://arxiv.org/abs/1512.00727).
- MySQL InnoDB Official Documentation, [*Making the Buffer Pool Scan Resistant (Midpoint Insertion)*](https://dev.mysql.com/doc/refman/8.4/en/innodb-buffer-pool.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DSA-07 · Sorting & Binary search thực dụng](../07-sorting-searching/README.md)
