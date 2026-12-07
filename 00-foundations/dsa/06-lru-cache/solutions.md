# DSA-06 · Đáp án — LRU Cache

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Với **Singly Linked List** (chỉ có `next`), khi `HashMap` tìm ra `node` ở giữa danh sách, muốn cắt `node` ra (`prev.next = node.next`), bạn **không có cách nào biết `prev` là node nào** ngoài việc duyệt từ `head` cho tới khi gặp `cur.next == node` $\implies$ độ phức tạp tụt từ $O(1)$ xuống **$O(n)$**!
- Khi thêm con trỏ **`prev`** (Doubly Linked List), ta nối trực tiếp `node.prev.next = node.next` và `node.next.prev = node.prev` trong **$O(1)$**.
- Thêm **2 sentinel node giả `head` và `tail`**: đảm bảo mọi node dữ liệu thật luôn có `node.prev != null` và `node.next != null`, triệt tiêu hoàn toàn các nhánh `if (node == head)` / `if (node == tail)` dễ gây lỗi null pointer khi tháo/gắn node đầu-cuối!
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
**CÓ — `accessOrder = true` VẪN BỊ RACE CONDITION NGAY CẢ KHI CHỈ GỌI `get()`!**
- Khi `accessOrder = false` (mặc định), `get()` chỉ đọc bảng băm và trả về giá trị (nếu map không bị `put`/`resize` thì đọc đồng thời an toàn).
- Nhưng khi **`accessOrder = true`**, mỗi lần `map.get(key)` tìm thấy entry, `LinkedHashMap` lập tức gọi **`afterNodeAccess(e)`** để tháo `e` khỏi vị trí cũ và nối `e` vào cuối (`tail`) bằng cách sửa các trường `e.before`, `e.after`, `tail`, `modCount`!
- Khi 2 thread cùng gọi `get()` không đồng bộ, chúng ghi đè chéo con trỏ `before`/`after` của nhau $\implies$ đứt gãy danh sách đôi, tạo vòng lặp hoặc văng `NullPointerException` / `ConcurrentModificationException`!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **2 hạn chế của `ShardedLruCache` so với kiến trúc Caffeine:**
   - **Vẫn phải lấy `ReentrantLock` ở mỗi lần `get()`:** Khi có 1 hot key cực nóng (vd 50% traffic đánh vào cùng 1 key), toàn bộ các thread đều băm vào **đúng 1 shard duy nhất** và vẫn tranh chấp `lock` trên shard đó! Ngược lại, Caffeine đọc qua `ConcurrentHashMap` **lock-free 100%**.
   - **Eviction chỉ mang tính cục bộ từng shard:** Mỗi shard chỉ giữ `capacity / S` phần tử độc lập nên nếu phân bố dữ liệu hơi lệch, một shard có thể evict mất entry còn ấm trong khi shard khác vẫn rảnh.
2. **Tại sao phải `h ^= (h >>> 16)` trước khi `h & (S - 1)`:**
   Vì `S` (số shard, vd `16`) nhỏ nên phép `h & 15` chỉ dùng 4 bit thấp nhất của `hashCode()`. Trộn 16 bit cao xuống 16 bit thấp tránh trường hợp nhiều key chỉ khác nhau ở bit cao (như `Long` ID bội số hoặc chuỗi có hậu tố giống nhau) dồn hết vào cùng 1 shard!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Chuyện gì xảy ra với Pure LRU khi job đọc `12.000` sản phẩm lạnh?**
   Vì `12.000 > 10.000` (dung lượng cache), toàn bộ **`3.000` sản phẩm nóng (hit-rate `92%`) bị đẩy văng sạch khỏi cache** và bị thay thế bởi `10.000` sản phẩm cuối cùng của batch job (những sản phẩm không ai đọc lại nữa!). Hit-rate của người dùng thật rớt về gần `0%`, mọi request đổ xuống DB!
