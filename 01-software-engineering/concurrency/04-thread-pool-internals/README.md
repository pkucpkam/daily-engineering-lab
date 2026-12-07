---
id: CONC-04
title: "Thread Pool Internals"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-03]
related_lessons: [CONC-02, CONC-03, CONC-05, CONC-08]
related_existing: []
last_updated: 2026-11-28
---

# CONC-04 · Thread Pool Internals

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-03](../03-cas-atomics/README.md) |

**Phạm vi bắt buộc**
- ThreadPoolExecutor: core/max/queue/keepAlive
- thứ tự tạo thread vs xếp hàng
- rejection policies
- Executors factory nguy hiểm (unbounded queue)
- sizing CPU-bound vs IO-bound

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao core=10,max=100 với LinkedBlockingQueue không bao giờ lên quá 10 thread?
- Pool nên lớn bao nhiêu cho tác vụ gọi DB?

**Ý tưởng lab / demo**
- Visualize trạng thái pool (active, queue size) khi bắn tải tăng dần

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

Tạo `new Thread(...).start()` cho từng request sẽ làm cạn RAM (mỗi Java thread mặc định tốn ~1 MB stack ngoài heap) và làm CPU nghẽn vì context-switch. Nhưng dùng `ThreadPoolExecutor` hay các hàm factory của `Executors` mà không hiểu cơ chế xếp hàng bên trong lại gây ra những tai nạn production kinh điển:

1. **`OutOfMemoryError: Java heap space` từ `Executors.newFixedThreadPool(10)`:** Hàng đợi mặc định là `LinkedBlockingQueue` **không giới hạn (`Integer.MAX_VALUE` phần tử)**. Khi downstream (DB hoặc cổng thanh toán) chậm đi, hàng triệu request bị giữ trong hàng đợi đến khi sập cả JVM thay vì từ chối tải sớm (*load shedding*)!
2. **"Cấu hình `core=10, max=100` để scale khi cao điểm, nhưng thực tế CPU tải tăng cao nhất vẫn chỉ thấy đúng 10 thread chạy!"**: Hiểu nhầm rằng `ThreadPoolExecutor` sẽ tăng lên `100` thread trước khi bỏ task vào hàng đợi.
3. **`Future.get()` treo vĩnh viễn không bao giờ trả kết quả khi dùng `DiscardPolicy` hoặc `DiscardOldestPolicy`:** Task bị âm thầm ném bỏ khỏi hàng đợi trong khi thread gọi `future.get()` vẫn ngồi chờ tín hiệu hoàn thành cho tới hết kiếp!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung `ThreadPoolExecutor` như một **quầy giao dịch ngân hàng có 3 lớp phòng thủ** (và quy tắc **lười thuê nhân viên thời vụ nhất có thể**!):

1. **Quầy chính thức (`corePoolSize`):** Nếu số nhân viên hiện tại `< corePoolSize`, khách vừa bước vào là **mở ngay 1 quầy mới** phục vụ ngay (dù các nhân viên khác đang rảnh!).
2. **Ghế chờ (`workQueue`):** Khi đủ `corePoolSize` nhân viên, khách mới **PHẢI RA GHẾ CHỜ NGỒI XẾP HÀNG** (`workQueue.offer()`), **KHÔNG** gọi nhân viên thời vụ ngay!
3. **Nhân viên thời vụ (`maximumPoolSize`):** **CHỈ KHI toàn bộ ghế chờ đã KÍN CHỖ (`workQueue.offer()` trả về `false`)**, ngân hàng mới gọi thêm nhân viên thời vụ tối đa lên tới `maximumPoolSize`. Hết giờ cao điểm (nhân viên thời vụ ngồi rảnh quá `keepAliveTime`), ngân hàng cho nghỉ bớt về lại `corePoolSize`.
4. **Bảo vệ chặn cửa (`RejectedExecutionHandler`):** Ghế chờ đã đầy **VÀ** số nhân viên đã chạm trần `maximumPoolSize` $\implies$ kích hoạt chính sách từ chối!

