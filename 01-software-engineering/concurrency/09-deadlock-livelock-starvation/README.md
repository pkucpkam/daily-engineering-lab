---
id: CONC-09
title: "Deadlock, Livelock, Starvation"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-08]
related_lessons: [CONC-02, CONC-06, CONC-07, CONC-10]
related_existing: []
last_updated: 2026-11-28
---

# CONC-09 · Deadlock, Livelock, Starvation

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-08](../08-virtual-threads/README.md) |

**Phạm vi bắt buộc**
- 4 điều kiện Coffman
- lock ordering
- tryLock timeout
- livelock
- starvation do fairness

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Phòng deadlock bằng lock ordering như thế nào?
- Livelock khác deadlock ra sao khi quan sát thread dump?

**Ý tưởng lab / demo**
- Tái hiện deadlock chuyển tiền A↔B, phát hiện bằng jstack và sửa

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

Trong hệ thống tài chính hay đơn hàng, 3 lỗi "ngừng tiến triển" (*Liveness failures*) có biểu hiện bề ngoài gần giống nhau là API đơ đứng, nhưng **nguyên nhân và cách chữa trị hoàn toàn trái ngược**:

1. **Deadlock kinh điển khi chuyển tiền `A -> B` và `B -> A` cùng lúc:** Thread 1 khóa tài khoản A đợi B; Thread 2 khóa B đợi A. Cả hai đứng **`BLOCKED` 0% CPU đến khi khởi động lại server** (chứng minh trong lab `[1]` với `Found 1 deadlock.` từ `jstack`).
2. **Sửa deadlock ngây thơ bằng `tryLock()` không backoff $\implies$ Livelock:** Hai người lịch sự bước vào hành lang hẹp cùng nhường sang trái, rồi cùng bước sang phải mãi mãi — CPU nhảy cao hoặc log quay liên tục **`0` giao dịch thành công** (`completed=0, failedCollisions=500` trong lab `[3a]`), nhưng **`jstack` và `ThreadMXBean` đều báo KHÔNG CÓ DEADLOCK**!
3. **Starvation (Đói tài nguyên):** Một luồng ưu tiên thấp hoặc một Writer trong `ReadWriteLock` non-fair chờ mãi không tới lượt, dù hệ thống không bị deadlock.

---

## 2. Mô hình tư duy (mental model)

Phân biệt bản chất 3 khái niệm Liveness chỉ bằng 3 bức tranh:

- **Deadlock (Tắc cứng):** Cả 2 xe đối đầu giữa cầu 1 làn, **tắt máy đứng im** (`BLOCKED`/`WAITING`), không ai lùi, mãi mãi không nhúc nhích.
- **Livelock (Nhường nhau vô tận):** Cả 2 xe đều nổ máy (`RUNNABLE`), cùng lúc lùi lại nhường đường, rồi cùng lúc nhấn ga tiến lên đúng nhịp, lặp vô tận (`CPU > 0%`, trạng thái thay đổi liên tục nhưng **0 công việc tiến triển**).
- **Starvation (Đói lượt):** Một xe cứu thương hay xe tải nặng cứ bị dòng xe máy chen ngang mãi ở ngã tư không có đèn tín hiệu (`non-fair` / thread priority / greedy hold), mãi chưa qua được ngã tư dù dòng xe kia vẫn chạy bình thường!

