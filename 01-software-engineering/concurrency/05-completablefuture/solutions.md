# CONC-05 · Đáp án — CompletableFuture & async composition

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Biến `res` có kiểu **`CompletableFuture<CompletableFuture<OrderHistory>>`** (lồng 2 lớp Future!). Để lấy được `OrderHistory`, code phía sau buộc phải gọi `.join().join()` hoặc lồng nhiều tầng `thenApply` rất khó đọc và dễ vỡ exception handling.
2. **Cách sửa:** Dùng **`thenCompose`** (tương đương `flatMap`) để làm phẳng chuỗi phụ thuộc bất đồng bộ thành **`CompletableFuture<OrderHistory>`**:
   ```java
   CompletableFuture<OrderHistory> res = fetchUserAsync(id)
           .thenCompose(user -> loadOrderHistoryAsync(user.id()));
   ```
   - Dùng **`thenCombine`** khi `taskA` và `taskB` **độc lập với nhau** (chạy song song từ đầu không cần đợi kết quả của nhau) rồi gộp kết quả `(a, b) -> result`.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
Vì mặc định khi gọi `CompletableFuture.supplyAsync(fn)` **không truyền `Executor`**, `CompletableFuture` đẩy task vào **`ForkJoinPool.commonPool()`** — và đây cũng là pool dùng chung toàn JVM cho **`Collection.parallelStream()`**!
- `commonPool` chỉ có `Runtime.availableProcessors() - 1` worker threads (ví dụ `11` threads trên máy 12 cores).
- Khi các lệnh gọi HTTP blocking chiếm kín toàn bộ `commonPool` threads, bất kỳ `parallelStream()` nào trong module khác đều phải đứng xếp hàng chờ cho tới khi HTTP timeout/xong (chứng minh trong lab: task `0 ms` bị kéo dài thành **`155 ms`** trên `commonPool`!).
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Khi `validateSignature` ném `InvalidSignatureException`, `CompletableFuture` bọc ngoại lệ đó vào trường `AltResult(ex)` bên trong chính object `CompletableFuture` vừa trả về — **KHÔNG ném ngược ra ngoài thread của `ioPool` và KHÔNG kích hoạt `Thread.UncaughtExceptionHandler`!** Vì caller cũng bỏ đi luôn giá trị trả về (fire-and-forget), lỗi **biến mất hoàn toàn** (`fireAndForgetReachedUncaughtHandler = false` trong lab).
2. **Cách sửa không nuốt lỗi mà vẫn bất đồng bộ (không block HTTP thread):** Gắn terminal handler **`.whenComplete`** hoặc **`.exceptionally`** để log & bắn metric/alert ở cuối chuỗi:
```java
public void processWebhookAsync(WebhookEvent event, Executor ioPool) {
    CompletableFuture.runAsync(() -> {
        validateSignature(event);
        saveToDatabase(event);
    }, ioPool).whenComplete((ignored, ex) -> {
        if (ex != null) {
            log.error("Webhook processing failed eventId={}", event.id(), ex);
            webhookErrorCounter.increment();
        }
    });
}
```
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **`exceptionally(ex -> fallback)`**: Chỉ kích hoạt khi stage cha thất bại, trả giá trị mặc định phục hồi về luồng chính.
2. **`whenComplete((res, ex) -> ...)`**: Chỉ dùng để **quan sát / log / telemetry** — **không làm biến mất ngoại lệ** (`join()` bên dưới vẫn nhận `CompletionException`, như kiểm chứng `whenCompletePreservedException = true` trong lab).
3. Nếu viết `.handle((res, ex) -> { log(ex); return res; })`: khi lỗi xảy ra, `res` là **`null`**, và `handle` lại **trả về `null` như một kết quả thành công bình thường** $\implies$ ngoại lệ gốc bị **nuốt mất tiêu** và stage sau nhận nhầm `null` dẫn tới `NullPointerException` khó hiểu!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
Vì **`CompletableFuture.orTimeout(100, MILLISECONDS)` chỉ đặt trạng thái của chính đối tượng `CompletableFuture` thành thất bại (`TimeoutException`) để caller ở HTTP thread thoát ra ngay sau `100 ms`** — nó **KHÔNG TỰ GỌI `Thread.interrupt()`** lên thread trong `dbPool` đang kẹt ở socket read JDBC `30 giây`!
- Kết quả: trong 2 phút, hàng trăm `legacyJdbcCall()` tiếp tục ngồi ngâm hết sạch toàn bộ worker threads trong `dbPool` và JDBC connection pool $\to$ server sập toàn tập!
- **Cách sửa:** Phải đặt đồng thời **JDBC Statement/Socket Timeout (`setQueryTimeout` / HikariCP socketTimeout)** ở tầng driver bên dưới **cùng với** `CompletableFuture.orTimeout`.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Trong lab `[1a]`: tổng thời gian 3 tác vụ nếu chạy tuần tự là `60 + 70 + 50 = 180 ms`, chạy song song bằng `CompletableFuture.allOf` chỉ tốn **`84 ms`** (gần bằng độ trễ nhánh chậm nhất ~70 ms + overhead nhỏ). Ở `[1b]`: khi Pricing ném `503` (fallback ngay via `.exceptionally`) và Fraud treo `220 ms` (cắt bằng `.completeOnTimeout(..., 80 ms)`), toàn bộ request trả về gọn gàng trong **`80 ms`**.
2. - **`checkAndReserveAsync` dùng `thenCompose`:** Vì bước `Reserve` **phụ thuộc kết quả** của bước `Check` (chỉ đặt giữ kho sau khi check kho trả về `warehouseId`!) và bản thân `Reserve` cũng là một tác vụ bất đồng bộ `CompletableFuture<InventoryQuote>`. Nếu dùng `thenApply` sẽ ra lồng ghép `CF<CF<InventoryQuote>>`.
   - **`aggregateOrder` dùng `thenCombine`:** Vì `inventoryCf` và `pricingCf` đã được **phát động chạy song song từ đầu độc lập nhau**, `thenCombine` đợi cả hai cùng xong rồi gộp `(inv, price)` thành một kết quả mới.
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Trên máy lab 12 logical cores (`i5-11400H`), `ForkJoinPool.commonPool().getParallelism() == 11`. Khi 11 task I/O ngủ `160 ms` trên `commonPool`:
   - Tác vụ nhanh gửi sang **dedicated IO pool** hoàn thành trong **`0 ms`**.
   - Cùng tác vụ đó gửi mặc định lên **`commonPool`** bị kẹt chờ worker suốt **`155 ms`** (`ForkJoinPool.commonPool-worker-3`)!
