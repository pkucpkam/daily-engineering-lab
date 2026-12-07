---
id: CONC-07
title: "ReentrantLock, ReadWriteLock, StampedLock"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-06]
related_lessons: [CONC-02, CONC-08, CONC-09]
related_existing: []
last_updated: 2026-11-28
---

# CONC-07 · ReentrantLock, ReadWriteLock, StampedLock

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-06](../06-concurrenthashmap-internals/README.md) |

**Phạm vi bắt buộc**
- AQS
- fairness
- tryLock với timeout
- Condition
- ReadWriteLock và writer starvation
- StampedLock optimistic read

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào chọn ReentrantLock thay synchronized?
- Optimistic read của StampedLock hoạt động thế nào?

**Ý tưởng lab / demo**
- Cache đọc nhiều ghi ít: so sánh synchronized/RWLock/StampedLock

**Tài liệu gốc gợi ý**
- Java Concurrency in Practice
- JSR-133 FAQ
- JEP 444 Virtual Threads
- Doug Lea's concurrency papers

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Trong [CONC-02](../02-volatile-synchronized/README.md), `synchronized` gọn và đủ cho phần lớn tình huống khóa thông thường. Nhưng trên hệ thống thực tế, `synchronized` bộc lộ 3 giới hạn lớn:

1. **Không thể đặt timeout hay hủy ngang lúc đang chờ khóa (`BLOCKED` vĩnh viễn):** Một thread gọi `synchronized (lockA)` nếu bị kẹt deadlock sẽ treo chết mãi mãi — không có `tryLock(timeout)` và không đáp ứng `Thread.interrupt()`!
2. **Chỉ có 1 phòng chờ (`wait/notifyAll`) & gây *pinning* trên Java 21 Virtual Threads:** Mọi thread chờ đầy và chờ rỗng của `BoundedBuffer` bị nhét chung vào một tập wait-set (phải gọi `notifyAll()` đánh thức cả đám vô tội). Đặc biệt trên JDK 21, `synchronized` giữ kẹt OS carrier thread nếu bên trong có blocking I/O (`CONC-08`).
3. **Cache đọc 99% ghi 1% bị khóa chéo vô lý hoặc chậm vì AQS `readLock`:** Cứ tưởng đổi `synchronized` sang `ReentrantReadWriteLock` là auto nhanh hơn — đo thật trong lab bài này cho thấy ở tác vụ đọc siêu ngắn (chỉ vài nanosecond đọc 2 trường `long`), `ReentrantReadWriteLock` mất **`897 ms`** (**chậm hơn `synchronized` `95 ms` tới gần 9.4x!**), trong khi **`StampedLock` optimistic read** chỉ tốn **`6 ms`** (**nhanh gấp ~150x `RWLock`**)!

---

## 2. Mô hình tư duy (mental model)

Toàn bộ họ khóa trong `java.util.concurrent.locks` (`ReentrantLock`, `Semaphore`, `CountDownLatch`, `ReentrantReadWriteLock`) đều đứng trên một bộ máy lõi duy nhất của Doug Lea: **AQS (`AbstractQueuedSynchronizer`)**.

Hãy hình dung AQS gồm 2 mảnh ghép:
1. **`volatile int state`:** Bảng điện tử trung tâm cập nhật bằng **CAS**. Với `ReentrantLock`: `state == 0` là rảnh, `>= 1` là đang khóa (cộng dồn khi cùng thread vào lại reentrant). Với `ReadWriteLock`: 32 bit của `state` bị chẻ đôi — **16 bit cao đếm số Reader**, **16 bit thấp đếm số lần vào của Writer**!
2. **Hàng đợi CLH (`Node` doubly-linked queue + `LockSupport.park/unpark`):** Khi thread giành CAS trên `state` thất bại, AQS bọc thread vào một `Node`, nối vào cuối hàng đợi FIFO và gọi `LockSupport.park()` cho đi ngủ chờ nút đứng trước nhả khóa ra gọi `unpark()`.

