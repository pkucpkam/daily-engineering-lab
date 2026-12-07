---
id: CONC-08
title: "Virtual Threads vs Platform Threads"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-07]
related_lessons: [CONC-04, CONC-05, CONC-07]
related_existing: []
last_updated: 2026-11-28
---

# CONC-08 · Virtual Threads vs Platform Threads

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-07](../07-locks-reentrant-stamped/README.md) |

**Phạm vi bắt buộc**
- carrier thread, mount/unmount
- pinning (synchronized, native)
- ThreadLocal với virtual thread
- khi virtual thread không giúp gì (CPU-bound, DB pool giới hạn)
- structured concurrency (preview)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- 10.000 virtual thread gọi DB có pool 20 thì sao?
- Pinning phát hiện bằng cách nào?

**Ý tưởng lab / demo**
- So sánh throughput HTTP server giả lập IO-bound: platform pool 200 vs virtual threads; quan sát pinning bằng -Djdk.tracePinnedThreads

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

Trong mô hình Java truyền thống (*Thread-per-request*), mỗi HTTP request chiếm `1` OS Platform Thread. Một platform thread tốn `~1 MB` bộ nhớ stack ngoài heap và vài microsecond OS context switch; vì thế trên thực tế một server chỉ giữ pool tối đa `~200` threads (như Tomcat mặc định). Khi lượng kết nối đồng thời tăng lên `2,000` (mỗi kết nối chỉ tốn 1 ms CPU rồi ngồi đợi mạng/DB 40 ms), **`1,800` request phải đứng xếp hàng chờ** dù CPU đang rảnh 95%!

**Virtual Threads (JDK 21 — JEP 444)** cho phép bạn mở hàng chục nghìn, thậm chí hàng trăm nghìn tác vụ I/O đồng thời bằng code **đồng bộ dễ đọc (`thread-per-task`)**, đưa thời gian chạy `2,000` request x `40 ms` từ **`432 ms`** (`Platform Pool 200`) xuống chỉ còn **`59 ms`** trong lab (**nhanh hơn ~7.3x**)!

Nhưng hiểu nhầm Virtual Thread thành "viên đạn bạc vạn năng" dẫn đến 3 tai nạn production mới trên JDK 21:
1. **Dùng Virtual Thread gọi DB với HikariCP pool 20 mà bỏ quên giới hạn ngoài:** Tưởng có `10,000` VT thì chạy nhanh gấp 50 lần — thực tế `9,980` VT bị nghẽn đứng chờ `20` kết nối DB, thậm chí dễ gây hết timeout hoặc OOM do bộ đệm request!
2. **Gọi HTTP/JDBC bên trong `synchronized` (trên JDK 21–23) gây *Pinning Carrier Thread*:** Chặn đứng luôn OS carrier thread (12 carrier mất sạch $\implies$ VT vô tội khác bị đứng hình **`118 ms`** trong lab!).
3. **Giữ `ThreadLocal<byte[]>` / `SimpleDateFormat` nặng trên `newVirtualThreadPerTaskExecutor()`:** Với pool `200` platform thread chỉ tạo `200` bản sao; chuyển sang `2,000` hoặc `100,000` Virtual Threads $\implies$ **nhân bản gấp `10x–500x` lần đối tượng trong Heap (`2,000` vs `200` trong lab!)** $\implies$ **`OutOfMemoryError`**!

---

## 2. Mô hình tư duy (mental model)

Đừng coi Virtual Thread là "một OS thread nhỏ hơn". Hãy hình dung quan hệ **M:N Scheduling** trong JVM:

- **Carrier Thread (OS Platform Thread thật):** Chính là một pool **`ForkJoinPool` riêng của Virtual Threads** (mặc định có `Runtime.availableProcessors()` threads, ví dụ `12` carrier trên máy 12T, **tách biệt với `commonPool`**!).
- **Virtual Thread (`java.lang.Thread`, `isVirtual() == true`):** Là một **`Continuation` nhẹ nằm trên Java Heap** (vài trăm bytes thay vì `1 MB` native stack!).
- **Mount & Unmount:** Khi Virtual Thread đến lượt chạy, JVM **mount** nó lên một Carrier Thread trống. Ngay khi VT chạm lệnh blocking trong JDK (như `socket.read()`, `Thread.sleep()`, `LockSupport.park()`, `ReentrantLock.lock()`), JVM lưu stack frame của VT ra Heap rồi **unmount** nó khỏi Carrier Thread! Carrier Thread **ngay lập tức rảnh tay nhận Virtual Thread khác chạy tiếp** — không tốn một nhịp chuyển ngữ cảnh OS nào!

