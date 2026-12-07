# CONC-09 · Bài tập — Deadlock, Livelock, Starvation

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm 4 điều kiện Coffman, Lock Ordering 3 tầng, Livelock vs Deadlock & Starvation | 5 | 25' |
| 🟡 L2 — Apply | Bắt deadlock `A <-> B` bằng `jstack`, tái hiện Livelock & sửa bằng Jitter + Lock Ordering | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Database Deadlock & Livelock Retry Storm trên JBoss AS 7.1.1 | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Chứng minh Deadlock chuyển tiền và chỉ ra cách phá từng điều kiện Coffman
Cho hàm cổ điển:
```java
void transfer(Account from, Account to, long amount) {
    synchronized (from) {
        synchronized (to) {
            from.debit(amount);
            to.credit(amount);
        }
    }
}
```
1. Liệt kê **4 điều kiện Coffman** xuất hiện trong đoạn code trên khi T1 gọi `transfer(A, B, 10)` và T2 gọi `transfer(B, A, 20)`.
2. Nếu thay `synchronized` bằng **`ReentrantLock.tryLock(timeout)` + `unlock()` khi trượt**, bạn đã phá hủy những điều kiện Coffman nào? Nếu dùng **Lock Ordering**, bạn phá điều kiện nào?

---

### E2. Tại sao sắp xếp khóa chỉ bằng `System.identityHashCode` (thiếu `TIE_LOCK`) vẫn có nguy cơ Deadlock?
Chứng minh tình huống hiếm gặp khiến 2 đối tượng `Account a` và `Account b` khác nhau hoàn toàn trong bộ nhớ nhưng vẫn bị khóa ngược thứ tự nếu bỏ quên chốt `TIE_BREAKER_LOCK`.

---

### E3. Phân biệt triệu chứng Deadlock vs Livelock trên `jstack` & Grafana CPU Monitor
Một API bị đơ 0 giao dịch/giây. Ops gửi bạn 2 tình huống khác nhau ở 2 ngày khác nhau:
- Ngày 1: CPU app ~0%, `jstack` báo `Found 1 deadlock`.
- Ngày 2: CPU app ~65%, `jstack` **KHÔNG** báo deadlock, thread cứ chuyển giữa `RUNNABLE` và `TIMED_WAITING` quanh hàm `tryLock`/`retry`.

Gọi tên chính xác 2 hiện tượng và giải thích vì sao `ThreadMXBean.findDeadlockedThreads()` bó tay ở Ngày 2.

---

### E4. Tìm bẫy Deadlock ẩn (*Alien Method Call*) trong class thread-safe
```java
class Taxi {
    private Point location, destination;
    private final Dispatcher dispatcher;

    public synchronized void setLocation(Point loc) {
        this.location = loc;
        if (loc.equals(destination)) {
            dispatcher.notifyAvailable(this); // Gọi method synchronized của class khác!
        }
    }
}
// Thread 2 gọi Dispatcher.getImage() -> synchronized trên Dispatcher -> gọi taxi.getLocation() (synchronized trên Taxi)!
```
1. Tại sao hai lập trình viên viết 2 class `Taxi` và `Dispatcher` hoàn toàn độc lập nhưng ghép lại vẫn bị Deadlock chéo?
2. Sửa hàm `setLocation` bằng kỹ thuật **Open Call** (thu hẹp khối `synchronized`).

---

### E5. Starvation trong ReadWriteLock & `tryLock` không Jitter
1. Khi nào `ReentrantReadWriteLock(false)` dẫn tới **Writer Starvation**?
2. Tại sao sửa Livelock bắt buộc phải dùng **`ThreadLocalRandom.current().nextInt(...)`** (ngẫu nhiên) chứ không phải `Thread.sleep(5)` cố định cho mọi thread?

---

## 🟡 L2 — Apply

