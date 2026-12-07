# CONC-06 · Bài tập — ConcurrentHashMap internals

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm kiến trúc J7 vs J8+, `computeIfAbsent`, `size()`, `null` & compound actions | 5 | 25' |
| 🟡 L2 — Apply | Benchmark CHM vs `synchronizedMap`, tái hiện Deadlock CHM & cài Single-Flight | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Treo toàn bộ Auth Cache vì gọi gRPC trong `computeIfAbsent` + Java 7 Lazy Cache Stampede | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao đoạn code kiểm tra-rồi-cộng bằng `ConcurrentHashMap` dưới đây vẫn bị mất số đếm?
```java
ConcurrentHashMap<String, Integer> hits = new ConcurrentHashMap<>();

void recordHit(String path) {
    Integer current = hits.get(path);
    if (current == null) {
        hits.put(path, 1);
    } else {
        hits.put(path, current + 1);
    }
}
```
1. Giải thích race condition khiến `10,000` request đồng thời vào `"/home"` chỉ ghi nhận còn `~4,200`!
2. Sửa lại gọn sạch bằng **1 dòng** dùng API chuẩn của CHM (Java 8+).

---

### E2. Tại sao CHM không cho phép `null`, còn `Collections.synchronizedMap(new HashMap<>())` thì có?
Lý giải chi tiết vì sao ngay cả khi giữ được tính nguyên tử của từng lệnh, việc CHM cho phép giá trị `null` vẫn phá vỡ ngữ nghĩa đa luồng cho người gọi `map.get(k)`.

---

### E3. Phân biệt cơ chế đếm của `ConcurrentHashMap.size()` ở Java 7 vs Java 8+
Tại sao ở Java 7, việc gọi `size()` liên tục trong lúc có nhiều thread ghi lại nặng nề hơn hẳn Java 8+, và tại sao Java 8+ khuyên dùng **`mappingCount()`** thay vì `size()`?

---

### E4. Vì sao `synchronizedMap` chậm hơn `ConcurrentHashMap` ngay cả khi 100% thao tác chỉ là `get()`?
Dựa vào cơ chế khóa bên trong của `Collections.synchronizedMap` so với lệnh đọc `tabAt()` của CHM, giải thích sự chênh lệch tốc độ **`168 ms` vs `52 ms`** ở workload `100% Read` trong lab.

---

### E5. Hai khóa `ReservationNode` trong `computeIfAbsent` — khi nào nổ `IllegalStateException`, khi nào Deadlock thật?
Phân biệt điều kiện xảy ra của:
- Lỗi **`IllegalStateException: Recursive update`** (trùng 1 thread)
- Và **Deadlock thật sự** chặn vô thời hạn ngay trên **JDK 21**.

---

## 🟡 L2 — Apply

