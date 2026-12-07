# CONC-09 · Đáp án — Deadlock, Livelock, Starvation

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **4 điều kiện Coffman đủ mặt trong `transfer(A, B)` vs `transfer(B, A)`:**
   - **Mutual Exclusion:** `synchronized (from)` / `synchronized (to)` chỉ cho phép 1 thread giữ mỗi lúc.
   - **Hold and Wait:** Thread giữ chặt khóa `from` trong lúc cố gắng xin tiếp khóa `to`.
   - **No Preemption:** Thread không thể bị ép nhả `synchronized` monitor; Thread kẹt chết không hủy được.
   - **Circular Wait:** T1 giữ `A` đợi `B`; T2 giữ `B` đợi `A` (vòng khép kín!).
2. - **`ReentrantLock.tryLock(timeout)` + `unlock()` khi trượt:** Phá đồng thời **Hold & Wait** (tự nhả lock 1 ngay lập tức) và **No Preemption** (hết timeout tự bỏ cuộc).
   - **Lock Ordering:** Phá trực tiếp **Circular Wait** (mọi đồ thị xin khóa trở thành một DAG có hướng một chiều!).
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
`System.identityHashCode(obj)` trả về số nguyên **32-bit `int`**. Theo nguyên lý chuồng bồ câu (*Pigeonhole Principle*) và nghịch lý ngày sinh (*Birthday Paradox*), hoàn toàn có thể tồn tại 2 object `Account a` và `Account b` khác địa chỉ vùng nhớ nhưng có **cùng giá trị `identityHashCode`**! Nếu thiếu `TIE_BREAKER_LOCK`, nhánh `else` sẽ khóa đại `synchronized (from)` rồi `synchronized (to)` khiến T1 và T2 lại rơi về khóa chéo đảo chiều và **deadlock**! Có `synchronized (TIE_BREAKER_LOCK)` bao ngoài bảo đảm tại một thời điểm chỉ có tối đa 1 thread đi qua cặp trùng hash đó.
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Ngày 1:** **Deadlock** (thật sự). Hai thread dừng cố định ở `BLOCKED` / `WAITING`, 0% CPU, `jstack` vẽ được vòng chờ monitor khép kín và báo `Found 1 deadlock`.
- **Ngày 2:** **Livelock**. Bởi vì mỗi khi `tryLock()` trượt, thread **đã gọi `unlock()` nhả khóa ra** rồi tiếp tục vòng lặp `while`! Tại mọi thời điểm chụp ảnh, `ThreadMXBean.findDeadlockedThreads()` không thấy bất kỳ chu trình "đang giữ A chờ B - đang giữ B chờ A" nào nên luôn trả về **`null`**, dù công việc thực tế vẫn đứng yên ở số `0` và đốt `65%` CPU!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Deadlock ẩn (Lock Order Inversion qua *Alien Method*):**
   - `setLocation` đang giữ khóa **`Taxi`**, rồi gọi sang **`Dispatcher`** $\to$ thứ tự khóa: `Taxi -> Dispatcher`.
   - `getImage` đang giữ khóa **`Dispatcher`**, rồi gọi sang **`Taxi`** $\to$ thứ tự khóa: `Dispatcher -> Taxi`!
   - Hai dev không nhìn code của nhau nên tự tạo vòng khóa chéo chết người dù mỗi class tự nó có vẻ "thread-safe"!
