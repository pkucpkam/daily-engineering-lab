# CONC-01 · Đáp án — Java Memory Model & happens-before

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án — 2 cơ chế:**
1. **`System.out.println(...)` bên trong sử dụng `synchronized (this)` trên `PrintStream`:** Theo quy tắc **Monitor Lock Rule** của JMM, việc vào và thoát khỏi khối `synchronized` tạo một memory barrier, buộc JVM vô hiệu hóa tối ưu giữ biến trong thanh ghi CPU và đọc lại `plainStop` từ bộ nhớ chính!
2. **Làm thay đổi phân tích tối ưu của JIT C2:** Khi có lời gọi hàm I/O đồng bộ phức tạp bên trong vòng lặp, JIT không còn chứng minh được tính bất biến của vòng lặp để áp dụng *Loop-Invariant Code Motion (hoisting)* kéo `!plainStop` ra ngoài `while` nữa!

*(Bài học quan trọng: Không bao giờ tin rằng "đã test thấy chạy được khi có log debug" đồng nghĩa với code không có Data Race!)*
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
**CÓ — `(4)` CHẮC CHẮN IN RA `999`!** Chứng minh bằng **3 bước happens-before (kỹ thuật Piggybacking):**
1. Trong Thread A, theo **Program Order Rule**: `(1) payload = 999` *happens-before* `(2) ready = true`.
2. Giữa Thread A và Thread B, theo **Volatile Variable Rule**: `(2) volatile write ready = true` *happens-before* `(3) volatile read ready == true`.
3. Trong Thread B, theo **Program Order Rule**: `(3) read ready` *happens-before* `(4) read payload`.
4. Theo tính **Transitivity (Bắc cầu)**: `(1) happens-before (2) happens-before (3) happens-before (4)` $\implies$ `(1) happens-before (4)`! Thread B **bắt buộc** thấy `payload == 999`!

- **Nếu Thread A đổi `(2)` lên trước `(1)`:** `ready = true` chạy trước `payload = 999` $\implies$ mất cạnh `happens-before` từ `(1)` tới `(2)` $\implies$ Thread B thấy `ready == true` hoàn toàn có thể đọc nhầm `payload == 0` (Data Race!).
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
`instance = new Singleton();` gồm 3 bước:
1. `memory = allocate()` (cấp vùng nhớ trên heap, `maxConnections = 0`).
2. `ctor(memory)` (gán `this.maxConnections = 50`).
3. `instance = memory` (gán con trỏ `instance != null`).

