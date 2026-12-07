---
id: CONC-02
title: "volatile, synchronized & monitor"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-01]
related_lessons: [CONC-01, CONC-03, CONC-07]
related_existing: []
last_updated: 2026-11-28
---

# CONC-02 · volatile, synchronized & monitor

> **TL;DR** — `volatile` chỉ bảo đảm **Visibility + Ordering**, tuyệt đối **KHÔNG bảo đảm Atomicity**: trong lab bài này với `8 threads × 200.000` lần cộng `volatile long count++`, kết quả thực tế chỉ đạt `362,807 / 1,600,000` (mất tới **1,23 triệu** lần cập nhật!) vì `count++` gồm 3 bước đọc–cộng–ghi rời rạc. Ngược lại, **`synchronized`** sử dụng **Intrinsic Lock (Monitor)** gắn trong Object Header (**Mark Word**) bảo đảm cả 3 yếu tố (Visibility + Ordering + Mutual Exclusion) kèm tính **Reentrant**. Trên JVM hiện đại (Java 15+ JEP 374), **Biased Locking đã bị loại bỏ**; `synchronized` chỉ còn nâng cấp giữa **Thin/Lightweight Lock** (CAS) và **Fat Lock (`ObjectMonitor` cấp OS)**. Đặc biệt: **`static synchronized` khóa `ClassName.class`**, hoàn toàn **khác** với instance `synchronized` khóa `this`!

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-01](../01-jmm-happens-before/README.md) |

**Phạm vi bắt buộc**
- monitor, intrinsic lock, reentrancy
- biased/thin/fat lock (lịch sử)
- volatile không đảm bảo atomicity
- wait/notify

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- count++ trên biến volatile có an toàn không?
- synchronized trên method static khóa gì?

**Ý tưởng lab / demo**
- Counter 4 cách: thường, volatile, synchronized, AtomicLong và đo kết quả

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

Ba lỗi production rất hay gặp do hiểu nhầm giữa `volatile`, `synchronized` và `wait/notify`:

1. **Đếm số lượng request / trừ số dư bằng `volatile count++` → thất thoát dữ liệu âm thầm:** Dev đổi `private long counter` thành `private volatile long counter` và yên tâm rằng "đã thread-safe". Dưới 8 luồng chạy đồng thời, **hơn `77%` lượt tăng biến mất** (`362,807` thay vì `1,600,000` trong lab!).
2. **Đặt `static synchronized` một nơi và `synchronized` (instance) một nơi cùng chạm vào `static Map` → Data Race nổ sập server:** Hai thread gọi 2 hàm `synchronized` khác nhau trong cùng 1 class nhưng vẫn chạy đè lên nhau vì một hàm khóa `MyClass.class` còn hàm kia khóa `this`!
3. **Dùng `if (queue.isEmpty()) wait();` và `notify()` trong Producer-Consumer → Crash `NoSuchElementException` hoặc Deadlock vĩnh viễn:** Khi có 2 consumer cùng chờ và 1 producer gọi `notify()`, thread consumer tỉnh dậy có thể bị consumer khác hớt tay trên (stolen wakeup) hoặc `notify()` đánh thức nhầm một producer khác đang ngủ chung trên cùng monitor!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung mỗi **Object trong Java** (bất kỳ instance nào và cả đối tượng `Class<?>` của mỗi lớp) đều có sẵn một **phòng họp kín (Monitor)** với đúng **1 chiếc chìa khóa (Intrinsic Lock)** được gắn ngay trên biển tên trước cửa (**Mark Word** trong Object Header — đã học ở [JVM-04](../../java-jvm/04-jvm-memory-areas/README.md)):