```mermaid
flowchart TD
    IN["executor.execute(task)"] --> C1{"poolSize < corePoolSize?"}
    C1 -->|"Có"| W1["Tạo Core Worker mới<br/>chạy ngay task"]
    C1 -->|"Không (>= core)"| Q1{"workQueue.offer(task)<br/>còn chỗ?"}
    Q1 -->|"Có (enqueue OK)"| Q2["Task nằm chờ trong Queue<br/>(KHÔNG tạo thêm thread!)"]
    Q1 -->|"Không (Queue ĐẦY)"| M1{"poolSize < maximumPoolSize?"}
    M1 -->|"Có"| W2["Tạo Non-Core Worker mới<br/>(hủy sau keepAliveTime nếu rảnh)"]
    M1 -->|"Không (Đạt MAX)"| REJ["Kích hoạt RejectedExecutionHandler<br/>(Abort / CallerRuns / Discard / DiscardOldest)"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 `ThreadPoolExecutor` và 7 tham số cốt lõi

Constructor đầy đủ của `ThreadPoolExecutor`:
```java
new ThreadPoolExecutor(
    int corePoolSize,                  // Số thread tối thiểu giữ sống (trừ khi allowCoreThreadTimeOut(true))
    int maximumPoolSize,               // Trần số thread tối đa khi queue đã đầy
    long keepAliveTime, TimeUnit unit, // Thời gian chờ trước khi thu hồi non-core thread đang rảnh
    BlockingQueue<Runnable> workQueue, // Hàng đợi chứa task khi >= corePoolSize
    ThreadFactory threadFactory,       // Đặt tên thread (ví dụ "order-io-1") & daemon=false!
    RejectedExecutionHandler handler   // Chiến lược khi queue đầy + poolSize == maximumPoolSize
);
```

Thứ tự kiểm tra trong mã nguồn thật của OpenJDK `ThreadPoolExecutor.execute(Runnable command)` dùng đúng 1 biến **`AtomicInteger ctl`** (gói cả `workerCount` ở 29 bit thấp và `runState` ở 3 bit cao bằng phép bit CAS, giúp đọc/tăng số worker không cần lock toàn pool khi submit tải):
1. Nếu `workerCountOf(c) < corePoolSize` $\to$ `addWorker(command, true)`.
2. Nếu không $\to$ `workQueue.offer(command)`. Nếu nhét vào queue thành công vẫn kiểm tra lại lần 2 (`recheck`) xem pool có vừa `shutdown()` hoặc `workerCount == 0` không để đảm bảo có thread bốc task ra chạy!
3. Chỉ khi `workQueue.offer(command)` trả về **`false`** mới gọi `addWorker(command, false)` (so sánh với `maximumPoolSize`). Nếu thất bại tiếp $\to$ gọi `reject(command)`.

### 3.2 Trả lời câu hỏi sâu #1: Vì sao `core=10, max=100` với `LinkedBlockingQueue` không bao giờ lên quá 10 thread?

Vì `new LinkedBlockingQueue<>()` mặc định khởi tạo với dung lượng **`Integer.MAX_VALUE` (~2.14 tỷ phần tử)**!
- Từ task thứ `#11` trở đi (`poolSize == 10 == corePoolSize`), `ThreadPoolExecutor` gọi `workQueue.offer(task)`.
- Do hàng đợi gần như **vô tận**, lệnh `offer()` **LUÔN LUÔN trả về `true`**!
- Nhánh tạo thread non-core từ `11 -> 100` chỉ chạy **KHI VÀ CHỈ KHI `workQueue.offer()` trả về `false`**. Vì điều kiện này không bao giờ xảy ra trước khi hết RAM, **`maximumPoolSize = 100` trở thành mã chết (dead code)**!
- *(Trong lab phần `[1]`, bắn 35 task vào pool `(10, 100, LinkedBlockingQueue)` ghi nhận chính xác `largestPool=10`, `queue=25`, không bao giờ xuất hiện thread thứ 11!)*

Để `maximumPoolSize = 100` có tác dụng thật, bạn bắt buộc phải truyền hàng đợi **có giới hạn (`ArrayBlockingQueue<>(cap)` hoặc `new LinkedBlockingQueue<>(cap)`)**, hoặc dùng `SynchronousQueue` (capacity = 0, mọi task đều tạo ngay thread mới tới `max`).

### 3.3 Bốn `RejectedExecutionHandler` chuẩn — và bẫy đi kèm