### E6. Benchmark `ConcurrentHashMap` vs `Collections.synchronizedMap`
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B exec:java` trong `./lab/` và xem phần `[1]` của `ChmLabRunner.java`. Để ý sự khác biệt giữa `100% Read` và `90% Read / 10% Write`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Ghi lại số đo của `100% Read` và `90% Read / 10% Write` trên máy bạn; giải thích vì sao ngay cả khi thêm 10% write, **`ConcurrentHashMap` (`37 ms`)** vẫn bỏ xa **`synchronizedMap` (`189 ms`)** hơn 5 lần!

---

### E7. Tái hiện Recursive Update (`"Aa"` / `"BB"`) & Cross-Thread Cyclic Deadlock trên CHM
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `ChmBenchmarkAndPitfalls.java`, xem `reproduceSameThreadRecursiveComputeIfAbsent()` và `runCrossThreadDeadlockProbeInThisProcess()`. Để ý mã định danh đối tượng lock in ra từ `ThreadMXBean`: `ConcurrentHashMap$ReservationNode`.

</details>

1. Giải thích tại sao 2 chuỗi khác nhau `"Aa"` và `"BB"` lại va chạm ngay trong bài test `[2]`, còn nếu đổi `"BB"` thành `"ZZ"` (hash khác) ở 1 thread duy nhất thì có thể không ném lỗi!
2. Đọc output phần `[3]`: hai thread `chm-dl-1` và `chm-dl-2` đang ở trạng thái thread gì và đang cùng giành giữ đúng kiểu lock nội bộ nào của `ConcurrentHashMap`?

---

### E8. Cài đặt Single-Flight Async Cache (Không bao giờ gọi I/O trong bin lock của CHM)
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [SingleFlightCachePattern.java](./lab/solutions/SingleFlightCachePattern.java). Bí quyết: dùng `putIfAbsent(key, newPromise)` hoàn thành tức thì trong nanosecond rồi mới chạy `supplyAsync` ở ngoài; nhớ `cache.remove(key, newPromise)` khi bị lỗi để không đầu độc cache vĩnh viễn!

</details>

Viết class `SingleFlightCachePattern` đảm bảo:
1. `12` request tới cùng 1 tích tắc cùng hỏi key `"RATE-USD"` $\to$ **chỉ duy nhất `1` lần gọi downstream DB** được kích hoạt (`upstreamCalls == 1`), tất cả 12 caller đều nhận chung 1 `CompletableFuture`.
2. Nếu lần gọi DB đó ném exception, lời gọi thứ `13` sau đó **phải thử gọi lại DB được**, không bị kẹt trả lại `CompletableFuture` lỗi cũ mãi mãi!
3. Bin lock của `ConcurrentHashMap` **KHÔNG bao giờ bị giữ** trong suốt thời gian `40 ms` ngủ I/O.

---

## 🔴 L3 — Deep

### E9. Ticket Production: Hàng chục key vô tội đứng hình vì 1 API timeout trong `computeIfAbsent` & Bão Cache Stampede trên Java 7
Trong hệ thống có 2 module đang gặp nạn vào giờ cao điểm:

**Sự cố 1 (Auth Service — Java 17):**
Dev viết cache Token/Policy bằng `ConcurrentHashMap<String, Policy>`:
```java
Policy getPolicy(String tenantId) {
    return policyCache.computeIfAbsent(tenantId, id -> {
        if (!"default".equals(id)) {
            Policy base = policyCache.computeIfAbsent("default", k -> authGrpc.loadDefault()); // (A)
            return mergeWithCustom(base, authGrpc.loadTenant(id)); // (B) gọi mạng mất 5s khi gRPC lag!
        }
        return authGrpc.loadDefault();
    });
}
```
Khi gRPC server chậm `5 giây` cho đúng 1 tenant `"t-broken"`, kiểm tra thread dump thấy **hàng chục thread khác xử lý các tenant bình thường hoàn toàn khác (thậm chí không liên quan `"t-broken"`) lại bị `BLOCKED`** tại đúng dòng `ConcurrentHashMap.computeIfAbsent`!

**Sự cố 2 (Rate Table Legacy Cache — Java 7 / JBoss AS 7.1.1):**
Dev trên codebase Java 7 thấy thiếu `computeIfAbsent` nên tự viết:
```java
RateTable table = cache.get(currency);
if (table == null) {
    table = expensiveOracleQuery(currency); // Tốn 800ms CPU + DB!
    cache.putIfAbsent(currency, table);
}
```
Mỗi sáng 8:00 lúc `USD` hết hạn cache, có `100` request cùng ập tới khiến DB Oracle ăn **đủ `100` câu query nặng giống hệt nhau cùng một lúc** (*Cache Stampede*), làm treo connection pool!

**Yêu cầu:**
1. Giải thích đầy đủ **tất cả các rủi ro** nằm trong đoạn code Sự cố 1 (tại sao tenant khác bị `BLOCKED` chung bin + tại sao dòng `(A)` có thể gây `IllegalStateException` hoặc `Deadlock`!). Đề xuất cách thiết kế lại chuẩn xác cho Java 17.
2. Viết lại mẫu **Memoizer Cache chống Cache Stampede chạy được trên Java 7 thuần** cho Sự cố 2 (dùng `ConcurrentHashMap<String, FutureTask<RateTable>>` + xử lý đúng khi query Oracle bị lỗi / `CancellationException`).

<details><summary>💡 Hint</summary>

- **Sự cố 1:** Thứ nhất, hai chuỗi `tenantId` khác nhau có cùng bucket index `(hash & (table.length - 1))` dùng chung **1 bin lock** $\to$ gRPC `5s` ở dòng `(B)` khóa chết mọi tenant chung bucket đó! Thứ hai, dòng `(A)` gọi `computeIfAbsent("default")` lồng bên trong `computeIfAbsent(tenantId)` $\to$ nếu `"default"` và `tenantId` rơi vào cùng bin (hoặc 2 thread gọi lồng chéo) sẽ nổ `IllegalStateException: Recursive update` hoặc Deadlock! Cách sửa: dùng `SingleFlight` (`CompletableFuture`) hoặc **Caffeine `AsyncLoadingCache` / `Cache`**!
- **Sự cố 2 (Java 7):** Bọc công việc query vào `FutureTask<RateTable>`, dùng `cache.putIfAbsent(currency, newTask)` — chỉ thread nào nhận lại `null` mới gọi `newTask.run()`; trong `catch (ExecutionException/CancellationException)`, gọi `cache.remove(currency, newTask)`!

</details>
