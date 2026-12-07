# CONC-08 · Bài tập — Virtual Threads vs Platform Threads

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm carrier/unmount, pinning (`synchronized`/JNI), `ThreadLocal` trap & giới hạn IO/CPU | 5 | 25' |
| 🟡 L2 — Apply | Chạy lab IO 2,000 req vs DB pool, bắt pinning trace & dùng `Semaphore` backpressure | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Nâng cấp JDK 21 làm treo hết request + OOM Heap vì `ThreadLocal` cũ | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao không được tạo `Executors.newFixedThreadPool(100, Thread.ofVirtual().factory())`?
Nêu 2 sai lầm kiến trúc khi áp tư duy "tái sử dụng pool" của Platform Threads lên Virtual Threads, và cho biết cách đúng để giới hạn số lượng truy cập đồng thời vào một dịch vụ bên ngoài yếu.

---

### E2. Tại sao nói "10.000 Virtual Threads gọi vào HikariCP pool 20 kết nối thì không nhanh hơn 20 Platform Threads"?
Giải thích đường đi của một Virtual Thread khi gọi `hikariDataSource.getConnection()`, và nguy cơ OOM hoặc timeout storm mới xuất hiện khi bỏ giới hạn thread pool của HTTP server.

---

### E3. Hai nguyên nhân gây Carrier Pinning trong JDK 21 & Cách sửa ngay
1. Chỉ ra **2 cấu trúc lập trình** khiến Virtual Thread trên JDK 21 không thể *unmount* khi gặp lệnh blocking (`socket.read` / `Thread.sleep`).
2. Viết lại mẫu sửa chuẩn cho khối `synchronized` đang chứa lời gọi JDBC/HTTP bên trong.

---

### E4. Sự khác nhau giữa `ThreadLocal` trên Platform Pool vs Virtual Threads
Giả sử mỗi request dùng `ThreadLocal<SimpleDateFormat>` hoặc `ThreadLocal<byte[65536]>`: tại sao hệ thống chạy `Tomcat Pool 200` suốt 5 năm tốn đúng ~13 MB ổn định, nhưng khi chuyển sang `Executors.newVirtualThreadPerTaskExecutor()` lại làm GC làm việc điên cuồng hoặc OOM?

---

### E5. Đúng hay Sai: "Dùng Virtual Threads tăng tốc gấp 10 lần thuật toán xử lý ảnh / mã hóa SHA-256"
Giải thích mối quan hệ giữa số lượng **OS Carrier Threads** mặc định với số nhân **CPU vật lý / logical** trên máy chủ.

---

## 🟡 L2 — Apply

