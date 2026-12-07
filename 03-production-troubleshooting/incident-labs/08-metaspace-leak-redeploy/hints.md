# INC-08 · Gợi ý điều tra (Hints)

> Mở từng tầng một. Thử kiểm chứng lại trên lab trước khi mở tầng kế tiếp.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

1. Mở [evidence/metaspace-oom.log](./evidence/metaspace-oom.log): để ý 2 chỉ số rất bất thường:
   - `metaspaceUsed` tăng đều đúng **`~1.9 MB` mỗi 100 redeploys** (`3.60 MB -> 5.53 MB -> 7.46 MB -> ... -> 16.85 MB`).
   - Số `unloaded` **đứng im hoàn toàn tại `96`** trong suốt `800` lần deploy mặc dù bản WAR cũ đã đóng (`try (ChildFirstWarClassLoader warCl = ...)`).
2. Khi `MaxMetaspaceSize = 20.00 MB`, ngay cả sau khi chạy `System.gc()` và `GC(98) Metaspace`, `17923K -> 17909K` (gần như **0 KB** metadata được giải phóng!).
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và nhìn cái gì trong `vm-metaspace.txt`?</summary>

1. Xem [evidence/vm-metaspace.txt](./evidence/vm-metaspace.txt):
   - Dòng đầu `VM.metaspace`: **`Total Usage - 178 loaders, 2444 classes`** — hàng trăm `ClassLoader` cũ vẫn sống!
   - Trong bảng `GC.class_histogram`: Heap chỉ có `311 KB` byte array (`#1`), cực kỳ trống, **NHƯNG** nhìn xuống dòng **`#2`** và **`#18`**:
     - `java.lang.Class`: **`2,549` instances**
     - `java.lang.ThreadLocal$ThreadLocalMap$Entry`: **`468` instances**!
2. Theo quy tắc class unloading của JVM, một `ClassLoader` chỉ được giải phóng khi **không còn instance nào, không còn `Class<?>` nào, và không còn đường GC Root nào trỏ tới chính `ClassLoader` đó**. Cái gì đang neo giữ các `ClassLoader` từ worker thread pool của app server?
</details>

---

<details><summary>🎯 Hint 3 — Vị trí chính xác của Root Cause trong code</summary>

Mở `WarContainerSimulator.java` và `WarBillingBundle.java`:
1. `WarContainerSimulator` có một thread pool server **`http-worker-1..4`** sống từ lúc start server đến lúc tắt JVM (không bao giờ chết giữa các lần redeploy!).
2. Trong `WarBillingBundle.java` (class thuộc mỗi bản WAR được nạp riêng bởi `ChildFirstWarClassLoader`), có biến **`private static final ThreadLocal<WarBillingBundle> CURRENT_CONTEXT = new ThreadLocal<>();`**.
3. Khi xử lý request trên `http-worker-*`, `WarBillingBundle.apply()` gọi `CURRENT_CONTEXT.set(this)` nhưng **chỉ gọi `CURRENT_CONTEXT.remove()` khi `cleanAfterRequest == true`**!
4. Vì vậy trên mỗi worker thread, `Thread.threadLocals` (`ThreadLocalMap.Entry`) giữ **Strong Reference** tới `value = WarBillingBundle instance` $\to$ `.getClass()` $\to$ `ChildFirstWarClassLoader` cũ $\to$ toàn bộ `11` class của bản WAR cũ không thể unload!
</details>