```mermaid
flowchart LR
    subgraph "3 Lỗi Liveness trong Concurrency"
        DL["Deadlock<br/>4 điều kiện Coffman đủ hết<br/>Thread đứng BLOCKED / WAITING (0% CPU)<br/>jstack báo 'Found 1 deadlock'"]
        LL["Livelock<br/>Khóa được giải phóng & thử lại đối xứng<br/>Thread ở RUNNABLE/TIMED_WAITING (CPU cao)<br/>jstack KHÔNG báo Deadlock!"]
        ST["Starvation<br/>Thread đợi mãi do unfairness / greedy holder<br/>Chỉ 1 nhóm thread tiến, nạn nhân bị bỏ rơi"]
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Bốn điều kiện Coffman để xảy ra Deadlock

Edward Coffman (1971) chứng minh Deadlock **CHỈ CÓ THỂ XẢY RA khi CẢ 4 điều kiện sau đúng cùng một lúc** (chỉ cần **phá đúng 1 trong 4 điều kiện** là Deadlock bất khả thi về mặt toán học!):

| # | Điều kiện Coffman | Nghĩa là gì? | Cách phá trong Java |
| :-: | :--- | :--- | :--- |
| 1 | **Mutual Exclusion (Độc quyền)** | Tài nguyên/khóa chỉ 1 thread giữ tại 1 thời điểm | Đổi sang dữ liệu bất biến / CAS / `StampedLock` optimistic (không giữ khóa) |
| 2 | **Hold and Wait (Giữ và Đợi)** | Thread đang ôm chặt Khóa A mà vẫn tiếp tục ngồi xin Khóa B | Lấy toàn bộ khóa cần thiết một lần hoặc dùng **`tryLock()` nhả ngay A nếu không lấy được B** |
| 3 | **No Preemption (Không tước đoạt)** | Không ai cưỡng ép giật khóa A khỏi tay thread khác được | Dùng **`ReentrantLock.tryLock(timeout)`** để tự nguyện bỏ cuộc có thời hạn thay vì `synchronized` khóa chết |
| 4 | **Circular Wait (Chờ vòng tròn)** | T1 giữ A đợi B; T2 giữ B đợi A | **Canonical Lock Ordering** (khóa mọi tài nguyên theo đúng một **thứ tự tổng toàn cục** duy nhất!) |

### 3.2 Trả lời câu hỏi sâu #1: Phòng deadlock bằng Lock Ordering như thế nào?

Phá **Điều kiện #4 (Circular Wait)** là phương pháp thanh lịch, sạch và ít overhead nhất cho trường hợp chuyển tiền `transfer(Account from, Account to)` hay cập nhật 2 bản ghi cùng loại:

Quy tắc 3 tầng hoàn chỉnh (không bao giờ sót ca nào — xem code chạy thật tại `AccountTransferAndHazards.transferSafeLockOrdering`):
1. **Kiểm tra tự chuyển (`if (from == to) return;`):** Không bao giờ khóa 1 object 2 lần theo sai đường dẫn.
2. **Sắp xếp theo khóa chính duy nhất (`from.id() < to.id()`):** Luôn luôn chiếm monitor của Account có **`id` nhỏ hơn TRƯỚC**, Account có `id` lớn hơn **SAU**! Nhờ vậy cả `transfer(A, B)` lẫn `transfer(B, A)` đều khóa `acc(101)` trước rồi mới `acc(202)` $\implies$ đồ thị chờ **vô chu trình (DAG)**, không thể tạo vòng!
3. **Xử lý trùng ID / không có ID bằng `System.identityHashCode` + `TIE_BREAKER_LOCK`:** Nếu hai đối tượng có thể trùng ID nghiệp vụ (`from.id == to.id`) hoặc không có ID: so sánh `System.identityHashCode(from)` vs `System.identityHashCode(to)`. Vì `identityHashCode` là 32-bit nên vẫn có xác suất siêu nhỏ hai đối tượng khác nhau trùng `identityHashCode` $\implies$ lúc đó bắt buộc chiếm **1 ổ khóa thứ 3 toàn cục (`private static final Object TIE_BREAKER_LOCK = new Object()`)** bao ngoài cặp khóa đó!

### 3.3 Giải quyết Deadlock bằng `tryLock(timeout)` + Jitter — và cái bẫy **Livelock**

Phá **Điều kiện #2 & #3** bằng `ReentrantLock.tryLock()`: Thread 1 lấy `lockA`, thử `lockB.tryLock()`, nếu trượt thì tự nhả `lockA` ngay để không giữ-và-đợi.

**Bẫy Livelock:** Nếu Thread 1 và Thread 2 có thời gian chạy đối xứng nhau (cùng lấy lock 1 $\to$ cùng `tryLock` trượt lock 2 $\to$ cùng nhả $\to$ cùng quay lại thử ngay lập tức hoặc cùng `sleep(10ms)` cố định), cả hai sẽ va chạm đúng nhịp lặp lại mãi mãi! Trong lab `[3a]`, `simulateLockstepLivelock(250)` tạo **`500` lần đụng độ thất bại** và **`0` lượt chuyển tiền thành công**!

**Cách vá Livelock triệt để:** Dùng **Randomized Jitter / Exponential Backoff** (`Thread.sleep(ThreadLocalRandom.current().nextInt(1, 5))`) sau khi nhả khóa, để 2 thread lệch pha nhau hoàn toàn và có 1 người chiến thắng tức thì ở nhịp tiếp theo (`[3b]` hoàn thành 100% giao dịch!).

### 3.4 Trả lời câu hỏi sâu #2: Livelock khác Deadlock ra sao khi quan sát Thread Dump?

| Dấu hiệu quan sát | **Deadlock** | **Livelock** |
| :--- | :--- | :--- |
| **Trạng thái thread (`jstack` / `jcmd`)** | Đứng cứng ở **`BLOCKED (on object monitor)`** (với `synchronized`) hoặc **`WAITING (parking)`** (với `ReentrantLock`) | Thường nằm ở **`RUNNABLE`** (nếu xoay vòng CAS/`tryLock` nóng) hoặc thay đổi nhanh qua lại giữa **`RUNNABLE` và `TIMED_WAITING`** (nếu có sleep backoff cố định) |
| **Phần cuối của `jstack` / `ThreadMXBean`** | In rõ bảng: **`Found one Java-level deadlock:`** (`waiting to lock <0x...> held by ...`). `findDeadlockedThreads()` trả về danh sách ID! | **KHÔNG có thông báo deadlock!** `ThreadMXBean.findDeadlockedThreads()` trả về **`null`**! |
| **Biểu hiện CPU & Log** | **CPU ~ 0%** ở các thread bị kẹt; hệ thống câm lặng | **CPU tăng vọt** (nếu spin không sleep) hoặc **log retry / rollback bắn liên tục** dù throughput nghiệp vụ `= 0`! |
| **Cách bắt qua 3 Thread Dumps** | Stack frame, state và lock address giữ nguyên bất động 100% qua cả 3 tấm ảnh | Dòng stack/state có thể xê dịch bên trong vòng lặp thử lại (`CAS retry` / `tryLock` / message redelivery) |

### 3.5 Starvation (Chết đói) do Fairness, Priority hoặc Greedy Holder

- **Do chiếm giữ khóa tham lam / mất công bằng (*Unfairness*):** Khi có luồng "tham lam" liên tục nhả khóa ra rồi giành lại ngay (`barging`), hoặc trên `ReentrantReadWriteLock` non-fair khi dòng Reader tràn vào liên tiếp đẩy Writer ra sau, hoặc thread giữ khóa lâu làm luồng khác chờ rất lâu mới chen vào được.
- **Giải pháp giảm Starvation:** Giữ vùng *critical section* cực ngắn, dùng `ReentrantLock(true)` / `Semaphore(permits, true)` (công bằng FIFO — chấp nhận đánh đổi throughput chậm hơn như lab `[4]` chứng minh!), không dùng `Thread.setPriority()` để điều khiển logic nghiệp vụ (hành vi priority phụ thuộc rất khác biệt giữa Windows và Linux CFS).

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/AccountTransferAndHazards.java](./lab/src/main/java/com/lab/conc/AccountTransferAndHazards.java) và [BankTransferOrderedAndTimed.java](./lab/solutions/BankTransferOrderedAndTimed.java):

```java
// ✅ PHÒNG DEADLOCK TẦNG 1 (Lock Ordering 3 lớp: ID -> identityHashCode -> TIE_LOCK):
int cmp = Long.compare(from.id(), to.id());
if (cmp < 0)      { synchronized (from) { synchronized (to) { move(...); } } }
else if (cmp > 0) { synchronized (to)   { synchronized (from) { move(...); } } }
else {
    int hFrom = System.identityHashCode(from), hTo = System.identityHashCode(to);
    if (hFrom < hTo)      { synchronized (from) { synchronized (to) { move(...); } } }
    else if (hFrom > hTo) { synchronized (to)   { synchronized (from) { move(...); } } }
    else { synchronized (TIE_LOCK) { synchronized (from) { synchronized (to) { move(...); } } } }
}
```

```java
// ✅ PHÒNG DEADLOCK TẦNG 2 (tryLock + Random Jitter chống Livelock):
while (System.nanoTime() < deadline) {
    if (from.lock().tryLock()) {
        try {
            if (to.lock().tryLock()) {
                try { move(from, to, amount); return true; }
                finally { to.lock().unlock(); }
            }
        } finally { from.lock().unlock(); }
    }
    Thread.sleep(ThreadLocalRandom.current().nextInt(1, 5)); // Jitter phá đối xứng!
}
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Cả `Lock Ordering` (`synchronized` + `System.identityHashCode`) lẫn `ReentrantLock.tryLock()` + `ThreadLocalRandom` đều hoạt động 100% chuẩn trên Java 7** (`ThreadLocalRandom` có từ chính JDK 7!).
2. **Cạm bẫy đặc trưng trong Transaction JBoss AS 7 / JDBC / EJB:**
   - **Database Deadlock không hiện trong `jstack`:** Hai HTTP request thực thi SQL cập nhật ngược thứ tự 2 dòng tài khoản `(UPDATE WHERE id=1` rồi `UPDATE WHERE id=2` vs ngược lại): PostgreSQL/Oracle sẽ tự bắt deadlock phía DB và ném **`SQLException` / `CannotAcquireLockException`** sau `deadlock_timeout` (`1s`), còn trong `jstack` của JBoss lúc đang chờ bạn chỉ thấy cả hai thread đang nằm `RUNNABLE` ở **`SocketInputStream.socketRead0`**! Cách phòng trên DB **giống hệt trong Java**: luôn `SELECT ... FOR UPDATE ORDER BY id ASC` (Lock Ordering ở câu SQL)!
   - **Deadlock chéo EJB Stateful / Cache Hibernate & Java monitor:** Tuyệt đối giữ thứ tự khóa nhất quán khi vừa dùng `synchronized` cache vừa lock DB record!

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo đạc thực tế:
1. **Unit Tests (`DeadlockLabTest`):** **4/4 tests pass** (`0.158 s`) — kiểm chứng `Lock Ordering`, `identityHashCode + TIE_LOCK` khi trùng ID, tái hiện `Lockstep Livelock` (`0` thành công, `findDeadlockedThreads == null`), và `tryLock + Jitter` không deadlock.
2. **Bắt Deadlock chuyển tiền `A <-> B` trực tiếp bằng `jstack` thật (`[1]`):**
   ```text
   Found one Java-level deadlock:
   =============================
   "transfer-A-to-B":
     waiting to lock monitor 0x000001faf21a9f70 (object 0x00000007137f1e58, a ...Account),
     which is held by "transfer-B-to-A"
   "transfer-B-to-A":
     waiting to lock monitor 0x000001faf219b5f0 (object 0x00000007137f1d40, a ...Account),
     which is held by "transfer-A-to-B"
   Found 1 deadlock.
   ```
