---
id: CONC-05
title: "CompletableFuture & async composition"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-04]
related_lessons: [CONC-04, CONC-08]
related_existing: []
last_updated: 2026-11-28
---

# CONC-05 · CompletableFuture & async composition

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-04](../04-thread-pool-internals/README.md) |

**Phạm vi bắt buộc**
- thenApply/thenCompose/thenCombine
- executor mặc định (ForkJoinPool.commonPool) và bẫy
- exception handling
- timeout
- allOf/anyOf

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao dùng commonPool cho tác vụ IO là nguy hiểm?
- Exception trong chuỗi CF bị nuốt khi nào?

**Ý tưởng lab / demo**
- Gọi song song 3 "service" giả lập có timeout và fallback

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

Trong một API chi tiết đơn hàng, bạn phải gọi 3 microservice độc lập: **Inventory (`60 ms`)**, **Pricing (`70 ms`)**, và **Fraud (`50 ms`)**. Nếu gọi tuần tự bằng code đồng bộ thông thường, tổng độ trễ là **`60 + 70 + 50 = 180 ms`**. Với `CompletableFuture`, bạn có thể chạy song song cả 3 và gom kết quả trong **`~84 ms`** (gần bằng độ trễ nhánh chậm nhất).

Tuy nhiên, `CompletableFuture` cũng là một trong những API dễ viết sai âm thầm nhất trong hệ sinh thái Java hiện đại:

1. **Dùng `CompletableFuture.supplyAsync(() -> httpClient.call())` không truyền `Executor`:** Mọi tác vụ I/O chặn kết nối bị đẩy chung vào **`ForkJoinPool.commonPool()`** — dùng chung toàn JVM với `parallelStream()`. Chỉ cần một đối tác chậm 2 giây, **toàn bộ ứng dụng (kể cả phần không liên quan) bị nghẽn dây chuyền** (`155 ms` vs `0 ms` trong lab)!
2. **Nuốt mất ngoại lệ (*Silent Exception Swallowing*):** Gọi `runAsync` / `supplyAsync` kiểu *fire-and-forget* mà không gắn `.exceptionally()` và không gọi `.join()` $\implies$ lỗi bị giam bên trong `CompletableFuture` mà **không hề kích hoạt `UncaughtExceptionHandler` hay in một dòng stack trace nào ra log** (`fireAndForgetReachedUncaughtHandler=false` trong lab)!
3. **Lồng `CompletableFuture<CompletableFuture<T>>` bằng `thenApply` hoặc quên timeout khiến thread treo vô thời hạn** khi chỉ 1 trong 3 service không phản hồi.

---

## 2. Mô hình tư duy (mental model)

Hãy xem `CompletableFuture<T>` như một **đường ống lắp ráp không chặn (*Async Pipeline / Promise DAG*)**, chứ KHÔNG phải `Future.get()` ngồi chờ thụ động:

- Mỗi stage (`CompletableFuture`) giữ một **kết quả hoặc ngoại lệ**, kèm một danh sách các **Completion Stage kế tiếp** đang chờ được đánh thức.
- Ngay khi stage cha hoàn thành (`complete` hoặc `completeExceptionally`), nó tự đẩy giá trị xuống mắt xích con thông qua các phép nối:
  - **`thenApply` (Transform / `map`):** Đầu ra là giá trị thuần `U` $\to$ chạy tiếp ngay.
  - **`thenCompose` (Chain / `flatMap`):** Hàm truyền vào lại trả về một `CompletableFuture<U>` khác $\to$ tự làm phẳng để không bị `CF<CF<U>>`.
  - **`thenCombine` (Fan-in 2 nhánh):** Chờ cả nhánh A và nhánh B đều xong rồi gộp `(a, b) -> r`.
  - **`allOf` / `anyOf` (Fan-in N nhánh):** Đợi toàn bộ tập hợp hoàn thành (`allOf`) hoặc lấy ngay kẻ về đích đầu tiên (`anyOf`).

