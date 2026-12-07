# CONC-07 · Đáp án — ReentrantLock, ReadWriteLock, StampedLock

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án (2 lỗi chí mạng):**
1. Nếu **`tryLock(100, MILLISECONDS)` trả về `false`** (không lấy được khóa!), luồng thực thi vẫn nhảy vào khối `finally` và gọi **`lock.unlock()`** $\implies$ ném **`IllegalMonitorStateException`** làm che khuất hoàn toàn lỗi gốc và phá vỡ flow!
2. Nếu thread nhận **`InterruptedException`** ngay tại lúc đợi `tryLock(100, ...)`, nó cũng nhảy vào `finally` và gọi `unlock()` khi **chưa từng sở hữu khóa**!

**Cách viết chuẩn duy nhất:**
```java
if (lock.tryLock(100, TimeUnit.MILLISECONDS)) {
    try {
        processOrder();
    } finally {
        lock.unlock();
    }
} else {
    // Xử lý timeout sạch sẽ
}
```
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
`ReentrantReadWriteLock.Sync` (kế thừa AQS) dùng **1 biến 32-bit `int state`** nhưng tách thành 2 phần:
- **16 bit cao (`state >>> 16`)**: đếm tổng số lần **`readLock` đang được giữ** (Shared count, tối đa 65,535).
- **16 bit thấp (`state & 0xFFFF`)**: đếm số lần tái nhập của **`writeLock`** (Exclusive count, giữ bởi tối đa 1 thread).

**Chống Writer Starvation:** Khi Writer đứng ở đầu hàng đợi CLH (`head.next` là Node exclusive), phương thức `readerShouldBlock()` trả về `true` $\to$ các Reader mới tới sẽ nhường chỗ đứng sau Writer để Writer không bị bỏ đói vô tận bởi dòng Reader đến liên tục!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
Dòng `(A)` gọi `Math.hypot(x, y)` **SAU KHI** đã kiểm tra `validate(stamp)`!
- Tại thời điểm gọi `sl.validate(stamp)`, chưa hề có Writer nào chạy nên `validate` trả về `true`.
- Nhưng **ngay tích tắc giữa dòng `if` và dòng `(A)`**, một Writer nhảy vào ghi **`x = 10`**, chưa kịp ghi `y = 10` $\implies$ dòng `(A)` đọc trúng **`x = 10, y = 4` (*torn read* hoàn toàn sai lệch!)**.

**Sửa chuẩn:** Bắt buộc phải copy `x` và `y` vào **biến cục bộ (`double curX = x; double curY = y;`) TRƯỚC KHI gọi `sl.validate(stamp)`**!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
Mỗi lần một Reader gọi `readLock()` rồi `unlock()` trên `ReentrantReadWriteLock`, AQS **vẫn bắt buộc phải sửa biến `volatile int state`** bằng chỉ thị **`LOCK CMPXCHG`** (cộng `+1` ở 16 bit cao khi vào, trừ `-1` khi ra — thực chất là **ghi vào bộ nhớ chia sẻ!**).
- Khi 12 core CPU đọc liên tục 4.8 triệu lượt siêu ngắn (`0` tốn CPU nghiệp vụ), cả 12 core thi nhau bắn `RFO` cache invalidation lên đúng **1 cache line của `state`** $\implies$ mất **`897 ms`**!
- Trong khi đó `StampedLock.tryOptimisticRead()` **chỉ đọc `volatile` và KHÔNG GHI GÌ CẢ**, nên chỉ tốn **`6 ms`**. **`RWLock` chỉ đáng dùng khi thời gian xử lý bên trong lock của Reader đủ lâu** (hàng microsecond–millisecond) để độ song song bù đắp chi phí CAS.
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
Với `synchronized`, chỉ có **duy nhất 1 hàng chờ** cho cả Producer lẫn Consumer!
- Nếu dùng **`notify()`** (chỉ gọi ngẫu nhiên 1 thread): giả sử queue đang rỗng, Consumer C1 vừa lấy xong thì nhẽ ra phải gọi Producer P1, nhưng `notify()` lại gọi nhầm **Consumer C2** đang ngủ. C2 tỉnh dậy thấy queue vẫn rỗng liền ngủ tiếp và **không ai gọi `notify` nữa $\implies$ Deadlock toàn hệ thống**! Do đó `synchronized` buộc phải dùng `notifyAll()` (gây lãng phí *"thundering herd"* gọi dậy hàng loạt thread không liên quan).
- Với `ReentrantLock` + `notFull` & `notEmpty`: Producer gọi `notEmpty.signal()` **đích xác chỉ đánh thức Consumer**, không bao giờ đánh thức nhầm đồng đội Producer!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
Theo số liệu đo thật trong lab:
1. **`11 readers + 1 writer` (`3,300,000 reads`):**
   - `StampedLock (optimistic)`: **`27 ms`** (`optimisticHits=3,298,481`, `fallbacks=1,519` $\to$ tỷ lệ hit lạc quan **99.95%**!)
   - `synchronized`: **`75 ms`** (~2.8x chậm hơn StampedLock).
   - `ReentrantReadWriteLock`: **`589 ms`** (**~21.8x chậm hơn StampedLock**!).