- **Entry Set (Hàng đợi ngoài cửa):** Các thread muốn vào `synchronized (obj)` nhưng thấy đã có thread khác đang giữ chìa khóa sẽ xếp hàng ở đây ở trạng thái `BLOCKED`.
- **Owner & Reentrancy (Thẻ đếm ra vào của chủ phòng):** Nếu Thread A đang ngồi trong phòng (giữ khóa `obj`), khi nó gọi lồng thêm một hàm `synchronized` khác trên **chính `obj` đó**, nhân viên giữ cửa **không đuổi ra** (nếu đuổi ra sẽ tự deadlock chính mình!) mà chỉ ghi tăng bộ đếm **`recursions++`** (`1 -> 2`). Phải `monitorexit` đủ 2 lần về `0` mới trả chìa khóa cho người ngoài!
- **Wait Set (Phòng chờ tạm bên trong):** Khi Thread A đang giữ khóa gọi `obj.wait()`, nó **trả tạm chìa khóa** cho người khác vào phòng và đi sang `Wait Set` ngủ (`WAITING`), chờ ai đó gọi `obj.notify()` / `obj.notifyAll()` rồi mới quay lại `Entry Set` giành lại khóa để đi tiếp!

**Chỗ ẩn dụ không còn đúng:**
Trong phòng họp thật, người giữ chìa khóa biết chính xác nên gọi riêng "người giao hàng" hay "người nhận hàng" dậy; nhưng monitor của `synchronized` chỉ có **1 `Wait Set` duy nhất** chung cho tất cả điều kiện! Do đó nếu vừa có producer vừa có consumer cùng ngủ trong `obj`, gọi `notify()` rất dễ đánh thức nhầm phe đang chờ ngược điều kiện $\implies$ phải dùng `notifyAll()` (hoặc dùng `ReentrantLock.newCondition()` ở [CONC-07](../07-locks-reentrant-stamped/README.md) để tách nhiều phòng chờ riêng!).