| Policy | Hành vi khi tràn (`max` + `queue` đầy) | Ưu điểm | Cạm bẫy production |
| :--- | :--- | :--- | :--- |
| **`AbortPolicy` (mặc định)** | Ném **`RejectedExecutionException`** ngay lập tức | Bảo vệ JVM khỏi OOM, ép caller biết hệ thống đang quá tải (trả HTTP 429/503) | Nếu caller không bắt exception, làm crash request đang xử lý |
| **`CallerRunsPolicy`** | Ép **chính thread vừa gọi `execute/submit`** phải trực tiếp chạy task đó | Tạo **backpressure** tự nhiên làm chậm tốc độ nhận request, không làm mất task | **NGUY HIỂM nếu caller là Netty EventLoop / Tomcat NIO Poller / UI thread!** Chạy tác vụ I/O 2 giây trên EventLoop sẽ đóng băng toàn bộ kết nối khác trên cùng EventLoop đó |
| **`DiscardPolicy`** | Im lặng ném bỏ task mới nhất | Không crash caller | Mất dữ liệu không dấu vết; **làm `executor.submit(...).get()` treo vĩnh viễn** vì `FutureTask` không bao giờ được gọi `run()` hay `cancel()`! |
| **`DiscardOldestPolicy`** | Xóa task **cũ nhất** đang đợi trong queue rồi `execute` lại task mới | Giữ dữ liệu mới nhất (hợp với bảng giá/radar thời gian thực) | Cũng làm **`submit().get()` của task bị xóa treo vĩnh viễn** (chứng minh trong lab: timeout sau `80 ms`); cấm dùng với `PriorityBlockingQueue` (vì xóa mất phần tử ưu tiên cao nhất!) |

### 3.4 Tại sao các `Executors.*` factory lại nguy hiểm trong Production?

Đây là lý do **Alibaba Java Coding Guidelines** và hầu hết tiêu chuẩn production nghiêm cấm tạo pool bằng `Executors`:
1. **`Executors.newFixedThreadPool(n)` & `newSingleThreadExecutor()`:** Dùng **`LinkedBlockingQueue()` không giới hạn**. Nếu upstream bắn request nhanh hơn tốc độ xử lý của `n` thread, hàng đợi phình to đến khi **OOM Heap**.
2. **`Executors.newCachedThreadPool()`:** Dùng `core=0`, **`maximumPoolSize = Integer.MAX_VALUE` (~2.14 tỷ)**, `SynchronousQueue`, `keepAliveTime = 60s`. Gặp một đợt nghẽn downstream 5 giây với 5,000 request đồng thời $\to$ đẻ ra **5,000 OS thread** $\to$ tốn ~5 GB native memory stack $\to$ **`OutOfMemoryError: unable to create native thread`**!
3. **`Executors.newScheduledThreadPool(n)`:** Dùng **`DelayedWorkQueue`** không giới hạn (`Integer.MAX_VALUE`) — cũng có thể tràn RAM nếu lên lịch quá nhiều task mà thực thi không kịp.

### 3.5 Sizing Pool: CPU-bound vs IO-bound & Trả lời câu hỏi sâu #2

- **CPU-bound (mã hóa, nén ảnh, tính toán thuần CPU — không block I/O):**
  $$N_{\text{threads}} = N_{\text{cpu}} + 1$$
  Thêm `+ 1` để bù khi một thread hiếm hoi gặp *page fault*. Đặt nhiều thread hơn `N_cpu` không làm tăng tốc, mà chỉ tăng context-switch (`threads=12` chạy **22 ms**, tăng lên `96` chậm lại **27 ms** trong lab!).
- **IO-bound (gọi HTTP, DB, gRPC — công thức lý thuyết Goetz):**
  $$N_{\text{threads}} = N_{\text{cpu}} \times U_{\text{cpu}} \times \left(1 + \frac{W}{C}\right)$$
  Trong đó $U_{\text{cpu}} \in (0, 1]$ là mức dùng CPU mục tiêu, $W$ là thời gian chờ I/O (*wait time*), $C$ là thời gian xử lý CPU (*compute time*).