```mermaid
flowchart LR
    subgraph "Hàng vạn Virtual Threads (Heap Continuations)"
        VT1["VT #1: sleep/IO -> Unmount khỏi Carrier"]
        VT2["VT #2: Đang chạy trên Carrier"]
        VT3["VT #3: ⚠️ synchronized + IO -> PINNED Carrier!"]
    end

    subgraph "JVM ForkJoinPool Carrier Threads (= số CPU cores)"
        C1["Carrier-1 (OS Thread)<br/>Tự do nhận VT khác khi VT#1 IO"]
        C2["Carrier-2 (OS Thread)<br/>Chạy tiếp VT#2"]
        C3["Carrier-3 (OS Thread)<br/>BỊ GHIM CHẾT bởi VT#3!"]
    end

    VT1 -.->|"Mount/Unmount linh hoạt"| C1
    VT2 ==>|"Running"| C2
    VT3 ==>|"Pinned: C3 không thoát được"| C3
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Khi nào Virtual Thread bị PINNING vào Carrier Thread?

Trong **JDK 21** (trước khi JEP 491 sửa `synchronized` ở JDK 24!), một Virtual Thread **KHÔNG THỂ unmount** và sẽ **ghim chặt (pin)** chính OS Carrier Thread của nó trong **2 trường hợp**:
1. **Đang thực thi bên trong khối hoặc phương thức `synchronized` (`reason:MONITOR`):** Vì trên JDK 21 monitor ownership của JVM gắn vào OS carrier thread ở mức C++/HotSpot chứ chưa gắn với `VirtualThread` continuation! (Khi gọi `Thread.sleep` hay `socket.read` trong `synchronized`, carrier OS thread buộc phải ngồi chờ theo!).
2. **Đang gọi phương thức `native` (JNI) hoặc Foreign Function trên stack.**

**Trả lời câu hỏi sâu #2 — "Pinning phát hiện bằng cách nào?"**
Có **3 cách phát hiện trực tiếp** khi phát triển và trên production JDK 21:
1. **Cờ JVM `-Djdk.tracePinnedThreads=full` hoặc `-Djdk.tracePinnedThreads=short`:** Ngay khi một VT bị block trong lúc đang pin (do `MONITOR` hay native frame), JVM in thẳng stack trace ra stdout chỉ rõ tên monitor & dòng code vi phạm (chứng minh trong lab `[4]`: `VirtualThread[#21,vt-pinned]/runnable@ForkJoinPool-1-worker-1 reason:MONITOR ... <== monitors:1`). *(Dùng `short` trong lúc dev/staging để log gọn dòng vi phạm).*
2. **Java Flight Recorder (JFR) Event `jdk.VirtualThreadPinned`:** Bật trên production với chi phí cực thấp (mặc định ghi mọi lần pinning kéo dài `>= 20 ms`), mở bằng JDK Mission Control hoặc `jfr print` để bắt chính xác method nào đang pin trong production!
3. **`jcmd <pid> Thread.dump_to_file -format=json dump.json`:** Phiên bản nâng cấp trên JDK 21 có khả năng xuất toàn bộ Virtual Threads cùng thông tin thread nào đang gắn với carrier nào (lưu ý `jstack` / `jcmd Thread.print` truyền thống **không liệt kê** hết hàng vạn VT để tránh tràn dump!).

**Cách khắc phục triệt để trên JDK 21:** Thay `synchronized` bọc quanh I/O bằng **`ReentrantLock`** (từ [CONC-07](../07-locks-reentrant-stamped/README.md)), hoặc chuyển lên **JDK 24+** (JEP 491 cho phép `synchronized` unmount bình thường!).

### 3.2 `ThreadLocal` với Virtual Threads (và `ScopedValue` preview)

Virtual Threads **VẪN hỗ trợ `ThreadLocal`** (nên framework cũ vẫn chạy được), nhưng tạo ra **2 rủi ro trí mạng**:
1. **Không bao giờ được dùng Pool cho Virtual Threads:** Dev quen `ThreadLocal` tái sử dụng `SimpleDateFormat`, `byte[64KB]` buffer, hay `EntityManager` cho mỗi worker thread. Ở pool `200` platform thread chỉ tốn `200` buffer (`~12 MB`); chuyển sang `newVirtualThreadPerTaskExecutor()`, mỗi task là **1 Virtual Thread mới tinh** (một server nhận 50,000 concurrent request tạo ngay `50,000` `ThreadLocal` object riêng $\to$ nổ RAM!). Trong lab phần `[1]`, `Platform(200)` tạo `200` ThreadLocal trong khi `VirtualThreads(2,000)` tạo đủ **`2,000`**!
2. **Cẩn thận `InheritableThreadLocal`:** Nếu tạo cây VT con, sao chép map tốn memory/CPU.

**Hướng giải quyết hiện đại:** Không dùng `ThreadLocal` để cache object đắt tiền theo thread nữa; cho truyền context bất biến (User ID, Trace ID) trên JDK 21+ sử dụng **`ScopedValue`** (Preview từ JDK 21 JEP 446 — *one-way immutable binding*, tự dọn khi thoát scope và chia sẻ $O(1)$ cho sub-tasks!).

### 3.3 Khi nào Virtual Thread KHÔNG giúp ích? & Trả lời câu hỏi sâu #1

**Trả lời câu hỏi sâu #1 — "10.000 virtual thread gọi DB có pool 20 thì sao?"**
1. **Tốc độ KHÔNG tăng thêm chút nào:** Nếu bạn có `10,000` VT gọi truy vấn PostgreSQL/Oracle qua HikariCP chỉ có `20` kết nối (mỗi SQL `20 ms`), ở mọi thời điểm chỉ có tối đa `20` query chạy thật trên DB — **`9,980` VT còn lại đều bị unmount ngồi đợi tới lượt trên queue của HikariCP!** Thời gian hoàn tất bằng đúng thời gian dùng Platform Pool 200 (chứng minh trong lab `[2]`: **`Platform(200) + DB(20) = 1,035 ms`** vs **`VirtualThreads + DB(20) = 1,049 ms`**!).
2. **Nguy cơ mới cần chú ý (Memory & DB Pool Timeout):** Trước đây Tomcat pool `200` vô tình đóng vai trò **cổng chặn tự nhiên** giới hạn chỉ tối đa `200` caller chờ trước `20` kết nối DB. Khi chuyển sang Virtual Thread, `10,000` request đồng thời **chui lọt hết** vào hàng đợi xin connection DB:
   - Nếu không đặt **`Semaphore(20)` / bulkhead** giới hạn tải vào service hoặc đặt `connectionTimeout` ngắn trên HikariCP, cả `10,000` VT cùng giữ request payload (JSON body/DTO) nằm trong Heap chờ tới lúc đồng loạt nổ `SQLTransientConnectionException: Connection is not available` hoặc **OOM Heap**!
   - *(Đừng bao giờ tạo Pool cho Virtual Threads — luôn tạo mới mỗi task qua `Executors.newVirtualThreadPerTaskExecutor()`, và giới hạn tài nguyên downstream bằng **`Semaphore`** như [DbRateLimitedVirtualThreadService.java](./lab/solutions/DbRateLimitedVirtualThreadService.java)!)*

**Virtual Thread cũng KHÔNG giúp gì cho tác vụ thuần CPU-bound:**
Vì CPU 12 cores chỉ có tối đa **12 OS threads** chạy tính toán song song tại cùng một thời điểm! Đẩy tác vụ tính toán mã hóa hay xử lý ảnh sang 10,000 Virtual Threads không đẻ thêm CPU core nào — ngược lại còn thêm nhẹ chi phí lập lịch `ForkJoinPool`! Tác vụ CPU-bound hãy giữ **`Platform Thread Pool` cỡ `N_cpu + 1`** hoặc `parallelStream()` (`commonPool`).

### 3.4 `StructuredTaskScope` (Structured Concurrency — Preview JDK 21, JEP 453)

Với `ExecutorService` cũ hay `CompletableFuture`, nếu nhánh A lỗi giữa chừng thì nhánh B vẫn chạy mồ côi (*thread leak*) và không có liên kết rõ trong stack trace.
**`StructuredTaskScope`** (preview trong JDK 21 với `--enable-preview`) ép vòng đời của mọi subtask con nằm gọn trong block `try (var scope = new StructuredTaskScope.ShutdownOnFailure())`:
- `scope.fork(() -> callServiceA())` và `scope.fork(() -> callServiceB())` sinh các Virtual Thread con.
- `scope.join().throwIfFailed()`: Nếu `callServiceA()` lỗi, **`ShutdownOnFailure` tự động `cancel/interrupt` ngay lập tức nhánh `callServiceB()` đang chạy**, không bao giờ bỏ rơi task con chạy ngầm sau khi thoát `try`!
- Biến thể `ShutdownOnSuccess<T>`: lấy kết quả đầu tiên rồi **hủy ngay tất cả các nhánh chậm còn lại** (phiên bản cấu trúc sạch hơn `CompletableFuture.anyOf`!).

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/VirtualThreadBenchmarks.java](./lab/src/main/java/com/lab/conc/VirtualThreadBenchmarks.java) và [DbRateLimitedVirtualThreadService.java](./lab/solutions/DbRateLimitedVirtualThreadService.java):

