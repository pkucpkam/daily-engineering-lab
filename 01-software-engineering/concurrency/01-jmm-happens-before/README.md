---
id: CONC-01
title: "Java Memory Model & happens-before"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: []
related_lessons: [JVM-05, CONC-02]
related_existing: []
last_updated: 2026-11-28
---

# CONC-01 · Java Memory Model & happens-before

> **TL;DR** — Trong JVM, một thread ghi `stop = true` **không đảm bảo** thread khác đang chạy `while (!stop)` sẽ nhìn thấy giá trị mới: trình biên dịch JIT C2 có thể *hoist* điều kiện kiểm tra ra khỏi vòng lặp để đọc mãi trong CPU register, còn CPU đa nhân có *Store Buffer* và được phép đảo thứ tự lệnh (*reordering*). **Java Memory Model (JMM — JSR-133)** không nói về RAM vật lý đơn thuần mà định nghĩa tập luật **happens-before** (nổi bật: Program Order, Monitor Unlock $\to$ Lock, Volatile Write $\to$ Read, Thread Start/Join, Transitivity). Nếu hai luồng truy cập cùng một biến (ít nhất 1 ghi) mà **không** có quan hệ happens-before thì đó là **Data Race** — và **Double-Checked Locking** nếu thiếu `volatile` có thể trả về một đối tượng **mới khởi tạo một nửa**!

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |

**Phạm vi bắt buộc**
- visibility, reordering, atomicity
- happens-before rules
- data race
- safe publication

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao một thread có thể không bao giờ thấy giá trị mới của biến?
- Double-checked locking sai ở đâu nếu thiếu volatile?

**Ý tưởng lab / demo**
- Tái hiện visibility bug với vòng lặp while(!stop) và sửa bằng volatile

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

Ba lỗi production cực kỳ khó debug (không bao giờ tái hiện khi chạy debug từng bước trên IDE!) đều bắt nguồn từ việc hiểu sai Java Memory Model:

1. **Worker thread chạy nền treo vô tận dù cờ `running = false` đã được bật lúc shutdown:** Một background poller chạy `while (!stop) { ... }` với biến `boolean stop` thông thường. Trên máy dev chạy vài giây ở chế độ interpreter thì dừng êm; lên production chạy đủ `10.000` vòng để JIT C2 biên dịch nóng, **server không bao giờ dừng được khi nhận tín hiệu tắt** (`PLAIN_STOP_EXITED=false` trong lab bài này)!
2. **Singleton Double-Checked Locking thiếu `volatile` trả về `port = 0` hoặc `url = null` dưới tải cao:** Một thread đang chạy giữa constructor `new Config()`, thread khác đọc ngay tham chiếu vừa gán và lấy nhầm object rỗng ruột chưa khởi tạo xong!
3. **"Code chạy đúng trên máy dev 1 năm, lên server 16-core mới gãy":** Hai biến độc lập bị CPU Store Buffer / JIT reordering đảo thứ tự thực thi khiến một thread thấy được trạng thái `ready = true` nhưng dữ liệu đi kèm lại là giá trị cũ (`0`/`null`)!

---

## 2. Mô hình tư duy (mental model)

Đừng hình dung CPU đọc/ghi trực tiếp vào một thanh RAM duy nhất theo đúng thứ tự từng dòng code Java. Hãy hình dung kiến trúc 3 tầng bên dưới mỗi Thread:

- **Tầng 1 — JIT Compiler (`C1`/`C2`):** Có quyền giữ biến cục bộ trong **CPU Register** và **đảo thứ tự (reordering)** hoặc xóa bớt các lệnh đọc lặp lại miễn sao *kết quả chạy 1 thread đơn lẻ (as-if-serial)* không đổi!
- **Tầng 2 — Store Buffer & L1/L2 Cache riêng của mỗi CPU Core:** Khi Core 0 ghi `x = 1`, giá trị có thể nằm tạm trong **Store Buffer** của Core 0 chưa đẩy xuống Cache chung; cùng lúc Core 1 đọc `x` từ L1 Cache hoặc **Invalidation Queue** chưa xử lý kịp nên vẫn thấy `x = 0`!
- **Tầng 3 — Bộ nhớ chính (Main Memory / Shared Cache Coherency):** Nơi đồng bộ chung khi có **Memory Barrier (Fence)** do `volatile`, `synchronized`, `Lock` hoặc `Atomic*` ép thực thi.