2. **Sửa bằng kỹ thuật Open Call (gọi `dispatcher` SAU KHI thoát khối `synchronized`):**
```java
public void setLocation(Point loc) {
    boolean reachedDestination;
    synchronized (this) {
        this.location = loc;
        reachedDestination = loc.equals(destination);
    } // Nhả sạch khóa Taxi TRƯỚC KHI gọi sang class bên ngoài!
    if (reachedDestination) {
        dispatcher.notifyAvailable(this);
    }
}
```
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Ở `ReentrantReadWriteLock(false)` (nếu không có ưu tiên chặn reader hoặc trong cài đặt RWLock thiên reader): khi hàng trăm Reader đến gối đầu liên tiếp (Reader mới chiếm `readLock` trước khi Reader cũ kịp `unlock`), số Reader luôn $> 0$ khiến **Writer chờ mãi không bao giờ giành được quyền ghi** (*Writer Starvation*).
2. Nếu cả hai thread cùng đặt cố định `Thread.sleep(5)` sau khi va chạm, chúng sẽ thức dậy **cùng một nhịp tích tắc ở chu kỳ tiếp theo** và lặp lại pha đụng đầu đối xứng! Thêm **`ThreadLocalRandom` jitter** (ngủ ngẫu nhiên `1..5 ms`) phá vỡ sự đồng bộ pha giữa hai thread để một thread kịp lấy trọn cả 2 khóa trước.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Theo output `jstack` thật trong lab `[1]`:
   `"transfer-A-to-B"` đang giữ monitor **`<0x00000007137f1d40>`** và chờ `<0x00000007137f1e58>` đang do `"transfer-B-to-A"` nắm; đồng thời `"transfer-B-to-A"` giữ **`<0x00000007137f1e58>`** và chờ `<0x00000007137f1d40>` của `"transfer-A-to-B"`. Khép kín chu trình $\to$ `jstack` kết luận: **`Found 1 deadlock.`**.
2. Khi chuyển sang `transferSafeLockOrdering` ở phần `[2]`, cả 4 luồng khóa thống nhất theo `id` tăng dần (`101` trước `202`), hoàn thành `20,000` giao dịch chéo trong **`6 ms`** và tổng tiền **`A + B = 200,000`** chính xác tuyệt đối.
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Ở `[3a]`, mỗi vòng cả 2 thread đều bị đồng bộ giữ lock 1 xong cùng thử `second.tryLock()` trước khi nhả $\implies$ 100% mọi vòng (`250` vòng x 2 thread = **`500` collisions**) đều thất bại và **`completedTransfers == 0`**. Dù không làm được gì, cả 2 thread vẫn chạy liên tục không bị kẹt khóa chéo cố định nên `ThreadMXBean.findDeadlockedThreads()` trả **`null`**.
2. Nếu chỉ dùng **1 barrier** và cho `return` sớm khi tình cờ thắng `tryLock`: khi `T1` kịp nhả `lockA` trước `T2` thử, `T2` lấy được khóa rồi `return` sớm bỏ qua barrier cuối vòng, bỏ rơi **`T1` ngồi chết đứng mãi mãi chờ ở `barrier.await()`**! Thêm barrier thứ 2 (`checkedSecondBarrier`) trước khi `unlock()` khóa chặt hai luồng luôn kết thúc đồng pha sạch sẽ.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mã nguồn chuẩn tại [lab/solutions/BankTransferOrderedAndTimed.java](./lab/solutions/BankTransferOrderedAndTimed.java).
- Khi `a.id == b.id`, thứ tự khóa được phân xử bằng **`System.identityHashCode(from)` vs `System.identityHashCode(to)`**, và chốt cuối cùng là **`synchronized (TIE_LOCK)`** nếu 2 hash trùng nhau.
- Nếu hết `budgetMs` mà chưa lấy được đủ 2 khóa trong `transferTimedWithJitter`, hàm trả về **`false`** (đảm bảo **không bao giờ chạy lệnh trừ/cộng tiền** ở ngoài vùng giữ đủ cả 2 khóa $\to$ bảo toàn 100% số dư tổng!).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Sự cố 1 (PostgreSQL Deadlock không hiện trong `jstack` của JBoss):**
- **Tại sao `jstack` không báo deadlock?** Vì các khóa vòng tròn là **Row-level Locks nằm trên Database Server PostgreSQL**, KHÔNG phải monitor `synchronized` hay `ReentrantLock` trong bộ nhớ JVM! Trên JBoss AS 7.1.1, cả 2 HTTP thread chỉ đứng đợi PostgreSQL trả kết quả query qua socket mạng, nên trạng thái trong `jstack` của chúng là **`RUNNABLE` tại `SocketInputStream.socketRead0`**! PostgreSQL tự phát hiện đồ thị chờ vòng sau `deadlock_timeout` và kill 1 query để cứu transaction kia.
- **Cách sửa chuẩn (Java 7 / JBoss AS 7.1.1):** Áp dụng **Canonical Lock Ordering ngay trước khi gọi SQL!**
```java
List<Long> sortedIds = new ArrayList<Long>(new TreeSet<Long>(walletIds)); // Vừa sort tăng dần vừa khử trùng!
// Sau đó query 1 lần duy nhất (hoặc loop theo sortedIds đã tăng dần):
// SELECT * FROM wallet WHERE id IN (...) ORDER BY id ASC FOR UPDATE
```