### E6. Tái hiện Deadlock `A <-> B` & Chụp bằng chứng bằng `jstack` thật
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B exec:java` trong `./lab/` và đọc phần `[1]` của `DeadlockLabRunner.java`. Để ý cặp địa chỉ `<0x...>` và chữ `Found one Java-level deadlock` do chính JDK `jstack.exe` xuất ra!

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Phân tích đoạn output thật của `jstack` trong phần `[1]`: vẽ vòng tròn trỏ từ `transfer-A-to-B` $\to$ monitor lock $\to$ `transfer-B-to-A` $\to$ monitor lock.
3. Đối chiếu phần `[2]`: chứng minh với **Lock Ordering**, `20,000` giao dịch chéo giữa 4 thread hoàn tất trong **`6 ms`** và tổng tiền `Sum = 200,000` không xê dịch dù 1 đồng.

---

### E7. Phân tích bài Livelock & Thí nghiệm phá Livelock bằng Random Jitter
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `AccountTransferAndHazards.java` đọc hàm `simulateLockstepLivelock(int maxRounds)` (cách dùng 2 `CyclicBarrier` `heldFirstBarrier` + `checkedSecondBarrier` để ép va chạm đồng bộ mà không deadlock barrier!).

</details>

1. Xem kết quả phần `[3a]`: giải thích vì sao `completedTransfers == 0` với `failedCollisions == 500` sau `250 rounds`, và `jmxDeadlocked == null`!
2. Xem lại kỹ thuật sửa ở `BankTransferOrderedAndTimed.java` và tự giải thích: điều gì từng khiến phiên bản chỉ dùng **1 `CyclicBarrier`** có thể bị treo nếu một thread return sớm trước barrier thứ 2?

---

### E8. Cài đặt 2 biến thể Transfer an toàn (`Ordered` + `Timed Jitter`)
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [BankTransferOrderedAndTimed.java](./lab/solutions/BankTransferOrderedAndTimed.java). Kiểm tra đủ cả 3 nhánh: `from.id < to.id`, `from.id == to.id` so `identityHashCode`, và chốt `TIE_LOCK`.

</details>

Chạy `java .\solutions\BankTransferOrderedAndTimed.java`, và bổ sung kiểm chứng trong suy nghĩ:
- Nếu `a.id == b.id` (hoặc tạo 2 wrapper account không có `id`) thì thứ tự khóa được quyết định bởi cái gì?
- Nếu thời gian chờ `budgetMs` quá ngắn khi có tranh chấp kéo dài, `transferTimedWithJitter` xử lý thế nào để **không làm hỏng tính toàn vẹn số dư**?

---

## 🔴 L3 — Deep

### E9. Ticket Production: Database Deadlock trong JBoss AS 7.1.1 & Bão Retry Livelock làm sập CPU Worker
Hệ thống thanh toán trên **Java 7 / JBoss AS 7.1.1 + PostgreSQL** gặp 2 sự cố liên tiếp:

**Sự cố 1 (Database Deadlock lúc user đổi quà hàng loạt — nhưng `jstack` KHÔNG thấy `"Found Java-level deadlock"`):**
API `swapBundle(List<Long> walletIds)` khóa lần lượt các dòng trong PostgreSQL theo **đúng thứ tự trong JSON payload** mà client gửi lên (`SELECT * FROM wallet WHERE id = ? FOR UPDATE`):
- Client 1 gửi `[10, 25]`.
- Client 2 gửi `[25, 10]`.
Log PostgreSQL báo `ERROR: deadlock detected` và hủy 1 transaction mỗi vài giây dưới tải cao, làm giao dịch fail ngẫu nhiên!

**Sự cố 2 (Bão Consumer Retry Livelock 100% CPU):**
Một worker đọc từ `ArrayBlockingQueue` dùng `tryLock()` để xử lý đơn hàng; nếu trượt `tryLock()` trên tồn kho, code hiện tại làm:
```java
if (!inventoryLock.tryLock()) {
    queue.offer(order); // Đẩy lại ngay vào hàng đợi, không sleep, không backoff!
    continue;
}
```
Khi có 1 lô 500 đơn trùng cùng SKU Flash Sale chạm nhau, hàng chục worker liên tục bốc ra $\to$ `tryLock()` trượt $\to$ nhét lại $\to$ bốc ra **hàng triệu lần mỗi giây**, CPU 100% dù không chốt nổi đơn hàng nào!

**Yêu cầu:**
1. Giải thích **tại sao `jstack` của JBoss ở Sự cố 1 lại KHÔNG báo Java deadlock** (nó báo trạng thái gì ở các HTTP thread khi đó?) và sửa code chuẩn xác ở tầng Java/SQL trên JBoss AS 7.1.1.
2. Phân tích **tại sao Sự cố 2 chính là Livelock**, và sửa lại thuật toán retry cho worker (dùng cả backoff/jitter + max retry hoặc lock ordering theo `skuId`)!

<details><summary>💡 Hint</summary>

- **Sự cố 1:** Khóa hàng `FOR UPDATE` nằm ở **PostgreSQL server**, không phải `synchronized` monitor của JVM! Thread Java chỉ chờ đọc kết quả socket nên nằm ở trạng thái **`RUNNABLE` tại `SocketInputStream.socketRead0`** $\to$ `jstack` không bao giờ tìm thấy Java-level deadlock! Sửa cực gọn: sắp xếp tăng dần **`Collections.sort(walletIds)`** (loại trùng) và/hoặc truy vấn một lượt `WHERE id IN (...) ORDER BY id ASC FOR UPDATE`!
- **Sự cố 2:** Thêm giới hạn số lần retry + `Thread.sleep(jitter)` hoặc `tryLock(50ms)` hoặc tốt hơn hết: **phân vùng (partition) các đơn theo `skuId.hashCode() % workerCount`** (hoặc single queue per SKU) để đơn cùng SKU đi tuần tự qua 1 worker, hết tranh chấp hoàn toàn!

</details>