**Chỗ ẩn dụ không còn đúng:**
Từ khóa `happens-before` trong JMM **KHÔNG** chỉ có nghĩa là "chuyện A xảy ra trước chuyện B theo đồng hồ vật lý"! Hai hành động có thể chạy cách nhau `5 giây` theo đồng hồ tường nhưng vẫn **KHÔNG có quan hệ happens-before** (vẫn có thể không nhìn thấy nhau!); ngược lại `A happens-before B` là **lời cam kết về mặt tầm nhìn bộ nhớ**: *mọi thay đổi của `A` chắc chắn nhìn thấy được tại `B`*.

```mermaid
flowchart TB
    subgraph "Thread 1 (Core 0)"
        T1W["1. data = 42 (plain write)"] --> T1V["2. volatile ready = true<br/>(StoreStore + StoreLoad Fence)"]
    end

    subgraph "JMM Happens-Before Bridge"
        T1V ==>|"Volatile Write -> Volatile Read<br/>(Happens-Before Edge)"| T2R
    end

    subgraph "Thread 2 (Core 1)"
        T2R["3. đọc volatile ready == true"] --> T2D["4. đọc data (CHẮC CHẮN thấy 42!)"]
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Ba trụ cột của Concurrency: Visibility, Reordering, Atomicity

| Khái niệm | Bản chất | `volatile` có đảm bảo? | `synchronized` / `Lock` có đảm bảo? |
| :--- | :--- | :---: | :---: |
| **Visibility (Khả kiến)** | Thread B có chắc chắn thấy giá trị mới mà Thread A vừa ghi không? | **Có** | **Có** |
| **Ordering (Chống Reordering)** | JIT & CPU có bị cấm đảo lệnh vượt qua điểm đồng bộ không? | **Có** (Memory Fence quanh read/write) | **Có** (chặn đảo lệnh ra ngoài khối `synchronized`) |
| **Atomicity (Nguyên tử)** | Thao tác phức hợp (`count++` = read $\to$ +1 $\to$ write) có không bị xen ngang không? | **KHÔNG!** *(chi tiết ở [CONC-02](../02-volatile-synchronized/README.md))* | **Có** |

### 3.2 Trả lời câu hỏi sâu #1: Vì sao một thread có thể không bao giờ thấy giá trị mới của biến?

Khi Thread A gán `plainStop = true;` và Thread B đang chạy:
```java
while (!plainStop) {
    counter++;
}
```
Có **`2` lý do** khiến Thread B có thể lặp **vô tận mãi mãi** mà không bao giờ dừng:
1. **JIT Compiler Hoisting (nguyên nhân phổ biến nhất gây treo cứng 100% trên JVM hiện đại):**
   Sau khi vòng lặp chạy qua ngưỡng nóng (~`10.000` iterations, xem [JVM-05](../../java-jvm/05-jit-compilation/README.md)), trình biên dịch **C2 Server JIT** phân tích luồng dữ liệu cục bộ của Thread B: *bên trong thân `while` hoàn toàn không có lệnh ghi nào vào `plainStop`, cũng không có lời gọi `synchronized`/`volatile` nào ép reload*. Vì JMM cho phép giả định *single-threaded execution* khi không có happens-before, C2 tối ưu bằng cách **kéo lệnh đọc `plainStop` ra ngoài vòng lặp (Loop-Invariant Code Motion / Hoisting)**:
   ```java
   // Mã máy thực tế sau khi C2 JIT biên dịch:
   if (!plainStop) {
       while (true) {
           counter++; // Không bao giờ đọc lại plainStop từ bộ nhớ nữa!
       }
   }
   ```
   *(Lưu ý: Nếu bạn chèn `System.out.println()` hay `Thread.sleep()` vào trong vòng lặp, bên trong các hàm đó có `synchronized` / native call tạo memory barrier làm biến vô tình được đọc lại — che giấu bug ngay lúc bạn đang debug!)*
2. **CPU Cache & Store Buffer:** Ngay cả trước khi JIT hoist, trên CPU đa nhân, lệnh ghi của Core 0 nằm trong Store Buffer chưa kịp flush sang Cache của Core 1, hoặc thứ tự ghi/đọc bị CPU đảo (*StoreLoad Reordering*).

### 3.3 Bộ luật Happens-Before (JSR-133 / JLS §17.4.5) & Data Race

**Định nghĩa Data Race:** Một chương trình có **Data Race** khi tồn tại 2 truy cập vào **cùng 1 biến chia sẻ** từ **2 thread khác nhau**, trong đó ít nhất 1 là **ghi (write)**, và chúng **KHÔNG được sắp thứ tự bởi quan hệ happens-before**. Nếu chương trình *không có data race* (DRF — Data-Race-Free), JMM đảm bảo nó chạy nhất quán tuần tự (Sequentially Consistent) như thể không có reordering!

**6 quy tắc Happens-Before cốt lõi cần thuộc lòng:**
1. **Program Order Rule:** Trong *cùng 1 thread*, mỗi hành động trước *happens-before* hành động sau theo thứ tự code *(nếu không có thay đổi ngữ nghĩa single-thread)*.
2. **Monitor Lock Rule:** `unlock` trên một monitor *happens-before* mọi lần `lock` kế tiếp trên **cùng monitor đó**.
3. **Volatile Variable Rule:** Một lần **ghi** vào biến `volatile` *happens-before* mọi lần **đọc** kế tiếp trên **cùng biến `volatile` đó** (kéo theo mọi biến non-volatile đã ghi trước khi ghi `volatile` cũng trở nên nhìn thấy được — như `data = 42` trong sơ đồ trên!).
4. **Thread Start Rule:** Lệnh `thread.start()` *happens-before* mọi hành động bên trong `thread` đó.
5. **Thread Termination Rule:** Mọi hành động bên trong `thread` *happens-before* lúc thread khác nhận được kết quả từ `thread.join()` hoặc `thread.isAlive() == false`.
6. **Transitivity (Tính bắc cầu):** Nếu `A happens-before B` và `B happens-before C` $\implies$ `A happens-before C`! *(Đây chính là cầu nối giúp ta "cõng" toàn bộ dữ liệu thông thường đi qua 1 biến `volatile` hoặc `BlockingQueue`!)*

### 3.4 Trả lời câu hỏi sâu #2: Double-Checked Locking sai ở đâu nếu thiếu `volatile`?

Xét mẫu Singleton Double-Checked Locking (DCL) **BỊ LỖI** khi thiếu `volatile`:
```java
public class BrokenDclSingleton {
    private static BrokenDclSingleton instance; // ❌ THIẾU volatile!
    private final int timeoutMs;

