# CONC-01 · Bài tập — Java Memory Model & happens-before

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc visibility, JIT hoisting, happens-before, DCL & safe publication | 5 | 20' |
| 🟡 L2 — Apply | Chạy lab visibility `while (!stop)`, sửa `this` escape & cài Safe Snapshot Publisher | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: JBoss service treo khi shutdown & NPE ngẫu nhiên ở DCL Cache | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao thêm `System.out.println` vào `while (!plainStop)` tự dưng lại làm vòng lặp thoát được?
Một dev chạy `while (!plainStop) { counter++; }` thì bị treo vĩnh viễn dù main thread đã đặt `plainStop = true`. Khi dev thêm `System.out.println(counter)` để debug bên trong vòng lặp, vòng lặp bỗng dưng thoát bình thường! Giải thích **2 cơ chế** gây ra sự khác biệt này.

---

### E2. Truy vết `happens-before` (Piggybacking)
Cho đoạn code sau với `ready` là **`volatile boolean`**, còn `payload` là **`int` thường (KHÔNG `volatile`)**:
```java
// Thread A:
payload = 999;          // (1)
ready = true;           // (2)

// Thread B:
if (ready) {            // (3) đọc thấy true
    print(payload);     // (4) có CHẮC CHẮN in ra 999 không?
}
```
Dùng các quy tắc **happens-before** trong JLS §17.4.5 để chứng minh tại sao `(4)` **luôn** in ra `999`, và điều gì xảy ra nếu Thread A đổi thứ tự `(2)` lên trước `(1)`.

---

### E3. Phân tích lỗi trong Double-Checked Locking thiếu `volatile`
Liệt kê `3` bước mà JVM/CPU thực hiện cho câu lệnh `instance = new Singleton();`, và vẽ lại kịch bản cụ thể khiến Thread B nhận được một `Singleton` có trường `int maxConnections == 0` thay vì `50` nếu `instance` không có `volatile`.

---

### E4. Đúng hay Sai + giải thích: "Khai báo `volatile Map<String, User> users = new HashMap<>()` giúp `users.put(k, v)` an toàn cho nhiều thread"
Phân tích sự khác biệt giữa **an toàn trên tham chiếu `users`** và **an toàn trên dữ liệu bên trong `HashMap`**.

---

### E5. Bẫy `this` escape trong Constructor
Đoạn code dưới đây có **1 lỗ hổng Safe Publication nghiêm trọng** dù trường `taxRate` đã được khai báo `final` — hãy chỉ ra lỗ hổng đó và sửa lại:
```java
public class TaxCalculator {
    private final int taxRate;

    public TaxCalculator(EventSource source) {
        source.registerListener(e -> System.out.println(this.taxRate));
        this.taxRate = 10;
    }
}
```

---

## 🟡 L2 — Apply

### E6. Tái hiện Visibility Bug `while (!plainStop)` & Kiểm chứng `volatile`
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `VisibilityStopLoopDemo.java`, `ReorderingDemo.java`, và `SafePublicationPatterns.java`.
**Yêu cầu:**
1. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
2. Quan sát kết quả `PLAIN_STOP_EXITED=false` vs `VOLATILE_STOP_EXITED=true` và giải thích vì sao `VisibilityStopLoopDemo` chạy dưới chế độ JVM `-server` (mặc định của JDK 21) luôn tái hiện được lỗi treo.
3. Chạy thử thêm cờ `-Xint` (chế độ interpreter tắt JIT) trên `VisibilityStopLoopDemo plain` để đối chứng!
   ```powershell
   mvn -o -q compile
   java -Xint -cp target\classes lab.concurrency.jmm.VisibilityStopLoopDemo plain
   ```

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `3/3` tests.
- [ ] Chứng minh thực nghiệm: với JIT bật mặc định thì `PLAIN_STOP_EXITED=false`, còn khi tắt JIT (`-Xint`) thì `PLAIN_STOP_EXITED=true` (khẳng định thủ phạm chính là **JIT C2 hoisting**!).

<details><summary>💡 Hint</summary>

Ở chế độ `-Xint`, JVM chỉ thông dịch bytecode mà không biên dịch mã máy nóng bằng JIT C2 nên lệnh đọc trường `plainStop` không bị hoist lên thanh ghi — vòng lặp thấy ngay `plainStop = true`! Điều này giải thích tại sao lỗi visibility thường chỉ lộ diện khi app chạy tải thật lâu trên production!
</details>

---

### E7. Xây dựng `SafeConfigSnapshotPublisher` (Atomic Snapshot Swap bằng `volatile` + Immutable Map)
**Bối cảnh:** Hệ thống cần đọc bảng cấu hình giá cước ở tần suất `50.000 req/s` và thỉnh thoảng reload toàn bộ bảng giá từ DB mỗi 5 phút mà **không** muốn khóa `synchronized` trên đường đọc.
**Yêu cầu:**
1. Tự cài lớp `ImmutablePricingTable` (tất cả field `private final`, dùng defensive copy + `Collections.unmodifiableMap`) và `SafeConfigSnapshotPublisher` giữ tham chiếu `private volatile ImmutablePricingTable current`.
2. So sánh với lời giải chuẩn tại `lab/solutions/SafeConfigSnapshotPublisher.java` và chạy `java solutions\SafeConfigSnapshotPublisher.java`.

**Tiêu chí hoàn thành:**
- [ ] Đường đọc `quote(tier)` hoàn toàn lock-free, không bao giờ nhìn thấy bảng giá đang bị sửa nửa chừng hoặc bị `ConcurrentModificationException`.

<details><summary>💡 Hint</summary>