```mermaid
flowchart LR
    subgraph "AQS Core Engine"
        ST["volatile int state<br/>(CAS cập nhật nguyên tử)"]
        Q["CLH Wait Queue (FIFO Nodes)<br/>Thread ngủ bằng LockSupport.park()"]
    end

    subgraph "3 Chiến lược Khóa"
        RL["ReentrantLock<br/>(Exclusive state + nhiều Condition + fair/non-fair)"]
        RWL["ReentrantReadWriteLock<br/>(Shared 16-bit Read + Exclusive 16-bit Write<br/>Ghi CAS state mỗi lần readLock!)"]
        SL["StampedLock (KHÔNG dùng AQS)<br/>(tryOptimisticRead: ĐỌC 0-LOCK KHÔNG GHI RAM,<br/>kiểm tra validate(stamp) cuối hàm!)"]
    end

    RL --> ST
    RWL --> ST
    RL --> Q
    RWL --> Q
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 AQS & Cái giá của `fair = true` (Fairness vs Non-Fair Barging)

`new ReentrantLock()` mặc định chọn **`fair = false` (*Non-fair / Chen hàng*)**:
- Khi Thread X gọi `lock()`, nó **nhảy vào thử CAS `state` từ `0 -> 1` ngay lập tức**, bất chấp trong hàng đợi CLH có Thread Y vừa được `unpark()` đang lồm cồm tỉnh dậy! Nếu Thread X giữ khóa chỉ trong vài chục nanosecond rồi trả xong trước khi Thread Y tỉnh hẳn, cả 2 đều hoàn tất siêu nhanh **mà không tốn nhịp OS context-switch**.
- Khi bật **`new ReentrantLock(true)` (*Fair / FIFO*)**: nếu hàng đợi có người đứng trước (`hasQueuedPredecessors()`), mọi thread mới **bắt buộc xếp cuối hàng đi ngủ (`park`)** và nhường chính xác người đầu hàng dậy chạy từng nhịp một. Kết quả đo thật trong lab `[3]`: **`nonFair = 27 ms` vs `fair(FIFO) = 968 ms`** — **Fair lock chậm hơn gấp `~35.8x`** dưới tranh chấp cao! Chỉ bật `fair = true` khi thực sự cần chống starvation và thời gian giữ khóa đủ lâu.

### 3.2 `tryLock(timeout)` và nhiều `Condition`

1. **`tryLock()` & `tryLock(long time, TimeUnit unit)`:** Thử chiếm khóa không chặn vĩnh viễn; quá thời gian chờ trả về `false` để caller rút lui an toàn (công cụ chủ chốt để phòng deadlock / timeout API). Đồng thời `lockInterruptibly()` cho phép thread đang đợi bị ngắt bởi `thread.interrupt()`.
2. **`Condition` (`lock.newCondition()`):** Mỗi `ReentrantLock` tạo được **nhiều wait-queue độc lập** (`notFull`, `notEmpty`). Producer nhét hàng xong gọi `notEmpty.signal()` $\to$ chỉ đánh thức đúng 1 Consumer, **không bao giờ đánh thức nhầm Producer khác** như `notifyAll()` của `synchronized`!

### 3.3 Trả lời câu hỏi sâu #1: Khi nào chọn `ReentrantLock` thay `synchronized`?

Trên Java hiện đại (Java 6+), hiệu năng uncontended của `synchronized` và `ReentrantLock` đã gần như ngang nhau; chỉ chọn `ReentrantLock` (thay vì `synchronized` vốn gọn và tự unlock an toàn) khi cần **ít nhất 1 trong 5 tính năng đặc biệt**:
1. **Cần `tryLock()` hoặc `tryLock(timeout, unit)`** để tránh Deadlock hoặc áp đặt SLA thời gian chờ khóa.
2. **Cần `lockInterruptibly()`** để hủy tác vụ đang kẹt đợi lock khi nhận lệnh shutdown/timeout.
3. **Cần nhiều `Condition`** (`notFull` tách biệt `notEmpty`) trong cấu trúc Producer-Consumer phức tạp.
4. **Cần khóa **không theo cặp block `{ ... }`** (Hand-over-hand / lock coupling khi duyệt cây/danh sách: giữ A, lấy B, mở A, giữ B...).
5. **Chạy trên Java 21 Virtual Threads (`CONC-08`):** Nơi bên trong vùng khóa có gọi blocking I/O (như gọi DB/file/socket) — thay `synchronized` bằng `ReentrantLock` giúp Virtual Thread **unmount khỏi carrier thread** sạch sẽ không bị *pinning* (cho đến khi nâng cấp lên JDK 24 JEP 491!).

*(⚠️ Luôn luôn đặt **`lock.unlock()` bên trong khối `finally { ... }`** vì khác `synchronized`, `ReentrantLock` KHÔNG tự mở khóa nếu code ném exception!)*

### 3.4 `ReadWriteLock` (`ReentrantReadWriteLock`) & Writer Starvation

- **Nguyên tắc:** Nhiều Reader được giữ `readLock()` **đồng thời** miễn là không có Writer nào giữ `writeLock()`; khi có Writer, cả Reader lẫn Writer khác phải đợi.
- **Writer Starvation (Bỏ đói luồng ghi):** Ở chế độ non-fair (`new ReentrantReadWriteLock()`), nếu có hàng trăm Reader nối đuôi nhau đọc liên tục gối đầu (Reader B vào trước khi Reader A ra), **Writer có thể bị bỏ đói lâu** nếu không có cơ chế ưu tiên. AQS xử lý phần nào bằng quy tắc **nếu phần tử đầu hàng đợi CLH đang là một Writer**, các Reader mới đến sẽ tạm nhường (`apparentlyFirstQueuedIsExclusive()`). Nếu vẫn bị starve có thể bật `fair = true` (với cái giá throughput rất lớn!).
- **Vì sao `ReentrantReadWriteLock` lại chậm (`897 ms` vs `95 ms`) ở bài toán đọc cache siêu ngắn?** Vì mỗi lần một Reader gọi `readLock().lock()` rồi `unlock()`, AQS **vẫn phải chạy `LOCK CMPXCHG` (ghi vào `state` chung trên bộ nhớ + cập nhật `HoldCounter`)**! 12 core CPU cùng chạy `CAS` lên 1 biến `state` tạo ra **bão cache-line invalidation** hệt `AtomicLong` trong `CONC-03`! `RWLock` chỉ nhanh hơn `synchronized` khi **bản thân thao tác đọc bên trong critical section kéo dài đáng kể** (vài trăm nanosecond trở lên, đủ để sự song song của các reader bù lại chi phí 2 lần CAS trên `state`).

### 3.5 Trả lời câu hỏi sâu #2: Optimistic Read của `StampedLock` hoạt động thế nào?

Ra đời từ Java 8 (không dùng AQS), `StampedLock` bổ sung chế độ đọc thứ 3 — **Optimistic Reading (Đọc lạc quan 0-Lock)** — mang lại tốc độ **nhanh gấp ~15x `synchronized` và ~150x `RWLock`** trong lab (`6 ms` cho 4.8 triệu lần đọc!):

Cơ chế 4 bước cực kỳ tinh gọn:
1. **Lấy tem (`long stamp = sl.tryOptimisticRead()`):** **KHÔNG ghi CAS, KHÔNG sửa cache line `state`, KHÔNG block bất kỳ ai!** Nó chỉ thực hiện đúng 1 lệnh **`volatile` read** đọc giá trị phiên bản `state` hiện tại (`stamp`). (Nếu đang có Writer giữ write-lock ngay lúc đó, `tryOptimisticRead()` trả về ngay số **`0L`** — báo hiệu thất bại tức thì).
2. **Đọc dữ liệu vào biến cục bộ (*local copy*):** Ví dụ `long curA = this.a; long curB = this.b;`.
   - ⚠️ **BẮT BUỘC phải copy toàn bộ trường cần dùng ra biến local** trước khi kiểm tra `validate()`, bởi vì trong lúc đọc hoàn toàn có thể có Writer chen ngang làm `curA != curB` (*torn read*)!
3. **Kiểm tra chữ ký (`if (!sl.validate(stamp))`):** Chèn một **LoadLoad memory fence** đảm bảo mọi lệnh đọc ở bước 2 hoàn thành trước khi đọc lại `state`, rồi so sánh `stamp` ban đầu với phiên bản hiện tại (che bit reader).
   - Nếu `true`: Trong suốt thời gian ta đọc, **không có Writer nào nhảy vào sửa** (`99.95%` các lần đọc trong lab!). Ta dùng thẳng `(curA, curB)` an toàn tuyệt đối với **ZERO ghi vào cache chung**!
4. **Fallback nếu `validate(stamp) == false`:** Bị Writer cắt ngang khi đang đọc $\to$ ném bỏ giá trị nháp `(curA, curB)` và chuyển sang **`sl.readLock()`** (pessimistic) để đọc lại an toàn rồi `unlockRead(stamp)` trong `finally`.

> ⚠️ **3 Bẫy chết người của `StampedLock`:**
> 1. **KHÔNG REENTRANT (Không thể tái nhập):** Cùng một thread đang giữ `writeLock()` mà gọi tiếp `writeLock()` (hoặc `tryWriteLock()`) sẽ **TỰ DEADLOCK NGAY LẬP TỨC**! (Chứng minh `[5]` trong lab: `tryWriteLock()` trả về `0L` bên trong `writeLock`).
> 2. **KHÔNG hỗ trợ `Condition`.**
> 3. **Luôn phải dùng `unlockWrite(stamp)` / `unlockRead(stamp)` khớp đúng kiểu** (hoặc `unlock(stamp)`), truyền nhầm `stamp` sai ném `IllegalMonitorStateException`!

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/ReadHeavyCacheBenchmark.java](./lab/src/main/java/com/lab/conc/ReadHeavyCacheBenchmark.java) và [StampedGeoPointCache.java](./lab/solutions/StampedGeoPointCache.java):

```java
// ✅ MẪU CHUẨN StampedLock Optimistic Read (copy ra local variable -> validate -> fallback readLock)
long stamp = sl.tryOptimisticRead();
double curX = this.x; // BẮT BUỘC copy vào biến local trước validate!
double curY = this.y;
if (!sl.validate(stamp)) {
    stamp = sl.readLock(); // Bị writer cắt ngang -> nâng lên pessimistic read lock
    try {
        curX = this.x;
        curY = this.y;
    } finally {
        sl.unlockRead(stamp);
    }
}
return Math.hypot(curX, curY);
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **`StampedLock` CHƯA TỒN TẠI trên Java 7** (được Doug Lea thêm ở **Java 8**)!
2. Với các cache đọc nhiều ghi ít trên JBoss AS 7.1.1:
   - Nếu đọc chỉ tốn vài nanosecond (lấy 2 trường hoặc đọc config), **dùng `volatile` trỏ sang object bất biến (`ConfigSnapshot`)** hoặc `ConcurrentHashMap` luôn nhanh hơn hẳn `ReentrantReadWriteLock` (nhờ không tốn 2 lệnh CAS `readLock`/`unlock`!).
   - Chỉ dùng `ReentrantReadWriteLock` trên Java 7 khi critical section của Reader đủ nặng (ví dụ tìm kiếm tuyến tính, lọc danh sách hàng trăm phần tử, hoặc đọc cây cấu hình đa tầng) mà không muốn khóa Reader này với Reader khác.