**Trả lời câu hỏi sâu #2 — "Pool nên lớn bao nhiêu cho tác vụ gọi DB?"**
Đừng áp dụng công thức $N_{\text{cpu}} \times (1 + W/C)$ một cách mù quáng cho tác vụ gọi DB! Công thức đó chỉ đúng **khi hệ thống downstream mở rộng vô hạn**!
Với tác vụ gọi DB:
1. **Nút thắt thật nằm ở DB Connection Pool (HikariCP) và số CPU core của Database Server!** Theo công thức chuẩn của PostgreSQL / HikariCP wiki: một node DB tối ưu thường chỉ cần khoảng `(core_count * 2) + effective_spindle_count` kết nối (thực tế thường từ **`10` đến `50` connection** cho cả cụm app!).
2. **Đo chứng minh ngay trong lab (`[5]`):** Khi **DB pool chỉ có `10` connections**, nâng app worker pool từ **`10` $\to$ `30` $\to$ `60` threads** KHÔNG làm nhanh hơn chút nào (**`124 ms` $\to$ `123 ms` $\to$ `125 ms`**)! Hàng chục thread dư thừa chỉ ngồi **block chết tại `HikariDataSource.getConnection()`**, tốn RAM thread stack vô ích và tạo contention nội bộ ở queue kết nối!
3. **Quy tắc thực chiến cho tác vụ gọi DB:** Đặt `workerPool` cho tác vụ DB **xấp xỉ `1x` đến `1.5x` kích thước HikariCP pool** của dịch vụ đó (hoặc dùng `BoundedQueue` + `AbortPolicy` / `CallerRunsPolicy` theo SLA). Nếu có nhiều DB/external HTTP khác nhau, **tách riêng Executor Pool cho từng downstream (*Bulkhead Pattern*)** để một DB chậm không làm chết chùm luồng gọi Redis/Kafka!

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/](./lab/src/main/java/com/lab/conc/) và mẫu factory production trong [BoundedGracefulShutdownExecutor.java](./lab/solutions/BoundedGracefulShutdownExecutor.java):

```java
// ✅ CHUẨN PRODUCTION: Tên thread rõ ràng, queue giới hạn, bounded max, graceful shutdown
ThreadPoolExecutor ioPool = new ThreadPoolExecutor(
        8,                                    // corePoolSize
        16,                                   // maximumPoolSize (chỉ mở khi queue đầy!)
        30L, TimeUnit.SECONDS,                // thu hồi non-core sau 30s rảnh
        new ArrayBlockingQueue<>(200),        // QUAN TRỌNG: giới hạn chặt dung lượng queue!
        new NamedThreadFactory("order-db"),   // Giúp soi jstack/thread dump nhận diện ngay nguồn gốc!
        new ThreadPoolExecutor.AbortPolicy()  // Hoặc CallerRunsPolicy tùy thread caller là ai
);
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Không bao giờ tự tạo `new ThreadPoolExecutor(...)` rải rác bên trong EJB stateless bean hay Servlet `doGet`:** Một sai lầm cực kỳ phổ biến ở code legacy Java 7 là tạo `Executors.newFixedThreadPool(5)` **mỗi lần nhận request hoặc tạo EJB instance** mà quên gọi `shutdown()` — mỗi pool để lại 5 non-daemon thread sống mãi đến khi hết native memory (*thread leak* trên JBoss)! Luôn định nghĩa pool duy nhất dùng `@Singleton` / `ServletContextListener` với `@PreDestroy` (`shutdown()` $\to$ `awaitTermination()` $\to$ `shutdownNow()`), hoặc dùng **`ManagedExecutorService`** của JBoss / container!
2. **Java 7 không có `Executors.newVirtualThreadPerTaskExecutor()` (JDK 21):** Do đó mọi blocking IO trên JBoss AS 7.1.1 đều chiếm giữ 1 OS platform thread đắt đỏ (`~1 MB` stack), bắt buộc phải đặt giới hạn `ArrayBlockingQueue` chặt chẽ và đặt tên thread rõ ràng (`NamedThreadFactory`) để bắt thread leak khi `kill -3 <pid>` (*thread dump*).

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`ThreadPoolLabTest`):** **3/3 tests pass** (`0.269 s`).
2. **Bẫy Unbounded Queue (`core=10, max=100, LinkedBlockingQueue`, burst 35 task):**
   - `task #01 -> pool=1, queue=0` | `task #10 -> pool=10, queue=0` | `task #11 -> pool=10, queue=1` | `task #35 -> pool=10, queue=25, largestPool=10` (chứng minh **không bao giờ lên tới thread #11**!).
3. **Bounded Pool (`core=2, max=5, ArrayBlockingQueue(4)`, burst 12 task):**
   - Tasks `#01..#02` $\to$ mở `pool=1..2`, `queue=0`.
   - Tasks `#03..#06` $\to$ giữ `pool=2`, lấp đầy `queue=1..4`.
   - Tasks `#07..#09` $\to$ tăng `pool=3..5` khi `queue=4`.
   - Tasks `#10..#12` $\to$ **`REJECTED`** (`3` task bị từ chối).
