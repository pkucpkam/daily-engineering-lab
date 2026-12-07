# INC-05 · Gợi ý điều tra (Hints)

> Mở từng tầng một.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

`active = 8 = maxPoolSize`, `queued` tăng, `completed = 0/s`, CPU ≈ 0: tất cả thread đều **chờ**, không ai làm việc. Không phải chậm — là **kẹt**. Chờ ai mà ai đó không bao giờ chạy?
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

Thread dump: cả 8 `quote-worker` ở `CompletableFuture.join` trong `buildQuote`. `join` chờ các future con — các future con được `supplyAsync(..., quotePool)` vào **pool nào**? Chúng đang ở đâu nếu cả 8 thread của pool đó đều đang chờ?
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

Task cha (controller, chạy trên `quote-worker`) đẩy 3 task con vào **cùng** `quote-worker` rồi `join()`. Khi số task cha đồng thời ≥ 8, mọi thread là cha đang chờ, task con nằm trong hàng đợi phía sau → không bao giờ chạy (deadlock do cạn tài nguyên). Dưới ngưỡng: cha chiếm k thread, con chạy trên 8−k thread còn lại → chỉ chậm. Phụ: `runAsync` không truyền executor → `ForkJoinPool.commonPool()` (11 thread) bị chiếm bởi lời gọi chặn 2s → `parallelStream` (cũng dùng commonPool) chỉ còn thread gọi tự chạy.
</details>