**Kịch bản sai khi thiếu `volatile`:**
- Vì không có rào cản bộ nhớ, JIT / CPU có thể đảo thứ tự thành `(1) -> (3) -> (2)`!
- Thread A chạy xong `(1)` và `(3)`: lúc này `instance` đã khác `null`, nhưng `(2)` chưa kịp chạy (`maxConnections` vẫn là `0`).
- Thread B vào `getInstance()`, ở dòng check ngoài cùng `if (instance == null)` thấy `false`, nên **bỏ qua `synchronized`** và trả ngay về `instance` đang khởi tạo dở $\implies$ Thread B đọc `instance.maxConnections` nhận về **`0`** thay vì `50`!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án — SAI:**
`volatile` trên `Map<String, User> users` **chỉ áp dụng lên chính biến tham chiếu `users`** (tạo happens-before khi bạn gán `users = newHashMap`), **KHÔNG hề** đồng bộ hóa các thao tác sửa dữ liệu bên trong đối tượng `HashMap` (`users.put(k, v)` chỉ đọc tham chiếu `users` rồi sửa mảng `table[]` bên trong!).
- Khi nhiều thread cùng gọi `users.put(...)`, nó vẫn bị mất entry, hỏng `size`, hoặc lặp vô tận trên Java 7 (`DSA-02`).
- Muốn nhiều thread vừa đọc vừa sửa map, phải dùng **`ConcurrentHashMap`**; chỉ dùng `volatile Map` khi map đó là **bất biến (`unmodifiableMap`)** và mỗi lần cập nhật tạo hẳn map mới rồi gán lại tham chiếu!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án — Lỗ hổng `this` escape:**
- Dòng `source.registerListener(e -> System.out.println(this.taxRate));` truyền tham chiếu `this` (qua lambda capture `this`) cho một thread/nguồn sự kiện bên ngoài **khi constructor chưa chạy xong** (thậm chí ngay trước dòng `this.taxRate = 10;`)!
- Nếu `source` kích hoạt event trên một thread khác ngay lập tức, listener sẽ đọc được `this.taxRate == 0` (giá trị mặc định chưa gán) — phá vỡ hoàn toàn bảo chứng của từ khóa `final` trong JLS §17.5!
- **Cách sửa chuẩn (Private Constructor + Static Factory Method):**
  ```java
  public class TaxCalculator {
      private final int taxRate;
      private final EventListener listener;

      private TaxCalculator() {
          this.taxRate = 10;
          this.listener = e -> System.out.println(this.taxRate);
      }

      public static TaxCalculator createAndRegister(EventSource source) {
          TaxCalculator calc = new TaxCalculator(); // Constructor đã chạy xong hoàn toàn!
          source.registerListener(calc.listener);
          return calc;
      }
  }
  ```
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Chạy trong `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
java -Xint -cp target\classes lab.concurrency.jmm.VisibilityStopLoopDemo plain
```
Kết quả thực tế quan sát được:
- `mvn -o -B verify`: **3/3 tests pass** (`1.057 s`).
- Mặc định (JIT bật): `PLAIN_STOP_EXITED=false` (treo kẹt!), `VOLATILE_STOP_EXITED=true` (thoát ngay).
- Khi chạy với `-Xint` (tắt JIT compiler): `PLAIN_STOP_EXITED=true` — chứng minh thủ phạm khiến vòng lặp treo cứng chính là tối ưu **JIT C2 hoisting**!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem mã nguồn chuẩn tại [lab/solutions/SafeConfigSnapshotPublisher.java](./lab/solutions/SafeConfigSnapshotPublisher.java).
- `ImmutablePricingTable` chứa các trường `private final` và bọc `Collections.unmodifiableMap(...)` bên trong constructor $\implies$ không ai thay đổi được nội dung sau khi khởi tạo.
- `SafeConfigSnapshotPublisher` giữ `private volatile ImmutablePricingTable current`:
  - Writer gọi `this.current = new ImmutablePricingTable(...)` (volatile write).
  - Reader chỉ đọc `current.rateFor(tier)` (volatile read) — hoàn toàn lock-free, luôn nhìn thấy bảng giá đồng nhất ở phiên bản cũ hoặc phiên bản mới, không bao giờ nhìn thấy trạng thái nửa chừng!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
1. **DCL có `volatile` + biến `local` (dùng khi có tham số khởi tạo động):**
   ```java
   private static volatile DynamicRegistry instance;

   public static DynamicRegistry getInstance(int maxSize) {
       DynamicRegistry local = instance; // Đọc volatile ĐÚNG 1 LẦN ở fast-path!
       if (local == null) {
           synchronized (DynamicRegistry.class) {
               local = instance;
               if (local == null) {
                   local = new DynamicRegistry(maxSize);
                   instance = local;
               }
           }
       }
       return local;
   }
   ```
   *(Nếu không dùng biến `local`, ở nhánh fast-path JVM phải đọc `volatile instance` **2 lần**: 1 lần ở `if (instance == null)` và 1 lần ở `return instance;` — trên một số kiến trúc CPU cần thêm memory barrier.)*
2. **Holder Idiom (ưu tiên khi không cần tham số):**
   ```java
   private static final class Holder {
       private static final StaticRegistry INSTANCE = new StaticRegistry();
   }
   public static StaticRegistry getInstance() { return Holder.INSTANCE; }
   ```
   - `Holder` chỉ được JVM nạp và chạy `<clinit>` ở lần đầu tiên `getInstance()` chạm vào `Holder.INSTANCE` (lazy 100%).
   - JVM Spec §12.4.2 đảm bảo chỉ đúng 1 thread được chạy khởi tạo class và tạo sẵn `happens-before` cho mọi thread đọc về sau — không cần `synchronized` hay `volatile` ở đường đọc!
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. Nguyên nhân gốc của 2 sự cố:**
- **Sự cố `InvoicePoller` treo CPU khi shutdown:** Biến `shutdownRequested` là `boolean` thường không `volatile`. Khi queue trống (`hasFastWorkInMemory()` chạy cực nhanh), vòng lặp chạy vượt ngưỡng nóng $\implies$ **JIT C2 hoist `if (!shutdownRequested)` ra ngoài `while`**, biến vòng lặp thành `while (true)` đọc giá trị `false` cố định từ thanh ghi CPU nên không bao giờ thấy tín hiệu `stop()`!
- **Sự cố `3` lỗi `NPE` trong `100ms` đầu ở `GeoIpLookupService`:**
  1. `instance` thiếu **`volatile`**: Khi Thread 1 chạy `instance = new GeoIpLookupService()`, bước gán con trỏ `instance != null` bị đảo lên trước bước hoàn tất constructor `this.countryMap = loadFromDisk()`.
  2. `countryMap` lại thiếu **`final`**: Không có bảo chứng `final` field (JLS §17.5). Các request đến trong 100ms đầu tiên qua nhánh `if (instance == null)` thấy `instance != null`, nhảy thẳng sang `lookup()` khi `this.countryMap` vẫn còn là **`null`** $\implies$ văng `NullPointerException`! Sau `100ms`, Thread 1 chạy xong constructor gán `countryMap` nên các request sau không còn lỗi nữa!