3. **Sửa bằng Canonical Lock Ordering (`[2]`):** `20,000` lượt chuyển tiền chéo 2 chiều `A <-> B` trên 4 thread hoàn tất sạch trong **`6 ms`**, tổng số dư bảo toàn chính xác tuyệt đối **`A=100,000, B=100,000, Sum=200,000`**.
4. **Tái hiện Livelock vs Jitter Backoff (`[3]`):**
   - `Naive Lockstep tryLock()` (`250 rounds`): `completed = 0`, `failedCollisions = 500`, **`jmxDeadlocked = null (threads active!)`**.
   - `tryLock + Random Jitter Backoff`: **`transferSucceeded = true`**.
5. **Đo thông lượng Fairness (`[4]` — `120 ms` với `greedy-worker`):**
   - `nonFair = 460,941` lượt lấy khóa của waiter vs `fair(FIFO) = 44,205` lượt *(cho thấy trong vòng lặp vi mô 120ms không giữ việc nặng bên trong lock, chế độ `non-fair` cho tổng lượt qua cửa cao gấp ~10.4x nhờ bỏ chi phí context switch FIFO; còn khi critical section kéo dài hoặc nhiều thread cạnh tranh bất đối xứng, `fair = true` bảo đảm công bằng thứ tự vào trước ra trước tránh thread nằm chờ vô hạn)*.

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Chiến lược | Điểm mạnh | Hạn chế / Chi phí | Khi nào **KHÔNG** dùng |
| :--- | :--- | :--- | :--- |
| **Canonical Lock Ordering** | Không bao giờ Deadlock hay Livelock, overhead ~0 (chỉ so sánh 2 số `id`), giữ `synchronized` gọn gàng | Yêu cầu biết trước toàn bộ các khóa cần lấy tại thời điểm bắt đầu (đối tượng lock phải xác định được thứ tự cố định) | Khi thứ tự khóa thay đổi động ở tầng khác không kiểm soát được (hoặc gọi callback ngoài bên trong khóa!) |
| **`tryLock(timeout)` + Jitter** | Phá Deadlock ngay cả khi không sắp xếp được thứ tự khóa; trả lỗi/retry sạch sẽ theo SLA | Nếu hết timeout vẫn bị fail (caller phải xử lý hoàn tác/retry); thiếu random jitter dễ bị **Livelock** | Tác vụ yêu cầu chắc chắn 100% thành công một lượt mà không thể retry |
| **`Fair Lock` (`fair=true`)** | Loại bỏ Starvation theo thứ tự FIFO | Đánh đổi throughput nặng (`~10x–35x` chậm hơn non-fair ở các đoạn khóa ngắn) | Hot-path throughput cao với critical section siêu ngắn |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Gọi hàm callback bên ngoài hoặc Event Listener bên trong vùng đang giữ khóa (*Alien Method in Lock*)** — *Triệu chứng:* Code của bạn viết Lock Ordering rất cẩn thận ở class A, nhưng bên trong khóa lại gọi `listener.onAccountUpdated(this)` $\to$ `listener` chạy vào class B lấy khóa B rồi quay ngược lại xin khóa A (*Hidden Lock Inversion*)! *Cách tránh:* Tuyệt đối giữ **Open Calls** — thu thập dữ liệu cần thiết trong khóa, **thoát khỏi `synchronized`/`lock` rồi mới gọi callback / listener / HTTP / DB**.
2. **Sắp xếp khóa chỉ bằng `hashCode()` mà quên `identityHashCode()` + `TIE_BREAKER_LOCK`** — *Triệu chứng:* `99.9999%` ngày chạy ổn, đến một ngày hai tài khoản có hash trùng nhau (như `"Aa"` và `"BB"` đều có `hashCode() == 2112`!) vẫn khóa ngược thứ tự và deadlock ngẫu nhiên! *Cách tránh:* Nếu không có khóa chính `Long/UUID` duy nhất 100%, bắt buộc phải có `TIE_BREAKER_LOCK` làm chốt an toàn tầng 3.
3. **Retry tức thì không Jitter trên Message Consumer (Kafka/RabbitMQ) khi gặp lỗi tạm thời** — *Triệu chứng:* Gặp 1 message bị lock conflict / lỗi DB, consumer `nack(requeue=true)` ngay lập tức, đẩy message lên đầu queue rồi bốc lại 10,000 lần/giây làm sập CPU (**Distributed Livelock**)! *Cách tránh:* Luôn chèn **Exponential Backoff + Random Jitter** (hoặc đẩy sang Retry Topic có delay) trước khi thử lại.