    private BrokenDclSingleton() { this.timeoutMs = 2000; }

    public static BrokenDclSingleton getInstance() {
        if (instance == null) {                     // (A) Đọc không khóa!
            synchronized (BrokenDclSingleton.class) {
                if (instance == null) {
                    instance = new BrokenDclSingleton(); // (B) NGUY HIỂM!
                }
            }
        }
        return instance;
    }
}
```
**Lỗi nằm ở dòng `(B)`:** Lệnh `instance = new BrokenDclSingleton();` **không phải là 1 phép gán nguyên tử**, mà là `3` bước:
1. `memory = allocate()` — cấp phát vùng nhớ trên Heap (các field mang giá trị mặc định `0` / `null`).
2. `ctorInstance(memory)` — chạy thân constructor gán `this.timeoutMs = 2000`.
3. `instance = memory` — gán con trỏ `static instance` trỏ tới vùng nhớ đó (`instance != null`).

**Kịch bản lỗi:** Không có `volatile`, JIT / CPU được phép **reordering bước `(2)` và `(3)`** (vì với riêng Thread 1 bên trong `synchronized`, miễn xong trước khi thoát khối là hợp lệ!).
- Thread 1 chạy `(1) -> (3)` (`instance` lúc này đã **`!= null`**) rồi chưa kịp chạy `(2)`!
- Đúng khoảnh khắc đó, Thread 2 gọi `getInstance()`: tại dòng `(A)` thấy `instance != null` nên **bỏ qua luôn khối `synchronized`**, nhận ngay object `instance` và đọc `instance.timeoutMs` $\implies$ nhận được giá trị **`0` (chưa khởi tạo xong!)** hoặc tệ hơn nếu có non-final `Map` sẽ bị `NullPointerException`!

**2 cách sửa đúng chuẩn:**
1. Thêm **`volatile`** (`private static volatile SafeDclConfig instance;`) — từ JDK 5+ (JSR-133), `volatile` tạo cầu happens-before và chèn memory barrier **cấm JIT/CPU đảo bước `(2)` ra sau `(3)`**! (Mẹo tối ưu: đọc `volatile` 1 lần vào biến cục bộ `SafeDclConfig local = instance;` để tránh đọc `volatile` 2 lần ở đường dẫn nóng).
2. **Initialization-on-demand Holder Idiom (khuyên dùng nếu không cần tham số động):**
   ```java
   private static final class Holder {
       static final HolderConfig INSTANCE = new HolderConfig(); // JVM Class Init Lock đảm bảo thread-safe & lazy 100%!
   }
   public static HolderConfig getInstance() { return Holder.INSTANCE; }
   ```

### 3.5 Safe Publication (Xuất bản đối tượng an toàn)

Để truyền an toàn một đối tượng vừa `new` từ Thread 1 sang Thread 2 mà không để Thread 2 nhìn thấy trạng thái dở dang, JMM quy định đúng **4 cách Safe Publication**:
1. Khởi tạo trong **`static` initializer** (`static final Foo X = new Foo();` hoặc Holder idiom — bảo vệ bởi JVM Class Initialization Lock).
2. Lưu tham chiếu vào trường **`volatile`** hoặc **`AtomicReference`** (`CONC-03`).
3. Lưu tham chiếu vào trường **`final`** của một đối tượng được xây dựng chuẩn (**không làm rò rỉ `this` trong constructor** — JLS §17.5 đảm bảo mọi `final` field và đồ thị reachable từ `final` nếu bất biến sẽ visible sau khi constructor kết thúc!).
4. Đọc/ghi tham chiếu bên dưới cùng một khóa (**`synchronized`**, `ReentrantLock`, hoặc đặt vào `ConcurrentHashMap` / `BlockingQueue`).

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/lab/concurrency/jmm/](./lab/src/main/java/lab/concurrency/jmm/):

```java
// ❌ SAI: Vòng lặp không có volatile/barrier -> JIT C2 hoist plainStop -> treo vĩnh viễn!
private static boolean plainStop = false;
while (!plainStop) { counter++; }
```

```java
// ✅ ĐÚNG: Thêm volatile tạo cạnh happens-before từ writer sang reader, cấm JIT hoist!
private static volatile boolean volatileStop = false;
while (!volatileStop) { counter++; }
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **JSR-133 đã có hiệu lực từ Java 5 (`1.5`):** Do đó `volatile` + Double-Checked Locking và đảm bảo của trường `final` đều hoạt động chuẩn trên **Java 7**. Tuy nhiên tuyệt đối **tránh** `Thread.stop()` (deprecated vì nhả hết monitor lock đột ngột làm hỏng trạng thái object giữa chừng!) — luôn dùng cờ `volatile boolean stopRequested` kết hợp `thread.interrupt()` để dừng thread an toàn.
2. **Cạm bẫy đọc cấu hình cache trong EJB / Servlet Filter Java 7:** Nếu một `@Singleton` hoặc `ServletContext` load lại bảng tỷ giá / danh mục vào một `HashMap` rồi gán vào biến static `CURRENT_MAP` không `volatile` cho hàng trăm request threads đọc đồng thời, hãy dùng **`volatile` + `Collections.unmodifiableMap(...)`** (Safe Publication bất biến — xem [SafeConfigSnapshotPublisher.java](./lab/solutions/SafeConfigSnapshotPublisher.java))!

