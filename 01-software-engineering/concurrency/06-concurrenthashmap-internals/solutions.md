# CONC-06 · Đáp án — ConcurrentHashMap internals

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Race Condition (Lost Update):** Hai thao tác `hits.get(path)` và `hits.put(path, current + 1)` hoàn toàn tách rời nhau! Thread A đọc được `current = 10`; cùng lúc Thread B cũng đọc được `current = 10`. Cả hai tự cộng thành `11` rồi `put(path, 11)` $\implies$ **mất trắng 1 lượt tăng**!
2. **Sửa 1 dòng chuẩn CHM Java 8+ (hoặc dùng `LongAdder` làm value nếu write cực cao):**
```java
hits.merge(path, 1, Integer::sum);
// Hoặc tốt hơn ở contention rất cao:
// ConcurrentHashMap<String, LongAdder> hits = ...
// hits.computeIfAbsent(path, k -> new LongAdder()).increment();
```
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
- `Collections.synchronizedMap(new HashMap<>())` giữ nguyên toàn bộ ngữ nghĩa của `HashMap` bên trong (với `HashMap` đơn thuần người ta viết `if (map.containsKey(k))` khi giữ cùng monitor lock).
- Nhưng `ConcurrentHashMap` được thiết kế cho **đọc không khóa (`get` không lock)**: nếu `chm.get(key)` trả về `null`, caller **không có cách nào gọi tiếp `chm.containsKey(key)` để phân biệt *"key chưa có"* vs *"key có nhưng value là null"*** — vì giữa 2 lệnh gọi đó, một thread khác đã kịp `put` hoặc `remove` mất rồi (lỗi *TOCTOU ambiguity*)! Do đó CHM cấm tuyệt đối `null` key lẫn `null` value (làm `get(k) == null` luôn mang nghĩa duy nhất: *key không tồn tại*).
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Ở Java 7:** `CHM.size()` chạy vòng lặp tối đa 2 lần quét toàn bộ 16 `Segment` không khóa và so sánh tổng `modCount`. Nếu trong lúc quét có thread khác sửa map làm `modCount` thay đổi, Java 7 **buộc phải quay sang KHÓA ĐỘC QUYỀN TOÀN BỘ MỌI SEGMENT (`segment.lock()`)** để đếm chính xác $\to$ nghẽn toàn bộ thao tác ghi trong tích tắc đó!
- **Ở Java 8+:** CHM dùng **`baseCount` + `@Contended CounterCell[]`** (mô hình `Striped64` của `LongAdder`). Khi gọi `size()` hay **`mappingCount()`**, CHM **không khóa bất kỳ bin nào**, chỉ cộng tổng `baseCount + CounterCell[i]`. Ngoài ra, bản đồ phân tán hoặc map lớn trên JVM 64-bit có thể chứa > $2^{31}-1$ phần tử nên **`mappingCount()` trả về `long`** để không bị tràn số `int` như `size()`.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Trong `Collections.synchronizedMap`, ngay cả hàm **`get(Object key)` cũng được bọc `synchronized (mutex)`**! Điều này nghĩa là ở 12 threads, tại cùng 1 thời điểm chỉ **duy nhất 1 thread được đọc**, 11 thread kia phải xếp hàng giành monitor lock (`mutex`) và chịu cache-line bounce/park-unpark ($\implies$ mất `168 ms`).
- Ngược lại, **`ConcurrentHashMap.get(key)` 100% Lock-Free**: sử dụng đọc `volatile` (`tabAt` qua `VarHandle`/`Unsafe` + `Node.val` là `volatile` + `Node.next` là `volatile`). Cả 12 thread có thể đọc song song **đồng thời không hề chặn nhau**, chỉ tốn **`52 ms`** trong lab!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Nổ `IllegalStateException: Recursive update`:** Xảy ra trên **JDK 9–21** khi **1 thread** đang ở bên trong `computeIfAbsent` (giữ khóa trên `ReservationNode` / bin head của bucket `i`) lại **tự gọi đệ quy** thêm một thao tác cập nhật (`computeIfAbsent`/`put`/`remove`) rơi trúng **chính bucket `i` đó** (như 2 chuỗi cùng hash `"Aa"` và `"BB"` trong lab) hoặc đúng lúc đang resize bin đó. *(Chú ý: trên JDK 8 trước bản vá kiểm tra lồng, nhiều tình huống tự gọi lại trúng `ReservationNode` gây treo vĩnh viễn!)*
- **Deadlock thật ngay trên JDK 21:** Xảy ra khi có **từ 2 thread trở lên** tạo vòng khóa chéo: Thread 1 giữ `ReservationNode` key A và gọi `computeIfAbsent(B)`, trong khi Thread 2 đang giữ `ReservationNode` key B và gọi `computeIfAbsent(A)`! Kiểm tra bằng `ThreadMXBean` trong lab `[3]` cho thấy cả 2 thread kẹt vĩnh viễn ở trạng thái `BLOCKED` chờ `ConcurrentHashMap$ReservationNode` của nhau!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
Kết quả đo thực tế trên `12 threads x 250,000 ops = 3,000,000 ops`:
- `100% Read`: `synchronizedMap = 168 ms` vs `ConcurrentHashMap = 52 ms` (**nhanh hơn ~3.2x**).
- `90% Read / 10% Write`: `synchronizedMap = 189 ms` vs `ConcurrentHashMap = 37 ms` (**nhanh hơn ~5.1x**).

