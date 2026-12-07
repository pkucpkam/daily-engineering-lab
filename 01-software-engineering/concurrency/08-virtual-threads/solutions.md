# CONC-08 · Đáp án — Virtual Threads vs Platform Threads

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Sai lầm 1:** Virtual Thread **không đắt như OS thread** (~vài trăm bytes trên Heap), mục tiêu sinh ra nó là *one thread per task*. Nhét nó vào pool kích thước `100` làm mất luôn ưu thế mở rộng hàng chục ngàn kết nối đồng thời!
2. **Sai lầm 2:** Rất dễ gây hiểu nhầm giữ lại thói quen dùng **`ThreadLocal` nặng** trên pool (mất hoàn toàn ý nghĩa nhẹ nhàng của VT).

**Cách đúng:** Tạo mới VT cho mỗi tác vụ bằng **`Executors.newVirtualThreadPerTaskExecutor()`**, và dùng **`Semaphore(permits)`** riêng lẻ bao bọc đúng phần tài nguyên hạn chế (ví dụ kết nối DB hoặc quota đối tác).
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Khi `10,000` VT gọi `hikariDataSource.getConnection()`, tối đa chỉ có **`20` kết nối DB hoạt động cùng lúc**. **`9,980` VT còn lại gọi `park` / `unmount`** nhường carrier thread và đứng xếp hàng chờ trên queue nội bộ của HikariCP! Tổng thông lượng bị **chặn trần bởi `20` kết nối DB** (`1,035 ms` vs `1,049 ms` trong lab `[2]`).
- **Nguy cơ mới:** Vì không còn cổng chặn `200` HTTP thread của Tomcat, cả `10,000` request cùng lúc tràn vào Heap (ôm JSON payload + DTO) đứng đợi tới hạn `hikari.connectionTimeout` (mặc định 30s) $\to$ dễ dẫn tới **OOM Heap hoặc bão lỗi timeout đồng loạt** nếu thiếu `Semaphore` / Rate Limiter ở đầu vào!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **2 nguyên nhân gây Pinning trong JDK 21:**
   - Gọi blocking (`sleep`, socket I/O, `park`, `Semaphore.acquire`) khi **đang giữ `synchronized` monitor** (`reason:MONITOR`).
   - Gọi blocking callback bên trong một **hàm `native` / JNI frame**.
