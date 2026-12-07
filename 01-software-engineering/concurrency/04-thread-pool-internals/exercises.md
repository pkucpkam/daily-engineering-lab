# CONC-04 · Bài tập — Thread Pool Internals

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc thứ tự core/queue/max, `Executors` traps, 4 rejection policies & sizing | 5 | 25' |
| 🟡 L2 — Apply | Đọc state transition trong lab, thử các rejection policy & viết Bounded Graceful Pool | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Treo toàn hệ thống Tomcat vì `CallerRunsPolicy` & 2,000 thread nghẽn DataSource | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao cấu hình `core=10, max=100` với `LinkedBlockingQueue()` không bao giờ lên được thread thứ 11?
Một tech lead muốn cấu hình pool bình thường chạy `10` thread, lúc cao điểm tự mở rộng tới `100` thread rồi cho dư ra 10 phút tự thu hồi:
```java
new ThreadPoolExecutor(10, 100, 60L, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
```
Theo dõi JVisualVM ở giờ cao điểm, có tới `4,500` task bị chậm nhưng số thread trong pool vẫn đứng yên ở con số `10`. Hãy giải thích chính xác nguyên nhân và 2 cách sửa cấu hình này.

---

### E2. Truy vết `ThreadPoolExecutor(2, 5, 60s, ArrayBlockingQueue(4))`
Giả sử mỗi task ngủ 10 giây, các task được đẩy liên tục vào pool trên trong tích tắc. Cho biết điều gì xảy ra ở **từng mốc**:
- Task #1 & #2
- Task #3 đến #6
- Task #7 đến #9
- Task #10

---

### E3. Phân tích thảm họa của `Executors.newCachedThreadPool()` và `Executors.newFixedThreadPool()`
So sánh cơ chế gây sập JVM của 2 hàm factory phổ biến này khi service gọi tới một API thanh toán bên thứ 3 bỗng dưng phản hồi chậm từ `50 ms` lên `15 giây`.

---

### E4. Vì sao `DiscardPolicy` và `DiscardOldestPolicy` lại làm `executor.submit(...).get()` treo vĩnh viễn?
Giải thích cơ chế bên trong lớp `FutureTask` khi hàm `submit(Callable)` bị `DiscardPolicy` hoặc `DiscardOldestPolicy` âm thầm vứt bỏ — và vì sao lời gọi `.get()` không ném `RejectedExecutionException` cũng không bao giờ return.

---

### E5. Pool size cho tác vụ gọi DB Oracle/PostgreSQL — 200 thread hay 20 thread?
Một server 8-core đang dùng **HikariCP có `maximumPoolSize = 15`**. Dev muốn tăng tốc API báo cáo (mỗi request chạy 1 câu SQL mất 40ms + 2ms xử lý Java) nên tính theo công thức `8 * (1 + 40/2) = 168` thread cho `reportExecutor`. Phân tích vì sao đặt `168` thread vừa không tăng throughput hơn `20` thread, vừa gây hại bộ nhớ.

---

## 🟡 L2 — Apply

### E6. Visualize dòng chảy Queue & Pool Size qua thực nghiệm
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `ThreadPoolBehaviorVisualizer.java` và `ThreadPoolLabRunner.java` trong `./lab/`, chạy `mvn -o -B exec:java` và quan sát output phần `[1]` và `[2]`.

</details>

1. Chạy `mvn -o -B exec:java` trên `./lab/`.
2. Đối chiếu kết quả phần `[1]` (`core=10, max=100, LinkedBlockingQueue`) và `[2]` (`core=2, max=5, ArrayBlockingQueue(4)`): ghi lại điểm thay đổi từng bước của `poolSize`, `queueSize`, `largestPoolSize`.
3. Chỉnh thử `new LinkedBlockingQueue<>(5)` trong `runUnboundedFixedTrapDemo()` ở local rồi chạy lại (sau đó nhớ hoàn nguyên nếu muốn giữ test pass): chứng minh `largestPoolSize` sẽ bắt đầu vượt `10` ngay sau task thứ `15`!

---

### E7. Thực nghiệm Saturation Policies & So sánh Throughput CPU vs DB-capped IO
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem output phần `[3]`, `[4]`, `[5]` trong `ThreadPoolLabRunner.java`. Để ý mốc `threads=10` so với `threads=60` khi có `DB pool = 10`.

</details>

1. Giải thích vì sao trong phần `[3]`, cột detail của `CallerRunsPolicy` lại in ra tên thread **`com.lab.conc.ThreadPoolLabRunner.main()`**!
2. So sánh tốc độ ở phần `[4]` (`CPU-bound`) giữa `threads=12` và `threads=96`; sau đó so sánh phần `[5]` (`IO-bound DB pool=10`) giữa `threads=10` và `threads=60`. Rút ra 2 quy tắc sizing bằng 1 câu cho mỗi loại.

---

