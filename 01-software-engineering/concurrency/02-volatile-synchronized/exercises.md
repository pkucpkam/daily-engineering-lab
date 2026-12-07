# CONC-02 · Bài tập — volatile, synchronized & monitor

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc non-atomicity của `volatile`, target lock của `static synchronized`, Biased/Thin/Fat & `wait/notify` | 5 | 20' |
| 🟡 L2 — Apply | Chạy lab Counter 4 cách, sửa bug `if`/`notify` sang `while`/`notifyAll` & dùng Private Lock | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: Bộ đếm hóa đơn trùng số & Deadlock khi khóa trên `String` ID | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao `volatile long total = 0; total++;` vẫn bị mất dữ liệu?
Phân tích ở tầng bytecode và CPU để giải thích vì sao `8` luồng chạy `volatileCount++` mỗi luồng `200.000` lần lại chỉ thu được `~360.000` thay vì `1.600.000`. Nếu thay `long` bằng `volatile int`, lỗi có hết không?

---

### E2. Trộn `static synchronized` và instance `synchronized`
Xét đoạn code sau:
```java
public class CacheManager {
    private static final Map<String, String> CACHE = new HashMap<>();

    public static synchronized void clearAll() { CACHE.clear(); }
    public synchronized void put(String k, String v) { CACHE.put(k, v); }
}
```
Nếu Thread 1 gọi `CacheManager.clearAll()` và Thread 2 gọi `new CacheManager().put("a", "1")` cùng lúc, Thread 2 có phải đứng chờ Thread 1 không? Chuyện gì xảy ra trên Java 7?

---

### E3. Biased Locking tại sao bị xóa từ Java 15+ (JEP 374)?
1. Phân biệt nhanh **Biased Lock**, **Thin/Lightweight Lock**, và **Fat/Heavyweight Lock (`ObjectMonitor`)**.
2. Tại sao kỹ thuật tối ưu Biased Locking từng giúp ích ở Java 6 lại trở thành gánh nặng hiệu năng (Safepoint pauses) trên ứng dụng server hiện đại?

---

### E4. Đúng hay Sai + giải thích: "Trong Producer-Consumer, dùng `if (queue.isEmpty()) wait();` và `notify()` là đủ đúng nếu chỉ có 1 producer và 2 consumers"
Chỉ ra kịch bản cụ thể khiến đoạn code trên **văng lỗi hoặc deadlock** ngay cả khi chỉ có `1` producer và `2` consumers!

---

### E5. Bẫy khóa trên đối tượng bị Intern / Cache (`String`, `Long`, `Integer`)
Tại sao hai dòng code dưới đây đều là **mầm mống deadlock hoặc nghẽn xuyên module**?
```java
synchronized (userId) { ... }       // userId kiểu Long (ví dụ 42L)
synchronized ("ORDER_LOCK") { ... } // String literal
```

---

## 🟡 L2 — Apply

### E6. Thực nghiệm Counter 4 cách & Lock Isolation trong Lab
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `FourWayCounterBenchmark.java`, `StaticVsInstanceLockDemo.java`, và `BoundedBufferWaitNotify.java`.
**Yêu cầu:**
1. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
2. So sánh số `lostUpdates()` giữa `plain long` vs `volatile long` vs `synchronized` vs `AtomicLong`, và tốc độ của `synchronized` vs `AtomicLong` dưới `8` threads.

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `3/3` tests.
- [ ] Chứng minh thực nghiệm: `volatile long` mất hàng trăm nghìn lần cộng giống `plain long`, còn `synchronized` và `AtomicLong` mất `0`.

<details><summary>💡 Hint</summary>

Để ý rằng `volatile long` trong lab mất `1.237.193` lần cộng — thậm chí ngang ngửa hoặc hơn `plain long` vì `volatile` không hề khóa hai thread cùng đọc một giá trị rồi ghi đè lên nhau!
</details>

---

### E7. Refactor `BankAccount` dùng Private Lock Object
**Bối cảnh:** Mở `lab/solutions/PrivateLockSafeAccount.java`. Trong codebase cũ, nhiều class khai báo `public synchronized void deposit(...)` nên một caller bên ngoài có thể viết `synchronized (account) { Thread.sleep(5000); }` làm khóa luôn toàn bộ thao tác rút/nạp của tài khoản đó.
**Yêu cầu:**
1. Tự viết lại class `PrivateLockSafeAccount` dùng `private final Object balanceLock = new Object();` sao cho caller bên ngoài dù giữ `synchronized (account)` cũng **không** làm tắc được `deposit()`/`withdraw()`.
2. Kiểm chứng bằng cách chạy `java solutions\PrivateLockSafeAccount.java`.

**Tiêu chí hoàn thành:**
- [ ] Toàn bộ trạng thái `balanceCents` chỉ được đọc và ghi bên trong `synchronized (balanceLock)`.

<details><summary>💡 Hint</summary>

Ngay cả getter `balance()` cũng bắt buộc phải bọc `synchronized (balanceLock)`! Nếu getter quên `synchronized`, reader thread có thể đọc giá trị cũ trên thanh ghi hoặc xé 64-bit `long` trên JVM 32-bit cổ!
</details>