---

## 5. Quan sát & đo đạc

Chạy lab kiểm chứng trực tiếp trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế:
1. **JUnit (`JmmLabTest`):** **3/3 tests pass** (`1.057 s`).
2. **Visibility Bug (`while (!stop)` dưới JIT C2):**
   - `Non-volatile stop`: `PLAIN_STOP_EXITED=false` (worker thread **treo kẹt không thoát** sau `350 ms` chờ dù main thread đã gán `plainStop = true`!).
   - `Volatile stop`: `VOLATILE_STOP_EXITED=true` (worker thread nhận ra ngay lập tức và thoát sạch!).
3. **StoreLoad Reordering (`20.000` runs với `CyclicBarrier`):**
   - Với `CyclicBarrier` (có khóa OS park/unpark nên 2 thread ít khi chập nhau từng nanosecond trên cùng vòng lặp ngắn): `(r1=0, r2=0) count = 0` và `Volatile int (10.000 runs) -> (vr1=0, vr2=0) count = 0`. *(Để quan sát reordering x86 thường xuyên phải dùng spin-loop không lock kiểu `jcstress` chạy hàng triệu vòng.)*
4. **Safe Publication (`SafeDclConfig` & `HolderConfig`):** Cả 2 mẫu đều giữ đúng singleton identity và giá trị khởi tạo đầy đủ.

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cơ chế đồng bộ | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`volatile`** | Đảm bảo **Visibility** + **Ordering**, không block thread, đọc rất rẻ trên x86 | **Không đảm bảo Atomicity** cho đọc-sửa-ghi (`count++`) | Cờ trạng thái (`stop`, `initialized`), xuất bản snapshot bất biến (`volatile Config`) |
| **`Holder Idiom` (`static final`)** | Lazy loading, **thread-safe 100%**, đọc sau khởi tạo **0 overhead** (không barrier) | Không truyền được tham số động vào constructor lúc runtime | Singleton không tham số (Stateless helper, Registry) |
| **`Double-Checked Locking` + `volatile`** | Lazy + truyền được tham số động, chỉ lock 1 lần duy nhất lúc khởi tạo | Code dài hơn Holder, quên `volatile` là gãy âm thầm | Lazy singleton cần tham số khởi tạo |
| **`synchronized` / `Lock`** | Đảm bảo cả **Visibility + Ordering + Atomicity** (Mutual Exclusion) | Có thể gây block/context-switch khi contention cao | Mọi thao tác phức hợp (`check-then-act`, `count++`, cập nhật nhiều field nhất quán) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng `boolean` thường làm cờ dừng background worker hoặc cờ reload cấu hình** — *Triệu chứng:* Test local pass 100%, lên production chạy > 10.000 vòng thì worker thread không bao giờ chịu dừng hoặc mãi mãi dùng config cũ. *Nguyên nhân:* JIT C2 hoist biến non-volatile lên thanh ghi CPU. *Cách tránh:* Luôn khai báo `volatile` (hoặc `AtomicBoolean`) cho cờ trạng thái chia sẻ.
2. **Rò rỉ `this` khỏi Constructor (*Improper Publication / `this` escape*)** — *Triệu chứng:* Một thread khác nhìn thấy object vừa tạo có cả **trường `final`** vẫn bị `null` hoặc `0`! *Nguyên nhân:* Bên trong constructor, dev viết `EVENT_BUS.register(this);` hoặc `new Thread(() -> use(this)).start();` **trước** khi constructor chạy xong dòng cuối! JLS §17.5 chỉ đảm bảo `final` field sau khi constructor hoàn tất. *Cách tránh:* Tuyệt đối không đăng ký `this` hay start thread bên trong constructor — hãy dùng **static factory method** (`createAndRegister()`).
3. **Tin rằng `volatile` trên một `List` / `Map` hoặc mảng `int[]` làm cho phần tử bên trong cũng thread-safe** — *Triệu chứng:* Dùng `volatile Map<String, String> cache = new HashMap<>();` rồi vẫn gọi `cache.put(...)` từ nhiều thread $\to$ mất dữ liệu hoặc infinite loop! *Nguyên nhân:* `volatile` chỉ bảo vệ **chính tham chiếu `cache`** (lúc gán `cache = newMap`), **không** bảo vệ thao tác sửa cấu trúc bên trong `HashMap`! *Cách tránh:* Muốn sửa nội dung dùng `ConcurrentHashMap`; muốn gán nguyên bản mới qua `volatile` thì object bên trong phải **bất biến hoàn toàn** (`Collections.unmodifiableMap` / `Map.copyOf`).

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1**:
1. Kiểm tra các background thread / polling loop / flag dừng service tự viết: rà xem biến cờ `running` / `stopped` đã gắn từ khóa **`volatile`** hoặc dùng **`AtomicBoolean`** chưa.
2. Rà soát các Singleton config hoặc cache được khởi tạo kiểu `if (instance == null) synchronized ...`: kiểm tra ngay biến static `instance` đã có **`volatile`** chưa, hoặc chuyển sang **Holder Idiom** cho gọn và an toàn tuyệt đối.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Giải thích vì sao một thread đang chạy vòng lặp `while (!stop)` có thể **không bao giờ** nhìn thấy `stop = true` từ thread khác (nêu đủ cả tầng JIT C2 lẫn tầng CPU).
2. Phân biệt **Visibility**, **Ordering (Reordering)**, và **Atomicity**. `volatile` giải quyết được những cái nào và không giải quyết được cái nào?
3. Định nghĩa chính xác **Data Race** theo JMM, và liệt kê 6 quy tắc **happens-before** quan trọng nhất.
4. Phân tích từng bước vì sao mẫu **Double-Checked Locking** lại **SAI** nếu thiếu `volatile`, và giải thích vai trò của `volatile` hoặc **Holder Idiom** khi sửa lại.
5. Nêu 4 cách **Safe Publication** theo JMM và giải thích bẫy rò rỉ `this` trong constructor (`this` escape).

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Visibility bug** | JIT C2 hoist biến non-volatile lên register + CPU Store Buffer chưa flush |
| **Data Race** | 2 thread truy cập cùng biến (ít nhất 1 write) **không** có quan hệ `happens-before` |
| **Happens-before chính** | Program Order · `unlock` $\to$ `lock` · `volatile write` $\to$ `read` · `start()` · `join()` · Transitivity |
| **`volatile`** | Đảm bảo **Visibility + Ordering** (memory barrier); **KHÔNG đảm bảo Atomicity** (`count++` vẫn sai!) |
| **DCL thiếu `volatile`** | `new` = `(1) alloc -> (2) ctor -> (3) assign`; reorder `(3)` trước `(2)` $\implies$ đọc trúng object rỗng! |
| **Safe Publication** | `static` init (Holder) · `volatile`/`AtomicReference` · `final` field (không leak `this`) · `synchronized`/concurrent collection |

---

## 11. Tài liệu tham khảo

- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 3 (*Sharing Objects*) & Chapter 16 (*The Java Memory Model*).
- Jeremy Manson, William Pugh, Sarita Adve, [*JSR-133: Java Memory Model and Thread Specification FAQ*](https://www.cs.umd.edu/~pugh/java/memoryModel/jsr-133-faq.html).
- Java Language Specification (JLS SE 21), [*§17.4 Memory Model & §17.5 final Field Semantics*](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html).
- Aleksey Shipilëv, [*Close Encounters of The Java Memory Model Kind / Safe Publication*](https://shipilev.net/blog/2014/safe-public-construction/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-02 · volatile, synchronized & monitor](../02-volatile-synchronized/README.md)
