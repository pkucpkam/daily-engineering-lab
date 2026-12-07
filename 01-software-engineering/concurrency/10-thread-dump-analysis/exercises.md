# CONC-10 · Bài tập — Đọc Thread dump

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm trạng thái thread, lock owner `<0x...>`, HikariPool `WAITING` & 3 dumps | 5 | 25' |
| 🟡 L2 — Apply | Chạy lab chụp 3x `jcmd Thread.print`, bắt lock owner & chạy triage script | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Đọc 2 đoạn Thread Dump thật từ sự cố sập Web JBoss / Spring Boot & kê đơn chuẩn | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Giải mã đúng `RUNNABLE` tại `SocketInputStream.socketRead0` vs `Pattern$Branch.match`
Trong cùng một Thread Dump, có 2 thread cùng báo trạng thái `java.lang.Thread.State: RUNNABLE`:
- Thread A dừng ở `java.net.SocketInputStream.socketRead0(Native Method)`.
- Thread B dừng ở `java.util.regex.Pattern$Branch.match` qua cả 3 lần dump.

Phân biệt sự khác nhau về **tiêu thụ CPU thật trên OS** và nguyên nhân gốc giữa Thread A và Thread B.

---

### E2. Tại sao nhìn thấy `200` HTTP thread đều `WAITING` trên `HikariPool.getConnection()` lại KHÔNG NÊN tăng pool DB lên `200`?
Giải thích chuỗi nguyên nhân – hậu quả khi mở rộng `hikari.maximumPoolSize = 200` trong khi DB phía sau đang gặp truy vấn chậm hoặc deadlock câu lệnh SQL.

---

### E3. Từng bước truy tìm Lock Owner khi thấy `BLOCKED`
Khi gặp 45 thread mang trạng thái:
```text
java.lang.Thread.State: BLOCKED (on object monitor)
    at com.pay.WalletService.deduct(WalletService.java:88)
    - waiting to lock <0x000000071a904f20> (a com.pay.RateCache)
```
Hãy mô tả **đúng chuỗi thao tác** dùng Ctrl+F (hoặc `grep`) trên Thread Dump để tìm ra thủ phạm duy nhất đang chặn 45 thread này.

---

### E4. Quy tắc `3` Thread Dumps cách nhau `3–5 giây` và cách ghép với `top -H` trên Linux
1. Điều gì bạn **KHÔNG THỂ biết được** nếu chỉ chụp đúng 1 thread dump duy nhất?
2. Trên Linux, lệnh `top -H -p 1234` báo OS LWP thread `1245` đang ăn `99.8%` CPU. Làm sao tìm chính xác thread đó trong file output của `jstack 1234`?

---

### E5. Lấy Thread Dump trên Java 7 / JBoss AS 7.1.1 khi container KHÔNG có sẵn `jstack` / `jcmd`
Một máy chủ legacy chỉ cài JRE tối giản nên gõ `jstack` báo `command not found`. Làm sao bạn lấy được 3 thread dump của process JBoss đang chạy **mà KHÔNG làm sập / restart process**, và kết quả sẽ xuất ra file nào?

---

## 🟡 L2 — Apply

### E6. Thực nghiệm `jcmd Thread.print` 3 lần & Tự động bắt Lock Owner
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B verify exec:java` trong `./lab/` và đọc kết quả `ThreadDumpLabRunner` in ra. Để ý địa chỉ `<0x...>` trong đoạn raw excerpt cuối cùng khớp thế nào với bảng `[Lock Ownership Trace]`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu trực tiếp output thô của `jcmd Thread.print` ở cuối log: chỉ ra tên lớp Java tạo khóa `Semaphore$FairSync` cho `http-nio-8080-exec-1`, và chỉ ra địa chỉ hex bộ nhớ kết nối `payment-blocked-1` với `order-lock-owner`.
3. Giải thích vì sao qua cả 3 mốc (`t+0ms`, `t+400ms`, `t+800ms`), bộ đếm `Cross-3-Dump Correlation` đánh dấu được 18 thread bị kẹt/spinning không tiến triển.

---

### E7. Viết & Chạy công cụ Triage đếm trạng thái và truy Lock Owner
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo `ThreadDumpAnalyzer.java` và [ThreadDumpTriageChecklist.java](./lab/solutions/ThreadDumpTriageChecklist.java). Regex trọng tâm: `- locked <(0x[0-9a-fA-F]+)>` và `- waiting to lock <(0x[0-9a-fA-F]+)>`.

</details>

Chạy thử `java .\solutions\ThreadDumpTriageChecklist.java`, sau đó giải thích:
1. Nhìn stack trace của `ajp-executor-threads-45` (`org.jboss.jca.core.connectionmanager.pool.semaphore.Semaphore.tryAcquire`): triệu chứng đó trên JBoss AS 7.1.1 tương ứng với hiện tượng gì trên Spring Boot + HikariCP?
2. Nhìn `batch-job-1`: tại sao nó mang trạng thái **`RUNNABLE`** tại `SocketInputStream.socketRead0`, nhưng lại **giữ khóa `<0x00000006c020b110>`** làm `http-executor-19` bị **`BLOCKED`**?

---

### E8. Kiểm chứng quy trình sửa Starvation bằng Pool Isolation + Loại bỏ Lock khỏi I/O
<details><summary>💡 Hint (mở nếu cần)</summary>

Phân tích 2 kịch bản trong `StarvationIncidentSimulator.java`: (1) Connection leak (`15_000 ms` hold permit) và (2) Giữ `synchronized (ORDER_MONITOR)` trong lúc gọi `Thread.sleep(15_000)` (giả lập I/O).

</details>

Từ kết quả lab `CONC-10`, viết ngắn gọn checklist **3 nguyên tắc phòng ngừa** để không bao giờ tạo ra:
- Chuỗi `BLOCKED` do `order-lock-owner`.
- Đám đông `WAITING` trên Hikari / JBoss Semaphore.

---

## 🔴 L3 — Deep

### E9. Ticket Production: Đọc & Chẩn đoán 2 Thread Dump thật từ Incident 2 giờ sáng
Bạn là kỹ sư trực (*On-call*). Dịch vụ đặt vé trên JBoss AS 7.1.1 / Spring bị treo 504 hàng loạt. Bạn kịp chạy `jcmd <pid> Thread.print` **3 lần** cách nhau 5 giây trước khi restart. Dưới đây là bản trích gọn (lặp lại hệt nhau trên cả **3 lần dump**):

```text
// Nhóm 1 (180 threads giống hệt nhau):
"http-nio-8080-exec-1..180" daemon prio=5 tid=0x10 nid=0x1a0 waiting on condition
   java.lang.Thread.State: TIMED_WAITING (parking)
    at jdk.internal.misc.Unsafe.park(Native Method)
    - parking to wait for <0x0000000600aa1100> (a java.util.concurrent.SynchronousQueue$TransferStack)
    at com.zaxxer.hikari.util.ConcurrentBag.borrow(ConcurrentBag.java:155)
    at com.zaxxer.hikari.pool.HikariPool.getConnection(HikariPool.java:181)

