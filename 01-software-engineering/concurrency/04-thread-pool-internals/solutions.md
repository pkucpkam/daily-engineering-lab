# CONC-04 · Đáp án — Thread Pool Internals

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Nguyên nhân:** `new LinkedBlockingQueue<>()` mặc định có dung lượng **`Integer.MAX_VALUE`** (~2.14 tỷ). Sau khi đủ `10` core threads, mọi task mới từ thứ 11 trở đi được đưa vào `workQueue.offer()` — và lệnh này **luôn luôn trả về `true`**. Vì `ThreadPoolExecutor` **chỉ tạo thêm non-core thread (từ 11 tới 100) khi `workQueue.offer()` trả về `false` (queue đầy)**, nhánh mở rộng lên `100` thread **không bao giờ được chạy**!
- **2 cách sửa chuẩn:**
  1. Truyền dung lượng giới hạn cho hàng đợi: `new ArrayBlockingQueue<>(200)` hoặc `new LinkedBlockingQueue<>(200)`. Khi 200 chỗ chờ kín, task thứ 211 trở đi sẽ mở dần thread từ `11` lên `100`.
  2. Hoặc dùng `new SynchronousQueue<>()` (capacity = 0) nếu muốn burst lên thẳng tới `100` thread ngay lập tức khi có đồng thời > 10 task, chấp nhận reject nếu vượt `100`.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án (đã kiểm chứng trực tiếp ở phần `[2]` trong lab):**
- **Task #1 & #2:** `poolSize < corePoolSize (2)` $\implies$ tạo ngay 2 core worker threads chạy #1 và #2 (`pool=2, queue=0`).
- **Task #3 $\to$ #6:** `poolSize == 2` $\implies$ `ArrayBlockingQueue(4)` còn chỗ $\implies$ cả 4 task xếp hàng đợi (`pool=2, queue=1..4`). **Chưa tạo thread thứ 3!**
- **Task #7 $\to$ #9:** Lúc này queue đã **đầy (`4/4`)**, `offer()` trả về `false`! Vì `poolSize < maxPoolSize (5)` $\implies$ tạo thêm **3 non-core threads** chạy ngay task #7, #8, #9 (`pool=3..5, queue=4`).
- **Task #10:** Queue đầy (`4/4`) **VÀ** `poolSize == maxPoolSize (5)` $\implies$ kích hoạt **`RejectedExecutionHandler`** (mặc định `AbortPolicy` ném `RejectedExecutionException`).
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
Khi bên thứ 3 chậm từ `50 ms` lên `15 giây`:
- **`Executors.newFixedThreadPool(n)`:** Dùng `LinkedBlockingQueue` **vô hạn (`Integer.MAX_VALUE`)**. Tốc độ đẩy vào lớn hơn tốc độ xử lý ra $\to$ hàng triệu `Runnable` (cùng context/payload request đi kèm) ứ đọng trong queue $\to$ **`OutOfMemoryError: Java heap space`** hoặc **GC pause 100%**.
- **`Executors.newCachedThreadPool()`:** Dùng `SynchronousQueue` + `maximumPoolSize = Integer.MAX_VALUE`. Gặp burst 5,000 request cùng lúc đang chờ 15s $\to$ đẻ ngay **5,000 OS platform threads** (~1 MB stack/thread $\approx$ 5 GB native memory + quá tải OS scheduler) $\to$ **`OutOfMemoryError: unable to create native thread`**.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
Khi gọi `executor.submit(Callable)`, `ThreadPoolExecutor` bọc `Callable` thành một **`FutureTask`** rồi gọi `execute(futureTask)`:
1. Nếu bị **`AbortPolicy`**, `execute()` ném `RejectedExecutionException` ngay trước khi trả về `Future` nên caller biết lỗi ngay.
2. Nếu bị **`DiscardPolicy`** (bỏ task mới) hoặc **`DiscardOldestPolicy`** (lôi `FutureTask` cũ nhất từ đầu queue vứt đi rồi không làm gì cả), **`futureTask.run()` và `futureTask.cancel()` KHÔNG BAO GIỜ ĐƯỢC GỌI!**
3. Thread đang gọi **`future.get()`** kiểm tra trạng thái `FutureTask` vẫn là `NEW`, liền gọi `LockSupport.park(this)` đi ngủ chờ tín hiệu đánh thức khi task xong — **tín hiệu đó mãi mãi không bao giờ tới!** (Đã tái hiện timeout sau `80 ms` trong `ThreadPoolBehaviorVisualizer`).
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Công thức $N_{\text{cpu}} \times (1 + W/C) = 168$ giả định **downstream (Database) có năng lực mở rộng song song cho tất cả 168 luồng**. Thực tế **HikariCP chỉ cấp tối đa `15` kết nối!**
2. Với 168 thread, tại mọi thời điểm nhiều nhất cũng chỉ có **đúng `15` thread chạy SQL thật sự trên DB**; **`153` thread còn lại ngồi ngủ vô nghĩa chờ `HikariPool.getConnection()`**, tốn ~`153 MB` RAM native stack, gây lock contention trên queue của HikariCP và context-switch thừa.
3. Trong lab phần `[5]`, với `DB pool = 10`, tốc độ xử lý ở `10 threads` (`124 ms`), `30 threads` (`123 ms`) và `60 threads` (`125 ms`) **giống hệt nhau**. Với HikariCP `15`, đặt `reportExecutor` khoảng **`15`–`24` threads** (`1x`–`1.5x` DB pool) kết hợp bounded queue là tối ưu nhất.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Phần `[1]` (`core=10, max=100, LinkedBlockingQueue`, 35 task): `largestPoolSize = 10` bất biến suốt 35 task; `queueSize` tăng dần từ `1` (`task #11`) đến `25` (`task #35`).
- Phần `[2]` (`core=2, max=5, ArrayBlockingQueue(4)`, 12 task):
  - `#01..#02`: `pool=1..2, queue=0`
  - `#03..#06`: `pool=2, queue=1..4`
  - `#07..#09`: `pool=3..5, queue=4`
  - `#10..#12`: `REJECTED` (3 task).
