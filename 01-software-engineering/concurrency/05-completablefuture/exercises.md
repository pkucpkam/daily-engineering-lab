# CONC-05 · Bài tập — CompletableFuture & async composition

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc `thenApply/Compose/Combine`, `commonPool` trap, exception & timeout | 5 | 25' |
| 🟡 L2 — Apply | Chạy pipeline 3 service có fallback, test starvation `commonPool` & thử mẫu Java 7 | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Notification Fire-and-Forget biến mất không log & Endpoint treo toàn JVM khi gọi Payment | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Phân biệt `thenApply` vs `thenCompose` vs `thenCombine` (tìm lỗi sai kiểu trả về)
Một dev viết hàm lấy `UserProfile` rồi gọi tiếp async `loadOrderHistoryAsync(userId)` như sau:
```java
var res = fetchUserAsync(id)
        .thenApply(user -> loadOrderHistoryAsync(user.id())); // (1)
```
1. Biến `res` ở dòng `(1)` có kiểu gì và tại sao code xử lý kết quả bên dưới trở nên cực kỳ rườm rà?
2. Sửa lại dòng `(1)` cho đúng, và cho biết khi nào mới cần dùng `thenCombine`.

---

### E2. Giải thích vì sao bỏ trống đối số `Executor` lại làm `parallelStream()` ở module khác bị đứng hình
Một service chỉ có 1 đoạn code `CompletableFuture.supplyAsync(() -> slowExternalHttpCall())` chạy liên tục dưới tải trung bình. Thình lình tác vụ tính toán báo cáo bằng `bigList.parallelStream()` ở một controller hoàn toàn khác bị chậm gấp 20 lần! Giải thích nguyên nhân dùng chung nội tại bên dưới JVM.

---

### E3. Đoạn code `CompletableFuture` dưới đây nuốt mất exception ở đâu?
```java
public void processWebhookAsync(WebhookEvent event, Executor ioPool) {
    CompletableFuture.runAsync(() -> {
        validateSignature(event);       // có thể ném InvalidSignatureException!
        saveToDatabase(event);
    }, ioPool);
}
```
Thread chạy `ioPool` sẽ làm gì khi `validateSignature` ném ngoại lệ? Liệu `Thread.setDefaultUncaughtExceptionHandler` có bắt được lỗi này không? Cách sửa để **không nuốt lỗi** và vẫn **không làm caller HTTP phải `.join()` đợi chờ**.

---

### E4. Phân biệt `whenComplete`, `handle`, và `exceptionally`
Trong 3 method xử lý kết thúc ở trên:
1. Method nào trả về giá trị phục hồi khi xảy ra lỗi nhưng bỏ qua hoàn toàn khi thành công?
2. Method nào **KHÔNG làm biến mất ngoại lệ** khi caller ở cuối gọi `.join()`?
3. Nếu bên trong `handle((res, ex) -> { log(ex); return res; })` bạn quên kiểm tra `ex != null` và chỉ trả về `res` (`null`), chuyện gì xảy ra với downstream?

---

### E5. Giới hạn của `completeOnTimeout` & `orTimeout`
Một dev gắn `.orTimeout(100, TimeUnit.MILLISECONDS)` lên `CompletableFuture.supplyAsync(() -> legacyJdbcCall(), dbPool)`. Sau khi đối tác DB bị lock bảng mất `30 giây` mỗi query, dev yên tâm vì HTTP request trả về lỗi 504 ngay sau `100 ms`. Nhưng 2 phút sau cả server hết thread và từ chối mọi request! Tại sao?

---

## 🟡 L2 — Apply

### E6. Thực nghiệm 3-service Aggregation với Fallback & Timeout
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `ParallelOrderAggregator.java` và `CfLabRunner.java` trong `./lab/`, chạy `mvn -o -B exec:java` và quan sát phần `[1a]`, `[1b]`, `[1c]`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu độ trễ phần `[1a]` (`wallClockMs = 84 ms` so với tổng tuần tự `180 ms`) và `[1b]` (Pricing lỗi 503 + Fraud 220ms bị cắt ở `80 ms`).
3. Giải thích vì sao trong hàm `checkAndReserveAsync(...)`, bước `Reserve` lại bắt buộc dùng **`thenCompose`** còn trong `aggregateOrder(...)`, bước kết hợp `inventoryCf` + `pricingCf` lại dùng **`thenCombine`**.

---

### E7. Chứng kiến `commonPool` IO Starvation & Exception Swallowing tận mắt
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `CommonPoolStarvationAndSwallowDemo.java`, để ý hai con số `fast task on dedicated IO pool` vs `fast task on STARVED commonPool` và cờ `fireAndForgetReachedUncaughtHandler` trong output phần `[2]` và `[3]`.