### E8. Cài đặt Production Bounded Executor + Two-Phase Graceful Shutdown
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [BoundedGracefulShutdownExecutor.java](./lab/solutions/BoundedGracefulShutdownExecutor.java). Cần dùng `NamedThreadFactory` với `daemon = false`, bọc `CallerRunsPolicy` để đếm metric `LongAdder`, và quy trình `shutdown()` -> `awaitTermination()` -> `shutdownNow()`.

</details>

Viết class `BoundedGracefulShutdownExecutor` đáp ứng 4 tiêu chí sau:
1. Tạo `ThreadPoolExecutor` với `NamedThreadFactory` (tên thread dạng `"order-io-1"`, `"order-io-2"`, `daemon = false`).
2. Dùng `ArrayBlockingQueue` có dung lượng cố định và bọc `CallerRunsPolicy` sao cho **mỗi lần bị tràn sẽ cộng `LongAdder backpressureEvents`** để bắn alert Prometheus/JMX.
3. Cung cấp hàm `shutdownGracefully(pool, timeout, unit)` đúng chuẩn 2 pha (không mất job đang chạy và xử lý đúng `InterruptedException`).
4. Chứng minh qua hàm `main()` rằng với `core=2, max=4, queue=4` khi bắn `14` task song song, có đúng `2` task chạy ngược về thread `main`.

---

## 🔴 L3 — Deep

### E9. Ticket Production: Tomcat treo toàn hệ thống khi đối tác OTP chậm + Thread Leak trên JBoss AS 7.1.1
Trong một tuần có 2 sự cố nghiêm trọng:

**Sự cố 1 (Payment Gateway trên Spring Boot / Tomcat NIO):**
Team tạo một `auditExecutor` dùng `core=4, max=8, ArrayBlockingQueue(20)` với **`CallerRunsPolicy`** để gửi log kiểm toán sang Elasticsearch (timeout cấu hình 3 giây). Bình thường chạy êm. Tối thứ 6, Elasticsearch bảo trì phản hồi chậm mất **3 giây mỗi request**. Kết quả trong 5 phút: **toàn bộ API `/checkout`, `/login`, thậm chí `/actuator/health` trên port 8080 đều chết cứng không trả lời bất kỳ user nào**, dù CPU server chỉ có **8%**! Thread dump cho thấy gần hết các thread `http-nio-8080-exec-*` của Tomcat đều đang kẹt trong trạng thái `WAITING` / `TIMED_WAITING` bên trong `auditExecutor.submit(...) -> RestTemplate.postForEntity`!

**Sự cố 2 (Module Report Legacy trên Java 7 / JBoss AS 7.1.1):**
Một `ReportServlet` sau mỗi đợt deploy vài ngày lại báo lỗi **`OutOfMemoryError: unable to create new native thread`**. Khi kiểm tra mã nguồn thấy bên trong method `doGet()` có đoạn:
```java
ExecutorService pool = Executors.newCachedThreadPool();
List<Future<Row>> results = pool.invokeAll(tasks);
return aggregate(results); // quên pool.shutdown()!
```

**Yêu cầu:**
1. Giải thích chuỗi domino đã đánh sập toàn bộ **Tomcat HTTP threads** ở **Sự cố 1** dù CPU chỉ `8%`. Đề xuất ít nhất **2 cách khắc phục** đúng bản chất (bao gồm khi nào chấp nhận bỏ log vs ghi đệm ngoài bộ nhớ).
2. Phân tích tại sao **Sự cố 2** gây rò rỉ OS native thread dù biến cục bộ `pool` đã ra khỏi scope của method `doGet()` (tức đáng lẽ phải bị GC thu hồi?!), và sửa lại chuẩn xác cho môi trường **Java 7 / JBoss AS 7.1.1**.

<details><summary>💡 Hint</summary>

- **Sự cố 1:** Tomcat dùng chung 1 HTTP connector thread pool (`maxThreads=200`). Khi `auditExecutor` đầy `20` chỗ + `8` thread đều block 3s trên Elasticsearch, **`CallerRunsPolicy` bắt từng thread `http-nio-8080-exec-*` trực tiếp chạy task gửi Elasticsearch mất 3s**, kéo sập toàn bộ `200` HTTP worker chỉ trong vài giây! Hướng sửa: tách bulkhead + chọn `AbortPolicy`/`DiscardOldestPolicy` cho telemetry không quan trọng, hoặc đẩy ra Kafka/disk async; không bao giờ để I/O non-critical block ngược caller HTTP thread bằng `CallerRunsPolicy`!
- **Sự cố 2:** Mỗi worker thread sống trong `ThreadPoolExecutor` là **GC Root**! Chừng nào worker còn sống chờ 60 giây trong `getTask()`, nếu là `newFixedThreadPool` chúng còn sống **mãi mãi**! Thậm chí với `newCachedThreadPool`, một burst 500 request đẻ ra hàng nghìn thread trước khi kịp hết 60s `keepAliveTime` cũng đủ chạm trần `ulimit -u` / RAM stack của JBoss!

</details>