2. Trong `CommonPoolStarvationAndSwallowDemo.demonstrateExceptionHandling`: `CompletableFuture` là hộp chứa kết quả; mọi exception ném ra trong supplier được bắt vào field nội bộ `result = AltResult(ex)` và đánh dấu `isCompletedExceptionally() == true`. Thread worker thoát bình thường mà không hề quăng exception ra JVM, nên `Thread.UncaughtExceptionHandler` mặc định **không bao giờ được gọi (`false`)**.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mã nguồn chạy thật trong [lab/solutions/Java7CompletionServiceComparison.java](./lab/solutions/Java7CompletionServiceComparison.java).
1. **Vì sao phải dùng chung `deadlineNanos`:** Nếu đặt `f1.get(90ms); f2.get(90ms); f3.get(90ms);` thì trường hợp xấu nhất 3 dịch vụ đều chậm, thread caller sẽ phải đợi **`90 + 90 + 90 = 270 ms`**, phá vỡ SLA `90 ms` của API! Tính `remainingNanos = Math.max(0L, deadlineNanos - System.nanoTime())` bảo đảm tổng thời gian chờ không bao giờ vượt quá ngân sách `90 ms`.
2. **Vì sao gọi `f.cancel(true)` khi `TimeoutException`:** Để gửi tín hiệu `interrupt()` hủy/giải phóng worker thread đang chạy HTTP/DB bên dưới (tránh tiếp tục đốt tài nguyên khi caller đã bỏ qua kết quả này và chuyển sang fallback).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Hai nguyên nhân gốc rễ trong `notifyUserAsync`:**
- **Mất log (Nuốt exception):** `CompletableFuture.runAsync(...)` ném lỗi từ `emailClient.sendWelcome` và lưu vào `AltResult` nội bộ của `CompletableFuture<Void>`. Vì cả `notifyUserAsync` lẫn `OrderService` **không gọi `.join()` và không gắn `.whenComplete()`/`.exceptionally()`**, exception không bao giờ tới `UncaughtExceptionHandler` hay logger!
- **Treo `parallelStream()` toàn JVM:** `CompletableFuture.runAsync(Runnable)` thiếu đối số `Executor` nên đã đẩy toàn bộ lời gọi SMTP/SMS blocking `10 giây` vào **`ForkJoinPool.commonPool()`**, chiếm sạch toàn bộ worker thread dùng chung với `records.parallelStream()` ở module kế toán!

**2. Code sửa Production-safe cho `notifyUserAsync`:**
```java
public CompletableFuture<Void> notifyUserAsync(String email, Executor notificationPool) {
    return CompletableFuture.runAsync(() -> emailClient.sendWelcome(email), notificationPool)
            .orTimeout(3, TimeUnit.SECONDS) // Giới hạn thêm ở tầng CF (kết hợp HTTP/SMTP socket timeout)
            .thenRun(() -> metrics.incrementSent())
            .whenComplete((ignored, ex) -> {
                if (ex != null) {
                    metrics.incrementFailed();
                    log.error("Failed to send welcome notification to {}", email, ex);
                }
            });
}
```