```mermaid
flowchart LR
    REQ["Order Request"] --> INV["supplyAsync(ioPool)<br/>Inventory Check + thenCompose(Reserve)"]
    REQ --> PRC["supplyAsync(ioPool)<br/>Pricing -> thenApply -> exceptionally(fallback)"]
    REQ --> FRD["supplyAsync(ioPool)<br/>Fraud -> completeOnTimeout(80ms fallback)"]

    INV --> COMB["thenCombine(Pricing)<br/>Subtotal + Warehouse"]
    COMB --> ALL["CompletableFuture.allOf(..., Fraud)"]
    FRD --> ALL
    ALL --> RESP["OrderAggregationResult (~84 ms)"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 `thenApply` vs `thenCompose` vs `thenCombine` và quy tắc chọn Thread

| Phép biến đổi | Chữ ký khái niệm | Dùng khi nào | Chạy trên Thread nào? |
| :--- | :--- | :--- | :--- |
| **`thenApply(fn)`** | `T -> U` | Biến đổi đồng bộ trên dữ liệu đã có (DTO mapping, tính tổng) | **Nếu cha đã xong trước lúc đăng ký:** chạy ngay trên **caller thread**! Nếu cha chưa xong: chạy trên **thread vừa hoàn thành cha** |
| **`thenCompose(fn)`** | `T -> CF<U>` | Bước sau là một tác vụ **bất đồng bộ phụ thuộc kết quả bước trước** (check kho $\to$ đặt giữ chỗ kho) | Tránh tạo kiểu `CompletableFuture<CompletableFuture<U>>` |
| **`thenCombine(other, fn)`** | `(T, V) -> U` | Gộp kết quả của **2 tác vụ chạy song song độc lập** (Inventory + Pricing) | Thread hoàn thành nhánh đến sau (hoặc caller nếu cả 2 đã xong) |
| **Biến thể `*Async(..., executor)`** | Như trên | Khi callback làm việc nặng (parse JSON lớn / I/O mới) không muốn chiếm thread của stage trước | Chạy trên `executor` chỉ định (hoặc `commonPool` nếu bỏ qua đối số 2!) |

> 💡 **Mẹo quan trọng:** Các tác vụ nhẹ như ánh xạ DTO (`dto -> new OrderDto(...)`) nên dùng `thenApply` thường (không `*Async`) để tránh tốn 1 lần nhảy thread/xếp hàng vô ích vào pool!

### 3.2 Trả lời câu hỏi sâu #1: Vì sao dùng `ForkJoinPool.commonPool()` cho tác vụ IO là nguy hiểm?

Mọi hàm `CompletableFuture.supplyAsync(supplier)`, `runAsync(runnable)`, hoặc `*Async(fn)` **không truyền `Executor`** đều mặc định chạy trên **`ForkJoinPool.commonPool()`**. Thiết kế mặc định này cực kỳ nguy hiểm cho tác vụ I/O (HTTP, JDBC, Redis, File) vì **3 lý do chí mạng**:

1. **Kích thước nhỏ chỉ dành cho CPU-bound (`parallelism = cores - 1`):** Trên máy 12 logical cores trong lab, `commonPool.getParallelism() == 11`. Nếu 11 request cùng gọi HTTP blocking 200ms trên `commonPool`, toàn bộ pool lập tức **bão hòa sạch worker** — không một task nhanh nào chen vào được (trong lab phần `[2]`, một phép tính 0 ms đã bị kẹt thành **`155 ms`** trên `commonPool`, trong khi chạy trên `dedicated IO pool` chỉ mất **`0 ms`**!).
2. **Dùng chung toàn JVM (Global Cross-Contamination):** `ForkJoinPool.commonPool()` dùng chung cho cả **`Collection.parallelStream()`**, **`Arrays.parallelSort()`**, và mọi thư viện bên thứ ba gọi `supplyAsync` không chỉ định pool! Một endpoint gọi partner chậm có thể làm treo hàng loạt luồng xử lý nội bộ hoàn toàn không liên quan (*lack of Bulkhead isolation*).
3. **Worker thread là Daemon Thread (`setDaemon(true)`):** Nếu bạn gửi tác vụ fire-and-forget lên `commonPool` (như ghi file/log khi app shutdown), JVM có thể **thoát ngang giữa chừng mà không chờ các daemon worker này làm xong**!

**Nguyên tắc thép:** **LUÔN LUÔN truyền tường minh một `Executor` riêng có giới hạn** (từ [CONC-04](../04-thread-pool-internals/README.md), hoặc Java 21 `Executors.newVirtualThreadPerTaskExecutor()` cho I/O) vào tham số thứ 2 của `supplyAsync(..., ioPool)`!

### 3.3 Exception Handling & Trả lời câu hỏi sâu #2: Exception trong chuỗi CF bị nuốt khi nào?

`CompletableFuture` bắt mọi ngoại lệ `Throwable` ném ra trong stage và gói vào đối tượng nội bộ **`AltResult(ex)`** để truyền xuống chuỗi, đồng thời bọc vào **`CompletionException`** khi gọi `.join()` (hoặc `ExecutionException` với `.get()`).

Ba API xử lý lỗi cốt lõi:
- **`exceptionally(Throwable -> T)`:** Chỉ chạy **khi có lỗi**, dùng để trả giá trị fallback phục hồi (*như `catch`*). *(Từ Java 12 có thêm `exceptionallyAsync`.)*
- **`handle((T result, Throwable ex) -> U)`:** Luôn chạy dù thành công hay lỗi, cho phép biến đổi kết quả hoặc phục hồi thành kiểu `U` mới (*như `try/catch` có biến đổi return*).
- **`whenComplete((T result, Throwable ex) -> void)`:** Luôn chạy để **quan sát / log / metric** (*như `finally/peek`*), **KHÔNG nuốt lỗi** — ngoại lệ gốc vẫn tiếp tục truyền xuống caller (đã kiểm chứng trong lab: `whenCompletePreservedException=true`!).

**Trả lời câu hỏi sâu #2 — "Exception trong chuỗi CF bị nuốt khi nào?"**
Exception bị biến mất hoàn toàn trong **4 kịch bản sau**:
1. **Fire-and-forget không gọi `.join()`/`.get()` và không gắn handler lỗi cuối chuỗi:** Khi bạn viết `CompletableFuture.runAsync(() -> mightThrow(), pool);` và không giữ/chờ kết quả, `CompletableFuture` nuốt trọn ngoại lệ vào biến `result` bên trong nó và **không bao giờ đẩy ra `Thread.getDefaultUncaughtExceptionHandler()`** (lab chứng minh `fireAndForgetReachedUncaughtHandler = false`, dù `fireAndForgetCompletedExceptionally = true`!).
2. **Dùng `CompletableFuture.allOf(f1, f2, ...)` hoặc `anyOf` mà không lấy lỗi đúng cách:**
   - Quên gọi `.join()` trên `allOf(...)`, hoặc viết `allOf(f1, f2).thenRun(...)` — vì `thenRun` chỉ chạy nếu thành công, lỗi của `f1` nằm chết trong `allOf` nếu caller không `.join()` hoặc gắn `.exceptionally()`!
   - Với `CompletableFuture.anyOf(f1, f2, f3)`: Nếu `f1` hoàn thành thành công ở 10ms, còn `f2` nổ exception lúc 50ms $\to$ lỗi của `f2` **bị nuốt im lặng**.
3. **Viết `.handle((res, ex) -> defaultVal)` hoặc `.exceptionally(ex -> defaultVal)` mà QUÊN log `ex`:** Caller ở tầng trên nhận được `defaultVal` tưởng bình thường trong khi bug nghiêm trọng bên dưới không để lại dấu vết.
4. **Exception ném ra bên trong block chuẩn bị TRƯỚC khi vào `supplyAsync`:** Ví dụ `preparePayload()` nằm ngoài lambda nhưng dev tưởng pipeline async sẽ hứng giúp trong `.exceptionally()`.

### 3.4 Timeout (`orTimeout` vs `completeOnTimeout`) và `allOf` / `anyOf`

Từ **Java 9+**, `CompletableFuture` bổ sung 2 phương thức timeout không chặn cực gọn:
- **`orTimeout(long timeout, TimeUnit unit)`:** Quá hạn chưa xong $\to$ hoàn thành đặc biệt với **`TimeoutException`** (hủy nhanh request fail-fast, kết hợp `.exceptionally(...)` nếu muốn).
- **`completeOnTimeout(T fallback, long timeout, TimeUnit unit)`:** Quá hạn chưa xong $\to$ tự động chốt kết quả thành **`fallback`** (`FraudDecision[REVIEW_FALLBACK, fromFallback=true]` trong lab!).

> ⚠️ **Cảnh báo quan trọng về `orTimeout` / `completeOnTimeout`:** Cả hai chỉ **đánh dấu trạng thái của đối tượng `CompletableFuture` là xong/lỗi** khi hết giờ để caller đi tiếp ngay; **CHÚNG KHÔNG TỰ HỦY (interrupt) thread đang chạy HTTP/DB bên dưới**! Bạn vẫn phải cấu hình socket read timeout / SQL statement timeout ở HTTP client hoặc JDBC driver để không bị leak thread nền!

**`allOf` vs `anyOf`:**
- `CompletableFuture.allOf(cf1, cf2, cf3)` trả về **`CompletableFuture<Void>`** (không tự trả về List kết quả!). Mẫu chuẩn là:
  ```java
  CompletableFuture<Void> all = CompletableFuture.allOf(cf1, cf2, cf3);
  all.thenApply(v -> new Result(cf1.join(), cf2.join(), cf3.join())).join();
  ```
- `CompletableFuture.anyOf(cf1, cf2)` trả về **`CompletableFuture<Object>`** mang kết quả (hoặc ngoại lệ!) của tác vụ **kết thúc đầu tiên** — cực kỳ hữu ích cho mô hình *Hedged Request* (đua 2 replica VN vs SG).

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/ParallelOrderAggregator.java](./lab/src/main/java/com/lab/conc/ParallelOrderAggregator.java):

```java
CompletableFuture<InventoryQuote> inventoryCf =
        checkAndReserveAsync(sku, 30, 30, ioPool); // dùng thenCompose vì bước Reserve phụ thuộc bước Check!

