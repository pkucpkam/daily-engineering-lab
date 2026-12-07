# CONC-02 · Đáp án — volatile, synchronized & monitor

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
`volatile long total = 0; total++;` **KHÔNG** an toàn và **ĐỔI sang `volatile int` cũng VẪN MẤT DỮ LIỆU y hệt**!
- **Nguyên nhân:** Phép `total++` không phải là 1 lệnh nguyên tử mà biên dịch thành 3 bước bytecode riêng rẽ: `getfield` (đọc `total` lên operand stack) $\to$ `ladd`/`iadd` (cộng `1` trong stack riêng của thread) $\to$ `putfield` (ghi xuống bộ nhớ).
- Hai thread đọc thấy cùng 1 giá trị (ví dụ `500`), cùng tự cộng thành `501`, và cùng ghi đè `501` $\implies$ mất 1 lần tăng (**Lost Update**). Trong lab `8 × 200.000`, `volatile long` mất tới `1,237,193` lần cộng!
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Thread 2 **KHÔNG** phải đứng chờ Thread 1!
- Lý do: `static synchronized void clearAll()` khóa **`CacheManager.class`**, còn instance `synchronized void put(...)` khóa **`this`** (hai đối tượng hoàn toàn khác nhau, hai monitor riêng biệt!).
- Trên **Java 7**, khi `clearAll()` và `put()` chạy đồng thời vào cùng một `HashMap` không đồng bộ, ngoài việc mất dữ liệu còn có thể kích hoạt bug `HashMap` `100%` CPU infinite loop (`DSA-02`)!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Phân biệt 3 mức khóa:**
   - **Biased Lock:** Ghi `ThreadID` vào Mark Word để cùng 1 thread vào lại không cần CAS.
   - **Thin/Lightweight Lock:** Dùng lệnh CAS nguyên tử trên Mark Word trỏ tới `Lock Record` trên stack của thread, không cần gọi OS.
   - **Fat/Heavyweight Lock (`ObjectMonitor`):** Dùng cấu trúc OS mutex/futex khi contention cao hoặc có `wait/notify`, đẩy thread vào trạng thái `BLOCKED`.
2. **Tại sao Biased Locking bị xóa (JEP 374, Java 15+):**
   Trên phần cứng hiện đại, lệnh CAS đơn lẻ đã rất nhanh; nhưng khi một object từng được biased cho Thread A bỗng bị Thread B truy cập, JVM buộc phải dừng toàn bộ các thread ứng dụng tại **Stop-The-World Safepoint** để thu hồi bias (*Biased Lock Revocation*). Với ứng dụng server dùng thread pool & concurrent collections, chi phí Safepoint này lớn hơn nhiều so với lợi ích tiết kiệm 1 CAS!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án — SAI:**
Kịch bản gãy với `1` Producer (`P`) và `2` Consumers (`C1`, `C2`) dùng `if (queue.isEmpty()) wait();` và `notify()`:
1. **Stolen Wakeup (văng `NoSuchElementException` / `null`):** `C1` kiểm tra thấy rỗng và đi `wait()`. `P` bỏ `1` phần tử vào và gọi `notify()` (đánh thức `C1` chuyển từ WaitSet sang EntrySet chờ xin lại khóa). Đúng lúc đó `C2` từ bên ngoài chen vào lấy được khóa trước `C1`, thấy queue có 1 phần tử nên `poll()` sạch! Sau đó `C1` mới giành được khóa, **vì dùng `if` chứ không phải `while` nên `C1` không kiểm tra lại `queue.isEmpty()`**, chạy thẳng xuống `queue.poll()` trên hàng đợi rỗng $\implies$ trả về `null` hoặc crash!
2. **Deadlock với `notify()`:** Nếu buffer đang rỗng, `C1` và `C2` ngủ; sau đó giả sử dùng cho nhiều producer/consumer, `notify()` chỉ đánh thức ngẫu nhiên 1 thread — rất dễ đánh thức nhầm thread cùng phe khiến tất cả các thread còn lại ngủ vĩnh viễn!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
Cả `Long` (trong khoảng `-128..127` được `Long.valueOf()` cache trong `LongCache`) lẫn `"ORDER_LOCK"` (nằm trong **String Pool** dùng chung toàn bộ JVM!) đều là **các object dùng chung toàn cục xuyên các class/thư viện không hề liên quan tới nhau**!
- Nếu một thư viện khác (hoặc module khác trong cùng JBoss JVM) cũng vô tình `synchronized (Long.valueOf(42L))` hoặc `synchronized ("ORDER_LOCK")`, hai module sẽ khóa nhầm lên **cùng một monitor** $\implies$ nghẽn lẫn nhau hoặc **deadlock chéo** cực kỳ khó hiểu!
- Luôn dùng **`private final Object lock = new Object();`** tách biệt hoàn toàn bên trong class của mình.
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
Kết quả thực tế quan sát trên máy soạn (`8 threads × 200.000 increments`, Windows 11 · Intel i5-11400H · JDK 21.0.10):
- `3/3` tests pass (`0.203 s`).
- `plain long`: `387,645 / 1,600,000` (mất `1,212,355`, `40 ms`).
- `volatile long`: `362,807 / 1,600,000` (mất `1,237,193`, `37 ms`).
- `synchronized`: `1,600,000 / 1,600,000` (mất `0`, `43 ms`).
- `AtomicLong`: `1,600,000 / 1,600,000` (mất `0`, `29 ms`).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem mã nguồn tại [lab/solutions/PrivateLockSafeAccount.java](./lab/solutions/PrivateLockSafeAccount.java).
- Khi dùng `private final Object balanceLock = new Object();` cho cả `deposit`, `withdraw`, và `balance()`, khóa này hoàn toàn ẩn kín bên trong class.
- Code bên ngoài dù viết `synchronized (account)` cũng chỉ khóa trên monitor của `account`, không hề chạm vào `balanceLock` nên không thể làm kẹt hay deadlock các thao tác bên trong `PrivateLockSafeAccount`.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải — `SimpleCountDownLatch` chuẩn:**
```java
public final class SimpleCountDownLatch {
    private int count;

    public SimpleCountDownLatch(int count) {
        if (count < 0) throw new IllegalArgumentException("count < 0");
        this.count = count;
    }

    public synchronized void await() throws InterruptedException {
        while (count > 0) {
            wait();
        }
    }

    public synchronized void countDown() {
        if (count > 0 && --count == 0) {
            notifyAll(); // Phải dùng notifyAll() để đánh thức TẤT CẢ các worker đang await()!
        }
    }
}
```
*(Nếu dùng `notify()` thay cho `notifyAll()`, khi có `4` worker cùng đang `await()`, chỉ duy nhất `1` worker tỉnh dậy, `3` worker còn lại ngủ vĩnh viễn!)*
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. Nguyên nhân gốc:**
- **Trùng mã hóa đơn (`++nextSeq` trên `volatile long`):** `++nextSeq` gồm 3 thao tác đọc–cộng–ghi rời rạc không nguyên tử. Khi nhiều HTTP worker thread cùng gọi `nextInvoiceCode()`, chúng đọc cùng giá trị (ví dụ `10500`), cùng tăng lên `10501` rồi cùng trả về `"INV-10501"` $\implies$ vi phạm Unique Constraint trong DB!
- **Deadlock giữa Thanh toán và Kho hàng:** Dùng `synchronized (lockKey.intern())` hoặc `synchronized (Long.valueOf(customerId))` lấy monitor từ **String Pool / LongCache dùng chung toàn JVM**. Vì cả hai module đều lấy cùng instance chuỗi `"CUST-101"` cho logic hoàn toàn khác nhau, luồng A giữ lock `"CUST-101"` ở module Thanh toán rồi gọi sang Kho, trong khi luồng B ở Kho cũng khóa nhầm đúng instance `"CUST-101"` khác hoặc thứ tự khác $\implies$ `BLOCKED` dây chuyền hoặc deadlock!