Kỹ thuật này gọi là **Immutable Snapshot + Volatile Reference** (Copy-On-Write cấp cấu hình): thread reload tạo hẳn 1 `ImmutablePricingTable` mới hoàn chỉnh (khởi tạo xong tất cả `final` fields), rồi thực hiện duy nhất `this.current = newSnapshot;` (volatile write $\implies$ happens-before tới mọi volatile read sau đó!).
</details>

---

### E8. Sửa `BrokenDclRegistry` bằng cả 2 cách: `volatile` DCL và Holder Idiom
**Bối cảnh:** Trong codebase legacy có class registry nhận tham số `maxSize` khi khởi tạo lười (lazy), và một class khác không nhận tham số.
**Yêu cầu:**
1. Viết bản sửa cho trường hợp có tham số động dùng **Double-Checked Locking + `volatile` + biến local** (giải thích vì sao biến `local` giúp giảm số lần đọc `volatile` từ 2 xuống 1 khi đã khởi tạo).
2. Viết bản sửa cho trường hợp không tham số dùng **Initialization-on-demand Holder Idiom** và giải thích cơ chế nào trong JVM Spec đảm bảo tính thread-safe của Holder mà không cần `synchronized` hay `volatile` tường minh.

**Tiêu chí hoàn thành:**
- [ ] Phân biệt rõ khi nào dùng `volatile` DCL vs khi nào ưu tiên Holder Idiom.

<details><summary>💡 Hint</summary>

Theo JVM Spec §12.4.2 (*Detailed Initialization Procedure*), khi một class được khởi tạo lần đầu (`Holder.class` lúc gọi `Holder.INSTANCE`), JVM dùng một khóa khởi tạo nội bộ đảm bảo chỉ 1 thread thực thi khối `<clinit>` và tự động tạo rào cản happens-before cho mọi thread đọc `Holder.INSTANCE` về sau!
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: Worker Polling treo vĩnh viễn khi Shutdown & `NullPointerException` lúc Warm-up dưới tải cao
**Tình huống:**
> Một ứng dụng **Java 7 / JBoss AS 7.1.1** triển khai 2 thành phần mới trong bản release tối qua:
> 1. **Job đồng bộ hóa đơn nền (`InvoicePoller`):**
>    ```java
>    public class InvoicePoller implements Runnable {
>        private boolean shutdownRequested = false;
>        private long polls = 0;
>        public void stop() { this.shutdownRequested = true; }
>        @Override public void run() {
>            while (!shutdownRequested) {
>                if (hasFastWorkInMemory()) { polls++; } // chạy non-blocking rất nhanh khi queue rỗng
>            }
>        }
>    }
>    ```
>    Khi quản trị viên stop ứng dụng trên JBoss, `stop()` đã được gọi nhưng thread `InvoicePoller` **vẫn quay 100% 1 core CPU mãi mãi**, khiến JBoss treo khi undeploy buộc phải `kill -9`!
> 2. **Singleton `GeoIpLookupService` dùng DCL không `volatile`:**
>    ```java
>    public class GeoIpLookupService {
>        private static GeoIpLookupService instance; // quên volatile!
>        private Map<String, String> countryMap;     // cũng KHÔNG final!
>
>        private GeoIpLookupService() {
>            this.countryMap = loadFromDisk();
>        }
>        public static GeoIpLookupService getInstance() {
>            if (instance == null) {
>                synchronized (GeoIpLookupService.class) {
>                    if (instance == null) instance = new GeoIpLookupService();
>                }
>            }
>            return instance;
>        }
>        public String lookup(String ip) { return countryMap.get(ip); }
>    }
>    ```
>    Trong 100 mili-giây đầu tiên ngay khi server vừa mở nhận traffic (`2.000 req/s`), có **`3` request** văng **`NullPointerException` tại `countryMap.get(ip)`** dù `loadFromDisk()` trả về Map hợp lệ và 1 giây sau đó mọi thứ lại chạy bình thường!

**Yêu cầu:**
1. Giải thích **cơ chế JMM + JIT** gây ra cả 2 sự cố (`InvoicePoller` treo vĩnh viễn và `3` lỗi `NPE` duy nhất trong 100ms đầu).
2. Chỉ ra 2 lỗ hổng JMM riêng biệt bên trong `GeoIpLookupService` (tại sao thiếu **`volatile`** lẫn thiếu **`final`** đều góp phần gây ra NPE).
3. Viết lại code hoàn chỉnh tương thích **Java 7 / JBoss AS 7.1.1** cho cả hai lớp trên.

**Tiêu chí hoàn thành:**
- [ ] Giải thích chính xác JIT hoisting trong `InvoicePoller` và reordering 3 bước của `new GeoIpLookupService()`.
- [ ] Viết lại `InvoicePoller` dùng `volatile` (hoặc `AtomicBoolean`) + `interrupt()`, và `GeoIpLookupService` dùng `volatile` + `final` (hoặc Holder Idiom) + `unmodifiableMap`.

<details><summary>💡 Hint</summary>

Trong `GeoIpLookupService`, ngoài việc `instance` thiếu `volatile` khiến Thread B đọc thấy `instance != null` trước khi constructor chạy xong, trường `countryMap` lại **không khai báo `final`** nên không được hưởng bảo chứng khởi tạo trong JLS §17.5! Nếu dùng cả `private static volatile GeoIpLookupService instance` **LẪN** `private final Map<String, String> countryMap = Collections.unmodifiableMap(...)` (hoặc chuyển hẳn sang Holder Idiom), lỗi NPE sẽ triệt tiêu 100%.
</details>
