# INC-07 · Phân tích & Đáp án — Memory leak trên heap

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 35 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Root Cause (Nguyên nhân gốc)

Sự cố `OutOfMemoryError: Java heap space` xuất phát từ **2 lỗi rò rỉ bộ nhớ đồng thời** bên trong [`OrderDispatchEngine.java`](./lab/src/main/java/lab/incident/heapleak/OrderDispatchEngine.java):

1. **Unbounded Cache (`unboundedCache`):** `ConcurrentHashMap<String, OrderSnapshot>` lưu toàn bộ snapshot (`byte[64 KB]` mỗi đơn) vĩnh viễn theo `orderId` mới mỗi request mà **không có giới hạn kích thước (`maximumSize`) hay thời gian sống (TTL)**.
2. **Event Listener Leak (`eventBus.subscribe` quên `unsubscribe`):** Mỗi request tạo một `OrderEventBus.OrderListener` lambda giữ tham chiếu ngầm tới mảng `exportBuffer` (`byte[32 KB]`) rồi đăng ký vào singleton `OrderEventBus` (`CopyOnWriteArrayList`), nhưng **không gọi `eventBus.unsubscribe(requestListener)` trong khối `finally`** — khiến toàn bộ listener và `32 KB` buffer sống mãi suốt đời JVM (chưa kể làm `publish()` chậm dần theo $O(N)$!).

---

## 2. Causal Chain & Bằng chứng

```text
Mỗi request tới OrderDispatchEngine.processOrderRequest():
  ├─► (1) unboundedCache.put(orderId, OrderSnapshot[64 KB]) -> không bao giờ xóa
  └─► (2) eventBus.subscribe(lambda capturing byte[32 KB])   -> quên unsubscribe trong finally
        ▼
  ~96 KB live objects bị neo chặt vào GC Root sau mỗi request
        ▼
  G1 Evacuation Pause không thu hồi được Old Gen:
  21M -> 33M -> 41M -> 51M -> 56M -> 61M (trên -Xmx64m)
        ▼
  G1 Evacuation Failure + Pause Full liên tục (gc-oom.log)
        ▼
  java.lang.OutOfMemoryError: Java heap space tại request ~630!
```

**Bằng chứng đối chiếu:**
- Trong [evidence/gc-oom.log](./evidence/gc-oom.log): lượng live heap sau `Pause Remark` & `Pause Full` tăng tịnh tiến tới `61M/64M`, xuất hiện `(Evacuation Failure)` rồi sập.
- Trong [evidence/class-histogram.txt](./evidence/class-histogram.txt) chụp giữa chừng (lúc ~`324` request):
  - `[B` (`byte[]`): `6,674` instances = **`32.1 MB`**
  - `OrderDispatchEngine$$Lambda`: **`324` instances** (1:1 với số request đã chạy!)
  - `OrderDispatchEngine$OrderSnapshot`: **`324` instances** (1:1 với số request đã chạy!)

---

## 3. Fix (Hotfix + Proper Fix)

### Immediate Mitigation (Hotfix)
- Rollback bản `v2.14.0` hoặc giới hạn tạm thời bằng restart theo lịch nếu chưa có bản vá; thu nhỏ payload snapshot không lưu nguyên `byte[]` nặng vào map.

### Proper Fix
Xem bản sửa trong [`OrderDispatchEngine.java`](./lab/src/main/java/lab/incident/heapleak/OrderDispatchEngine.java) (`--mode=fixed`) và mẫu độc lập [`lab/fixed/BoundedOrderRegistryFixed.java`](./lab/fixed/BoundedOrderRegistryFixed.java):
1. **Đặt trần cứng cho mọi cache in-memory:**
   - Trên Java 21: dùng **Caffeine** (`maximumSize` / `maximumWeight` + `expireAfterWrite`), xem [DSA-06](../../../00-foundations/dsa/06-lru-cache/README.md).
   - Trên Java 7 / không phụ thuộc thư viện ngoài: dùng bounded `LinkedHashMap` (`removeEldestEntry`) bọc đồng bộ (hoặc Guava `CacheBuilder`).
2. **Luôn gỡ Listener trong `finally` (hoặc tránh đăng ký listener theo từng request!):**
   ```java
   eventBus.subscribe(requestListener);
   try {
       eventBus.publish(orderId);
   } finally {
       eventBus.unsubscribe(requestListener); // BẮT BUỘC trong finally!
   }
   ```
   *(Thiết kế tốt hơn: Không tạo listener theo từng HTTP request vào singleton EventBus — hãy đăng ký 1 listener singleton duy nhất và truyền dữ liệu qua tham số hoặc `CompletableFuture` cục bộ!)*

**Kiểm chứng sau sửa (`--mode=fixed -Xmx64m`):**
- Chạy `3.000` requests liên tiếp (gấp ~`5×` ngưỡng crash cũ): `usedHeap` dao động ổn định **`8–39 MB / 64 MB`** và quay về `8–12 MB` mỗi đợt Young GC (`Completed all 3000 requests cleanly | mode=fixed`).

---

## 4. Prevention (Phòng ngừa tái diễn)

| Hạng mục | Hành động cụ thể |
| :--- | :--- |
| **Test tự động** | Thêm test như [`HeapLeakIncidentTest`](./lab/src/test/java/lab/incident/heapleak/HeapLeakIncidentTest.java) khẳng định `cachedEntriesCount() <= max` và `activeListenerCount() == 0` sau hàng nghìn request. |
| **Code Review Guardrail** | Cấm tuyệt đối `static final Map` / singleton `List` không có cơ chế eviction hoặc `remove()` đối xứng trong `finally`. |
| **JVM Flag Production** | Bắt buộc bật `-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/dumps/ -XX:+ExitOnOutOfMemoryError` để luôn có `.hprof` hậu kiểm thay vì đoán mò. |
| **Alerting** | Cảnh báo trên **heap live usage sau Full/Mixed GC (`jvm_memory_used_bytes` hậu GC) > 75% liên tục 15 phút**, không chỉ alert khi sắp chạm 99%! |

---

## 5. Kiến thức liên quan
- [JVM-09 · Heap dump, Eclipse MAT, JFR](../../../01-software-engineering/java-jvm/09-heap-dump-mat-jfr/README.md)
- [DSA-06 · LRU Cache](../../../00-foundations/dsa/06-lru-cache/README.md)

</details>