// Nhóm 2 (19 threads giống nhau):
"http-nio-8080-exec-181..199" daemon prio=5 tid=0x22 nid=0x210 waiting for monitor entry
   java.lang.Thread.State: BLOCKED (on object monitor)
    at com.ticket.service.PromoCodeCache.refreshFromPartner(PromoCodeCache.java:54)
    - waiting to lock <0x0000000600bb2200> (a com.ticket.service.PromoCodeCache)
    at com.ticket.controller.OrderController.checkout(OrderController.java:102)
    // Đáng chú ý: Đã giữ 1 DB Connection mở ở Spring @Transactional bên ngoài!!

// Thread đơn lẻ duy nhất:
"http-nio-8080-exec-200" daemon prio=5 tid=0x99 nid=0x2ff runnable
   java.lang.Thread.State: RUNNABLE
    at java.net.SocketInputStream.socketRead0(Native Method)
    at sun.net.www.http.HttpClient.parseHTTPHeader(HttpClient.java:780)
    at com.ticket.service.PromoCodeCache.refreshFromPartner(PromoCodeCache.java:61)
    - locked <0x0000000600bb2200> (a com.ticket.service.PromoCodeCache)
    at com.ticket.controller.OrderController.checkout(OrderController.java:102)
    // Cũng đang mở @Transactional giữ 1 DB Connection!
```

*(Biết HikariCP cấu hình `maximumPoolSize = 20`, kết nối đủ `20` DB connections đang bị giữ bởi `exec-181..200`!)*

**Yêu cầu:**
1. Vẽ lại **chuỗi nhân-quả hoàn chỉnh** nối từ 1 sự kiện nhỏ ở `exec-200` dẫn tới toàn bộ **`200/200` HTTP threads đều bị đánh gục** (`exec-1..180` TIMED_WAITING trên Hikari + `exec-181..199` BLOCKED + `exec-200` giữ khóa gọi HTTP)!
2. Tại sao **cả tăng HikariCP lên 100 lẫn tăng Tomcat `maxThreads` lên 500 đều vô tác dụng** trong trường hợp này?
3. Đưa ra **3 biện pháp sửa code triệt để** để ngắt vĩnh viễn sự cố dây chuyền này.

<details><summary>💡 Hint</summary>

Hãy ghép từng mảnh ghép:
- `exec-200` giữ đồng thời **1 Hikari DB Connection (`@Transactional`)** VÀ **`synchronized` monitor `<0x0000000600bb2200>`**, rồi đi gọi **HTTP `HttpClient` sang đối tác Promo đang không phản hồi (quên set readTimeout!)**.
- `19` request tiếp theo (`exec-181..199`) vào `checkout()` $\to$ lấy nốt **19/19 DB Connections còn lại** trong `@Transactional` $\to$ rồi mới vào `refreshFromPartner()` đâm đầu `BLOCKED` vào đúng monitor `<0x0000000600bb2200>` mà `exec-200` đang giữ!!
- Hệ quả: **20/20 DB Connections bị giữ chết tại `exec-181..200`** $\implies$ **180 request còn lại (`exec-1..180`) kẹt sạch tại `HikariPool.getConnection()`**!

</details>