2. **Điểm yếu của LFU nguyên thủy sau vài tuần chạy:**
   **Cache Pollution do "công thần cũ" (Stale Frequency Pollution):** Một sản phẩm flash-sale hot hồi tháng trước tích lũy `frequency = 500.000`. Sang tháng này hết khuyến mãi không ai xem nữa, nhưng bất kỳ sản phẩm mới nào ra mắt có `frequency = 1..50` đều bị LFU đẩy ra ngay lập tức không thể chen vào thay thế cái bóng `500.000` kia được! (Đó là lý do **W-TinyLFU** phải định kỳ **chia đôi toàn bộ bộ đếm `reset()`** để quên dần quá khứ!)
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
Trace từng bước (`head` = MRU, `tail` = LRU, `cap = 3`):
- `put(1, A)` $\to$ `[1:A]`
- `put(2, B)` $\to$ `[2:B, 1:A]`
- `put(3, C)` $\to$ `[3:C, 2:B, 1:A]`
- `get(1)` $\to$ đẩy `1` lên đầu: `[1:A, 3:C, 2:B]` (`2` thành LRU!)
- `put(4, D)` $\to$ đầy! **Evict `2`** $\to$ `[4:D, 1:A, 3:C]` (`3` thành LRU)
- `get(2)` $\to$ miss (`null`, không đổi thứ tự)
- `put(3, C2)` $\to$ cập nhật `3` và đẩy lên MRU: `[3:C2, 4:D, 1:A]` (`1` thành LRU!)
- `put(5, E)` $\to$ đầy! **Evict `1`** $\to$ `[5:E, 3:C2, 4:D]`

**Kết luận:**
1. Thứ tự bị evict: **`2`**, sau đó là **`1`**.
2. Trạng thái cuối (MRU $\to$ LRU): **`5:E` $\to$ `3:C2` $\to$ `4:D`**.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Chạy trong `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```
Kết quả thực tế trên máy soạn (Windows 11 · Intel i5-11400H · JDK 21.0.10):
- `3/3` tests pass (`0.149 s`).
- Benchmark `8 threads × 500.000 ops`: `GlobalLockedLruCache = 555 ms` vs `ShardedLruCache(16) = 404 ms` (nhanh hơn **`1.37×`**).
- Scan pattern (`cap=1000`, `hot=600`, `cold scan=1500`):
  - `Pure LRU`: `100.0%` $\to$ **`0.0%`**
  - `Segmented 2Q`: `100.0%` $\to$ **`100.0%`** (vì các key trong cold scan chỉ được chạm `1` lần nên chỉ luân chuyển nội bộ trong vùng `Probation 30%`, không bao giờ đủ điều kiện chen chân vào vùng `Protected 70%`!).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem mã nguồn đầy đủ của `ConstantTimeLfuCache` tại [lab/solutions/LruAndLfuComparison.java](./lab/solutions/LruAndLfuComparison.java).
- Để đạt $O(1)$ cho mọi thao tác:
  1. `values`: `Map<K, V>` lưu giá trị.
  2. `counts`: `Map<K, Integer>` lưu tần suất hiện tại của mỗi key.
  3. `buckets`: `Map<Integer, LinkedHashSet<K>>` gom nhóm các key có cùng tần suất `f` (giữ đúng thứ tự LRU bên trong mỗi `LinkedHashSet` để chọn nạn nhân lâu nhất nếu trùng tần suất!).
  4. `minFreq`: giữ tần suất nhỏ nhất đang có mặt — tăng `minFreq++` ngay khi phần tử cuối của bucket `minFreq` vừa được nâng lên `minFreq + 1`, và reset `minFreq = 1` khi thêm key mới!