2. **Cách sửa:** Đổi `synchronized` sang **`ReentrantLock`** (tạo bằng `new ReentrantLock()`, khóa ngoài `try`, mở trong `finally`) — `ReentrantLock` sử dụng `LockSupport.park()` ở Java thuần nên VT unmount mượt mà khỏi carrier thread! *(Hoặc nâng cấp lên JDK 24+ JEP 491).*
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Với `Tomcat Pool 200`, `200` OS thread được **tái sử dụng lặp đi lặp lại** qua hàng triệu request $\implies$ tối đa chỉ có đúng `200 x 64 KB ≈ 12.8 MB` tồn tại trong `ThreadLocalMap`.
- Với `newVirtualThreadPerTaskExecutor()`, **mỗi request là một Virtual Thread hoàn toàn mới**! Nếu có `50,000` request chạy đồng thời (chỉ tốn `25 MB` cho VT stack), nhưng `50,000 x 64 KB` từ `ThreadLocal` lại ngốn ngay **`3.2 GB` rác/live objects** trên Heap (`2,000` vs `200` đã chứng minh ngay trong lab `[1]`!), gây áp lực GC dữ dội hoặc OOM!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
**SAI.** Virtual Threads **chạy trên tập OS Carrier Threads bị giới hạn theo số CPU cores** (ví dụ `12` carrier trên CPU 12T). Với tác vụ thuần CPU không hề block I/O, Virtual Thread không có cơ hội unmount để tận dụng thời gian chờ; `12` nhân CPU cũng chỉ thực thi tối đa `12` luồng tính toán song song cùng lúc, nên tăng từ `12` lên `10,000` VT chỉ thêm chi phí lập lịch và tạo stack trên Heap mà thôi.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Ở `[1]` (unbounded IO `2,000 reqs x 40ms`): `Platform Pool(200)` tốn **`432 ms`** (tối thiểu `10` lô x `40 ms`), còn `Virtual Threads` chỉ tốn **`59 ms`** (**nhanh hơn ~7.3x**) vì cả `2,000` VT cùng unmount khi `sleep(40)`.
- Ở `[2]` (`1,000 reqs x 20ms` qua `DB pool = 20`): `Platform(200)` tốn **`1,035 ms`** và `VirtualThreads` tốn **`1,049 ms`** — ngang nhau hoàn toàn vì nút thắt cổ chai nằm ở **20 permit DB** (`50` lô x `20 ms ≈ 1,000 ms`), VT không tự đẻ thêm kết nối DB được!
- Cột `threadLocals` cho thấy `Platform(200)` chỉ tạo `200` bản copy, còn `VirtualThreads` tạo đủ `2,000` (tỷ lệ **1:1 với số request**!).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Dòng log `VirtualThread[#21,vt-pinned]/runnable@ForkJoinPool-1-worker-1 reason:MONITOR ... <== monitors:1` báo chính xác: Virtual Thread `#21` (`vt-pinned`) khi đang gắn trên OS carrier `ForkJoinPool-1-worker-1` đã gặp lệnh blocking trong lúc giữ **`1` monitor `synchronized`** tại dòng `VirtualThreadBenchmarks.java:127`, khiến carrier bị **pin cứng**. Trong khi `vt-reentrant` dùng `ReentrantLock` không xuất hiện một dòng cảnh báo nào!
2. Vì trên máy 12 logical cores, pool carrier chỉ có đúng `12` OS threads. Khi `12` VT `vt-hog-0..11` đồng loạt bị pin giữ chặt cả **`12/12` Carrier Threads suốt `120 ms`**, VT vô tội `vt-victim` dù không hề chạm `synchronized` vẫn không tìm đâu ra lấy 1 Carrier Thread trống để mount lên chạy $\to$ phải đứng chờ **`118 ms`**!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mã nguồn chuẩn tại [lab/solutions/DbRateLimitedVirtualThreadService.java](./lab/solutions/DbRateLimitedVirtualThreadService.java).
- Kết quả chạy thật: `Handled 200 VT requests via Semaphore(20) in 176 ms | sample=ok-0@vt=true | auditedCount=200`.
- `Semaphore(20)` giới hạn đúng tối đa 20 DB call đồng thời (chỉ tốn 10 lô x `15 ms` $\approx$ `176 ms`) trong khi vẫn tận dụng toàn bộ `Virtual Threads` ở lớp điều phối và không gây pinning nhờ `ReentrantLock`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Phân tích Triệu chứng 1 (Toàn cụm endpoint treo vì 16 user gọi `synchronized`):**
- **Nguyên nhân:** Máy chủ 16 vCPU có pool Carrier Threads mặc định là **`16` OS threads**. Khi `16` request vào `synchronized charge(...)` và block socket `2.5s` ở `soapSocketClient.postAndWait`, tất cả `16` VT đều **pin chặt toàn bộ `16/16` Carrier Threads của toàn JVM**! Hàng nghìn request tới `/products`, `/health` dù siêu nhẹ cũng không còn lấy 1 Carrier Thread nào để chạy $\implies$ treo toàn app!
- **Chẩn đoán Production:** Bật JFR ghi nhận event **`jdk.VirtualThreadPinned`** (`threshold >= 20ms`), hoặc test lại trên staging với JVM flag **`-Djdk.tracePinnedThreads=short`**.
- **Sửa mã nguồn:** Trước hết xem lại `charge` có thực sự cần khóa toàn cục cho mọi user khác nhau không (thường **KHÔNG** — bỏ `synchronized` khỏi method gọi mạng!). Nếu thực sự cần khóa cục bộ (hoặc khóa theo từng `orderId`), thay `synchronized` bằng **`ReentrantLock`** (tốt nhất là partitioned lock per `orderId`) hoặc nâng cấp lên JDK 24+ (JEP 491).