4. **4 Rejection Policies (`core=1, max=1, queue=1`, task thứ 3 tràn):**
   - `AbortPolicy`: ném `RejectedExecutionException` ngay lập tức.
   - `CallerRunsPolicy`: chạy task 3 trên chính thread gọi (`com.lab.conc.ThreadPoolLabRunner.main()`).
   - `DiscardPolicy` & `DiscardOldestPolicy`: `submit().get(80ms)` ném `TimeoutException` (bằng chứng treo vĩnh viễn nếu dùng `.get()` không timeout!).
5. **Sizing CPU-bound (`48` heavy tasks trên máy 12 logical cores):**
   - `2 threads`: `112 ms` · `6 threads`: `37 ms` · **`12 threads`: `22 ms`** *(điểm ngọt `= N_cpu`)* · `48 threads`: `23 ms` · `96 threads`: `27 ms` *(chậm đi do context switch!)*.
6. **Sizing IO-bound (`60` tasks x `20 ms` IO wait):**
   - Downstream vô hạn: `4 threads -> 308 ms` · `12 -> 103 ms` · `30 -> 44 ms` · `60 -> 24 ms`.
   - **Khi có `DB pool = 10` (HikariCP limit):** `4 threads -> 311 ms` · **`10 -> 124 ms`** · `30 -> 123 ms` · `60 -> 125 ms` *(vượt quá 10 thread không nhanh hơn được miligiây nào!)*.

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cấu hình Pool | Lợi ích | Đánh đổi / Rủi ro | Khi nào dùng / KHÔNG dùng |
| :--- | :--- | :--- | :--- |
| **Core=Max, Bounded `ArrayBlockingQueue` + `AbortPolicy`** | Tiêu thụ RAM cực kỳ dự đoán được, bảo vệ SLA nhờ fail-fast khi quá tải | Caller phải tự xử lý `RejectedExecutionException` (trả 429/503 hoặc fallback) | API production, worker xử lý đơn hàng, thanh toán |
| **Bounded Queue + `CallerRunsPolicy`** | Không làm mất task, tự hãm tốc độ đầu vào (*backpressure*) | Làm nghẽn **caller thread** (nguy hiểm chết người nếu caller là Netty EventLoop / Servlet Poller!) | Batch job nội bộ / Kafka consumer tự đọc từ pull loop; **TRÁNH** gọi từ async I/O event loop |
| **`SynchronousQueue` + bounded `max`** | Task giao thẳng tay worker, không chờ queue (latency thấp) | Dễ bị reject khi burst ngắn; tăng `max` cao tốn stack thread | Hệ thống nhạy latency có tải burst vừa phải, muốn scale nhanh tới trần `max` |
| **Tạo 1 Pool khổng lồ chung cho mọi việc** | Cấu hình đơn giản | Một service chậm làm **chết chùm toàn bộ app** (*thread starvation*) | **KHÔNG DÙNG** cho hệ thống nhiều downstream — hãy tách pool theo **Bulkhead** |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng `Executors.newFixedThreadPool` hoặc `newCachedThreadPool` cho HTTP worker / background service** — *Triệu chứng:* Hoặc OOM Heap do queue hàng triệu task chờ, hoặc OOM Native Thread (`unable to create native thread`) do đẻ hàng nghìn thread khi DB chậm! *Cách tránh:* Luôn `new ThreadPoolExecutor(...)` trực tiếp với queue có kích thước giới hạn (`ArrayBlockingQueue` / bounded `LinkedBlockingQueue`), đặt tên thread rõ ràng, và chọn Rejection Policy chủ động.
2. **Dùng `CallerRunsPolicy` trên pool nhận việc từ Netty EventLoop / gRPC / Tomcat IO thread** — *Triệu chứng:* Chỉ một microservice phụ bị chậm, đột nhiên **toàn bộ endpoint (kể cả `/healthcheck`) mất phản hồi 100%**! *Nguyên nhân:* Queue đầy nên `CallerRunsPolicy` ép chính thread Netty EventLoop đang gánh 5,000 socket khác phải đứng lại chạy tác vụ blocking 2–5 giây! *Cách tránh:* Trên reactive/non-blocking ingress layer, dùng **`AbortPolicy`** trả `429 Too Many Requests` / `503`, tuyệt đối không để caller chạy thay task nặng.
3. **Không gọi 2-phase `shutdown()` $\to$ `awaitTermination()` $\to$ `shutdownNow()`, hoặc quên `ThreadFactory` đặt tên** — *Triệu chứng:* Deploy phiên bản mới bị Kubernetes `SIGKILL` làm đứt gãy giao dịch giữa chừng; hoặc thread dump tràn ngập hàng trăm `pool-42-thread-7` không biết dòng code nào sinh ra! *Cách tránh:* Luôn cài **Shutdown Hook / `@PreDestroy`** đợi job đang chạy hoàn tất tối đa `N` giây rồi mới `shutdownNow()`, và luôn đặt tên prefix theo module nghiệp vụ.

