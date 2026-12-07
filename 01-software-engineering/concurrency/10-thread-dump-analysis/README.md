---
id: CONC-10
title: "Đọc Thread dump"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-09]
related_lessons: [CONC-04, CONC-07, CONC-08, CONC-09]
related_existing: []
last_updated: 2026-11-28
---

# CONC-10 · Đọc Thread dump

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-09](../09-deadlock-livelock-starvation/README.md) |

**Phạm vi bắt buộc**
- jstack/jcmd Thread.print
- trạng thái thread (RUNNABLE, BLOCKED, WAITING, TIMED_WAITING)
- tìm lock owner
- nhiều dump cách nhau vài giây
- fastthread.io

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- 200 thread WAITING trên HikariPool nghĩa là gì?
- Vì sao cần lấy 3 dump cách nhau?

**Ý tưởng lab / demo**
- Kịch bản thread pool starvation, chẩn đoán chỉ bằng thread dump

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

Khi production treo 504 Gateway Timeout lúc 2 giờ sáng, restart pod chỉ giúp app sống tạm rồi lại sập mà **không bao giờ tìm được nguyên nhân gốc** nếu bạn không lấy **Thread Dump** trước khi restart!

**Thread Dump** là bản chụp X-quang toàn bộ mọi thread đang sống trong JVM tại thời điểm lấy mẫu. Đọc sai Thread Dump rất dễ dẫn tới kết luận nhầm hoàn toàn:
1. **Nhìn nhầm "nạn nhân" thành "hung thủ":** Thấy 200 thread đều đang `WAITING` ở dòng `HikariPool.getConnection()` bèn vội tăng `hikari.maximumPoolSize` lên 200 — làm sập luôn cả DB PostgreSQL phía sau thay vì tìm xem **20 thread đang GIỮ connection làm gì** (`SocketInputStream.read` hay quên `.close()`)!
2. **Chỉ lấy đúng 1 file dump duy nhất rồi phán bừa:** Không phân biệt được một thread `RUNNABLE` đang đi bình thường hay bị vòng lặp vô tận đốt CPU 100%, hay một `BLOCKED` chỉ vừa mới va chạm thoáng `2 ms`!
3. **Bỏ qua địa chỉ `<0x00000007137ed7b8>`:** Nhìn thấy 50 thread `BLOCKED` nhưng không biết tìm ngược dòng `- locked <0x...>` để lôi cổ đúng `1` thread thủ phạm đang ôm khóa đi ngủ hoặc gọi mạng chậm!

---

## 2. Mô hình tư duy (mental model)

Hãy xem quy trình đọc Thread Dump như **khám nghiệm hiện trường 4 bước** trên **3 bức ảnh chụp cách nhau 3–5 giây**:

1. **Lọc bảng trạng thái (`RUNNABLE`, `BLOCKED`, `WAITING`, `TIMED_WAITING`):** Xem đám đông đang đứng tập trung ở đâu.
2. **Nếu thấy cụm `BLOCKED`:** Chép địa chỉ hex `- waiting to lock <0x...>` $\to$ bấm `Ctrl+F` tìm chuỗi **`- locked <0x...>`** trên toàn file để tóm đúng **1 Lock Owner**!
3. **Nếu thấy cụm `WAITING (parking)` trên Pool (HikariCP / JBoss JCA / Apache Commons Pool):** Đó là **tầng nạn nhân**, tuyệt đối không chỉ dừng ở đó — phải lục ngay tìm **nhóm nhỏ thread `RUNNABLE` tại `SocketInputStream` / `JDBC` hoặc kiểm tra leak connection**!
4. **Đối chiếu 3 snapshot ($t_0, t_0+5s, t_0+10s$):** Thread nào đứng im bất động trên **cùng dòng code + cùng `nid`/`tid`** qua cả 3 tấm ảnh chính là điểm nghẽn thật sự!

