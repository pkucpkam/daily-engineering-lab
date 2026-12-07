# INC-05 · Phân tích & Đáp án — Thread pool starvation

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 30 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Giả thuyết & kiểm chứng

| # | Giả thuyết | Kiểm chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | Downstream chậm | Downstream p99 50ms và **không nhận request** | Loại |
| H2 | GC / CPU | CPU 0,3%, không GC dài | Loại |
| H3 | Deadlock khóa (`synchronized`) | Thread dump: không `BLOCKED`, không "Found one Java-level deadlock" | Loại |
| H4 | Pool cạn do task chờ task trong cùng pool | 8/8 `quote-worker` `WAITING` ở `CompletableFuture.join` ← `buildQuote`; `completed = 0/s`; `queued` tăng | **Root cause** |

## 2. Root cause

`v6.0` song song hóa 3 lời gọi downstream bằng `supplyAsync(..., quotePool)` — **cùng pool** đang chạy task cha (`@Async("quoteExecutor")`), rồi `join()` chặn. Đây là *thread starvation deadlock* (Java Concurrency in Practice §8.1.1): task phụ thuộc vào task khác xếp hàng trong cùng pool có kích thước giới hạn.

Lab (pool 8, fan-out 3, mỗi lời gọi 50ms, pool đã "ấm"):

| Đồng thời | v6.0: ok / timeout / p99 | Bản sửa: ok / timeout / p99 |
| ---: | :--- | :--- |
| 1 | 1 / 0 / 53ms | 1 / 0 / 57ms |
| 2 | 2 / 0 / 56ms | 2 / 0 / 56ms |
| 4 | 4 / 0 / **184ms** | 4 / 0 / 60ms |
| **8** | **0 / 8** | 8 / 0 / 59ms |
| 16 | **0 / 16** | 16 / 0 / 123ms |

- Dưới ngưỡng (k cha < 8): con chạy trên `8 − k` thread → chậm dần (4 đồng thời: 12 con trên 4 thread = 3 đợt ≈ 150–184ms).
- Tại ngưỡng (k ≥ 8): **0 thread** cho con → kẹt vĩnh viễn; pool không bao giờ tự thoát (không có timeout trong `join()`), hàng đợi phình ra. Restart chỉ xóa trạng thái; lưu lượng còn cao thì kẹt lại.

## 3. Causal chain

```text
v6.0: buildQuote() (trên quote-worker) → 3 × supplyAsync(..., quote-worker) → join()
  └─► 10:59 email chiến dịch → lưu lượng ×4 → ≥ 8 request cùng lúc
        └─► 8 thread đều là "cha" đang join; 24 task "con" nằm trong hàng đợi phía sau
              └─► không ai làm việc: CPU 0,3%, downstream không nhận gì, completed = 0/s
                    └─► gateway timeout 2s → 100% lỗi; hàng đợi không giới hạn tiếp tục phình
```

**Sự cố phụ (commonPool):** `CompletableFuture.runAsync(task)` không truyền executor → `ForkJoinPool.commonPool()` (parallelism = CPU − 1 = 11). Job `audit-export` đẩy lời gọi chặn 2s vào đó → mọi worker của commonPool ngồi chờ I/O → `parallelStream()` của `loyalty` (cũng dùng commonPool) chỉ còn thread gọi tự làm. Lab: `63ms → 322ms`; chuyển audit sang executor riêng: `61ms`.

## 4. Fix

**Hotfix:** tăng `quote-worker` lên (ví dụ 64) **chỉ** đẩy ngưỡng lên — vẫn kẹt khi có ≥ 64 request đồng thời; đây chỉ là mua thời gian; thêm timeout vào `join` (`orTimeout(1, SECONDS)`) để kẹt chuyển thành lỗi nhanh, pool tự giải phóng.

**Proper fix:** tách pool theo vai trò (bulkhead) — việc con chạy trên `quote-io`, không bao giờ trên pool của cha (lab `buildQuoteBulkhead`):

```java
CompletableFuture<Integer> base  = supplyAsync(() -> basePrice(id), ioPool).orTimeout(500, MILLISECONDS);
CompletableFuture<Integer> promo = supplyAsync(() -> promotion(id), ioPool).orTimeout(500, MILLISECONDS);
CompletableFuture<Integer> ship  = supplyAsync(() -> shipping(id),  ioPool).orTimeout(500, MILLISECONDS);
return base.thenCombine(promo, (b, p) -> b - p).thenCombine(ship, Integer::sum);   // không join trong pool
```

Các lựa chọn khác:
- **Không chặn trong pool:** controller trả `CompletableFuture` (Spring MVC hỗ trợ trả `CompletableFuture`/`DeferredResult`) thay vì `join()` trên thread pool.
- **Virtual threads** (JDK 21): mỗi request một virtual thread, việc con cũng là virtual thread → không có pool cố định để cạn ([CD-03](../../../01-software-engineering/concept-decisions/virtual-vs-platform-threads.md)); vẫn cần giới hạn downstream (Semaphore).
- **commonPool:** luôn truyền executor cho `supplyAsync/runAsync` khi task có I/O; cấm I/O trong `parallelStream`.

## 5. Prevention

- **Quy tắc:** không bao giờ `join()/get()` một future được submit vào **cùng** pool từ một thread của pool đó. Không dùng `supplyAsync` không có executor cho I/O. (Có thể kiểm bằng ArchUnit/Error Prone rule tùy chỉnh; Sonar có rule cho `runAsync` không truyền executor ở một số bộ quy tắc.)
- **Test tải đồng thời ≥ kích thước pool** (như `StarvationIncidentTest`) — test 1–2 request đồng thời không bao giờ thấy lỗi này.
- **Metric/alert:** `executor.active == executor.pool.max` **và** `executor.completed` rate = 0 trong 1 phút → kẹt; `executor.queued` tăng liên tục.
- **Hàng đợi có giới hạn** + chính sách từ chối (`AbortPolicy`/trả 503) thay vì hàng đợi vô hạn che giấu sự cố.
- **Timeout ở mọi `join`/`get`** (`orTimeout`, `get(timeout)`).

## 6. Bài học hệ thống

- "Song song hóa để nhanh hơn" đã đổi một hệ thống *chậm có giới hạn* thành một hệ thống *nhanh nhưng có thể kẹt hoàn toàn* dưới tải.
- CPU thấp + 100% timeout + downstream rảnh = **chờ**, không phải **làm**. Thread dump là công cụ đầu tiên ([CONC-10](../../../01-software-engineering/concurrency/10-thread-dump-analysis/README.md)).
- Pool dùng chung (commonPool) là tài nguyên toàn cục: một module chặn nó làm chậm module không liên quan.
- Lý thuyết: [CONC-04](../../../01-software-engineering/concurrency/04-thread-pool-internals/README.md), [CONC-05](../../../01-software-engineering/concurrency/05-completablefuture/README.md), [CONC-08](../../../01-software-engineering/concurrency/08-virtual-threads/README.md).

</details>