**2. Sự cố 2 (Bão Consumer Retry Livelock 100% CPU):**
- **Nguyên nhân:** Việc `queue.offer(order); continue;` khi `tryLock()` trượt không hề làm giảm tranh chấp mà biến hàng chục worker thành máy **bơm đẩy – bốc lại** không ngừng (*Livelock loop*), đốt sạch 100% CPU mà tiến trình xử lý gần như bằng 0!
- **Cách sửa chuẩn:**
  1. **Tốt nhất theo kiến trúc (Key-Sharded / Single-Writer Partition):** Hash `skuId` để điều hướng mọi đơn hàng cùng một `skuId` vào **cùng 1 single-thread partition worker** (`workers[Math.abs(skuId.hashCode()) % N]`) $\implies$ loại bỏ hoàn toàn lock contention cho SKU nóng!
  2. **Nếu vẫn giữ shared queue + `tryLock`:** Dùng `inventoryLock.tryLock(20, TimeUnit.MILLISECONDS)` (ngủ đợi có thời hạn nhẹ nhàng thay vì quay 0ms), giới hạn `maxAttempts`, và dùng Scheduled/Delay retry với **Random Jitter Backoff** trước khi `offer` lại (hoặc đưa sang Dead-Letter/Delay queue)!
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

4 điều kiện Coffman: **(1) Mutual Exclusion** (độc quyền khóa), **(2) Hold & Wait** (giữ A xin B), **(3) No Preemption** (không tước được khóa), **(4) Circular Wait** (chờ vòng tròn A $\to$ B $\to$ A). Phá bằng: Lock Ordering (phá #4), `tryLock(timeout)` + release (phá #2 & #3), CAS/Immutable (phá #1).
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

Sắp xếp mọi khóa theo thứ tự toàn cục tăng dần: **(1)** So sánh `id` duy nhất (`from.id < to.id` khóa `from` trước); **(2)** Nếu `id` bằng nhau, so sánh **`System.identityHashCode(from)` vs `System.identityHashCode(to)`**; **(3)** Nếu trùng cả `identityHashCode`, phải lấy **1 khóa thứ 3 cố định (`TIE_BREAKER_LOCK`)** bao ngoài cặp khóa đó!
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

**Livelock** là trạng thái các thread không bị block cứng, vẫn thay đổi trạng thái liên tục để nhường/thử lại với nhau nhưng **không tạo ra tiến triển nào** (`0` công việc xong). Ví dụ: hai thread lấy lock 1 rồi cùng `tryLock()` trượt lock 2 nên cùng nhả lock 1 và quay lại thử đúng cùng pha đối xứng nhau. Vá bằng **Random Jitter / Exponential Backoff** (`ThreadLocalRandom`) trước khi thử lại.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

- **Deadlock:** Thread đứng cứng ở `BLOCKED` / `WAITING`, 0% CPU, `jstack` / `ThreadMXBean` phát hiện và in rõ **`Found one Java-level deadlock:`**.
- **Livelock:** Thread nằm ở `RUNNABLE` / `TIMED_WAITING`, CPU hoặc log retry tăng vọt, **`jstack` báo KHÔNG có deadlock (`null`)**.
- **Starvation:** Có thread (nhóm thắng) vẫn tiến triển bình thường, nhưng 1 thread nạn nhân kẹt lâu ở `WAITING`/`BLOCKED` qua nhiều lần dump vì unfairness hoặc bị khóa bởi luồng giữ quá lâu.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Vì khi gọi một **Alien Method** (listener, callback, service khác) từ bên trong khối `synchronized`/`Lock`, bạn không kiểm soát được đối tượng đó sẽ khóa thêm lock gì bên dưới — cực dễ tạo ra **vòng đảo thứ tự khóa (*Lock Inversion*)** như cặp `Taxi <-> Dispatcher`. Kỹ thuật **Open Calls** tách phần gọi hàm ngoài ra hoàn toàn khỏi phạm vi giữ khóa.
</details>