- Nếu đổi sang `new LinkedBlockingQueue<>(5)`: ở burst `35` task, từ task `#11..#15` queue lấp đầy `5/5`, tới task `#16` trở đi `poolSize` lập tức nhảy từ `11` lên `35` (`rejected = 0`).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Vì khi `pool(core=1, max=1, queue=1)` đã bận 1 task đang chạy và 1 task đang nằm trong queue, task thứ 3 rơi vào **`CallerRunsPolicy.rejectedExecution(r, executor)`**, bên trong hàm này gọi thẳng **`r.run()`** ngay trên **thread đang gọi `executor.submit(...)`** — ở đây chính là thread `main` của `ThreadPoolLabRunner`!
2. - **CPU-bound:** Tốc độ tối ưu nhất khi số thread xấp xỉ **`N_cpu`** (`12 threads -> 22 ms`), tăng lên `96 threads` chậm đi còn `27 ms` do context-switch. *(Quy tắc: $N_{\text{cpu}} + 1$).*
   - **DB/IO-bound (`DB pool = 10`):** Tăng trên `10 threads` (`124 ms -> 125 ms`) không tăng thông lượng dù 1 ms vì tất cả bị chặn ở kết nối DB! *(Quy tắc: giới hạn kích thước IO pool bám sát ngưỡng bottleneck downstream như HikariCP pool size).*
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mã nguồn hoàn chỉnh tại [lab/solutions/BoundedGracefulShutdownExecutor.java](./lab/solutions/BoundedGracefulShutdownExecutor.java).
Điểm chốt:
- `NamedThreadFactory` đặt `t.setDaemon(false)` và prefix rõ ràng.
- Bọc `CallerRunsPolicy` tăng `LongAdder backpressureEvents` trước khi ủy quyền cho caller chạy (bảo toàn backpressure + có số liệu observability).
- Kết quả chạy thực tế: `Completed tasks=14 | largestPoolSize=4 | backpressureHits=2 | ranOnMainThread=2`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**Sự cố 1 (Tomcat chết cứng dù CPU 8% do `CallerRunsPolicy`):**
- **Chuỗi domino:**
  1. Elasticsearch chậm `3s` $\implies$ `8` worker của `auditExecutor` bị block toàn bộ ở lệnh HTTP I/O, queue `20` chỗ lấp đầy trong nháy mắt.
  2. Mỗi request `/checkout` hay bất kỳ API nào kích hoạt audit tiếp theo đều bị `CallerRunsPolicy` **trừng phạt bằng cách bắt chính `http-nio-8080-exec-*` thread của Tomcat tự chạy `RestTemplate.postForEntity` mất `3s`**!
  3. Toàn bộ HTTP thread của Tomcat bị hút hết vào chờ I/O Elasticsearch (vì thread đang ngủ chờ socket I/O nên **CPU chỉ ăn 8%!**), khiến mọi API khác kể cả `/actuator/health` hết thread phục vụ và sập toàn bộ service!
- **Cách khắc phục:**
  1. Với tác vụ phụ không làm mất tính đúng giao dịch (audit log / metrics): đổi từ `CallerRunsPolicy` sang **`AbortPolicy`** (hoặc **`DiscardOldestPolicy`** nếu dùng `execute` không chờ `Future`, kết hợp đếm counter cảnh báo mất log) để **cắt nhanh bảo vệ HTTP thread pool**.
  2. Tốt hơn về kiến trúc: không gọi HTTP đồng bộ tới Elasticsearch từ request path — ghi ra local ring buffer / async log appender / Kafka với timeout rất ngắn và circuit breaker.