```mermaid
stateDiagram-v2
    [*] --> EntrySet: "Thread vào synchronized(obj)<br/>(chìa khóa đang bận -> BLOCKED)"
    EntrySet --> Owner: "Giành được Intrinsic Lock<br/>(monitorenter, recursions = 1)"
    Owner --> Owner: "Gọi lồng synchronized cùng obj<br/>(Reentrant: recursions++)"
    Owner --> WaitSet: "Gọi obj.wait()<br/>(nhả lock tạm thời -> WAITING)"
    WaitSet --> EntrySet: "Được notify()/notifyAll()<br/>(phải xin lại lock + kiểm tra while!)"
    Owner --> [*]: "Thoát synchronized<br/>(monitorexit, recursions == 0 -> nhả lock)"
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Trả lời câu hỏi sâu #1: `count++` trên biến `volatile` có an toàn không?

**KHÔNG!** `volatile` chỉ bảo đảm: (a) đọc thấy giá trị mới nhất đã ghi và (b) cấm reorder vượt rào cản `volatile` — nhưng **KHÔNG tạo Mutual Exclusion**.

Khi bạn viết `volatile long count = 0; count++;`, trình biên dịch `javac` sinh ra **`3` bước bytecode rời rạc** (không phải 1 lệnh nguyên tử):
1. `getfield` — đọc giá trị `count` hiện tại từ bộ nhớ chính vào Operand Stack cục bộ của thread (ví dụ đọc thấy `100`).
2. `lconst_1; ladd` — cộng `1` ngay trên stack riêng của thread đó (`100 + 1 = 101`).
3. `putfield` — ghi số `101` trở lại vào `count`.

**Tại sao mất dữ liệu?**
- Thread 1 thực hiện bước (1) đọc `100` (hoàn toàn đúng, rất "visible"!).
- Ngay trước khi Thread 1 kịp ghi ở bước (3), OS chuyển sang Thread 2: Thread 2 cũng thực hiện bước (1) đọc thấy `100`!
- Cả hai tự cộng trong stack riêng thành `101`, rồi lần lượt ghi `101` xuống ở bước (3). Hai lượt tăng hợp lệ chỉ tạo kết quả tăng **`+1`** (**Lost Update**)!
- **Chỉ nên dùng `volatile` để gán nguyên tử trực tiếp** khi giá trị mới **KHÔNG phụ thuộc giá trị cũ** (ví dụ `stop = true;`, `currentSnapshot = newSnapshot;`). Với bộ đếm `count++`, phải dùng `synchronized`, `AtomicLong` (CAS) hoặc `LongAdder` ([CONC-03](../03-cas-atomics/README.md)).

### 3.2 Trả lời câu hỏi sâu #2: `synchronized` trên method `static` khóa gì?

Java chỉ có 2 dạng khai báo `synchronized` method — và chúng khóa **2 đối tượng hoàn toàn khác nhau**:

| Dạng khai báo | Khóa monitor của đối tượng nào? | Phạm vi ảnh hưởng |
| :--- | :--- | :--- |
| `public synchronized void foo()` | Khóa **`this`** (instance hiện tại) | Chỉ các thread gọi trên **cùng 1 instance** mới chặn nhau |
| `public static synchronized void bar()` | Khóa **`ClassName.class`** (đối tượng `java.lang.Class` đại diện cho lớp) | Mọi thread trên **toàn bộ JVM** gọi vào `bar()` (hoặc `synchronized (ClassName.class)`) đều chặn nhau |

**Bẫy cực nguy hiểm:** Nếu một class vừa có `static synchronized void writeConfig()` (khóa `Config.class`) vừa có `synchronized void readConfig()` (khóa `this`) cùng truy cập chung một `static Map`, hai thread có thể **chạy đồng thời** vào hai hàm đó mà **không hề chờ nhau** (vì `Config.class != this` — đã kiểm chứng trực tiếp trong lab bài này!).

### 3.3 Lịch sử nâng cấp Lock trong HotSpot JVM: Biased $\to$ Thin $\to$ Fat Lock

Bên trong Object Header có vùng **Mark Word (`64-bit` trên JVM 64-bit)** chứa các bit cờ trạng thái khóa (`lock bits`). Để giảm chi phí gọi OS mutex tốn kém (`kernel context switch`), HotSpot từng sử dụng cơ chế leo thang (*Lock Escalation*):

1. **Biased Locking (Java 6 $\to$ 14; Deprecated ở Java 15 — JEP 374; Removed ở Java 18+):**
   - Ý tưởng (thời 2006): Nếu chỉ có đúng 1 thread lặp đi lặp lại vào khóa đó, lưu thẳng `ThreadID` vào Mark Word trong lần đầu (chỉ tốn 1 CAS), các lần sau **không cần làm phép atomic CAS nào**!
   - **Tại sao bị loại bỏ từ Java 15+ (JEP 374)?** Trên CPU hiện đại, một lệnh CAS không tranh chấp đã rất rẻ, còn trên workload đa luồng thật (thread pool, collections mới), chi phí **Revocation** (phải dừng **Stop-The-World Safepoint** toàn JVM để thu hồi bias khi có thread thứ 2 chạm vào!) đắt hơn rất nhiều so với lợi ích! *(Nếu chạy Java 7 / 8–14 ở workload contention cao, đôi khi phải tắt bằng `-XX:-UseBiasedLocking` để tránh Safepoint spikes!)*
2. **Thin / Lightweight Lock (Spinning + CAS trên Mark Word):**
   - Khi có thread vào khóa, JVM tạo một `Lock Record` trên stack của thread đó và dùng **1 lệnh CAS** hoán đổi con trỏ Mark Word trỏ tới `Lock Record`. Không tốn OS syscall!
   - Nếu có thread thứ 2 đụng vào trong thời gian cực ngắn, nó có thể spin nhẹ (adaptive spinning) chờ nhả khóa.
3. **Fat / Heavyweight Lock (`ObjectMonitor` + OS Mutex):**
   - Khi có nhiều thread tranh chấp thực sự (contention kéo dài) hoặc gọi `wait()`, khóa phình lên thành **`ObjectMonitor` (C++ struct trong HotSpot)** dùng cơ chế sleep/wakeup của hệ điều hành (Futex trên Linux, CriticalSection/Event trên Windows), chuyển các thread chờ sang trạng thái **`BLOCKED`**.
   - **Lưu ý cực quan trọng với Virtual Threads (Java 21+, [CONC-08](../08-virtual-threads/README.md)):** Trên Java 21, nếu Virtual Thread gọi blocking I/O bên trong khối `synchronized`, nó bị **pinned** kẹt cứng vào Carrier Platform Thread! *(Java 24 — JEP 491 mới gỡ bỏ hạn chế pinning của `synchronized`; còn trên Java 21 hãy ưu tiên `ReentrantLock` cho đoạn có I/O!)*

### 3.4 Cơ chế `wait()`, `notify()`, `notifyAll()`

- **Bắt buộc nằm trong `synchronized (obj)`:** Nếu gọi `obj.wait()` hoặc `obj.notify()` khi chưa giữ khóa của `obj`, JVM ném ngay **`IllegalMonitorStateException`** (nhằm tránh *lost notification race* nếu check điều kiện xong mà chưa kịp ngủ thì thread khác đã `notify`!).
- **Luôn dùng `while (!condition)` chứ KHÔNG dùng `if (!condition)`:**
  1. **Spurious wakeup:** Đặc tả JVM và POSIX pthread cho phép thread đang `wait()` thỉnh thoảng tự tỉnh dậy mà không ai gọi `notify()`.
  2. **Stolen wakeup:** Consumer A được đánh thức lúc `notifyAll()`, nhưng Consumer B vừa chui từ ngoài vào lấy mất phần tử duy nhất trong hàng đợi trước khi Consumer A giành lại được monitor lock! Nếu dùng `if`, Consumer A chạy tiếp trên hàng đợi rỗng và crash!
- **Ưu tiên `notifyAll()` thay cho `notify()`** trừ phi mọi thread ngủ trong WaitSet đều đồng nhất hoàn toàn về điều kiện thức dậy (vì `notify()` chỉ đánh thức ngẫu nhiên 1 thread — có thể đánh thức nhầm một producer khác khi buffer đang đầy làm hệ thống treo deadlock!).

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/lab/concurrency/monitor/](./lab/src/main/java/lab/concurrency/monitor/):

```java
// ❌ SAI 1: count++ trên volatile vẫn mất dữ liệu hàng loạt
private volatile long volatileCount = 0;
public void increment() { volatileCount++; } // read -> +1 -> write không nguyên tử!