3. `ReentrantLock` và `Condition` đã có đầy đủ từ Java 5 nên dùng bình thường trên Java 7; nhớ luôn luôn kiểm tra kỹ mọi nhánh `unlock()` đều nằm trong `finally` để không gây treo toàn hệ thống JBoss khi có `RuntimeException`.

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`LocksLabTest`):** **4/4 tests pass** (`0.267 s`) — xác nhận `StampedLock` không bao giờ đọc rách `(a != b)` dưới tranh chấp ghi, không reentrant (`tryWriteLock() == 0`), `tryLock(25ms)` trả `false` sạch sẽ, và `DualConditionBoundedQueue` chuyển đủ `500` phần tử.
2. **Read-heavy (`11` readers x `300,000` reads + `1` writer x `20,000` writes = `3,300,000` reads):**
   - **`StampedLock (optimistic)`**: **`27 ms`** (`optimisticHits=3,298,481`, `fallbacks=1,519` — tỷ lệ hit lạc quan **99.95%**)
   - **`synchronized`**: **`75 ms`**
   - **`ReentrantReadWriteLock`**: **`589 ms`** (chậm do tranh chấp CAS trên AQS `state` ở mỗi lệnh `readLock()`/`unlock()`)
3. **Read-only (`12` readers x `400,000` reads = `4,800,000` reads, `0` writers):**
   - **`StampedLock (optimistic)`**: **`6 ms`** (`4,800,000` hits, `0` fallbacks — nhanh gấp **~15.8x `synchronized`** và **~149.5x `ReentrantReadWriteLock`**!)
   - **`synchronized`**: **`95 ms`**
   - **`ReentrantReadWriteLock`**: **`897 ms`**