### E6. Thực nghiệm IO-bound 2,000 Requests vs Bottleneck DB Pool = 20
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B exec:java` trong `./lab/` và đối chiếu kết quả phần `[1]` với phần `[2]`. Đừng quên xem cả hai cột `distinctThreads` và `threadLocals`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu kết quả phần `[1]` (`Platform Pool 200` = `432 ms` vs `Virtual Threads` = `59 ms`) với phần `[2]` (cả hai đều có `DB pool = 20`: `1,035 ms` vs `1,049 ms`). Giải thích sự biến mất của phép màu tốc độ ở phần `[2]`.
3. Quan sát cột `threadLocals` ở `[1]` (`200` vs `2,000`) và rút ra kết luận cho caching per-thread.

---

### E7. Tận mắt bắt Pinning Stack Trace bằng `-Djdk.tracePinnedThreads=short` & Quan sát Carrier Starvation
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `VirtualThreadBenchmarks.java` hàm `triggerSynchronizedPinningVsReentrantLock()` và `VtLabRunner.runForkedPinningProbe()`. Để ý xem nhánh `vt-reentrant` có xuất hiện trong output pinning của JVM hay không!

</details>

1. Đọc dòng output phần `[4]` của lab: giải thích ý nghĩa cụm **`VirtualThread[#21,vt-pinned]/runnable@ForkJoinPool-1-worker-1 reason:MONITOR ... <== monitors:1`**.
2. Tại sao ở bài kiểm chứng cuối phần `[4]`, `vt-victim` **không hề chạm vào bất kỳ khóa `synchronized` nào** nhưng vẫn bị trễ **`118 ms`** mới bắt đầu chạy được?

---

### E8. Thiết kế Virtual Thread Service có Backpressure (`Semaphore`) + Không Pinning
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [DbRateLimitedVirtualThreadService.java](./lab/solutions/DbRateLimitedVirtualThreadService.java). Nhớ đặt `acquire()`/`release()` với `try { ... } finally { dbPermit.release(); }` và dùng `ReentrantLock` thay cho `synchronized`.

</details>

Đọc và chạy `java .\solutions\DbRateLimitedVirtualThreadService.java`, kiểm chứng:
1. `200` Virtual Threads cùng chạy hàm `handleRequest`, tại mọi thời điểm có tối đa `20` tác vụ vào vùng DB (`Semaphore(20)`).
2. Thao tác tăng biến `auditedCount` dùng `ReentrantLock` không gây pinning ngay cả nếu sau này nhét thêm thao tác I/O vào bên trong.

---

## 🔴 L3 — Deep

### E9. Ticket Production: Sau khi bật `spring.threads.virtual.enabled=true` trên JDK 21, API thỉnh thoảng đứng hình toàn bộ & Heap phình tới 8GB OOM
Một hệ thống thương mại điện tử nâng cấp từ Java 17 (Tomcat `maxThreads=200`) lên **Java 21 bật Virtual Threads** và gặp ngay 2 sự cố trong ngày đầu tiên:

**Triệu chứng 1 (Đứng hình toàn cụm API mỗi khi gọi đối tác thanh toán cũ):**
Một lớp `LegacyPaymentClient` viết từ thời Java 7 dùng mẫu:
```java
public synchronized Receipt charge(PaymentRequest req) { // <-- synchronized method!
    return soapSocketClient.postAndWait(req); // Chậm 2.5 giây khi đối tác lag!
}
```
Khi có chỉ `16` user bấm thanh toán cùng lúc (trên server 16 vCPU), **toàn bộ các endpoint không liên quan (`/products`, `/health`) chạy trên Virtual Threads cũng đột nhiên treo đứng `2.5 giây`**!

**Triệu chứng 2 (RAM tăng từ 1.5 GB lên 8 GB OOM sau 2 giờ tải cao):**
Một filter bảo mật cũ giữ:
```java
private static final ThreadLocal<byte[]> CRYPTO_SCRATCH_BUFFER =
        ThreadLocal.withInitial(() -> new byte[128 * 1024]); // 128 KB buffer mỗi thread!
```

**Yêu cầu:**
1. Giải thích vì sao chỉ **`16` request thanh toán chậm** (trong khi server có thể mở hàng triệu VT!) lại đánh sập toàn bộ các endpoint khác trên server 16 vCPU. Nêu rõ **công cụ chẩn đoán** trên production JDK 21 để khẳng định giả thuyết và cách sửa mã nguồn.
2. Tính nhẩm mức RAM rò rỉ/phình thêm ở Triệu chứng 2 khi có `30,000` Virtual Threads đồng thời hoạt động so với Tomcat pool `200` threads cũ, và đề xuất 2 phương án thay thế `CRYPTO_SCRATCH_BUFFER`.
3. Phác thảo đoạn gọi song song 2 service (Inventory + Payment) dùng **`StructuredTaskScope.ShutdownOnFailure`** của JDK 21 để tự hủy nhánh còn lại ngay khi 1 nhánh fail.

<details><summary>💡 Hint</summary>

- **Triệu chứng 1:** `synchronized charge()` + blocking `postAndWait()` (2.5s) ghim chết hết **16/16 Carrier Threads** trên máy 16 vCPU! Chẩn đoán bằng **JFR `jdk.VirtualThreadPinned`** hoặc `-Djdk.tracePinnedThreads=short`. Sửa: đổi `synchronized` thành `ReentrantLock` (hoặc loại bỏ lock quanh HTTP call nếu mỗi request độc lập!).
- **Triệu chứng 2:** `200 * 128 KB ≈ 25 MB` vs `30,000 * 128 KB ≈ 3.75 GB` (chưa tính overhead header + giữ trong Heap!). Sửa: cấp phát buffer local (dùng xong GC Young Gen thu dọn ngay) hoặc dùng pool nhỏ `ConcurrentLinkedQueue<byte[]>` tối đa 64 phần tử!

</details>
