# INC-08 · Phân tích & Đáp án — OOM Metaspace sau nhiều lần redeploy

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 35 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Root Cause (Nguyên nhân gốc)

Sự cố `java.lang.OutOfMemoryError: Metaspace` xảy ra do **ClassLoader Leak** gây ra bởi **`ThreadLocal` không được `.remove()` trên persistent thread pool của App Server**:

- Bên trong [`WarBillingBundle.java`](./lab/src/main/java/lab/incident/metaspace/warapp/WarBillingBundle.java) (đại diện cho các class nằm trong file `.war`, được nạp riêng bởi từng `ChildFirstWarClassLoader` ở mỗi lần deploy), có khai báo:
  `private static final ThreadLocal<WarBillingBundle> CURRENT_CONTEXT = new ThreadLocal<>();`
- Các worker thread của App Server (`http-worker-1..4` trong [`WarContainerSimulator.java`](./lab/src/main/java/lab/incident/metaspace/WarContainerSimulator.java)) được tạo một lần bởi Container ClassLoader và **tái sử dụng suốt vòng đời JVM** (không bị hủy khi undeploy WAR).
- Khi xử lý request ở chế độ `buggy`, `CURRENT_CONTEXT.set(this)` lưu `WarBillingBundle` vào `Thread.threadLocals` (`ThreadLocalMap.Entry.value` là **Strong Reference**!), nhưng **bỏ quên `CURRENT_CONTEXT.remove()` trong khối `finally`**.
- Tạo thành vòng giữ mạnh bất tử từ GC Root (`http-worker` Thread):
  `Thread` $\to$ `ThreadLocalMap` $\to$ `Entry.value (WarBillingBundle v_k)` $\to$ `Class<WarBillingBundle v_k>` $\to$ `static CURRENT_CONTEXT` & `ChildFirstWarClassLoader v_k` $\to$ toàn bộ `11` class (`Step01..Step10`) của bản WAR cũ **không bao giờ được unload**!

---

## 2. Causal Chain & Bằng chứng

```text
Mỗi lần redeploy WAR:
  ChildFirstWarClassLoader mới nạp WarBillingBundle + 10 inner classes (11 classes)
        ▼
  http-worker-1..4 chạy request -> CURRENT_CONTEXT.set(bundle) -> quên .remove()!
        ▼
  Undeploy / warCl.close(): WarBillingBundle cũ vẫn bị neo qua ThreadLocalMap.Entry.value
        ▼
  GC không thể unload ClassLoader cũ (unloadedClasses đứng im tại 96 qua 800 deploys!)
  Metaspace tăng tuyến tính ~1.9 MB / 100 deploys (3.60 -> 5.53 -> ... -> 16.85 MB)
        ▼
  Chạm trần -XX:MaxMetaspaceSize=20m tại ~850 redeploys (GC(80) thu hồi được 0 KB)
        ▼
  java.lang.OutOfMemoryError: Metaspace!
```

**Bằng chứng đối chiếu:**
- [evidence/metaspace-oom.log](./evidence/metaspace-oom.log): `unloaded` đóng băng ở `96`, Metaspace tăng đều tới `17923K(20480K)` rồi xuất hiện `Metaspace (data) allocation failed ... MaxMetaspaceSize: 20.00 MB` và `java.lang.OutOfMemoryError: Metaspace`.
- [evidence/vm-metaspace.txt](./evidence/vm-metaspace.txt):
  - `Total Usage - 178 loaders, 2444 classes` dù app chỉ cần vài chục class đang hoạt động.
  - `GC.class_histogram`: `java.lang.Class` vọt lên `2,549` instances (`#2`) và `java.lang.ThreadLocal$ThreadLocalMap$Entry` là `468` instances (`#18`) trong khi Java Heap chỉ vỏn vẹn ~`1 MB`.

---

## 3. Fix (Hotfix + Proper Fix)

### Immediate Mitigation (Hotfix trên App Server)
- **Không** hot-redeploy trực tiếp nhiều lần trên JVM production đang chạy (đặc biệt trên **JBoss AS 7.1.1 / Java 7** có PermGen giới hạn nhỏ ~`256 MB`); luôn thực hiện **rolling restart sạch tiến trình JVM** khi release bản mới.
- Đặt cầu chì `-XX:MaxMetaspaceSize=256m` (hoặc `-XX:MaxPermSize=256m` trên Java 7) kết hợp `-XX:+HeapDumpOnOutOfMemoryError` để tránh app ăn cạn native memory làm Linux OOM Killer bắn chết container.

### Proper Fix
Xem bản sửa trong [`WarBillingBundle.java`](./lab/src/main/java/lab/incident/metaspace/warapp/WarBillingBundle.java) (`--mode=fixed`) và mẫu độc lập [`lab/fixed/CleanContextFilterFixed.java`](./lab/fixed/CleanContextFilterFixed.java):
1. **Luôn dọn `ThreadLocal` trong `finally` tại ranh giới Servlet Filter / Thread Pool Task:**
   ```java
   CURRENT_CONTEXT.set(context);
   try {
       // xử lý request
   } finally {
       CURRENT_CONTEXT.remove(); // Giải phóng Entry khỏi ThreadLocalMap của worker thread!
   }
   ```
2. **Tổng rà soát 3 nguồn ClassLoader Leak phổ biến khác trên JBoss/Tomcat:**
   - Đặt JDBC driver (`ojdbc`, `postgresql`) làm **Server-level Module / Datasource**, không đóng gói trong `WAR/WEB-INF/lib` (tránh `java.sql.DriverManager` Bootstrap ClassLoader giữ Driver của WAR).
   - Trong `ServletContextListener.contextDestroyed()`, gọi `shutdown()` cho mọi `ExecutorService` / `Timer` do WAR tự tạo và gỡ đăng ký JMX MBean / ShutdownHook.

**Kiểm chứng sau sửa (`--mode=fixed`, `-XX:MaxMetaspaceSize=20m`, `1.500` redeploys):**
- `deploy= 100 | metaspaceUsed= 1.76 MB | totalLoaded= 2290 | unloaded= 1175`
- `deploy=1500 | metaspaceUsed= 1.92 MB | totalLoaded=17694 | unloaded=16586` (Metaspace ổn định phẳng lặng ở `~1.92 MB`, unload sạch **16,586** classes!).

---

## 4. Prevention (Phòng ngừa tái diễn)

| Hạng mục | Hành động cụ thể |
| :--- | :--- |
| **Test tự động** | Thêm test như [`MetaspaceLeakIncidentTest`](./lab/src/test/java/lab/incident/metaspace/MetaspaceLeakIncidentTest.java) khẳng định `unloadedClasses` tăng tương xứng số deploy lặp lại. |
| **Code Review Guardrail** | Mọi `ThreadLocal.set(...)` bắt buộc nằm ngay trước khối `try { ... } finally { tl.remove(); }` (tránh bọc rải rác trong business logic). |
| **Deployment Policy** | Pipeline CI/CD restart container / JBoss instance mới thay vì hot-deploy `.war` đè lên JVM cũ (immutable infrastructure). |
| **Monitoring** | Theo dõi `jvm_memory_used_bytes{area="nonheap",id="Metaspace"}` và `jvm_classes_unloaded_total`; alert nếu Metaspace tăng đơn điệu vượt `75% MaxMetaspaceSize`. |

---

## 5. Kiến thức liên quan
- [JVM-10 · Metaspace & ClassLoader leak](../../../01-software-engineering/java-jvm/10-metaspace-classloader-leak/README.md)

</details>

