# DSA-06 · Bài tập — LRU Cache

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc cấu trúc LRU $O(1)$, `LinkedHashMap`, lock striping, scan pattern & LFU | 5 | 20' |
| 🟡 L2 — Apply | Chạy lab đa luồng & scan pattern, cài LRU bằng `LinkedHashMap` và LFU $O(1)$ | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: Sập cache hit-rate mỗi 02:00 sáng & NPE trên `LinkedHashMap` | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao LRU cần Doubly Linked List mà không dùng Singly Linked List?
Giả sử bạn giữ `HashMap<K, Node>` kết hợp **Singly Linked List** (chỉ có con trỏ `next`, không có `prev`). Khi gọi `get(key)` trúng một node nằm ở giữa danh sách, độ phức tạp thời gian của thao tác đưa node đó lên đầu MRU là bao nhiêu? Vì sao thêm con trỏ `prev` + 2 sentinel node giải quyết trọn vẹn?

---

### E2. Tại sao `LinkedHashMap(16, 0.75f, true)` chết ngay cả khi chỉ gọi `get()` ở nhiều thread?
Phân tích cơ chế bên trong `LinkedHashMap` khi `accessOrder = true` và `accessOrder = false`. Nếu nhiều HTTP request thread chỉ đọc (`get()`), không thread nào gọi `put()`, liệu `accessOrder = true` có bị race condition không? Giải thích.

---

### E3. Sharded LRU vs Global Locked LRU vs Caffeine Ring Buffer
1. Tại sao `ShardedLruCache` chia làm `16` shard lại nhanh hơn `GlobalLockedLruCache`, nhưng **vẫn có 2 hạn chế** so với kiến trúc đọc lock-free của Caffeine?
2. Khi tính chỉ số shard (`h & (S - 1)`), tại sao ta nên trộn `h ^= (h >>> 16)` trước khi AND bit?

---

### E4. Scan Pattern Pollution & LRU vs LFU
Một service có cache capacity = `10.000` sản phẩm, tập nóng gồm `3.000` sản phẩm đạt hit-rate `92%`.
1. Điều gì xảy ra với **Pure LRU** nếu một job chạy qua `12.000` sản phẩm ít dùng (mỗi cái đọc 1 lần)?
2. **LFU nguyên thủy** giải quyết được đợt quét trên, nhưng bản thân LFU lại mắc bẫy gì sau vài tuần chạy liên tục?

---

### E5. Trace tay trạng thái LRU Cache (`capacity = 3`)
Thực hiện lần lượt các thao tác trên `HandcraftedLruCache(3)`:
`put(1, A)` → `put(2, B)` → `put(3, C)` → `get(1)` → `put(4, D)` → `get(2)` → `put(3, C2)` → `put(5, E)`.
1. Liệt kê các key bị evict theo đúng thứ tự.
2. Trạng thái cuối cùng từ MRU đến LRU gồm những cặp key-value nào?

---

## 🟡 L2 — Apply

### E6. Chạy Lab `HandcraftedLruCache`, Benchmark 8 Threads & Scan Pattern Pollution
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `HandcraftedLruCache.java`, `ShardedLruCache.java`, và `ScanPatternDemo.java`.
**Yêu cầu:**
1. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
2. Quan sát phần `[2]` (so sánh `GlobalLockedLruCache` vs `ShardedLruCache(16)` trên `8 threads × 500.000 ops`) và phần `[3]` (hit-rate của Pure LRU vs Segmented 2Q trước và sau cold scan `1.500` keys).

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `3/3` tests.
- [ ] Giải thích chính xác tại sao `SegmentedTwoQueueCache` vẫn giữ được `100.0%` tập `600` hot keys sau đợt cold scan `1.500` keys trong khi `Pure LRU` rớt về `0.0%`.

<details><summary>💡 Hint</summary>

`SegmentedTwoQueueCache` tách dung lượng thành `Probation (300)` và `Protected (700)`. Các key chỉ xuất hiện đúng 1 lần trong đợt cold scan chỉ quanh quẩn và tự đẩy nhau trong `Probation` (chưa bao giờ được hit lần 2 nên không chạm tới `Protected`)!
</details>

---

### E7. Cài đặt LRU bằng `LinkedHashMap` vs LFU $O(1)$ bằng `minFreq`
**Bối cảnh:** Đôi khi trong phỏng vấn hoặc khi không cần viết Linked List thủ công trong single-thread, ta dùng `LinkedHashMap`; ngược lại khi cần **LFU chuẩn $O(1)$** (cả `get` và `put` đều $O(1)$, không dùng `PriorityQueue` tốn $O(\log n)$), ta phải dùng bảng `buckets` theo tần suất!
**Yêu cầu:**
1. Tự cài lớp `ConstantTimeLfuCache<K, V>` đạt $O(1)$ cho cả `get` và `put` (tie-break theo LRU trong cùng 1 mức tần suất bằng `LinkedHashSet`).
2. So sánh kết quả với `lab/solutions/LruAndLfuComparison.java` bằng cách chạy `java solutions\LruAndLfuComparison.java`.

**Tiêu chí hoàn thành:**
- [ ] Không dùng vòng lặp tìm `minFreq` khi evict: cập nhật `minFreq` trong $O(1)$ khi `buckets.get(oldFreq)` rỗng hoặc khi chèn key mới (`minFreq = 1`).

<details><summary>💡 Hint</summary>