---

## 8. Liên hệ thực tế công việc

Áp dụng trực tiếp cho codebase **Java 7 / JBoss AS 7.1.1**:
1. Rà soát toàn bộ các service chuyển tiền, cập nhật cặp kho/ví/đơn hàng có khóa hai bản ghi cùng lúc (kể cả `synchronized` trong Java lẫn câu lệnh **`SELECT ... FOR UPDATE`** trong Oracle/PostgreSQL): đảm bảo luôn sắp xếp theo **`id` tăng dần** (hoặc `ORDER BY id ASC` trong SQL)!
2. Kiểm tra mọi chỗ dùng `synchronized` có gọi EJB khác, DAO, hoặc listener bên trong: tách thành Open Calls ngoài khóa; và kiểm tra các retry loop dùng `tryLock()` xem đã có **`ThreadLocalRandom` jitter backoff** và giới hạn số lần/thời gian thử lại chưa.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Nêu đầy đủ **4 điều kiện Coffman** bắt buộc phải có mặt cùng lúc để xảy ra Deadlock, và chỉ ra mỗi kỹ thuật Java (`Lock Ordering`, `tryLock`, `CAS`) phá hủy điều kiện nào.
2. Mô tả cách cài đặt **Canonical Lock Ordering** đầy đủ khi hai tài khoản có thể có cùng `identityHashCode`.
3. **Livelock** là gì? Cho ví dụ một code sửa Deadlock lại vô tình tạo ra Livelock và cách vá bằng Random Jitter.
4. Khi mở **Thread Dump (`jstack` / `jcmd Thread.print`)**, sự khác biệt hoàn toàn giữa **Deadlock**, **Livelock**, và **Starvation** là gì?
5. Tại sao "Open Calls" (không gọi hàm ngoài/listener khi đang giữ lock) lại là quy tắc vàng phòng chống Deadlock tiềm ẩn (*Alien Method Hazard*)?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **4 Điều kiện Coffman** | `1. Mutual Exclusion` · `2. Hold & Wait` · `3. No Preemption` · `4. Circular Wait` (Phá 1 = hết Deadlock!) |
| **Lock Ordering** | Phá *Circular Wait*: luôn khóa theo `id` tăng dần (`from.id < to.id`); trùng ID $\to$ `identityHashCode` + `TIE_BREAKER_LOCK` |
| **`tryLock` + Jitter** | Phá *Hold & Wait / No Preemption*: nhả lock 1 ngay nếu `lock2.tryLock()` trượt + **`sleep(random jitter)`** để không lặp đối xứng |
| **Deadlock vs Livelock trên Dump** | Deadlock: `BLOCKED`/`WAITING`, 0% CPU, `jstack` báo `Found deadlock`; Livelock: `RUNNABLE`/`TIMED_WAITING`, CPU/log cao, **`findDeadlockedThreads == null`!** |
| **Open Calls & DB Ordering** | Không gọi listener/callback/I/O trong lock; khi khóa nhiều dòng DB phải dùng **`SELECT ... FOR UPDATE ORDER BY id`** |

---

## 11. Tài liệu tham khảo

- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 10 (*Avoiding Liveness Hazards*: Lock Ordering Deadlocks, Open Calls, Resource Deadlocks, Starvation, Livelock).
- E. G. Coffman, M. J. Elphick, A. Shoshani (1971), *System Deadlocks*, ACM Computing Surveys.
- Oracle Java Tutorials, [*Concurrency: Deadlock, Starvation, and Livelock*](https://docs.oracle.com/javase/tutorial/essential/concurrency/starvelive.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-10 · Đọc Thread dump](../10-thread-dump-analysis/README.md)