CompletableFuture<PricingQuote> pricingCf =
        fetchPricingAsync(sku, 70, simulateFail, ioPool); // thenApply + exceptionally fallback

CompletableFuture<FraudDecision> fraudCf =
        evaluateFraudWithTimeoutAsync(orderId, 220, 80, ioPool); // completeOnTimeout sau 80ms

CompletableFuture<Void> all = CompletableFuture.allOf(inventoryCf, pricingCf, fraudCf);
all.join();
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**, lớp **`CompletableFuture` CHƯA TỒN TẠI** (chỉ có từ **Java 8**)!
Khi cần gọi song song 3 dịch vụ kèm timeout tổng thể trên JBoss AS 7.1.1, kỹ sư Java 7 phải tự xử lý thủ công theo 1 trong 3 cách:
1. **`ExecutorService` + `Future.get(remainingBudgetNanos, TimeUnit.NANOSECONDS)`:** Tự theo dõi `deadlineNanos = System.nanoTime() + budget` rồi đọc lần lượt từng `Future` với thời gian còn lại, nếu quá hạn phải tự `f.cancel(true)` (xem bản chạy thật tại [Java7CompletionServiceComparison.java](./lab/solutions/Java7CompletionServiceComparison.java)). Nhược điểm: **block mất thread điều phối** trong lúc chờ và không nối chuỗi non-blocking `thenCompose`/`thenCombine` được!
2. **`ExecutorCompletionService<T>`:** Lấy kết quả theo đúng thứ tự **ai xong trước trả về trước** (tương đương thô sơ của `anyOf` hoặc fan-in không cần đợi người chậm nhất).
3. **Guava `ListenableFuture` / `Futures.allAsList` hoặc EJB `@Asynchronous`:** Cách phổ biến trong các dự án Java 7 lớn trước khi nâng cấp lên Java 8+.