CHM nhanh hơn vượt bậc khi có 10% write vì 90% lệnh `get()` vẫn hoàn toàn **lock-free**, còn 10% lệnh `put()` rải ra **`4,096` bucket** nên mỗi bin lock `synchronized (binHead)` hầu như **không đụng độ ai**. Trong khi đó `synchronizedMap` dồn tất cả 3,000,000 lệnh đọc và ghi qua **1 cửa hẹp duy nhất** (`mutex`), gây contention dữ dội!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Lý do `"Aa"` và `"BB"` đụng nhau:** `'A'*31 + 'a' = 65*31 + 97 = 2112` và `'B'*31 + 'B' = 66*31 + 66 = 2112` $\implies$ có **cùng `hashCode()` tuyệt đối**, chắc chắn rơi vào đúng cùng 1 bucket dù `table.length` to cỡ nào! Khi gọi đệ quy `"BB"` bên trong lambda của `"Aa"`, `computeIfAbsent` kiểm tra thấy bin này đang bị giữ bởi `ReservationNode` của chính luồng hiện tại nên ném `IllegalStateException: Recursive update`. Nếu dùng `"ZZ"` (hash khác), hầu hết các lần `"Aa"` và `"ZZ"` nằm ở 2 bucket khác nhau nên thoát kiểm tra ở bin hiện tại (trừ khi xui chia dư trùng bucket!).
2. **Kết quả phần `[3]`:** Hai thread `chm-dl-1` và `chm-dl-2` đều ở trạng thái **`BLOCKED`** và khóa chéo vào hai đối tượng **`java.util.concurrent.ConcurrentHashMap$ReservationNode`** của nhau!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mã nguồn hoàn chỉnh trong [lab/solutions/SingleFlightCachePattern.java](./lab/solutions/SingleFlightCachePattern.java).
Ba điểm then chốt:
1. Dùng `cache.putIfAbsent(key, newPromise)` chớp nhoáng — **không bao giờ giữ bin lock trong lúc chạy `Thread.sleep(40)` I/O**.
2. Toàn bộ 12 request tới đồng thời chỉ kích hoạt **`Upstream DB calls executed=1`** và cùng nhận về một `CompletableFuture` chung.
3. Trong `.whenComplete((val, ex) -> ...)`, nếu `ex != null` thì gọi ngay `cache.remove(key, newPromise)` (so sánh đúng instance đang lỗi) để request thứ `13` tự hồi phục gọi lại DB được!
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Phân tích toàn bộ lỗi của Sự cố 1 (Auth Service — Java 17):**
- **Tại sao tenant vô tội bị `BLOCKED` chung?** `ConcurrentHashMap` chia mảng `table` thành các bin theo `hash & (N - 1)`. Dù hai `tenantId` khác nhau hoàn toàn nhưng cùng chia dư ra cùng index bucket (hoặc khi map bị trigger `resize()` giúp chuyển bin đang có `ReservationNode`), mọi thread truy cập cùng bucket đó đều chạm trúng **`synchronized (binNode)`** mà thread gọi gRPC `5 giây` cho `"t-broken"` đang ôm khư khư! Kết quả: hàng chục tenant khỏe mạnh bị chặn cứng theo!
- **Rủi ro thứ 2 ở dòng `(A)`:** Gọi `policyCache.computeIfAbsent("default", ...)` **lồng bên trong** `policyCache.computeIfAbsent(tenantId, ...)`: nếu `"default"` và một `tenantId` nào đó tình cờ trùng hash bucket $\implies$ nổ ngay **`IllegalStateException: Recursive update`**! Ngoài ra nếu dùng Virtual Threads trên JDK 21, `synchronized` trong `computeIfAbsent` còn gây pinning carrier thread trong suốt `5s` gRPC!
- **Cách sửa chuẩn cho Java 17:** Tách `"default"` ra tải riêng (hoặc ngoài lambda), **KHÔNG gọi `authGrpc` bên trong `computeIfAbsent`** — dùng **`SingleFlightCachePattern` (`ConcurrentHashMap<String, CompletableFuture<Policy>>` với `putIfAbsent` + `.orTimeout(...)`)** hoặc **`Caffeine.newBuilder().buildAsync(...)`**.