**2. Triệu chứng 2 (`ThreadLocal<byte[128KB]>` gây OOM):**
- **Tính toán:** Trên `Tomcat 200` threads cũ chỉ tốn `200 * 128 KB ≈ 25 MB`. Khi `30,000` Virtual Threads đồng thời đều truy cập `CRYPTO_SCRATCH_BUFFER.get()`, bộ nhớ bị giữ tức thì lên tới **`30,000 * 128 KB = 3,840,000 KB ≈ 3.66 GB`**, cộng thêm HashMap entry overhead của `ThreadLocalMap` dễ dàng đẩy Heap vượt ngưỡng và gây GC thrashing / OOM!
- **2 cách thay thế:**
  1. Cấp phát mảng `new byte[...]` biến cục bộ ngắn hạn trong method (thoát hàm là Young Gen G1GC thu gọn siêu nhanh, thậm chí JIT Scalar Replacement xóa bỏ cấp phát!).
  2. Nếu buffer thực sự quá lớn hoặc cần dùng lại: tạo **Object Pool có giới hạn kích thước** (`ArrayBlockingQueue<byte[]>(64)`) mượn/trả theo `try/finally`, hoặc chuyển từ `ThreadLocal` lưu context sang **`ScopedValue`** (JDK 21 preview+).

**3. Phác thảo `StructuredTaskScope.ShutdownOnFailure` (JDK 21 `--enable-preview`):**
```java
try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
    Subtask<Inventory> invTask = scope.fork(() -> inventoryClient.reserve(orderId));
    Subtask<Receipt> payTask   = scope.fork(() -> paymentClient.charge(req));

    scope.join()           // Chờ cả 2 xong HOẶC 1 nhánh vừa throw -> hủy nhánh kia ngay!
         .throwIfFailed(); // Ném exception ra ngoài nếu có bất kỳ nhánh nào lỗi

    return new OrderResult(invTask.get(), payTask.get());
}
```
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

- **Carrier Thread:** OS platform thread thật nằm trong `ForkJoinPool` riêng của JVM (kích thước mặc định = số CPU cores).
- **Virtual Thread:** Thực thể `Thread` nhẹ chứa `Continuation` (stack frame lưu trên Java Heap).
- **Mount/Unmount:** JVM gắn VT lên Carrier chạy (`mount`); ngay khi gặp lệnh blocking Java (sleep, socket IO, lock wait), JVM lưu stack VT vào Heap và giải phóng Carrier tức thì (`unmount`) để Carrier chạy VT khác không tốn OS context-switch.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

**Pinning** là trạng thái Virtual Thread không thể *unmount* khi bị block, ghim chặt OS Carrier Thread theo nó.
- **2 nguyên nhân (JDK 21–23):** Block bên trong **`synchronized` monitor** (`reason:MONITOR`) hoặc bên trong **hàm `native` / JNI**.
- **Phát hiện:** Cờ JVM **`-Djdk.tracePinnedThreads=short/full`** lúc dev/staging, và JFR event **`jdk.VirtualThreadPinned`** trên production.
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

Tốc độ hoàn tất **KHÔNG tăng** vì chỉ có tối đa `20` kết nối DB chạy SQL đồng thời (`1,035 vs 1,049 ms` trong lab); **`9,980` VT còn lại unmount ngồi chờ HikariCP queue**. Rủi ro mới: `10,000` request đồng thời tràn vào Heap có thể gây **OOM Heap hoặc timeout hàng loạt** ở DB Pool nếu không đặt thêm **`Semaphore` / Rate Limiter** giới hạn trước khi vào DB.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

- **Không pool VT:** Vì VT vốn sinh ra để tạo mới per-task siêu nhẹ (`newVirtualThreadPerTaskExecutor`); bỏ vào fixed pool sẽ làm mất khả năng concurrency cao. Dùng `Semaphore` để giới hạn tài nguyên downstream.
- **Không lưu `ThreadLocal` nặng:** Vì VT không tái sử dụng như platform pool, mỗi VT sẽ tạo một bản `ThreadLocal` riêng trong Heap (`2,000` vs `200` trong lab) $\to$ OOM. Thay bằng biến local, pool nhỏ độc lập, hoặc `ScopedValue` (cho immutable context).
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

**KHÔNG.** CPU chỉ có số nhân vật lý/logical cố định (`N_cpu`). Tác vụ tính toán thuần CPU không hề dừng chờ I/O để VT unmount nhường đường; đẩy sang hàng nghìn VT không tạo thêm core xử lý nào mà chỉ cộng thêm overhead lập lịch. Hãy giữ `Platform Thread Pool` kích thước **`N_cpu + 1`**.
</details>