**3. `allOf` tổng hợp 3 nguồn giá cổ phiếu độc lập (timeout từng nguồn 150 ms, vẫn giữ 2 nguồn kia):**
```java
CompletableFuture<StockQuote> hsxCf = fetchQuoteAsync("HSX", ioPool)
        .completeOnTimeout(StockQuote.unavailable("HSX"), 150, TimeUnit.MILLISECONDS)
        .exceptionally(ex -> StockQuote.unavailable("HSX"));

CompletableFuture<StockQuote> hnxCf = fetchQuoteAsync("HNX", ioPool)
        .completeOnTimeout(StockQuote.unavailable("HNX"), 150, TimeUnit.MILLISECONDS)
        .exceptionally(ex -> StockQuote.unavailable("HNX"));

CompletableFuture<StockQuote> upcomCf = fetchQuoteAsync("UPCOM", ioPool)
        .completeOnTimeout(StockQuote.unavailable("UPCOM"), 150, TimeUnit.MILLISECONDS)
        .exceptionally(ex -> StockQuote.unavailable("UPCOM"));

List<StockQuote> quotes = CompletableFuture.allOf(hsxCf, hnxCf, upcomCf)
        .thenApply(v -> List.of(hsxCf.join(), hnxCf.join(), upcomCf.join()))
        .join();
```
*(Chìa khóa: gắn `completeOnTimeout` + `exceptionally` lên **từng nhánh con TRƯỚC `allOf`**, để 1 sàn lỗi/chậm không kéo hỏng cả `allOf`!)*
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

- **`thenApply(T -> U)`:** Biến đổi đồng bộ giá trị khi stage trước xong (`map`). Ví dụ: map `PricingInt` sang `PricingQuote`.
- **`thenCompose(T -> CF<U>)`:** Nối tiếp bước bất đồng bộ phụ thuộc kết quả bước trước (`flatMap`, tránh `CF<CF<U>>`). Ví dụ: `checkInventoryAsync` $\to$ `reserveStockAsync`.
- **`thenCombine(CF<V>, (T, V) -> U)`:** Gộp kết quả của 2 `CompletableFuture` độc lập chạy song song. Ví dụ: gộp `inventoryCf` với `pricingCf`.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

1. **Kích thước nhỏ cố định theo CPU (`cores - 1`):** Dễ bị tắc toàn pool ngay khi vài chục request I/O cùng bị chậm/sleep.
2. **Dùng chung toàn JVM:** Một endpoint blocking I/O làm chết chùm `parallelStream()` và các `CompletableFuture` của tính năng hoàn toàn khác (*không có Bulkhead*).
3. **Daemon Threads:** Worker của `commonPool` là daemon thread — nếu dùng làm tác vụ nền ghi file/cleanup lúc app tắt, JVM có thể kill ngang giữa chừng.
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

**3 tình huống nuốt exception:**
1. Fire-and-forget `supplyAsync`/`runAsync` không gọi `.join()` và không gắn `.exceptionally()`/`.whenComplete()`.
2. Dùng `allOf(...)` / `anyOf(...)` nhưng quên `.join()` tổng, hoặc 1 nhánh nhanh của `anyOf` thắng trước làm lỗi nhánh chậm biến mất.
3. Dùng `.handle((r, ex) -> defaultVal)` hoặc `.exceptionally(...)` nhưng quên log `ex` (hoặc trả thẳng `r` là `null`).

**Phân biệt:** `exceptionally` bắt lỗi và trả fallback; `handle` nhận cả kết quả lẫn lỗi để map kết quả mới (nuốt lỗi nếu không rethrow); `whenComplete` chỉ xem/log kết quả hoặc lỗi và **giữ nguyên ngoại lệ truyền xuống caller**.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

- `orTimeout`: Quá hạn $\to$ hoàn thành đặc biệt với **`TimeoutException`**.
- `completeOnTimeout(fallback)`: Quá hạn $\to$ tự chốt kết quả bằng **`fallback`**.
- **Chưa đủ:** Cả hai **không tự động gửi `interrupt` hay đóng socket bên dưới**! Nếu thiếu HTTP read timeout hoặc JDBC query timeout ở tầng driver, các thread I/O trong pool vẫn tiếp tục bị treo cho tới khi cạn sạch pool!
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Trên **Java 7**, chưa có `CompletableFuture`, `thenCompose` hay `orTimeout`. Lập trình viên phải gửi `Callable` vào `ExecutorService`, giữ tay `deadlineNanos` rồi chặn caller thread bằng `Future.get(remainingBudget, NANOSECONDS)` kèm tự gọi `f.cancel(true)` khi quá hạn (hoặc dùng `ExecutorCompletionService` để nhận ai xong trước). Trên **Java 9+**, `CompletableFuture` biểu diễn dạng DAG không chặn caller, gắn fallback/timeout từng nhánh bằng `completeOnTimeout` + `exceptionally` rồi gộp qua `allOf`/`anyOf`.
</details>