</details>

1. Ghi lại số `commonPool parallelism` trên máy của bạn và tỷ lệ chênh lệch độ trễ giữa dedicated IO pool vs starved `commonPool` trong output `[2]`.
2. Đọc hàm `demonstrateExceptionHandling` ở phần `[3]`: chứng minh vì sao `fireAndForget.isCompletedExceptionally()` là **`true`**, trong khi `globalHandlerInvoked` vẫn là **`false`**!

---

### E8. Legacy Bridge — Viết lại Fan-out 3 service với ngân sách Timeout tổng bằng Java 7
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [Java7CompletionServiceComparison.java](./lab/solutions/Java7CompletionServiceComparison.java). Tính trước `deadlineNanos = System.nanoTime() + budget`, ở mỗi `Future` chỉ được `.get(Math.max(0, deadlineNanos - System.nanoTime()), NANOSECONDS)`, hết giờ phải gọi `f.cancel(true)`.

</details>

Giả sử bạn đang làm trên codebase **Java 7 / JBoss AS 7.1.1** (chưa có `CompletableFuture`):
1. Chạy thử `java .\solutions\Java7CompletionServiceComparison.java`.
2. Giải thích vì sao phải dùng **`deadlineNanos` dùng chung** thay vì gọi cố định `f1.get(90ms); f2.get(90ms); f3.get(90ms)` (sẽ biến thành `270 ms` tổng!), và tại sao khối `catch (TimeoutException)` nên gọi `f.cancel(true)`.

---

## 🔴 L3 — Deep

### E9. Ticket Production: Hàng nghìn email OTP biến mất không dấu vết & 2 dịch vụ chết chùm khi Gateway SMS lag
Bạn nhận cùng lúc 2 báo cáo sự cố từ vận hành trên một hệ thống Java 17 dùng `CompletableFuture`:

**Sự cố 1 (Mất email/SMS kích hoạt không một dòng error log):**
Hàm gửi thông báo bất đồng bộ sau chạy suốt 2 tháng. Khách hàng khiếu nại không nhận được mail kích hoạt, nhưng grep Kibana theo chữ `Exception` hay `ERROR` hoàn toàn trống rỗng!
```java
public CompletableFuture<Void> notifyUserAsync(String email) {
    return CompletableFuture.runAsync(() -> emailClient.sendWelcome(email))
            .thenAccept(v -> metrics.incrementSent());
}
// Caller ở OrderService:
orderRepository.save(order);
notifyUserAsync(order.email()); // Không gắn exceptionally, không join!
```

**Sự cố 2 (Treo toàn bộ endpoint tính toán thống kê dùng `parallelStream()`):**
Cùng lúc bên đối tác SMTP/SMS bị timeout `10 giây`, module báo cáo kế toán (dùng `records.parallelStream().map(...)`, vốn chẳng đụng chạm gì tới SMTP!) tự dưng chậm đứng hình mất `10–20 giây` mới xong dù chỉ có `1,000` bản ghi trong RAM!

**Yêu cầu:**
1. Giải thích **cả 2 nguyên nhân gốc rễ** xuất phát ngay từ 4 dòng code trong `notifyUserAsync` trên (`commonPool` + `nuốt exception`).
2. Viết lại phiên bản **Production-safe** cho `notifyUserAsync` (sử dụng dedicated bounded pool `notificationExecutor`, timeout cho tác vụ bất đồng bộ, log lỗi đầy đủ + đếm metric fail và tuyệt đối không nuốt ngoại lệ nếu có lỗi).
3. Giả sử **khách yêu cầu `allOf` tổng hợp 3 nguồn giá cổ phiếu** (`HSX`, `HNX`, `UPCOM`), trong đó nếu 1 nguồn timeout `150 ms` thì vẫn trả kết quả 2 nguồn còn lại thay vì fail cả 3 — viết phác thảo đoạn composition đó.

<details><summary>💡 Hint</summary>

- **Sự cố 1:** `emailClient.sendWelcome` ném exception $\to$ `thenAccept` bị skip $\to$ exception kẹt lại trong `CompletableFuture<Void>` mà `OrderService` ném bỏ không `.join()` và không gắn `.whenComplete` / `.exceptionally`!
- **Sự cố 2:** `CompletableFuture.runAsync(Runnable)` thiếu đối số `ioPool` nên đã chiếm hết worker của `ForkJoinPool.commonPool()` (vốn là pool chạy ngầm cho `records.parallelStream()`!).
- **AllOf phần 3:** Gắn `.orTimeout(150, MILLISECONDS).exceptionally(ex -> StockQuote.emptyFallback())` lên **từng future con TRƯỚC khi đưa vào `CompletableFuture.allOf(...)`**, thay vì gắn sau `allOf`!

</details>