```java
// ✅ Tạo 1 Virtual Thread mới cho mỗi request bằng try-with-resources (tự đóng đợi xong hết!)
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    executor.submit(() -> service.handleRequest(id));
}

// ❌ NGUY HIỂM trên JDK 21: gọi IO blocking bên trong synchronized -> PIN Carrier Thread!
synchronized (lock) {
    jdbcTemplate.queryForList(...); // Nếu pool JDBC chờ lâu -> giam luôn OS carrier thread!
}

// ✅ ĐÚNG trên JDK 21: Dùng ReentrantLock thay synchronized quanh phần blocking IO!
reentrantLock.lock();
try {
    jdbcTemplate.queryForList(...); // Unmount khỏi carrier sạch sẽ khi chờ socket!
} finally {
    reentrantLock.unlock();
}
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Virtual Threads KHÔNG TỒN TẠI trên Java 7** (chỉ chính thức có từ **Java 21 LTS**!). Mọi `Thread` trên JBoss AS 7.1.1 đều ánh xạ **1:1 sang OS Kernel Thread** (`~1 MB` stack, số lượng tối đa giới hạn bởi `ulimit -u` và RAM native OS).
2. **Bài học ngược lại để chuẩn bị lộ trình nâng cấp từ Java 7 lên Java 21:**
   - Nhiều codebase viết từ thời Java 7 dùng dày đặc các helper `synchronized` bọc quanh gọi HTTPClient, đọc file, hay `DataSource.getConnection()`, cùng `ThreadLocal<SimpleDateFormat>` / `ThreadLocal<Connection>` gắn chặt lên thread của JBoss Servlet container!
   - Nếu sau này nâng cấp runtime container lên JDK 21 bật Virtual Threads (`spring.threads.virtual.enabled=true`) mà không rà trước 2 thứ đó, hệ thống sẽ dính **Pinning hàng loạt ở driver/code cũ (`synchronized`)** và **bùng nổ RAM bởi `ThreadLocal` cũ**! Do đó hãy ưu tiên không cache object nặng trong `ThreadLocal` ngay từ bây giờ.

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`VtLabTest`):** **2/2 tests pass** (`0.720 s`).
2. **IO-bound High Concurrency (`2,000` concurrent requests x `40 ms` sleep, không bị chặn bởi DB):**
   - `Platform Pool(200)`: **`432 ms`** (`distinctThreads=200`, `threadLocals=200`).
   - `Virtual Threads`: **`59 ms`** (**nhanh gấp ~7.3x!** — `distinctThreads=2,000`, `threadLocals=2,000` — lưu ý `ThreadLocal` bị nhân bản theo số VT!).
3. **Nút thắt DB Connection Pool (`1,000` requests x `20 ms` SQL với `DB pool = 20`):**
   - `Platform(200) + DB(20)`: **`1,035 ms`**.
   - `VirtualThreads + DB(20)`: **`1,049 ms`** (**0% tăng tốc!** Bị chặn hoàn toàn tại `Semaphore(20)`!).
4. **Workload thuần CPU (`36` tác vụ tính hash nặng):**
   - `Platform Pool(12)`: `48 ms` · `Virtual Threads`: `15 ms` *(Lưu ý kỹ thuật trung thực: lần chạy đầu `Platform Pool(12)` chịu chi phí khởi động JIT C1/C2 lần đầu (*cold warmup*) trước khi vòng sau chạy `Virtual Threads` nóng sẵn; về mặt lý thuyết kiến trúc và ở trạng thái ổn định steady-state, tác vụ CPU thuần chạy trên cùng số OS core nên Virtual Threads không nhanh hơn Platform Pool và không giải quyết bài toán CPU-bound)*.
5. **Bắt Pinning thực tế với `-Djdk.tracePinnedThreads=short` (`[4]`):**
   - In chính xác stack trace vi phạm:
     `VirtualThread[#21,vt-pinned]/runnable@ForkJoinPool-1-worker-1 reason:MONITOR ... (VirtualThreadBenchmarks.java:127) <== monitors:1`
   - Trong khi nhánh `vt-reentrant` dùng **`ReentrantLock` hoàn toàn sạch bóng pinning**.
   - Khi `12` Virtual Threads bị ghim đồng thời `120 ms` trong `synchronized`, một VT vô tội (`vt-victim`) không làm gì cũng bị **treo chờ tới `118 ms`** vì hết sạch carrier thread!

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Đặc tính | Platform Thread Pool | Virtual Threads (JDK 21) | Khi nào **KHÔNG** dùng Virtual Threads |
| :--- | :--- | :--- | :--- |
| **Chi phí tạo & chờ IO** | ~1 MB native stack/thread, tối đa vài trăm–vài ngàn | Vài trăm bytes trên Heap (`Continuation`), tạo hàng trăm ngàn dễ dàng | Khi xử lý tác vụ **CPU-bound thuần túy** (dùng `Platform Pool` cỡ `N_cpu + 1`) |
| **Cách quản lý vòng đời** | **Tái sử dụng (Pool)** qua `ThreadPoolExecutor` | **Không bao giờ Pool VT!** Tạo mới per-task qua `newVirtualThreadPerTaskExecutor()` | Khi dev định bọc VT trong `FixedThreadPool` — làm mất hết lợi ích lightweight! |
| **Tài nguyên Downstream** | Kích thước pool tự giới hạn gián tiếp độ đồng thời | Không có trần tự nhiên $\implies$ **BẮT BUỘC đặt `Semaphore` / bulkhead** khi gọi DB | Khi hệ thống thiếu `Semaphore` bảo vệ dịch vụ downstream yếu (DB nhỏ, legacy SOAP API) |
| **`ThreadLocal` & `synchronized`** | An toàn tương đối nhờ pool giới hạn thread | `ThreadLocal` nặng gây phình Heap; `synchronized` + IO (JDK 21–23) gây **pinning** | Thư viện cũ dùng nhiều `synchronized` lồng IO nặng mà chưa nâng cấp được lên JDK 24+ hoặc `ReentrantLock` |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Tạo Thread Pool cố định cho Virtual Threads (`Executors.newFixedThreadPool(10, Thread.ofVirtual().factory())`)** — *Triệu chứng:* Mất sạch khả năng mở rộng đồng thời `10,000` kết nối; tác vụ xếp hàng sau đúng 10 VT như pool cũ! *Nguyên nhân:* Hiểu nhầm VT là "thread rẻ cần quản lý pool" — thực ra phải kiểm soát độ đồng thời vào DB bằng **`Semaphore(permits)`**, không phải pool lại VT! *Cách tránh:* Luôn dùng `Executors.newVirtualThreadPerTaskExecutor()`.
2. **Quên đổi `synchronized` sang `ReentrantLock` xung quanh JDBC/HTTP call trên JDK 21 (hoặc dùng JDBC driver cũ có `synchronized` bên trong)** — *Triệu chứng:* Throughput sụp đổ thảm hại khi có nhiều yêu cầu blocking I/O đồng thời vì toàn bộ `ForkJoinPool` carrier threads bị đóng băng! *Cách tránh:* Chạy staging với **`-Djdk.tracePinnedThreads=short`** và theo dõi **JFR `jdk.VirtualThreadPinned`**, nâng cấp JDBC driver mới (PostgreSQL / MySQL / Oracle bản hỗ trợ VT) hoặc nâng cấp lên JDK 24+ (JEP 491).
3. **Cache đối tượng nặng (`SimpleDateFormat`, `ByteBuffer`, Gson/Jackson buffer) vào `ThreadLocal` trên Virtual Thread** — *Triệu chứng:* Sau khi bật Virtual Threads vài giờ, Heap tăng thẳng đứng và **OOM Heap**, hoặc GC pause liên tục! *Cách tránh:* Thay bằng singleton thread-safe (`DateTimeFormatter`), object pooling nhỏ độc lập (`ConcurrentLinkedQueue`), hoặc **`ScopedValue`** (JDK 21 preview+) thay `ThreadLocal`.

---

## 8. Liên hệ thực tế công việc

Áp dụng thực chiến khi thiết kế hoặc chuẩn bị lộ trình hiện đại hóa từ **Java 7 / JBoss AS 7.1.1** lên **Java 21 LTS**:
1. Trước khi bật `Virtual Threads`, rà soát toàn bộ dependency (`ojdbc`, `postgresql`, `httpclient`, logging appenders) và các class nội bộ dùng **`synchronized`** kết hợp thao tác mạng/DB (cần upgrade driver hoặc đổi sang `ReentrantLock` nếu ở JDK 21).
2. Nếu giữ codebase Java 7 hiện tại, tuyệt đối nắm chắc nguyên tắc: không nhồi object lớn (buffer 1MB, list kết quả lớn) vào `ThreadLocal`, và luôn xác định rõ bottleneck thật nằm ở **HikariCP / JBoss DataSource pool size** hay ở số Servlet worker threads.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Phân biệt rõ **Carrier Thread** và **Virtual Thread**; giải thích quá trình **mount / unmount (`Continuation`)** khi một VT gọi hàm blocking I/O trong JDK 21.
2. **Pinning** là gì trên JDK 21, xảy ra trong **2 tình huống nào**, và làm cách nào để phát hiện chính xác dòng code gây pinning khi chạy hoặc trên production?
3. Nếu mở **`10,000` Virtual Threads cùng lúc gọi vào DB có HikariCP pool 20 kết nối**, điều gì thực sự xảy ra về mặt tốc độ lẫn rủi ro bộ nhớ/timeout?
4. Tại sao nói **"Không bao giờ pool Virtual Threads, nhưng không được lưu `ThreadLocal` nặng trên Virtual Threads"**? Cách xử lý thay thế là gì?
5. Với tác vụ **CPU-bound thuần** (tính hash / resize ảnh trong RAM), Virtual Threads có giúp tăng tốc so với `FixedThreadPool(N_cpu)` không? Tại sao?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Bản chất M:N** | VT = `Continuation` nhẹ trên Heap (~vài trăm B); JVM mount/unmount VT trên pool **Carrier Threads** (= `cores` OS threads) |
| **Pinning (JDK 21–23)** | Xảy ra khi block trong **`synchronized` (`reason:MONITOR`)** hoặc **JNI native frame** $\to$ sửa bằng **`ReentrantLock`** (hoặc lên JDK 24 JEP 491) |
| **Cách bắt Pinning** | JVM flag **`-Djdk.tracePinnedThreads=short/full`** khi dev + JFR event **`jdk.VirtualThreadPinned`** trên prod |
| **DB Pool 20 + 10k VT** | Không nhanh hơn 1 ms nào (`1,035 vs 1,049 ms`); phải dùng **`Semaphore(permits)`** làm backpressure tránh `10k` VT tràn heap / timeout! |
| **2 Điều Cấm với VT** | ❌ Không tạo Thread Pool tái sử dụng VT; ❌ Không cache object nặng trong **`ThreadLocal`** (dùng `ScopedValue` / shared immutable) |
| **CPU-bound & Structured** | CPU-bound không lợi (dùng `N_cpu + 1`); **`StructuredTaskScope`** (preview JEP 453) tự hủy task con khi anh em lỗi |

---

## 11. Tài liệu tham khảo

- Ron Pressler & Alan Bateman, [*JEP 444: Virtual Threads (JDK 21)*](https://openjdk.org/jeps/444).
- Alan Bateman, [*JEP 453: Structured Concurrency (Preview)*](https://openjdk.org/jeps/453) & [*JEP 491: Synchronize Virtual Threads without Pinning (JDK 24)*](https://openjdk.org/jeps/491).
- Oracle JDK 21 Documentation, [*Virtual Threads User Guide & Pinning Diagnostics*](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-09 · Deadlock, Livelock, Starvation](../09-deadlock-livelock-starvation/README.md)