2. **`12 readers, 0 writers` (`4,800,000 reads`):**
   - `StampedLock (optimistic)`: **`6 ms`** (**`4,800,000` optimistic hits, `0` fallbacks**) — **nhanh gấp ~15.8x `synchronized` (`95 ms`)** và **gấp ~149.5x `ReentrantReadWriteLock` (`897 ms`)**!
3. **Fairness (`8T x 25k cycles`):** `nonFair = 27 ms` vs `fair = 968 ms` (**thuế context-switch lên tới ~35.8x**).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Nếu gọi thẳng `sl.writeLock()` lần 2 bên trong cùng thread đang giữ `writeLock()`, vì **`StampedLock` KHÔNG reentrant** (không lưu `ownerThread`), chính thread đó sẽ **tự block treo cứng vĩnh viễn** làm suite JUnit bị kẹt timeout! Dùng `sl.tryWriteLock()` trả về **`0L`** ngay lập tức để chứng minh không thể lấy khóa lần 2 mà vẫn hoàn tất test an toàn.
2. Kể cả với `Condition.await()`, luôn phải kiểm tra điều kiện trong **`while (items.size() == capacity)`** để chống 2 hiện tượng:
   - **Spurious wakeup** (OS/JVM có quyền tự đánh thức thread không lý do).
   - **Lock stealing (bị chen hàng giữa lúc nhận `signal` và lúc lấy lại `lock`):** Ở chế độ non-fair, từ lúc được `signal()` đến lúc chiếm lại `lock` bên trong `await()`, một Producer thứ 3 đã chen ngang nhét đầy queue trở lại $\to$ dùng `if` sẽ làm tràn dung lượng `capacity`!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Kết quả chạy: `Initial distance: 5.0 | Conditional upgrade moved=true | New distance: 10.0`.
2. **Tại sao phải `unlockRead(stamp)` trước `writeLock()` và bọc trong `while`?**
   - Không thể gọi thẳng `writeLock()` khi đang cầm `readLock()` vì sẽ tự deadlock (Writer chờ chính Reader mình đang giữ!). Khi `tryConvertToWriteLock(stamp)` thất bại (`== 0L`, do có Reader khác cũng đang đọc), ta bắt buộc phải **nhả hẳn `readLock`** (`unlockRead`) rồi mới xin `writeLock()`.
   - Trong khoảng khe hở không giữ khóa giữa hai lệnh `unlockRead(stamp)` và `writeLock()`, một **Writer khác có thể đã chen vào sửa mất `(x, y)`**! Vì vậy vòng `while (this.x == expectedX && this.y == expectedY)` kiểm tra lại điều kiện sau khi lấy `writeLock()` — nếu dùng `if`, ta sẽ ghi đè sai điều kiện nghiệp vụ!
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Sự cố 1 (Treo chết bởi `StampedLock` self-deadlock):**
- **Nguyên nhân:** `StampedLock` **KHÔNG phải khóa Reentrant** và không hề kiểm tra chủ sở hữu (`ownerThread`)! Khi `updateDriverZone` giữ `writeLock()`, bit exclusive trên `state` đang bật. Hàm con `recalculateZoneStats` gọi tiếp `sl.readLock()` từ chính thread đó $\implies$ `StampedLock` thấy đang có writer giữ khóa nên cho **chính thread đó `park()` đợi chính nó mở khóa $\implies$ Self-Deadlock vĩnh viễn 0% CPU!** *(Trong khi ở `ReentrantReadWriteLock`, cùng 1 thread giữ `writeLock()` được phép hạ cấp lấy `readLock()` hợp lệ — lock downgrading!)*
- **Cách sửa chuẩn:** Tách logic thành helper private `recalculateZoneStatsAlreadyLocked(id)` chạy thẳng bên trong `writeLock()` mà không gọi `readLock()`, hoặc nếu đã xong phần ghi mới chuyển đổi xuống read bằng `long readStamp = sl.tryConvertToReadLock(stamp);`.