---

### E8. Sửa `BrokenLatch` tự viết bằng `wait/notifyAll`
**Bối cảnh:** Hãy tự cài một `SimpleCountDownLatch(int count)` mini bằng `synchronized`, `wait()` và `notifyAll()` gồm hai hàm `await()` và `countDown()` (trước khi quen dùng `java.util.concurrent.CountDownLatch`).
**Yêu cầu:**
1. Cài `SimpleCountDownLatch` đảm bảo: nếu `count` đã về `0` trước khi thread gọi `await()`, `await()` trả về ngay không ngủ; khi `countDown()` giảm `count` về `0`, mọi thread đang chờ đều tỉnh dậy an toàn.
2. Viết test với `4` worker chờ `await()` và `3` thread gọi `countDown()`, kiểm chứng không thread nào bị bỏ quên ngủ mãi.

**Tiêu chí hoàn thành:**
- [ ] Dùng `while (count > 0) { wait(); }` và gọi `notifyAll()` khi `count == 0`.

<details><summary>💡 Hint</summary>

```java
public synchronized void await() throws InterruptedException {
    while (count > 0) {
        wait();
    }
}
public synchronized void countDown() {
    if (count > 0 && --count == 0) {
        notifyAll();
    }
}
```
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: Trùng mã hóa đơn giờ cao điểm & Treo toàn bộ Request trên JBoss
**Tình huống:**
> Hệ thống xuất hóa đơn **Java 7 / JBoss AS 7.1.1** gặp 2 lỗi cùng lúc vào sáng đầu tháng:
> 1. **Trùng mã hóa đơn (`Invoice Sequence Duplicate`):**
>    ```java
>    public class InvoiceSequenceService {
>        private static volatile long nextSeq = 10000L;
>        public static String nextInvoiceCode() {
>            return "INV-" + (++nextSeq);
>        }
>    }
>    ```
>    Database báo lỗi `UniqueConstraintViolation` hàng trăm lần mỗi phút dù dev khẳng định đã dùng **`volatile`**!
> 2. **Treo request toàn bộ Module Thanh toán & Kho hàng (Cross-Module Deadlock):**
>    - Ở module **Thanh toán**, dev khóa theo mã khách hàng (ví dụ `"CUST-101"`):
>      ```java
>      String lockKey = customerCode; // ví dụ đọc từ DB hoặc "CUST-" + id rồi .intern()
>      synchronized (lockKey.intern()) {
>          // gọi DB cập nhật ví -> mất 500ms -> đôi khi chờ kho
>      }
>      ```
>    - Ở module **Kho hàng** (nhóm khác viết!), dev cũng dùng một biến hằng/chuỗi trùng tên `"CUST-101"` đã `.intern()` (hoặc `Long.valueOf(customerId)` trong dải `-128..127`) để `synchronized` làm khóa tuần tự, và gọi ngược sang kiểm tra ví!
>    - Thread dump `kill -3` báo nhiều worker threads `BLOCKED` kẹt chéo lên cùng `java.lang.String` / `java.lang.Long` objects!

**Yêu cầu:**
1. Giải thích **nguyên nhân gốc** của cả 2 sự cố (`++nextSeq` trên `volatile` và `synchronized` trên `String.intern()` / `LongCache`).
2. Viết lại code chuẩn cho **Java 7 / JBoss AS 7.1.1** giải quyết triệt để cả hai (không còn trùng mã, không bao giờ khóa chéo qua String/Long pool, và tránh luôn blocking khóa dài trong RAM nếu thực tế chạy nhiều node JBoss!).

**Tiêu chí hoàn thành:**
- [ ] Giải thích chính xác `++nextSeq` gồm 3 bước read–increment–write không nguyên tử.
- [ ] Giải thích cơ chế String Pool / `LongCache` (`-128..127`) khiến 2 module khóa nhầm cùng 1 object monitor.
- [ ] Đưa ra `AtomicLong` (hoặc DB sequence nếu đa node!) cho `nextInvoiceCode()`, và `ConcurrentHashMap` / `Lock` riêng theo domain (hoặc row lock DB) thay cho `synchronized (str.intern())`.

<details><summary>💡 Hint</summary>

1. Trên **1 JVM**: dùng `AtomicLong` (`nextSeq.incrementAndGet()`). Nhưng nếu hệ thống JBoss chạy **cluster ≥ 2 node**, ngay cả `AtomicLong` hay `synchronized` trong JVM cũng vẫn trùng nhau giữa 2 server — lúc đó phải lấy từ **`SEQUENCE` của PostgreSQL/Oracle**!
2. Thay vì `synchronized (str.intern())`, hãy tạo một bảng khóa riêng cho từng module (`ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>()` kết hợp `putIfAbsent` trên Java 7, hoặc tốt hơn nữa là **không lock theo user trong RAM qua I/O DB**, hãy để DB `SELECT ... FOR UPDATE` quản lý khóa giao dịch!).
</details>