Duy trì `Map<Integer, LinkedHashSet<K>> buckets` và biến `int minFreq`. Khi chạm (`touch`) một key từ `oldFreq` lên `oldFreq + 1`, xóa nó khỏi `buckets.get(oldFreq)`: nếu `oldFreq == minFreq` và tập `buckets.get(oldFreq)` vừa rỗng $\implies$ tăng `minFreq++`! Khi thêm key hoàn toàn mới (`freq = 1`), luôn đặt lại `minFreq = 1`.
</details>

---

### E8. Nâng cấp `ShardedLruCache` hỗ trợ `computeIfAbsent` an toàn (tránh nạp trùng xuống DB)
**Bối cảnh:** Trong code thực tế, gọi `get(k)` rồi nếu `null` mới đi gọi DB và `put(k, v)` sẽ bị 10 thread cùng cache-miss và cùng đâm xuống DB (cache stampede cục bộ).
**Yêu cầu:**
1. Thêm phương thức `V getOrLoad(K key, Function<K, V> loader)` vào `ShardedLruCache` (tức khóa theo từng shard trong lúc load — cảnh báo luôn trade-off nếu `loader` chạy I/O chậm!).
2. Viết test với `8` thread cùng gọi `getOrLoad("hot-key", loader)` đồng thời và kiểm chứng `loader` chỉ thực sự chạy **đúng 1 lần** (`AtomicInteger calls == 1`).

**Tiêu chí hoàn thành:**
- [ ] `calls.get() == 1` khi `8` thread cùng đòi `hot-key` tại cùng thời điểm.
- [ ] Nêu rõ nhược điểm của việc giữ `Segment.lock` trong khi gọi I/O DB (`loader`).

<details><summary>💡 Hint</summary>

Bên trong `seg.lock.lock() ... try { V val = seg.lru.get(key); if (val == null) { val = loader.apply(key); seg.lru.put(key, val); } return val; } finally { seg.lock.unlock(); }`. Trade-off: giữ `Segment.lock` khi `loader` gọi DB mất `100ms` sẽ chặn luôn mọi key khác vô tình băm trúng shard đó (đây cũng là lý do `ConcurrentHashMap.computeIfAbsent` cấm I/O lâu hoặc cần cơ chế Singleflight/per-key `CompletableFuture` như `ARCH-07`!).
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: Cache Hit-Rate tụt từ `94%` về `4%` lúc 02:00 sáng + `NullPointerException` ngẫu nhiên trong `LinkedHashMap`
**Tình huống:**
> Một ứng dụng thương mại điện tử **Java 7 / JBoss AS 7.1.1** dùng một static cache tự viết để cache thông tin chi tiết sản phẩm (`ProductDto`):
> ```java
> public class ProductCache {
>     private static final Map<Long, ProductDto> CACHE =
>         new LinkedHashMap<Long, ProductDto>(10_000, 0.75f, true) {
>             @Override
>             protected boolean removeEldestEntry(Map.Entry<Long, ProductDto> eldest) {
>                 return size() > 10_000;
>             }
>         };
>     public static ProductDto get(Long id) { return CACHE.get(id); }
>     public static void put(Long id, ProductDto dto) { CACHE.put(id, dto); }
> }
> ```
> Hiện tượng ghi nhận trong tuần:
> 1. **Ban ngày (lưu lượng cao):** thỉnh thoảng xuất hiện `NullPointerException` tại `java.util.LinkedHashMap$LinkedHashIterator` / `LinkedHashMap.recordAccess` hoặc API trả về `null` dù sản phẩm có trong DB và đã được `put` trước đó.
> 2. **Đúng 02:00 sáng mỗi ngày:** Job đồng bộ tồn kho quét tuần tự `25.000` mã sản phẩm (`productId` 1..25.000) chạy qua chính hàm `ProductService.findById(id)` (có gọi `ProductCache.get`/`put`). Ngay sau `02:00`, **database CPU nhảy vọt lên `95%`** trong `15` phút vì cache hit-rate rớt từ **`94%` xuống `4%`**, khiến traffic người dùng lúc sáng sớm dính latency spike!

**Yêu cầu:**
1. Giải thích **cơ chế bên trong** gây ra cả `2` lỗi: (a) vì sao `CACHE.get(id)` gây `NPE` / hỏng con trỏ danh sách đôi ở ban ngày, và (b) vì sao job lúc 02:00 sáng đánh sập hit-rate từ `94%` xuống `4%`.
2. Đưa ra **giải pháp sửa hoàn chỉnh** cho cả hệ thống **Java 7 / JBoss AS 7.1.1** lẫn **Java 21** (cả tầng đồng bộ cache lẫn kiến trúc tách luồng scan).

**Tiêu chí hoàn thành:**
- [ ] Chỉ rõ `accessOrder = true` biến `get()` thành thao tác ghi sửa `before`/`after` pointers gây data race.
- [ ] Chỉ rõ cơ chế Scan Pattern Pollution trên Pure LRU (`25.000 > 10.000`).
- [ ] Đưa ra giải pháp thread-safe (Sharded LRU / Guava trên Java 7; Caffeine `W-TinyLFU` trên Java 21) + tách riêng hàm đọc bypass cache cho batch job.

<details><summary>💡 Hint</summary>

1. Không chỉ sửa `ProductCache` thành `ShardedLruCache` / Guava / Caffeine, lỗi kiến trúc lớn nhất ở sự cố 02:00 sáng là **batch job gọi chung `findById()` có side-effect ghi vào cache**!
2. Cách sửa triệt để: (a) Dùng Caffeine (`W-TinyLFU` có cửa sổ Admission chống scan tự nhiên trên Java 21), hoặc trên Java 7 dùng Guava `CacheBuilder` / `ShardedLruCache` **kết hợp** tạo method `findByIdNoCache()` (hoặc `loadBatchStream()`) cho batch job 02:00 sáng!
</details>