4. **Thuế Fairness (`8` threads x `25,000` lock/unlock):**
   - `nonFair = 27 ms` vs **`fair(FIFO) = 968 ms`** (**chậm gấp `~35.8x`**).
5. **Conditional Lock Upgrade (`StampedGeoPointCache.java`):** `Initial distance: 5.0 | Conditional upgrade moved=true | New distance: 10.0`.

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cơ chế khóa | Thế mạnh | Đánh đổi / Điểm mù | Khi nào **KHÔNG** nên dùng |
| :--- | :--- | :--- | :--- |
| **`synchronized`** | Cú pháp gọn nhất, tự nhả khóa khi exception, có `biased/lightweight` optimization cho ít tranh chấp | Không timeout, không interruptible, chỉ 1 wait-queue, gây pinning Virtual Threads (JDK 21) | Cần `tryLock(timeout)`, nhiều `Condition`, hoặc chạy I/O trong Virtual Thread JDK 21 |
| **`ReentrantLock`** | Có `tryLock(timeout)`, `lockInterruptibly`, nhiều `Condition`, `fair` tùy chọn, không pin Virtual Thread | Quên `finally { unlock(); }` = deadlock cả app; code dài hơn | Logic đơn giản chỉ cần mutual exclusion (dùng `synchronized` đỡ quên `unlock` trừ trên VT + IO) |
| **`ReentrantReadWriteLock`** | Cho phép nhiều Reader đọc song song khi critical section đọc dài | Chi phí CAS AQS `state` lớn ở tác vụ đọc siêu ngắn (`897 ms` vs `6 ms`!), có thể starve Writer | Tác vụ đọc chỉ vài dòng field (hãy dùng `StampedLock` hoặc `volatile` snapshot) |
| **`StampedLock` (Optimistic)** | Tốc độ đọc kỷ lục (**0-lock**, không ghi bộ nhớ chung), hỗ trợ `tryConvertToWriteLock` | **KHÔNG reentrant** (gọi lồng tự deadlock!), không có `Condition`, code dễ sai nếu quên copy local | Bên trong critical section gọi sang method khác lại chiếm chính lock này, hoặc cần `Condition` |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Quên đặt `unlock()` trong khối `finally` hoặc đặt `lock()` BÊN TRONG `try`** — *Triệu chứng:* Một `NullPointerException` thoáng qua làm toàn bộ thread khác treo vĩnh viễn không ai mở khóa nổi; hoặc đặt `lock.lock()` sai vào trong `try` khiến `lock.tryLock()` thất bại vẫn nhảy xuống `finally` gọi `unlock()` ném `IllegalMonitorStateException`! *Cách tránh:* Luôn viết đúng mẫu chuẩn: gọi `lock.lock()` (hoặc check `if (lock.tryLock(...))`) **ngay trước** `try { ... } finally { lock.unlock(); }`.
2. **Tự deadlock do gọi đệ quy vào `StampedLock` (tưởng nó cũng Reentrant như `ReentrantLock`)** — *Triệu chứng:* Method A lấy `writeLock()`, gọi Method B cũng cần `writeLock()` trên cùng `StampedLock` $\implies$ thread treo đứng hình vĩnh viễn! *Cách tránh:* Tuyệt đối ghi nhớ `StampedLock` **KHÔNG reentrant**; tách hàm nội bộ private (`xxxLocked()`) không chiếm lại khóa hoặc chuyển sang `ReentrantLock`/`ReentrantReadWriteLock`.
3. **Bật `new ReentrantLock(true)` khắp nơi hoặc đổi hết sang `ReentrantReadWriteLock` mà không đo** — *Triệu chứng:* Latency tổng thể chậm tụt dốc `10x–35x` (`968 ms vs 27 ms`) hoặc `RWLock` khiến read cache nhỏ chậm hơn `synchronized` (`897 ms vs 95 ms`). *Cách tránh:* Mặc định dùng non-fair, luôn benchmark JMH/load-test theo độ dài thực tế của critical section.