---

## 5. Quan sát & đo đạc

Chạy lab thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`CfLabTest`):** **4/4 tests pass** (`0.369 s`).
2. **Gọi song song 3 service (`seq sum = 60 + 70 + 50 = 180 ms`):**
   - `[1a]` Cả 3 khỏe mạnh: hoàn thành tổng thể trong **`84 ms`** (tiết kiệm >53% thời gian so với tuần tự).
   - `[1b]` Khi **Pricing lỗi HTTP 503** + **Fraud bị chậm 220 ms** (giới hạn `completeOnTimeout = 80 ms`): trả ngay trong **`80 ms`** với `PricingQuote[250, cached-fallback:Pricing upstream HTTP 503]` và `FraudDecision[REVIEW_FALLBACK, fromFallback=true]`.
   - `[1c]` `anyOf` đua 2 replica (`90 ms` vs `20 ms`): trả về người thắng **`replica-vn`**.
3. **Bẫy `ForkJoinPool.commonPool()` bị nghẽn IO (`[2]`):**
   - `commonPool parallelism = 11` (trên CPU 12 logical cores).
   - Khi 11 task I/O ngủ `160 ms` chiếm hết `commonPool`: một tác vụ nhanh nộp vào **dedicated IO pool mất `0 ms`**, nhưng cùng tác vụ đó nộp mặc định vào **`commonPool` bị kẹt mất `155 ms`** (`ForkJoinPool.commonPool-worker-3`)!