```mermaid
flowchart TD
    S["Lấy 3 Thread Dumps cách nhau 3-5s<br/>(jcmd <pid> Thread.print)"] --> G{"Nhóm thread kẹt nhiều nhất ở đâu?"}
    G -->|"BLOCKED (on object monitor)"| BLK["Lấy địa chỉ waiting to lock <0x...><br/>-> Tìm dòng '- locked <0x...>' để bắt Lock Owner"]
    G -->|"WAITING (parking) trên Hikari/Pool"| WAIT["NẠN NHÂN Pool Exhaustion!<br/>-> Tìm các thread đang giữ DB connection<br/>(Socket read / slow SQL / connection leak)"]
    G -->|"RUNNABLE cố định qua 3 dump"| CPU["So khớp nid (hex) với top -H -p <pid><br/>-> Hot CPU Loop / Regex ReDoS / GC Thrash"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Cách lấy Thread Dump: `jcmd Thread.print` vs `jstack` vs `kill -3`

| Công cụ / Lệnh | Cách dùng | Khi nào ưu tiên dùng | Lưu ý quan trọng |
| :--- | :--- | :--- | :--- |
| **`jcmd <pid> Thread.print`** | `jcmd <pid> Thread.print > td1.txt` (thêm `-l` nếu cần `ConcurrentLocks`) | **Khuyên dùng hàng đầu trên JDK 8–21** | Nhẹ, chuẩn hóa bởi JDK mới; trên JDK 21 nếu cần xuất cả Virtual Threads hãy dùng `jcmd <pid> Thread.dump_to_file -format=json out.json` |
| **`jstack`** | `jstack -l <pid> > td1.txt` | Rất phổ biến trên JDK 7–8 (flag `-l` in thông tin AQS `OwnableSynchronizers`) | Trên JDK 7/8 nếu JVM treo nặng không phản hồi attach, mới dùng cờ ép `-F` (tuy nhiên `-F` gây STW rất lâu!) |
| **`kill -3 <pid>` (Linux)** | `kill -3 <pid>` | Khi container dùng JRE tối giản (không có `jcmd`/`jstack`!) | Không làm chết JVM (`SIGQUIT`); output ghi thẳng ra **`stdout` / `catalina.out` / `server.log`** của JBoss/Tomcat! |

### 3.2 Giải phẫu 1 khối Thread & 4 trạng thái cốt lõi

Xem một đoạn output thật chụp từ lab bài này bằng `jcmd <pid> Thread.print`:
```text
"payment-blocked-1" #36 [25616] daemon prio=5 os_prio=0 cpu=0.00ms elapsed=0.35s tid=0x00000147c16a7f60 nid=25616 waiting for monitor entry
   java.lang.Thread.State: BLOCKED (on object monitor)
        at com.lab.conc.StarvationIncidentSimulator...
        - waiting to lock <0x00000007137ed7b8> (a java.lang.Object)
```
Cách đọc từng thành phần:
- **`"payment-blocked-1"`:** Tên thread (đây là lý do bài [CONC-04](../04-thread-pool-internals/README.md) bắt buộc dùng `NamedThreadFactory`!).
- **`nid=...` (Native Thread ID):** Mã định danh OS thread! Trên Linux, quy đổi PID thread tốn 100% CPU từ lệnh `top -H -p <pid>` (hệ thập phân) sang **hex (`printf "%x\n" <lwp_id>`)** rồi tìm `nid=0x...` trong thread dump để bắt chính xác dòng code đang đốt CPU! *(Trên JDK 21 Windows/Linux bản mới `jcmd` in kèm trực tiếp `cpu=...ms` và `[nid]` dễ đọc!)*
- **`java.lang.Thread.State` quan trọng:**
  1. **`RUNNABLE`:** Thread đang chạy trên CPU **HOẶC** đang chờ OS CPU scheduler cấp lượt, **HOẶC ĐANG BLOCK Ở NETWORK/FILE I/O Ở TẦNG OS (`SocketInputStream.socketRead0`)!** *(Rất nhiều kỹ sư mới nhầm: thấy `RUNNABLE` tưởng ăn CPU, kỳ thực đọc socket từ DB chưa trả về vẫn mang trạng thái `RUNNABLE`! Cần check thêm `cpu=...ms` hoặc so `top -H`.)*
  2. **`BLOCKED (on object monitor)`:** Đang xếp hàng bên ngoài cửa `synchronized`. Luôn đi kèm dòng **`- waiting to lock <0x...>`**. Tìm dòng **`- locked <0x...>`** (trong thread trạng thái `TIMED_WAITING` hay `RUNNABLE` khác) để tóm cổ Lock Owner!
  3. **`WAITING (on object monitor / parking)`:** Đang chủ động đi ngủ không giới hạn thời gian (`Object.wait()`, `LockSupport.park()`, `Semaphore.acquire()`, `BlockingQueue.take()`, `CompletableFuture.get()`).
  4. **`TIMED_WAITING`:** Đang ngủ có hẹn giờ (`Thread.sleep`, `Object.wait(timeout)`, `LockSupport.parkNanos`, `poll(timeout)`).

### 3.3 Trả lời câu hỏi sâu #1: `200 thread WAITING trên HikariPool` nghĩa là gì?

Khi bạn thấy `200` HTTP worker (`http-nio-8080-exec-*`) đều nằm im ở trạng thái:
```text
java.lang.Thread.State: WAITING (parking) / TIMED_WAITING (parking)
  at jdk.internal.misc.Unsafe.park(Native Method)
  - parking to wait for <0x...> (a java.util.concurrent.Semaphore$FairSync / ConcurrentBag)
  at com.zaxxer.hikari.pool.HikariPool.getConnection(...)