**Sự cố 2 (`Executors.newCachedThreadPool()` trong `doGet()` rò rỉ native thread):**
- **Tại sao biến cục bộ `pool` ra khỏi scope vẫn không được GC dọn?**
  - Trong JVM, **mọi Java `Thread` đang còn chạy (`ALIVE`) đều là một GC Root!**
  - Bên trong `ThreadPoolExecutor`, mỗi `Worker` thread chạy vòng lặp gọi `workQueue.poll(60, SECONDS)` (với CachedPool) hoặc `workQueue.take()` (với FixedPool). Thread giữ tham chiếu ngược lại tới `Worker` $\to$ giữ sống luôn `ThreadPoolExecutor` $\to$ **không bao giờ bị GC dù `doGet()` đã kết thúc**!
  - Nếu dùng `FixedThreadPool` trong `doGet()`, thread sống **vĩnh viễn**; còn với `newCachedThreadPool()` mà quên `shutdown()`, trong lúc tải cao hàng loạt request đồng thời tạo hàng ngàn thread sống ít nhất `60 giây` trước khi tự tắt, dễ dàng đụng trần native thread / `ulimit -u` của OS trên JBoss!
- **Cách sửa chuẩn cho Java 7 / JBoss AS 7.1.1:**
  - Tuyệt đối **không** `new ExecutorService` bên trong `doGet()`! Hãy tạo **1 pool chia sẻ duy nhất cấp ứng dụng** (qua `ServletContextListener` hoặc `@Singleton` EJB với `@PostConstruct` / `@PreDestroy` gọi `shutdownGracefully`, hoặc dùng **ManagedExecutorService / WorkManager** của JBoss AS 7) với **`ArrayBlockingQueue`** giới hạn kích thước và `NamedThreadFactory`!
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

1. Nếu `poolSize < corePoolSize` $\to$ tạo ngay Core Thread mới (kể cả khi thread khác đang rảnh).
2. Nếu `>= corePoolSize` $\to$ gọi `workQueue.offer(task)` để xếp vào hàng đợi (**chưa mở non-core thread**).
3. Chỉ khi **`workQueue.offer(task)` trả về `false` (queue đầy)** và `poolSize < maximumPoolSize` $\to$ mới tạo Non-Core Thread mới.
4. Nếu queue đầy **VÀ** `poolSize == maximumPoolSize` $\to$ kích hoạt `RejectedExecutionHandler`.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

Vì `new LinkedBlockingQueue<>()` không truyền tham số có dung lượng **`Integer.MAX_VALUE`** (~2.14 tỷ phần tử). Sau khi tạo đủ `10` core threads, mọi task mới được đưa vào `offer()` luôn trả về `true` cho đến khi hết RAM heap, nên điều kiện `queue đầy` để mở thread thứ 11 tới 100 **không bao giờ xảy ra**!
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

- `AbortPolicy`: ném `RejectedExecutionException` (mặc định).
- `CallerRunsPolicy`: ép caller thread tự chạy task (**cạm bẫy**: làm đứng hình Netty EventLoop / Tomcat HTTP thread nếu task có I/O chậm!).
- `DiscardPolicy`: im lặng vứt task mới (**cạm bẫy**: làm `submit().get()` treo vĩnh viễn không timeout).
- `DiscardOldestPolicy`: vứt task cũ nhất ở đầu queue rồi submit lại (**cạm bẫy**: cũng làm `Future` của task cũ đó treo vĩnh viễn tại `.get()`, và phá hỏng `PriorityBlockingQueue`).
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

- `newFixedThreadPool` & `newSingleThreadExecutor`: dùng **`LinkedBlockingQueue` vô tận (`Integer.MAX_VALUE`)** $\to$ khi consumer chậm hơn producer sẽ phình RAM thành `OutOfMemoryError: Java heap space`.
- `newCachedThreadPool`: đặt **`maximumPoolSize = Integer.MAX_VALUE`** với `SynchronousQueue` $\to$ gặp burst kết nối/I/O nghẽn sẽ đẻ hàng nghìn OS thread dẫn tới `OutOfMemoryError: unable to create native thread`.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Công thức $N_{\text{cpu}} \times U_{\text{cpu}} \times (1 + W/C)$ giả định **downstream xử lý vô hạn**. Với tác vụ gọi DB, nút thắt thực sự nằm ở **DB Connection Pool (HikariCP)** và lõi CPU của DB server (`~10-50 connections`). Mở app pool lớn gấp nhiều lần DB pool không tăng throughput mà chỉ khiến thread thừa ngồi chờ `getConnection()` vô ích. Thực tế nên đặt app pool gọi DB khoảng **`1x`–`1.5x` kích thước DB pool** và tách bulkhead theo từng downstream.
</details>