// ❌ SAI 2: synchronized method bình thường dùng `if` quanh wait()
public synchronized T takeBroken() throws InterruptedException {
    if (queue.isEmpty()) wait(); // BUG: Spurious wakeup hoặc bị consumer khác lấy trước!
    return queue.poll();         // Trả null / crash!
}
```

```java
// ✅ ĐÚNG: Dùng private final Object lock + while (!condition) quanh wait()
private final Object lock = new Object();
public T takeSafe() throws InterruptedException {
    synchronized (lock) {
        while (queue.isEmpty()) {
            lock.wait();
        }
        T item = queue.poll();
        lock.notifyAll();
        return item;
    }
}
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Biased Locking mặc định BẬT trên Java 7 (`+UseBiasedLocking`):** Nếu một server JBoss Java 7 có hiện tượng **stop-the-world pause ngắn vài chục ms lặp đi lặp lại** dù GC log rất sạch, hãy kiểm tra log `-XX:+PrintSafepointStatistics` — rất có thể `RevokeBias` đang kích hoạt Safepoint khi nhiều worker thread đụng vào cùng một legacy synchronized collection (`Hashtable`, `Vector`, `StringBuffer`)!
2. **Tránh `synchronized` lên `String` literal hoặc `Integer` / `Long` boxed:**
   Nếu viết `synchronized (userId)` (trong khi `userId` là `Long` nhỏ `-128..127` nằm trong `LongCache` hoặc `String` đã `intern()`), các module hoàn toàn khác nhau trong cùng JBoss JVM có thể **vô tình khóa chung một instance cache** gây deadlock bất ngờ! Luôn dùng `new Object()` làm private lock (xem [PrivateLockSafeAccount.java](./lab/solutions/PrivateLockSafeAccount.java)).