---

## 8. Liên hệ thực tế công việc

Áp dụng trực tiếp cho codebase **Java 7 / JBoss AS 7.1.1** và hệ thống Java 17–21:
1. Trên **Java 7 / JBoss AS 7.1.1**: kiểm tra tất cả chỗ dùng `ReentrantLock.lock()` xem **100% có nằm ngay trước `try { ... } finally { unlock(); }` chưa**; kiểm tra các `ReentrantReadWriteLock` bọc quanh map/cache nhỏ xem đổi sang `ConcurrentHashMap` hay `volatile` immutable object có loại bỏ được lock overhead không.
2. Khi chuẩn bị nâng cấp lên **Java 21 Virtual Threads**: rà các vùng `synchronized` có gọi JDBC/HTTP/File IO bên trong và thay bằng `ReentrantLock` + `Condition` (chống *carrier pinning*).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. **AQS (`AbstractQueuedSynchronizer`)** hoạt động dựa trên hai thành phần cốt lõi nào, và làm sao `ReentrantReadWriteLock` dùng chung 1 trường `int state` cho cả Reader lẫn Writer?
2. Tại sao **`fair = true` (`ReentrantLock(true)`)** lại chậm hơn tới `~35x` so với non-fair mặc định trong thí nghiệm tranh chấp ngắn?
3. Liệt kê **5 trường hợp nên chọn `ReentrantLock` thay vì `synchronized`**.
4. Giải thích **4 bước của Optimistic Read trong `StampedLock`**, vì sao bắt buộc phải chép field vào biến local trước khi `validate(stamp)`, và tại sao `StampedLock` đạt tốc độ `6 ms` so với `897 ms` của `RWLock`?
5. Nêu **3 hạn chế / cạm bẫy** chết người của `StampedLock` mà `ReentrantLock` không bị.

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **AQS Core** | `volatile int state` (CAS) + hàng đợi FIFO CLH (`LockSupport.park/unpark`) |
| **Fairness Tax** | Non-fair cho phép chen hàng (barging), tránh OS context switch (`27 ms` vs Fair FIFO `968 ms`!) |
| **Khi nào chọn `ReentrantLock`** | `tryLock(timeout)` · `lockInterruptibly()` · nhiều `Condition` (`notFull`/`notEmpty`) · không block-scoped · tránh VT pinning (JDK 21) |
| **`ReentrantReadWriteLock`** | Tốt khi critical section đọc **dài**; nếu chỉ đọc 1-2 field ngắn sẽ chậm (`897 ms`) do mọi Reader phải CAS vào chung AQS `state`! |
| **`StampedLock` Optimistic** | `stamp = tryOptimisticRead()` (0 ghi RAM!) $\to$ copy local $\to$ `if (!validate(stamp))` fallback `readLock()` (`6 ms` vs `95 ms` sync!) |
| **Kỷ luật khóa** | `lock()` ngoài `try`, `unlock()` trong `finally`; **`StampedLock` KHÔNG REENTRANT** & không có `Condition`! |

---

## 11. Tài liệu tham khảo

- Doug Lea, [*The `java.util.concurrent` Synchronizer Framework (AQS Paper)*](https://gee.cs.oswego.edu/dl/papers/aqs.pdf).
- OpenJDK Javadoc, [*`StampedLock`, `ReentrantLock` & `ReentrantReadWriteLock`*](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/StampedLock.html).
- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 13 (*Explicit Locks*) & Chapter 14 (*Building Custom Synchronizers*).
- Heinz Kabutz, [*The Java Specialists' Newsletter — `StampedLock` Idioms & Phasing*](https://www.javaspecialists.eu/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-08 · Virtual Threads vs Platform Threads](../08-virtual-threads/README.md)