---

## 8. Liên hệ thực tế công việc

Áp dụng trực tiếp trên hệ thống **Java 7 / JBoss AS 7.1.1**:
1. Chạy `grep` toàn bộ repo tìm `Executors.newFixedThreadPool`, `Executors.newCachedThreadPool`, `Executors.newSingleThreadExecutor`: kiểm tra xem chúng được tạo ở scope `@Singleton` hay bị tạo mới bên trong method (thread leak!), và thay hàng đợi không giới hạn bằng `ArrayBlockingQueue` có metric cảnh báo queue depth.
2. Đối chiếu kích thước thread pool gọi Oracle/PostgreSQL với cấu hình **`<max-pool-size>`** trong `standalone.xml` DataSource của JBoss AS 7.1.1 — nếu app pool đang lớn hơn DataSource pool gấp 3–5 lần, hãy rà lại vì các thread dư chỉ đang ngồi đợi kết nối DB!

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Trình bày chính xác **thứ tự 4 bước** mà `ThreadPoolExecutor` xử lý khi nhận 1 `Runnable` mới.
2. Vì sao một `ThreadPoolExecutor(10, 100, 60s, new LinkedBlockingQueue<>())` **KHÔNG BAO GIỜ** tạo ra quá `10` thread dù có `10,000` task đang xếp hàng?
3. So sánh 4 `RejectedExecutionHandler` mặc định; chỉ ra bẫy cụ thể của **`CallerRunsPolicy`** và **`DiscardOldestPolicy`**.
4. Tại sao `Executors.newFixedThreadPool` và `Executors.newCachedThreadPool` đều bị coi là **"quả bom nổ chậm"** trên production?
5. Với tác vụ gọi DB, công thức sizing $N_{\text{cpu}} \times (1 + W/C)$ sai lệch ở điểm nào và thực tế nên chỉnh kích thước theo tham số nào?

---

## 10. Cheatsheet 1 trang

| Hạng mục | Ghi nhớ nhanh |
| :--- | :--- |
| **Thứ tự xử lý** | `1. < core -> mở thread` $\to$ `2. workQueue.offer()` $\to$ `3. queue ĐẦY & < max -> mở non-core thread` $\to$ `4. Rejected` |
| **Bẫy `LinkedBlockingQueue()`** | Mặc định capacity = `Integer.MAX_VALUE` $\implies$ `offer()` luôn `true` $\implies$ `maxPoolSize` thành **dead code** + nguy cơ OOM Heap! |
| **Bẫy `Executors.*`** | `Fixed/Single` = Queue vô tận (OOM Heap); `Cached` = Max `2.14B` threads (OOM Native Thread) |
| **Rejection Policies** | `Abort` (fail-fast chuẩn API) · `CallerRuns` (cấm dùng từ EventLoop/Poller!) · `Discard` / `DiscardOldest` (treo `Future.get()` nếu không timeout!) |
| **Sizing CPU vs DB** | CPU-bound: $N_{\text{cpu}} + 1$; DB/IO-bound: bị **chặn trần bởi DB Connection Pool (`~1x..1.5x` HikariCP max)** |
| **Vệ sinh Production** | Đặt tên thread (`NamedThreadFactory`), dùng Bounded Queue, Shutdown 2 pha (`shutdown` $\to$ `awaitTermination` $\to$ `shutdownNow`) |

---

## 11. Tài liệu tham khảo

- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 8 (*Applying Thread Pools*: Sizing, Saturation Policies, Configuring `ThreadPoolExecutor`).
- OpenJDK `ThreadPoolExecutor` Javadoc, [*Execution & Queuing Strategy*](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.html).
- Brett Wooldridge (HikariCP), [*About Pool Sizing (Why DB connections beat massive app thread pools)*](https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-05 · CompletableFuture & async composition](../05-completablefuture/README.md)