---

## 5. Quan sát & đo đạc

Chạy lab kiểm chứng trực tiếp trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế (`8 threads × 200.000 increments = 1.600.000` kỳ vọng):

| Cách cài đặt | Kết quả thực tế | Số lần mất dữ liệu (Lost Updates) | Thời gian |
| :--- | ---: | ---: | ---: |
| `plain long` | `387,645 / 1,600,000` | **Mất `1,212,355` (~75.8%)** | `40 ms` |
| `volatile long` | `362,807 / 1,600,000` | **Mất `1,237,193` (~77.3%)** | `37 ms` |
| `synchronized` | **`1,600,000 / 1,600,000`** | **`0`** | `43 ms` |
| `AtomicLong` | **`1,600,000 / 1,600,000`** | **`0`** | **`29 ms`** |

- **`MonitorLabTest`:** **3/3 tests pass** (`0.203 s`).
- **Static vs Instance Lock:** `static synchronized va instance synchronized chay SONG SONG (khac lock!): true`.
- **`BoundedBufferWaitNotify` (`3` producers × `3` consumers):** `Total consumed = 1500 (expected=1500)`.

*(Chi tiết hướng dẫn & tự chạy xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Công cụ | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`volatile`** | Visibility + Ordering, không block | **Không atomicity** (`count++` sai) | Cờ boolean đơn giản (`stop`), xuất bản snapshot bất biến (`CONC-01`) |
| **`synchronized`** | Đơn giản, tự nhả khóa khi exception, đủ 3 bảo chứng | Không thử khóa timeout (`tryLock`), không ngắt khi `BLOCKED`, 1 `WaitSet`, pin Virtual Thread trên Java 21 | Đoạn critical section ngắn thuần CPU trong Java 7–21 |
| **`AtomicLong` / `LongAdder`** | Lock-free CAS, không block OS thread | Chỉ áp dụng cho 1 biến đơn lẻ (không gom nhiều biến cùng lúc) | Bộ đếm, sequence, CAS state machine ([CONC-03](../03-cas-atomics/README.md)) |
| **`ReentrantLock` + `Condition`** | Có `tryLock(timeout)`, `lockInterruptibly()`, nhiều `Condition` queue, không pin Virtual Thread | Phải tự gọi `unlock()` trong `finally` nếu quên là rò rỉ lock vĩnh viễn | Cần timeout/interrupt, tách Producer/Consumer queue, hoặc code có I/O trên Virtual Thread ([CONC-07](../07-locks-reentrant-stamped/README.md)) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng `synchronized (this)` hoặc `static synchronized` lộ ra ngoài cho caller bên thứ ba khóa ké** — *Triệu chứng:* Deadlock xảy ra dù bên trong class của bạn chỉ có 1 hàm `synchronized`! *Nguyên nhân:* Code caller bên ngoài tự viết `synchronized (myServiceInstance) { ... }` chiếm đúng lock `this` của bạn theo thứ tự khóa khác. *Cách tránh:* Luôn dùng biến khóa riêng `private final Object lock = new Object();` (`CONC-02/solutions/PrivateLockSafeAccount`).
2. **Dùng `synchronized` khóa trên đối tượng có thể bị cache/intern (`String`, `Integer`, `Long`, `Boolean`)** — *Triệu chứng:* Hai user/module hoàn toàn độc lập khóa nhầm lên cùng object `Long.valueOf(100L)` hoặc cùng string literal `"LOCK"` gây nghẽn toàn cục hoặc deadlock. *Nguyên nhân:* `Long.valueOf(-128..127)` và String literal dùng chung instance pool toàn JVM. *Cách tránh:* Không bao giờ `synchronized` trực tiếp lên primitive wrapper hay `String` — dùng `ConcurrentHashMap` / Striped locks theo ID.
3. **Gọi `I/O` chậm (HTTP call, JDBC query, `Thread.sleep`) bên trong khối `synchronized`** — *Triệu chứng:* Một downstream chậm 5 giây kéo sập throughput của cả service về 0.2 req/s, và trên Java 21 còn làm **pin Carrier Thread** của Virtual Threads! *Nguyên nhân:* Các thread khác đều kẹt ở `BLOCKED` tại `Entry Set` suốt thời gian chờ mạng. *Cách tránh:* Chỉ giữ `synchronized` quanh thao tác đọc/cập nhật trạng thái bộ nhớ cực nhanh; tách toàn bộ network/DB I/O ra ngoài khối khóa!

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1**:
1. Chạy tìm từ khóa `synchronized` trên các class DAO / Service / Helper: kiểm tra xem có chỗ nào đang gọi JDBC SQL hoặc HTTP client *bên trong* method `synchronized` hay đang trộn lẫn `static synchronized` với `synchronized` (instance) trên cùng dữ liệu static không!
2. Nếu gặp class dùng `Hashtable` / `Vector` / `Collections.synchronizedMap` cũ của Java 7 bị tranh chấp nhiều trên JBoss, lên kế hoạch thay bằng `ConcurrentHashMap` hoặc `ArrayBlockingQueue` (tránh tự viết `wait/notify` thủ công nếu JDK `java.util.concurrent` đã có sẵn!).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Tại sao `volatile long count = 0; count++;` vẫn bị **Lost Update** dưới nhiều luồng? Mô tả chính xác 3 bước bytecode của `count++`.
2. `static synchronized` khóa đối tượng nào, instance `synchronized` khóa đối tượng nào, và vì sao trộn hai thứ đó trên cùng dữ liệu static lại sinh bug?
3. Giải thích cơ chế **Monitor** của một Java Object (Entry Set, Owner + Reentrancy count, Wait Set) và dòng đời chuyển đổi **Biased (đã bỏ từ Java 15+) $\to$ Thin Lock $\to$ Fat Lock**.
4. Tại sao khi gọi `wait()`, ta bắt buộc phải: (a) nằm bên trong `synchronized (obj)`, (b) bọc trong `while (!condition)` chứ không dùng `if`, và (c) thường ưu tiên `notifyAll()` hơn `notify()`?
5. Vì sao nên dùng `private final Object lock = new Object()` thay cho `public synchronized void ...`, và tuyệt đối không khóa trên `String` hay `Integer`/`Long`?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **`volatile` vs `count++`** | `volatile` = Visibility + Ordering, **KHÔNG Atomicity** (`getfield -> ladd -> putfield` vẫn lost update!) |
| **Monitor Lock Target** | `synchronized` (method) $\to$ **`this`** · `static synchronized` $\to$ **`ClassName.class`** (2 lock riêng biệt!) |
| **Reentrancy** | Cùng 1 thread vào lại monitor tăng `recursions++`, không tự deadlock |
| **Lock Escalation** | Biased (bị bỏ ở Java 15+ JEP 374) $\to$ **Thin Lock** (CAS Mark Word) $\to$ **Fat Lock** (`ObjectMonitor` OS) |
| **`wait()` / `notifyAll()`** | Luôn giữ monitor, **luôn bọc trong `while (!condition)`** (chống spurious & stolen wakeup) |
| **Best Practice** | Private lock object `new Object()`; cấm I/O trong `synchronized`; không lock trên `String`/`Long`! |

---

## 11. Tài liệu tham khảo

- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 2 (*Thread Safety*) & Chapter 14 (*Building Custom Synchronizers*: `wait`/`notify`).
- OpenJDK JEP 374, [*Disable and Deprecate Biased Locking*](https://openjdk.org/jeps/374).
- OpenJDK HotSpot Wiki, [*Synchronization and ObjectMonitor*](https://wiki.openjdk.org/display/HotSpot/Synchronization).
- Java Language Specification (JLS SE 21), [*§17.1 Synchronization & §17.2 Wait Sets and Notification*](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-03 · CAS, Atomic* & LongAdder](../03-cas-atomics/README.md)