- Chạy `java lab/solutions/LruAndLfuComparison.java`:
  `LinkedHashMap LRU keys: [hot, new]`
  `LFU kept 'hot': true | evicted 'scan-1': true`.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public V getOrLoad(K key, java.util.function.Function<K, V> loader) {
    Segment<K, V> seg = segmentFor(key);
    seg.lock.lock();
    try {
        V val = seg.lru.get(key);
        if (val != null) {
            return val;
        }
        val = loader.apply(key);
        if (val != null) {
            seg.lru.put(key, val);
        }
        return val;
    } finally {
        seg.lock.unlock();
    }
}
```
- **Trade-off quan trọng:** Nếu `loader.apply(key)` gọi sang PostgreSQL hoặc HTTP downstream mất `200 ms`, toàn bộ các thread khác dù đọc **key hoàn toàn khác** nhưng vô tình rơi vào **cùng shard** đó đều bị chặn `200 ms`! Do đó trong thiết kế production (xem `ARCH-07`), ta hoặc tách khóa ở mức key (`ConcurrentHashMap<K, CompletableFuture<V>>` — Singleflight), hoặc dùng `Caffeine.get(key, loader)` (khóa cục bộ theo từng entry trong bucket của `ConcurrentHashMap`!).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. Nguyên nhân gốc của 2 sự cố:**
- **(a) `NPE` / trả về `null` ngẫu nhiên ban ngày:** `ProductCache.CACHE` là `LinkedHashMap` với **`accessOrder = true`** nhưng **không có đồng bộ hóa** giữa các HTTP worker threads của JBoss! Khi nhiều thread cùng gọi `ProductCache.get(id)`, hàm `get()` thực chất **thay đổi con trỏ liên kết đôi** (`afterNodeAccess`) để đưa node lên cuối danh sách — gây data race làm hỏng cấu trúc danh sách liên kết và bảng băm!
- **(b) Hit-rate sụt từ `94%` xuống `4%` lúc 02:00 sáng:** Job tồn kho duyệt tuần tự `25.000` sản phẩm (`> capacity 10.000`) qua chính hàm có ghi cache. Bởi vì `LinkedHashMap` dùng **Pure LRU**, `10.000` sản phẩm cuối cùng trong batch job (dữ liệu lạnh) đã **đẩy sạch `100%` tập sản phẩm nóng** ra khỏi cache!

**2. Giải pháp khắc phục triệt để:**
- **Tầng kiến trúc (cả Java 7 lẫn Java 21):**
  - Tách riêng hàm truy vấn cho batch job (`findByIdBypassCache()` hoặc stream JDBC `SELECT ...` theo lô) — **tuyệt đối không để batch scan ghi đè vào online cache!**
- **Tầng cấu trúc dữ liệu cache:**
  - **Trên Java 7 / JBoss AS 7.1.1:** Thay `LinkedHashMap` trần bằng **Guava `CacheBuilder`** (`maximumSize(10_000)` + `expireAfterWrite(10, TimeUnit.MINUTES)` — bên trong dùng `Segment` locking an toàn đa luồng như `ShardedLruCache`).
  - **Trên Java 21:** Thay bằng **Caffeine (`Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(10)).build()`)** — vừa đọc lock-free qua `ConcurrentHashMap` + Ring Buffer, vừa dùng **W-TinyLFU** kháng lại scan pattern tự nhiên ngay cả khi lỡ có luồng scan lọt vào!
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **HashMap + Doubly Linked List + 2 Sentinels:** `HashMap` trỏ tới node trong $O(1)$; Doubly Linked List có `prev` và `next` nên tháo node giữa danh sách chỉ mất $O(1)$ (Singly Linked List không biết `prev` nên mất $O(n)$!). Hai sentinel `head`/`tail` rỗng đảm bảo mọi node thật luôn có 2 hàng xóm, bỏ hết code check `null` ở biên.
2. **`LinkedHashMap(accessOrder = true)` không thread-safe khi chỉ `get()`:** Vì `accessOrder = true` biến `get()` thành thao tác **ghi** (gọi `afterNodeAccess()` sửa `before`/`after` pointers để chuyển node về cuối danh sách).
3. **`2` cách làm LRU thread-safe không global lock:** (a) **Sharded LRU** (Lock Striping chia thành $S = 2^k$ segment với `ReentrantLock` riêng; nhược: vẫn lock lúc `get()` và LRU cục bộ từng shard); (b) **Caffeine** (`ConcurrentHashMap` cho đọc lock-free 100%, ghi sự kiện truy cập vào Lossy Ring Buffer và 1 thread drain theo batch).
4. **Scan Pattern Pollution:** Khi luồng đọc tuần tự dữ liệu lạnh có kích thước $\ge$ dung lượng cache đi qua Pure LRU, toàn bộ tập nóng bị đẩy sạch (`hit-rate -> 0%`). **Segmented 2Q / W-TinyLFU** chặn bằng vùng `Probation` / `Window` + `FrequencySketch` (chỉ thăng hạng lên `Protected` khi được truy cập lặp lại!).
5. **LRU vs LFU:** LRU giữ theo *Recency* (nhanh thích nghi cái mới nhưng chết dưới scan pattern); LFU giữ theo *Frequency* (chống scan tốt nhưng giữ mãi "công thần cũ" đã hết hot nếu không có cơ chế chia đôi / *aging* định kỳ như W-TinyLFU).
</details>