```
Điều đó **KHÔNG CÓ NGHĨA HikariCP bị bug hay chậm!** Nó mang ý nghĩa chính xác sau (*tương tự kịch bản lab `12` `http-nio` threads đợi `SimulatedHikariPool`*):
- Toàn bộ kết nối trong DB pool (ví dụ 20/20 connection) đều đã bị chiếm sạch và chưa được trả về. `200` thread HTTP kia chỉ là **NẠN NHÂN** xếp hàng xin connection (hoặc đang chờ tới mốc `connectionTimeout = 30s`).
- **3 nguyên nhân gốc cần truy ngay lập tức:**
  1. **Slow SQL / Missing Index / DB Lock (`FOR UPDATE`):** Tìm ngay các thread ít ỏi còn lại đang ở trạng thái **`RUNNABLE` tại `SocketInputStream.socketRead0` / JDBC `PgStream` / Oracle `T4CConnection`**. Chúng đang giữ connection đợi DB trả kết quả quá lâu!
  2. **Connection Leak (Mượn connection quên trả):** Code mở `Connection conn = dataSource.getConnection()` thủ công ngoài Spring/JTA transaction mà **quên `conn.close()` trong `finally`** (bật `hikari.leakDetectionThreshold = 5000` để JVM tự in stack trace thủ phạm mượn quên trả!).
  3. **Call HTTP/Redis bên trong `@Transactional`:** Mở transaction giữ nguyên `Connection` DB trong suốt 5 giây gọi API bên ngoài!

### 3.4 Trả lời câu hỏi sâu #2: Vì sao cần lấy 3 dump cách nhau vài giây?

Một tấm ảnh chụp đơn lẻ **không có chiều thời gian** — bạn sẽ mắc sai lầm thảm khốc nếu kết luận chỉ từ 1 dump:
1. **Phân biệt Nghẽn thật (*Stuck*) với Vận hành bình thường thoáng qua (*Transient*):** Ở một server khỏe 5,000 RPS, chụp 1 bức ảnh ngẫu nhiên lúc nào cũng bắt gặp vài thread đang `BLOCKED` 1 millisecond trên log appender hay đang `RUNNABLE` tại `socketRead0` 3 ms! Nếu qua cả **3 dump cách nhau 3–5 giây**, một thread vẫn nằm im ở **cùng địa chỉ stack & cùng frame** (`payment-blocked-1..4` và `http-nio-8080-exec-1..12` trong lab `[Dump #1..#3]`), bạn mới có bằng chứng thép nó thật sự bị kẹt!
2. **Phân biệt `RUNNABLE` kẹt vòng lặp CPU (Infinite Loop / Livelock) vs `RUNNABLE` đang tiến triển bình thường:** So `cpu=150ms -> cpu=5120ms -> cpu=10080ms` và vị trí dòng code (`Pattern$Branch.match` ở cùng stack sâu qua cả 3 dump = **Regex ReDoS / Infinite Loop**!).
3. **Phát hiện Slow Lock Owner hoặc Alternating Deadlock:** Biết chính xác lock owner ở Dump 1 còn sống sang Dump 2 hay đã đổi sang thread khác (*Lock Contention* nối đuôi vs *Deadlock* bất động).

### 3.5 Phân tích nhanh với `fastthread.io` (hoặc IBM Thread Analyzer / VisualVM)

Khi production có file thread dump dài `5,000–30,000` dòng (vài trăm thread Tomcat + Kafka + Netty), đọc tay bằng Notepad dễ sót:
- Upload 3 file dump lên **`fastthread.io`** (hoặc dùng tool offline như **IBM TMDA / JVisualVM / IntelliJ Stack Trace Analyzer** nếu chính sách bảo mật công ty cấm đẩy dump lên web công cộng!):
  - Công cụ tự vẽ **Biểu đồ phân bố trạng thái** (`RUNNABLE` vs `WAITING` vs `BLOCKED`).
  - Tự nhóm **Flame Graph / Identical Stack Trace** (nhìn thấy ngay *"200 threads identical stack trace at `HikariPool.getConnection`"*).
  - Tự vẽ **Blocking Graph (Transitive Lock Dependency Graph)** chỉ thẳng nút thắt cổ chai (`1 thread blocking 150 threads`).
  - Tự kiểm tra phần **`Found Java-level deadlock`** cuối dump.

---

## 4. Code minh họa

Xem công cụ phân tích 3 snapshot `jcmd` tự động tại [lab/src/main/java/com/lab/conc/ThreadDumpAnalyzer.java](./lab/src/main/java/com/lab/conc/ThreadDumpAnalyzer.java) và [ThreadDumpTriageChecklist.java](./lab/solutions/ThreadDumpTriageChecklist.java):

```text
// 1. Dấu hiệu Lock Contention trong jcmd Thread.print thật chụp từ lab:
"order-lock-owner" ... java.lang.Thread.State: TIMED_WAITING (sleeping)
    at java.lang.Thread.sleep(...)
    - locked <0x00000007137ed7b8> (a java.lang.Object)     <-- KẺ GIỮ KHÓA!

"payment-blocked-1" ... java.lang.Thread.State: BLOCKED (on object monitor)
    - waiting to lock <0x00000007137ed7b8> (a java.lang.Object) <-- NẠN NHÂN!
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Cách lấy 3 dump trên server Linux JBoss AS 7.1.1:**
   - Lệnh `jcmd` **bắt đầu có từ JDK 7u40 trở đi**, nhưng nhiều server Java 7 production cài JRE hoặc JDK 7 cũ hơn không có `jcmd` $\to$ dùng **`jstack -l <pid>`** hoặc gửi tín hiệu OS **`for i in 1 2 3; do kill -3 <pid>; sleep 5; done`** rồi trích xuất từ **`standalone/log/server.log`** (hoặc `nohup.out`)! *(Hoặc dùng JBoss CLI `/core-service=platform-mbean/type=threading:dump-all-threads`!).*
2. **Nhận diện "JBoss Pool Exhaustion" (tương đương HikariPool trên Java 7):** Trong stack dump JBoss AS 7.1.1 (IronJacamar JCA), hàng trăm thread `ajp-executor-threads-*` / `http-executor-*` sẽ nằm `WAITING (parking)` tại:
   `org.jboss.jca.core.connectionmanager.pool.semaphore.Semaphore.tryAcquire(...)` (xem mẫu phân tích trong [ThreadDumpTriageChecklist.java](./lab/solutions/ThreadDumpTriageChecklist.java))! Phác đồ chẩn đoán giống hệt HikariCP: tìm các thread ít ỏi còn lại đang `RUNNABLE` ở JDBC `socketRead0` hoặc bật `cached-connection-manager debug="true"` trong `standalone.xml` để bắt connection leak!
3. **Bảo mật dữ liệu trước khi dùng `fastthread.io`:** Không upload thẳng thread dump thật của ngân hàng/doanh nghiệp có chứa tên class nội bộ lên cloud nếu chưa kiểm tra chính sách bảo mật — có thể dùng script phân tích offline (như **IBM Thread and Monitor Dump Analyzer - JCA** chạy JAR tại máy hoặc parser regex riêng!).

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả chạy `jcmd <childPid> Thread.print` **3 lần liên tiếp** cách nhau `400 ms`:
1. **Unit Tests (`ThreadDumpLabTest`):** **2/2 tests pass** (`0.123 s`).
2. **Thống kê qua 3 Dump thật từ `jcmd Thread.print`:**
   - `[Dump #1 @ t+0ms]`: `states={RUNNABLE=9, BLOCKED=4, WAITING=13, TIMED_WAITING=5} | blocked=4 | hikariWaiters=14`
   - `[Dump #2 @ t+400ms]`: `states={RUNNABLE=9, BLOCKED=4, WAITING=13, TIMED_WAITING=5} | blocked=4 | hikariWaiters=14`
   - `[Dump #3 @ t+800ms]`: `states={RUNNABLE=9, BLOCKED=4, WAITING=13, TIMED_WAITING=5} | blocked=4 | hikariWaiters=14`
   *(Ghi chú: 2 `db-leak-worker` + 12 `http-nio` threads đều đi qua hàm `SimulatedHikariPool.getConnectionAndQuery` trong frame nên bộ đếm frame khớp `14`, trong đó đúng `12` `http-nio` kẹt ở `WAITING (parking)` trên `Semaphore$FairSync` và `2` `db-leak-worker` ngủ ở `TIMED_WAITING`!)*
3. **Truy vết Lock Owner tự động từ địa chỉ hex `jcmd`:**
   - `payment-blocked-1..4 [BLOCKED] waiting to lock <0x00000007137ed7b8> -> held by 'order-lock-owner'` (`order-lock-owner` đang nằm `TIMED_WAITING (sleeping)` trong `StarvationIncidentSimulator`).
4. **Cross-3-Dump Correlation:** Phát hiện chính xác **`18` threads đứng im bất động trên cùng top frame qua cả 3 tấm ảnh** (`12` `http-nio-8080-exec-*` + `4` `payment-blocked-*` + `order-lock-owner` + `regex-cpu-spinner`).
5. **Standalone Triage (`ThreadDumpTriageChecklist.java`):** `Triage state summary: {WAITING=1, RUNNABLE=1, BLOCKED=1} | Blocked culprit: 'http-executor-19' waits on <0x00000006c020b110> owned by 'batch-job-1'`.

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Công cụ chẩn đoán | Ưu điểm | Hạn chế / Overhead | Khi nào KHÔNG đủ |
| :--- | :--- | :--- | :--- |
| **3x `jcmd Thread.print` (`jstack`)** | Có sẵn mọi nơi trong JDK, ảnh hưởng gần như 0 tới app, bắt chết deadlock / blocking / pool exhaustion trong 10 giây | Chỉ là **3 tấm ảnh tĩnh**; không đo chính xác hàm Java nào ăn % CPU tổng thể; **không liệt kê hết hàng vạn Virtual Threads** trên JDK 21 | Cần profile CPU hotspot chi tiết từng millisecond $\to$ dùng **Java Flight Recorder (`jfr`) / Async-Profiler**; cần xem toàn bộ 50k VT $\to$ dùng **`jcmd Thread.dump_to_file -format=json`** |
| **Java Flight Recorder (JFR)** | Ghi liên tục allocation, CPU samples, monitor blocks, pinning, JDBC events với overhead <1–2% | File lớn hơn vài MB, cần phân tích qua JMC / `jfr` CLI | Khi máy chủ chết đột ngột chỉ còn đúng 5 giây thao tác CLI nhanh tại hiện trường (`jcmd Thread.print` nhanh nhất!) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Thấy `java.lang.Thread.State: RUNNABLE` tại `SocketInputStream.socketRead0` và nghĩ server đang ăn 100% CPU** — *Triệu chứng:* Báo sai team hạ tầng thiếu CPU trong khi thực chất CPU server chỉ `2%`, nguyên nhân thật là **DB hoặc API đối tác không trả response** (thread Java đang bị treo trên OS `recv()` syscall)! *Cách tránh:* Luôn nhìn dòng frame ngay dưới `RUNNABLE`: nếu là `socketRead0` / `epolls` $\to$ đó là I/O wait; kết hợp xem trường `cpu=...ms` hoặc `top -H -p <pid>` qua 3 dump!
2. **Thấy `200 thread WAITING trên HikariPool` bèn tăng `maximumPoolSize` từ 20 lên 200** — *Triệu chứng:* App hết waiting trên HikariCP nhưng đẩy dồn 200 concurrent queries vào DB khiến CPU Database vọt lên 100%, lock contention trong PostgreSQL/Oracle đánh sập luôn toàn cụm các microservice khác! *Cách tránh:* `200` `WAITING` chỉ là triệu chứng; hãy đi tìm thread đang giữ DB connection (slow query / connection leak / HTTP call bên trong `@Transactional`).
3. **Restart service ngay lập tức trước khi chạy `jcmd Thread.print` (hoặc lấy thiếu heap/thread dump)** — *Triệu chứng:* Phục hồi dịch vụ sau 2 phút nhưng xóa sạch toàn bộ dấu vết hiện trường; lỗi lặp lại tuần sau mà không ai sửa nổi! *Cách tránh:* Chuẩn hóa kịch bản **Runbook 30 giây trước khi restart**: lấy **3x thread dump** (cách nhau 5s) + lưu metrics/GC log $\to$ sau đó mới `systemctl restart` / `kubectl delete pod`.

---

## 8. Liên hệ thực tế công việc

Áp dụng ngay vào vận hành thực chiến hệ thống **Java 7 / JBoss AS 7.1.1**:
1. Kiểm tra trước trên server staging/prod xem `jstack` / `jcmd` có sẵn trong `$JAVA_HOME/bin` chưa, và log output của **`kill -3 <pid>`** có đổ ra đúng file `server.log` không — **đừng đợi tới lúc sự cố thật mới thử tìm lệnh lấy dump!**
2. Áp dụng bảng **3x Dump Check** cho mọi cảnh báo treo thread trên JBoss: đối chiếu `http-executor-*` / `ajp-executor-*` ở trạng thái `WAITING` trên `org.jboss.jca...Semaphore` hoặc `BLOCKED` trên monitor `<0x...>`, trace `nid` sang `top -H` nếu CPU vọt cao!

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Phân biệt ý nghĩa và cách đọc 4 trạng thái thread chính trong thread dump: **`RUNNABLE`** (phân biệt CPU hotspot vs `socketRead0`), **`BLOCKED`**, **`WAITING`**, và **`TIMED_WAITING`**.
2. Khi thấy `10` thread ở trạng thái **`BLOCKED (on object monitor)`**, từng bước bạn tìm ra đúng thread **Lock Owner** như thế nào?
3. Giải thích chính xác **`200 thread WAITING trên HikariPool` nghĩa là gì**, và 3 nguyên nhân gốc hay gặp nhất đứng đằng sau nó.
4. Tại sao quy trình chuẩn luôn yêu cầu **lấy 3 thread dump cách nhau 3–5 giây** thay vì chỉ lấy đúng 1 dump?
5. Làm sao ánh xạ một thread Java đang ngốn 100% CPU trên Linux từ công cụ `top -H -p <pid>` sang đúng stack trace bên trong output của `jstack`?

---

## 10. Cheatsheet 1 trang

| Tình huống thấy trên Thread Dump | Bản chất thật sự | Hành động kế tiếp |
| :--- | :--- | :--- |
| **`jcmd <pid> Thread.print`** | Công cụ chụp dump chuẩn JDK 8–21 (fallback `jstack -l` / `kill -3 <pid>` $\to$ `server.log` trên JBoss J7) | Chụp **3 lần cách nhau 3–5s** **TRƯỚC KHI** restart pod/JBoss! |
| **Nhiều `BLOCKED` `- waiting to lock <0xABC>`** | Tranh chấp khóa `synchronized` hoặc Deadlock | Ctrl+F **`- locked <0xABC>`** tìm đúng 1 thread Owner; check cuối file xem mục `Found Java-level deadlock` |
| **200 `WAITING` tại `HikariPool.getConnection` / `JBoss Semaphore`** | Cạn kết nối DB (**Nạn nhân**, không phải lỗi Hikari!) | Đừng tăng pool mù quáng! Tìm thread đang giữ connection (`socketRead0` / slow SQL / connection leak / HTTP trong `@Transactional`) |
| **`RUNNABLE` giống hệt nhau qua 3 dump** | Hoặc **Hot CPU Loop / Regex ReDoS** hoặc **treo I/O mạng (`socketRead0`)** | Nếu `socketRead0` = đối tác/DB treo I/O; nếu tính toán Java thuần = đổi LWP từ `top -H` sang hex `nid=0x...` để tìm |
| **Virtual Threads (JDK 21)** | `jstack` / `Thread.print` thông thường ẩn bớt VT | Dùng **`jcmd <pid> Thread.dump_to_file -format=json`** |

---

## 11. Tài liệu tham khảo

- Oracle JDK 21 Troubleshooting Guide, [*The `jcmd` Utility & Thread Dumps Analysis*](https://docs.oracle.com/en/java/javase/21/troubleshoot/diagnostic-tools.html).
- fastThread.io, [*Universal Java Thread Dump Analyzer & Patterns*](https://fastthread.io/).
- Brett Wooldridge (HikariCP), [*Troubleshooting Pool Exhaustion & Leak Detection*](https://github.com/brettwooldridge/HikariCP).
- Red Hat JBoss EAP / AS 7 Documentation, [*Collecting Thread Dumps (`kill -3`, `jstack`) and Diagnosing JCA Pool Exhaustion*](https://access.redhat.com/solutions/18178).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Hoàn tất chủ đề [Concurrency](../README.md) · Chủ đề tiếp theo: [Database Internals (PostgreSQL)](../../database/README.md)