**2. Memoizer chống Cache Stampede chuẩn Java 7 / JBoss AS 7.1.1 (dùng `FutureTask`):**
```java
private final ConcurrentHashMap<String, FutureTask<RateTable>> cache =
        new ConcurrentHashMap<String, FutureTask<RateTable>>();

public RateTable getRateTable(final String currency) throws Exception {
    while (true) {
        FutureTask<RateTable> future = cache.get(currency);
        if (future == null) {
            FutureTask<RateTable> newTask = new FutureTask<RateTable>(new Callable<RateTable>() {
                @Override
                public RateTable call() throws Exception {
                    return expensiveOracleQuery(currency);
                }
            });
            future = cache.putIfAbsent(currency, newTask);
            if (future == null) {
                future = newTask;
                newTask.run(); // CHỈ duy nhất 1 thread thắng putIfAbsent thực thi query Oracle!
            }
        }
        try {
            return future.get(); // 99 thread kia chờ kết quả của cùng 1 query duy nhất!
        } catch (CancellationException e) {
            cache.remove(currency, future); // Gỡ bản hỏng để thử lại sạch sẽ
        } catch (ExecutionException e) {
            cache.remove(currency, future); // KHÔNG giữ exception vĩnh viễn trong cache!
            throw new RuntimeException("Failed loading rate for " + currency, e.getCause());
        }
    }
}
```
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

- **Java 7:** Chia thành mảng `Segment[]` (`ReentrantLock`, mặc định `16` phân khu). Mức độ song song tối đa bằng số Segment; đọc dùng `volatile`.
- **Java 8+:** Bỏ `Segment[]`, dùng thẳng mảng `Node[] table`: bin trống thì ghi bằng **CAS (`casTabAt`) không lock**, bin đã có node thì **`synchronized (binHead)`** khóa siêu mịn ở đúng **từng bucket riêng lẻ**, và tự chuyển danh sách sang **Red-Black Tree (`TreeBin`)** khi độ dài bin $\ge 8$ (và kích thước bảng $\ge 64$). Đọc `get()` hoàn toàn lock-free.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

`Node[] table` là `volatile`, các trường `val` và `next` bên trong từng `Node` đều là `volatile` (truy cập qua `tabAt` đọc với ngữ nghĩa `acquire`). Nhờ **Volatile Variable Rule** và tính **Transitivity** của JMM, mọi thay đổi nút hoặc giá trị do `put()` ghi (bên trong CAS hoặc `synchronized`) đều tạo cạnh `happens-before` đảm bảo `get()` lock-free nhìn thấy ngay trạng thái hợp lệ mới nhất.
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

- **Java 8+:** Áp dụng kiến trúc **`Striped64`** gồm `baseCount` + mảng `@Contended CounterCell[]`: ghi tăng giảm không va chạm trên một ô chung; khi gọi `size()` hay `mappingCount()` chỉ cộng dồn `baseCount + CounterCell[i]` **không khóa bất kỳ bin nào** (nên `mappingCount()` trả về `long` ước lượng tức thời).
- **Java 7:** Thử 2 lần quét đếm không lock theo `modCount`; nếu vẫn có luồng khác ghi giữa chừng thì phải **khóa toàn bộ mọi `Segment`** để đếm lại.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

1. **1 thread tự gọi đệ quy CHM trùng bin** (ví dụ `"Aa"` rồi `"BB"` cùng `hash=2112`): JDK 9–21 ném `IllegalStateException: Recursive update` (JDK 8 bị kẹt deadlock ở một số trường hợp).
2. **2 thread gọi chéo khóa vòng `computeIfAbsent(A)` $\leftrightarrow$ `computeIfAbsent(B)`:** Cả 2 giữ `ReservationNode` của nhau và **`BLOCKED` Deadlock vĩnh viễn ngay trên JDK 21**!
3. **Không chạy I/O trong `computeIfAbsent`:** Vì nó giữ **`synchronized` monitor lock trên cả bucket** suốt lúc I/O chạy, làm `BLOCKED` cả các key vô tội chia dư trùng bucket (và gây pinning Virtual Thread).
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Do **sự nhập nhằng trong môi trường đa luồng**: khi `map.get(k)` trả về `null`, ở 1 thread bạn có thể gọi `containsKey(k)` để hỏi tiếp *"chưa có key hay value = null?"*, nhưng ở đa luồng giữa 2 câu hỏi đó thread khác có thể đã kịp chèn hoặc xóa `k` (TOCTOU race!). Ngoài ra CHM dùng `val == null` làm trạng thái nội bộ của `ReservationNode` trong `computeIfAbsent`, nên cấm tuyệt đối `null` cho cả key và value.
</details>