**2. Sự cố 2 (Dịch vụ Bảng giá Java 7 / JBoss AS 7.1.1):**
- **Vì sao `ReentrantReadWriteLock` chậm gấp 4 lần?** Vì nghiệp vụ đọc `(minPrice, maxPrice)` chỉ tốn `5 ns` quá ngắn; mỗi lần `readLock()` + `unlock()` lại tốn 2 lệnh `LOCK CMPXCHG` ghi vào cache line `state` chung của 100k reader/s $\to$ cache-line ping-pong nặng hơn cả dùng `synchronized`!
- **Thiết kế nhanh nhất chuẩn Java 7 (0-lock khi đọc, không cần `StampedLock`):**
  Bọc cặp giá trị thành một class bất biến **`PriceRange` (`private final double minPrice, maxPrice;`)** rồi lưu bằng **`private volatile PriceRange currentRange;`**!
  - Hàm đọc `100,000 lần/giây`: chỉ việc đọc `PriceRange r = this.currentRange;` (**0 lock, 0 CAS**, nhanh ngang ngửa `StampedLock`!).
  - Hàm ghi `10 lần/giây`: đánh dấu **`synchronized void update(double min, double max)`** và gán `this.currentRange = new PriceRange(min, max);` (Safe Publication chuẩn JMM `final` + `volatile`!).
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

AQS đứng trên 2 thành phần: **(1) `volatile int state`** cập nhật bằng CAS và **(2) Hàng đợi CLH FIFO** quản lý thread ngủ bằng `LockSupport.park/unpark`. `ReentrantReadWriteLock` chẻ đôi 32-bit của `int state`: **16 bit cao** lưu số lượng Reader (Shared), **16 bit thấp** lưu số lần tái nhập của Writer (Exclusive).
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

Vì **`fair = false` cho phép barging (chen hàng)**: thread đang chạy sẵn trên CPU giành ngay khóa bằng 1 lệnh CAS mà không cần đợi thread đang ngủ trong hàng đợi CLH tỉnh dậy (*context switch*), xong việc trong vài nanosecond. Còn **`fair = true` (FIFO)** ép mọi thread mới xếp đuôi đi ngủ (`park`) và kích hoạt OS chuyển ngữ cảnh (*unpark/schedule*) qua từng bước hàng đợi $\to$ chậm hơn ~35.8x trong lab (`968 ms vs 27 ms`).
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

1. Cần **`tryLock()` / `tryLock(timeout)`** để phòng deadlock hoặc áp SLA chờ lock.
2. Cần **`lockInterruptibly()`** để hủy tác vụ đang kẹt đợi lock.
3. Cần nhiều hàng chờ **`Condition`** tách biệt (`notFull`, `notEmpty`).
4. Cần cấu trúc khóa **không khớp cặp `{ }`**, ví dụ hand-over-hand locking.
5. Chạy trên **Java 21 Virtual Threads** mà bên trong vùng khóa có blocking I/O (tránh carrier thread pinning do `synchronized`).
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

4 bước: **(1)** `stamp = sl.tryOptimisticRead()` (chỉ đọc `volatile`, **0 ghi RAM / 0 CAS**); **(2)** copy toàn bộ field vào **biến local**; **(3)** gọi `sl.validate(stamp)` (chèn LoadLoad barrier kiểm tra tem không đổi); **(4)** nếu sai thì fallback sang `sl.readLock()` + `finally { unlockRead(stamp); }`.
Bắt buộc copy vào biến local trước `validate()` để tránh Writer chen vào sửa giữa lúc kiểm tra và lúc sử dụng (*torn read*). Đạt `6 ms` vs `897 ms` của `RWLock` vì `RWLock` vẫn phải ghi CAS `LOCK CMPXCHG` vào AQS `state` ở mỗi lần `readLock`/`unlock`, còn Optimistic Read hoàn toàn không ghi cache chung.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

1. **KHÔNG Reentrant** (tự gọi `writeLock`/`readLock` lồng trên cùng thread $\implies$ tự deadlock!).
2. **Không hỗ trợ `Condition`**.
3. **Bắt buộc nhả đúng `stamp` và đúng chế độ `unlockRead`/`unlockWrite`** (sai stamp nổ `IllegalMonitorStateException`; truyền thẳng `readLock` không hạ được khi quên copy/validate).
</details>