**2. Code sửa chuẩn cho Java 7 / JBoss AS 7.1.1:**
```java
// 1) InvoicePoller: dùng volatile (hoặc AtomicBoolean) + kiểm tra isInterrupted()
public class InvoicePoller implements Runnable {
    private volatile boolean shutdownRequested = false;
    private long polls = 0;

    public void stop() {
        this.shutdownRequested = true;
    }

    @Override
    public void run() {
        while (!shutdownRequested && !Thread.currentThread().isInterrupted()) {
            if (hasFastWorkInMemory()) {
                polls++;
            } else {
                // Tránh busy-spin ăn 100% CPU nếu queue rỗng (LockSupport.parkNanos / BlockingQueue.poll)
            }
        }
    }
}

// 2) GeoIpLookupService: dùng Initialization-on-demand Holder Idiom + final unmodifiableMap
public class GeoIpLookupService {
    private final Map<String, String> countryMap;

    private GeoIpLookupService() {
        this.countryMap = Collections.unmodifiableMap(loadFromDisk());
    }

    private static class Holder {
        private static final GeoIpLookupService INSTANCE = new GeoIpLookupService();
    }

    public static GeoIpLookupService getInstance() {
        return Holder.INSTANCE;
    }

    public String lookup(String ip) {
        return countryMap.get(ip);
    }
}
```
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **Vì sao thread không thấy giá trị mới của biến:** Do `2` tầng: (1) **JIT C2 hoisting** kéo điều kiện đọc biến non-volatile ra khỏi vòng lặp để giữ trên thanh ghi CPU mãi mãi; (2) **CPU Store Buffer / Cache** chưa flush giá trị ghi sang core khác khi thiếu memory barrier (`happens-before`).
2. **Visibility vs Ordering vs Atomicity:** *Visibility* là đảm bảo thread khác thấy giá trị mới; *Ordering* là cấm compiler/CPU đảo thứ tự lệnh vượt rào cản; *Atomicity* là thao tác phức hợp (như `count++`) không bị thread khác xen ngang. **`volatile` đảm bảo Visibility + Ordering, nhưng KHÔNG đảm bảo Atomicity!**
3. **Data Race & 6 luật Happens-before:** Data Race xảy ra khi 2 thread truy cập cùng 1 biến (ít nhất 1 write) mà không có thứ tự happens-before. 6 luật chính: Program Order · Monitor `unlock` $\to$ `lock` · `volatile write` $\to$ `read` · `Thread.start()` · `Thread.join()` · Transitivity.
4. **Double-Checked Locking sai ở đâu khi thiếu `volatile`:** `new Singleton()` gồm `alloc` $\to$ `ctor` $\to$ `assign`. Thiếu `volatile`, JVM/CPU có thể đảo `assign` lên trước `ctor`, khiến thread khác thấy `instance != null`, bỏ qua `synchronized` và nhận object rỗng ruột chưa khởi tạo xong! Sửa bằng **`volatile`** (tạo memory fence) hoặc **Holder Idiom** (nhờ JVM Class Init Lock).
5. **4 cách Safe Publication & `this` escape:** (1) `static` initializer/Holder, (2) `volatile`/`AtomicReference`, (3) `final` field (JLS §17.5), (4) truy cập cùng dưới 1 lock (`synchronized`/concurrent collection). Bẫy `this` escape: truyền `this` ra ngoài trong constructor trước khi constructor xong làm thread khác đọc thấy trường `final` vẫn bằng `0`/`null`.
</details>
