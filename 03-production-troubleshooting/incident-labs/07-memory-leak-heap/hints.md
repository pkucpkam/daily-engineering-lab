# INC-07 · Gợi ý điều tra (Hints)

> Mở từng tầng một. Thử kiểm chứng lại trên lab trước khi mở tầng kế tiếp.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

1. Mở [evidence/gc-oom.log](./evidence/gc-oom.log): nhìn vào phần **sau mũi tên `->`** của các dòng `Pause Young` và `Pause Full (G1 Compaction Pause)`:
   `22M->21M(64M)` $\to$ `33M->33M(64M)` $\to$ `41M->41M(64M)` $\to$ `51M->51M(64M)` $\to$ `63M->61M(64M)`.
2. Dung lượng **sau GC (live set)** tăng tuyến tính theo số request dù mỗi request đã kết thúc từ lâu. Điều này loại trừ giả thuyết traffic đột biến nhất thời (spike) và khẳng định 100% có **tham chiếu giữ sống từ GC Root** tăng theo từng request!
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

1. Xem [evidence/class-histogram.txt](./evidence/class-histogram.txt) (hoặc mở file `.hprof` tạo bởi `-XX:+HeapDumpOnOutOfMemoryError` bằng Eclipse MAT -> **Dominator Tree** / **Histogram**):
   - Đứng `#1` là `[B` (`byte[]`) chiếm `32.1 MB` sau mới `~324` requests (`~99 KB/request`).
   - Nhưng hãy nhìn xuống dòng **`#8`**, **`#18`** và **`#19`** trong histogram:
     - `java.util.concurrent.ConcurrentHashMap$Node` (`1,589` instances)
     - `OrderDispatchEngine$$Lambda` (**`324` instances** — khớp đúng với số request đã chạy!)
     - `OrderDispatchEngine$OrderSnapshot` (**`324` instances** — cũng khớp đúng số request đã chạy!)
2. Tại sao cả `OrderSnapshot` lẫn `OrderDispatchEngine$$Lambda` đều có **đúng `324` bản sống sót** sau khi request đã xong?
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

Kiểm tra `OrderDispatchEngine.java` và `OrderEventBus.java` theo đúng 2 nhánh GC Root lộ ra trong Dominator Tree (`Path to GC Roots -> exclude weak/soft`):
1. **Nhánh 1 (Cache không giới hạn):** `OrderDispatchEngine.unboundedCache` (`ConcurrentHashMap`) chỉ gọi `.put(orderId, snapshot)` (giữ `byte[64 KB]`) mà **không có cơ chế eviction (`maxEntries` / TTL)**!
2. **Nhánh 2 (Listener không gỡ):** Trong `processOrderRequest()`, lambda `requestListener` (đang capture mảng `exportBuffer = new byte[32 KB]` trong closure!) được truyền vào `eventBus.subscribe(requestListener)` nhưng **khối `finally` không hề gọi `eventBus.unsubscribe(requestListener)`** khi `boundedMode == false`!

Cả `2` nhánh cộng lại làm rò rỉ **`64 KB + 32 KB ≈ 96 KB` mỗi request**!
</details>