4. **Nuốt Exception (`[3]`):**
   - `fireAndForgetReachedUncaughtHandler = false` (dù `fireAndForgetCompletedExceptionally = true` — lỗi bốc hơi không chạm `UncaughtExceptionHandler`!).
   - `whenCompletePreservedException = true`, `exceptionallyFallbackValue = fallback:downstream-down`.
5. **Legacy Java 7 (`Java7CompletionServiceComparison.java`):**
   - `Java 7 Future result -> INV:OK | PRICE:240 | FRAUD:TIMEOUT_FALLBACK`
   - `Java 7 ExecutorCompletionService first-done -> region-vn`

*(Chi tiết hướng dẫn chạy lại xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cơ chế | Lợi ích | Hạn chế / Đánh đổi | Khi nào **KHÔNG** nên dùng |
| :--- | :--- | :--- | :--- |
| **`CompletableFuture` + Custom IO Pool** | Gom nhiều I/O song song cực gọn, có timeout/fallback chuẩn ở JDK 9+ | Vẫn tốn **1 platform thread đang block** cho mỗi I/O call (trừ khi truyền Virtual Thread executor JDK 21) | Pipeline cần backpressure theo từng chunk dữ liệu (streaming lớn) $\to$ dùng Reactive (`Reactor`) hoặc **Virtual Threads (`CONC-08`)** nếu chỉ cần code tuần tự dễ đọc |
| **`thenApply` (sync)** | Nhanh, không chuyển thread thừa | Chạy **trên thread vừa làm xong cha** (có thể kéo chậm upstream thread nếu thân hàm nặng!) | Biến đổi nặng CPU hoặc blocking I/O (hãy dùng `thenApplyAsync(..., pool)`) |
| **`Executors.newVirtualThreadPerTaskExecutor()` (JDK 21)** | Viết code thẳng tuột `.get()` / sequential với chi phí gần như 0 mỗi block | Cần JDK 21+; chú ý tránh `synchronized` pinning trên Java 21 (xem [CONC-08](../08-virtual-threads/README.md)) | Trên Java 7–17 bắt buộc vẫn dùng bounded `ThreadPoolExecutor` + `CompletableFuture` |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng `supplyAsync` / `thenApplyAsync` không truyền `Executor` cho REST/DB call** — *Triệu chứng:* Một dịch vụ phụ chậm làm chết đứng các luồng dùng `parallelStream()` hoặc các `CompletableFuture` hoàn toàn khác trên cùng JVM. *Nguyên nhân:* Mọi thứ dùng chung `ForkJoinPool.commonPool()` có `cores - 1` thread daemon. *Cách tránh:* Cấm tuyệt đối dùng `supplyAsync(fn)` 1 tham số cho bất kỳ tác vụ I/O nào; luôn truyền `ioPool` tách theo **Bulkhead**.
2. **Dùng `completeOnTimeout` / `orTimeout` nhưng quên timeout ở HTTP Client / JDBC Driver** — *Triệu chứng:* API trả response sau 80 ms ổn áp, nhưng sau 15 phút lượng thread trong `ioPool` cạn sạch và từ chối toàn bộ request mới! *Nguyên nhân:* `orTimeout` chỉ cắt kết quả trả về cho caller, **không hủy socket read đang treo bên dưới**! *Cách tránh:* Luôn cấu hình song song cả socket `connectTimeout`/`readTimeout` ở client tầng dưới lẫn `CompletableFuture.orTimeout`.
3. **Bỏ quên `.join()` hoặc `.exceptionally()` ở nhánh fire-and-forget hoặc `allOf`** — *Triệu chứng:* Tác vụ nền gửi email / cập nhật cache chết liên tục suốt nhiều tuần nhưng **không có lấy 1 dòng ERROR log nào**! *Cách tránh:* Mọi `CompletableFuture` không gọi `.join()` bắt buộc phải kết thúc bằng `.exceptionally(ex -> { log.error(...); return null; })` hoặc `.whenComplete((r, ex) -> { if (ex != null) log.error(...); })`.

---

## 8. Liên hệ thực tế công việc

Áp dụng thực chiến cả trên codebase **Java 7 / JBoss AS 7.1.1** lẫn dịch vụ Java 8–21:
1. Nếu đang bảo trì **Java 7 / JBoss AS 7.1.1**: rà các chỗ gọi nhiều external service tuần tự (`serviceA(); serviceB(); serviceC();`) gây tổng latency cao; có thể tăng tốc ngay bằng mẫu **`ExecutorCompletionService` / `Future.get(remainingBudgetNanos, NANOSECONDS)`** (kèm `f.cancel(true)` khi timeout và dùng pool quản lý tập trung, không tạo pool trong từng request!).
2. Nếu làm service Java 8–21: kiểm tra mọi nơi gọi `CompletableFuture.supplyAsync(...)` / `runAsync(...)` xem đã truyền executor thứ 2 chưa, và kiểm tra mọi `runAsync` xem có terminal handler log lỗi chưa.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Phân biệt rõ **`thenApply`**, **`thenCompose`**, và **`thenCombine`**; cho ví dụ cụ thể khi nào dùng mỗi hàm.
2. Tại sao việc dùng **`ForkJoinPool.commonPool()`** mặc định cho các tác vụ I/O (HTTP, DB) lại nguy hiểm cho cả ứng dụng (nêu đủ 3 lý do)?
3. Liệt kê **3 tình huống khiến ngoại lệ trong chuỗi `CompletableFuture` bị nuốt im lặng** không ra log, và phân biệt hành vi của `whenComplete`, `handle`, `exceptionally`.
4. `orTimeout` và `completeOnTimeout` hoạt động khác nhau thế nào, và tại sao chỉ đặt timeout trên `CompletableFuture` là **chưa đủ** để ngăn rò rỉ thread I/O?
5. So sánh nhanh cách viết 3-service fan-out có deadline trên **Java 7 (`Future` + `ExecutorCompletionService`)** so với **Java 9+ (`CompletableFuture` + `allOf` + `completeOnTimeout`)**.

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Biến đổi & Nối chuỗi** | `thenApply` (`T -> U`, sync) · `thenCompose` (`T -> CF<U>`, async nối tiếp) · `thenCombine` (`CF + CF -> U`, fan-in 2 nhánh) |
| **Default Executor** | Bỏ qua `Executor` $\implies$ chạy trên `ForkJoinPool.commonPool()` (**size = cores - 1, daemon, shared toàn JVM** $\to$ CẤM dùng cho IO!) |
| **Xử lý lỗi** | `whenComplete` (peek, **không nuốt lỗi**) · `exceptionally` (catch & fallback) · `handle` (map cả result lẫn error) |
| **Nuốt lỗi** | Quên `.join()`/`.exceptionally()` ở fire-and-forget (không tới `UncaughtExceptionHandler`!), hoặc quên log trong `.handle()` |
| **Timeout (Java 9+)** | `orTimeout` (fail với `TimeoutException`) · `completeOnTimeout` (trả fallback); vẫn **BẮT BUỘC** set HTTP/JDBC timeout tầng dưới! |
| **Java 7 Legacy** | Chưa có `CompletableFuture` $\to$ dùng `Future.get(remainingBudget, NANOSECONDS)` + `f.cancel(true)` hoặc `ExecutorCompletionService` |

---

## 11. Tài liệu tham khảo

- OpenJDK `CompletableFuture` Javadoc, [*CompletionStage & Asynchronous Execution Semantics*](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletableFuture.html).
- Tomasz Nurkiewicz, [*`CompletableFuture` in Action / Definitive Guide & Common Pitfalls*](https://nurkiewicz.com/).
- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 6 (*Task Execution*: `CompletionService` & `Future` timeouts).
- JEP 444, [*Virtual Threads*](https://openjdk.org/jeps/444) (bối cảnh thay thế mô hình callback phức tạp ở JDK 21 — học sâu tại [CONC-08](../08-virtual-threads/README.md)).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-06 · ConcurrentHashMap internals](../06-concurrenthashmap-internals/README.md)