**2. Code sửa chuẩn cho Java 7 / JBoss AS 7.1.1:**
- **Mã hóa đơn:**
  - Nếu hệ thống chỉ chạy **1 node JBoss**: dùng **`AtomicLong`** (`NEXT_SEQ.incrementAndGet()`).
  - Nếu JBoss chạy **cluster nhiều node** (thực tế production): **KHÔNG** sinh sequence trong JVM RAM — phải dùng **`SEQUENCE` của Database** (`SELECT NEXT VALUE FOR inv_seq` / `nextval('inv_seq')`) để đảm bảo duy nhất toàn cụm!
- **Thay thế `synchronized (lockKey.intern())`:**
  - **Không bao giờ giữ lock trong RAM khi gọi DB / mạng!** Hãy chuyển việc khóa theo khách hàng xuống tầng Database bằng **`SELECT ... FOR UPDATE`** (theo thứ tự ID tăng dần như `DSA-05`), hoặc nếu thực sự cần khóa theo key thuần trong RAM thì dùng `ConcurrentHashMap<String, Object>` riêng biệt cho từng module (`new Object()` làm lock value qua `putIfAbsent`) thay vì `.intern()`.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **`volatile` & `count++`:** Không an toàn! `count++` là 3 bước bytecode rời rạc (`getfield` $\to$ `ladd` $\to$ `putfield`). Hai thread đọc cùng một giá trị rồi ghi đè kết quả giống nhau gây Lost Update.
2. **`static synchronized` vs instance `synchronized`:** `static synchronized` khóa **`ClassName.class`**, instance `synchronized` khóa **`this`**. Đây là 2 monitor khác nhau hoàn toàn; trộn lẫn trên cùng dữ liệu static khiến 2 thread chạy đè lên nhau không hề block!
3. **Monitor & Biased/Thin/Fat Lock:** Monitor gắn trên Mark Word gồm Entry Set (`BLOCKED`), Owner (kèm `recursions++` cho reentrancy), và Wait Set (`WAITING`). Lịch sử: Biased Lock (bỏ ở Java 15+ JEP 374 vì Safepoint revocation tốn kém) $\to$ Thin Lock (CAS trên Mark Word) $\to$ Fat Lock (`ObjectMonitor` OS mutex).
4. **3 quy tắc của `wait()`:** (a) Phải giữ monitor (`synchronized (obj)`) để tránh lost-wakeup race; (b) luôn bọc `while (!condition)` chống spurious wakeup và stolen wakeup; (c) ưu tiên `notifyAll()` vì tất cả thread dùng chung 1 `WaitSet`, tránh `notify()` đánh thức nhầm phe gây deadlock.
5. **Private lock vs `String`/`Long` lock:** Private `new Object()` ẩn lock khỏi caller bên ngoài tránh bị khóa ké gây deadlock; tuyệt đối không khóa trên `String` (String Pool) hay `Long`/`Integer` (`-128..127` cache) vì bị chia sẻ ngầm toàn JVM!
</details>
