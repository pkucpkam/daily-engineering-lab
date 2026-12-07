# CONC-10 · Đáp án — Đọc Thread dump

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Thread A (`SocketInputStream.socketRead0`):** Trong JVM, thread đang bị OS block ở lệnh đọc/ghi socket mạng/DB (`syscall read/recv`) vẫn được báo là **`RUNNABLE`**! Nó tiêu thụ **~0% CPU**; vấn đề nằm ở **độ trễ I/O downstream** (DB query chậm, partner HTTP treo, thiếu socket `readTimeout`).
- **Thread B (`Pattern$Branch.match` qua cả 3 dump):** Đang thực thi mã Java thuần liên tục trên CPU cores, tiêu thụ **gần 100% 1 nhân CPU** (dấu hiệu điển hình của vòng lặp vô tận hoặc **Regex ReDoS — *Catastrophic Backtracking***!). Check thêm `cpu=...ms` tăng vọt qua từng snapshot hoặc đối chiếu `nid` với `top -H -p <pid>`.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
`200` thread `WAITING` trên `HikariPool.getConnection()` chỉ là **nạn nhân đứng xếp hàng**! Vì sao không được tăng DB pool lên `200`:
1. Nguyên nhân kẹt là các câu SQL đang chạy trên `20` connection hiện tại xử lý không kịp (do thiếu index, table lock DB, hoặc connection leak).
2. Nếu tăng `maximumPoolSize` lên `200`, thay vì giữ ở cửa App, bạn **xả đồng thời `200` truy vấn nặng vào thẳng Database Server** — làm bão hòa toàn bộ CPU / Disk IOPS / Lock manager của PostgreSQL/Oracle và **kéo sập luôn cả các microservice khác đang dùng chung DB**!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án (3 bước truy tìm chuẩn):**
1. Sao chép chính xác địa chỉ ô nhớ hex từ dòng **`- waiting to lock <0x000000071a904f20>`**.
2. Tìm (`Ctrl+F` / `grep`) chuỗi **`- locked <0x000000071a904f20>`** trong toàn bộ cùng file thread dump đó.
3. Đọc ngược lên tiêu đề thread chứa dòng `- locked <...>` vừa tìm thấy để xác định tên thread Lock Owner (và xem stack trace của nó để biết **vì sao nó giữ khóa `RateCache` lâu thế** — ví dụ đang ngủ `TIMED_WAITING` hay đang `RUNNABLE` gọi mạng `socketRead0` bên trong khối `synchronized`!).
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Với **chỉ 1 thread dump**, bạn không thể phân biệt:
   - Một `BLOCKED` hay `socketRead0` thoáng qua mất `5 ms` lúc vận hành bình thường vs một tình trạng treo cứng vĩnh viễn.
   - Một thread `RUNNABLE` đang đi qua các hàm khác nhau bình thường vs một thread đang xoay vòng lặp vô tận tại đúng một hàm suốt `10` giây.
2. **Cách map `top -H -p 1234` $\to$ `jstack 1234`:**
   - Đổi PID của LWP đang ngốn CPU (`1245` hệ 10) sang **hệ thập lục phân (hex)**: `printf "%x\n" 1245` $\implies$ `0x4dd`.
   - Mở file dump của `jstack 1234` và tìm chuỗi **`nid=0x4dd`** để trỏ trúng thread thủ phạm ăn CPU!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
Trên Linux (với quyền user đang chạy tiến trình JVM), gửi tín hiệu **`SIGQUIT`** qua lệnh:
```bash
for i in 1 2 3; do kill -3 <jboss_pid>; sleep 5; done
```
- `kill -3` **KHÔNG giết hay restart JVM** — JVM chặn `SIGQUIT` để in toàn bộ Thread Dump!
- Với **JBoss AS 7.1.1**, luồng output của `kill -3` đổ ra `stdout` của tiến trình Java, thường được ghi lại trong **`standalone/log/server.log`** (ConsoleHandler) hoặc file redirect lúc khởi động (`nohup.out` / `console.log`).
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Trong raw output của `jcmd Thread.print`:
   - `http-nio-8080-exec-1` đang `WAITING (parking)` tại dòng `- parking to wait for <0x00000007137eee70> (a java.util.concurrent.Semaphore$FairSync)` bên trong `SimulatedHikariPool.getConnectionAndQuery`.
   - `payment-blocked-1` mang trạng thái `BLOCKED (on object monitor)` chờ **`- waiting to lock <0x00000007137ed7b8> (a java.lang.Object)`**, khớp chính xác dòng **`- locked <0x00000007137ed7b8>`** đang thuộc về thread **`order-lock-owner`** (`TIMED_WAITING (sleeping)`).
2. Vì sau `400 ms` rồi `800 ms` (`Dump #1 -> #2 -> #3`), tổng số phân bố trạng thái `{RUNNABLE=9, BLOCKED=4, WAITING=13, TIMED_WAITING=5}` và **top frame của toàn bộ 18 thread sự cố hoàn toàn bất động không đổi một dòng**, chứng minh 100% đây là lỗi treo/starvation thực sự chứ không phải nhiễu tức thời.
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. `org.jboss.jca.core.connectionmanager.pool.semaphore.Semaphore.tryAcquire` chính là hàng đợi giới hạn kết nối DataSource của JBoss IronJacamar — bản chất giống hệt `HikariPool.getConnection() -> ConcurrentBag.borrow / Semaphore`: biểu hiện **cạn sạch kết nối DB trong pool**!
2. `batch-job-1` đang ở trạng thái **`RUNNABLE` tại `SocketInputStream.socketRead0`** — tức là nó đang chờ phản hồi mạng/DB rất chậm **TRONG KHI VẪN GIỮ CHẶT monitor `<0x00000006c020b110>` của `BillingCache`**, khiến `http-executor-19` và mọi request khác gọi `BillingService.getRate` bị `BLOCKED` dây chuyền!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án (3 nguyên tắc phòng ngừa rút ra từ lab):**
1. **Tuyệt đối KHÔNG gọi mạng (HTTP/JDBC/Sleep) khi đang giữ `synchronized` hoặc Lock dài hạn** (`order-lock-owner`): kéo dữ liệu mạng về xong rồi mới vào khóa cập nhật bộ nhớ trong vài microsecond.
2. **Đóng chặt mọi `Connection` và đặt Timeout ở mọi tầng (`connectTimeout`, `readTimeout`, `statement_timeout`, `hikari.leakDetectionThreshold`)**: không để 1 request chậm giữ connection tới 15 giây làm đói cả pool.
3. **Không bọc HTTP/Partner calls vào trong `@Transactional` của Spring/JTA**: chỉ mở DB transaction quanh phần ghi/đọc DB thực sự.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Chuỗi Domino đánh sập toàn bộ `200/200` HTTP threads:**
1. **`exec-200` là Kẻ Châm Ngòi:** Request vào `OrderController.checkout()` (đang mở `@Transactional`, tức đã **mượn 1/20 Hikari DB connection!**). Bên trong transaction, nó gọi `PromoCodeCache.refreshFromPartner()` vốn là hàm **`synchronized`** (giữ monitor `<0x0000000600bb2200>`), rồi trực tiếp gọi **`HttpClient` sang partner Promo** mà **KHÔNG đặt Socket Read Timeout** $\implies$ `exec-200` bị kẹt vĩnh viễn ở `socketRead0` (`RUNNABLE`), ôm khư khư **cả 1 DB connection LẪN khóa `PromoCodeCache`**!
2. **`exec-181..199` (19 threads) cướp nốt 19/20 DB Connections:** 19 user tiếp theo gọi `/checkout`, mỗi người đều mở `@Transactional` **lấy sạch 19 DB connections còn lại**, sau đó tiến vào `PromoCodeCache.refreshFromPartner()` và đâm sầm vào cửa khóa `<0x0000000600bb2200>` của `exec-200` $\implies$ toàn bộ 19 thread đứng `BLOCKED`, và **giữ chết luôn toàn bộ `20/20` kết nối DB không nhả!**
3. **`exec-1..180` (180 threads) kẹt sạch ở HikariCP:** Bất kỳ API nào khác cần đụng DB (`/products`, `/user`, `/orders`) bước vào `HikariPool.getConnection()` đều không còn connection nào $\implies$ toàn bộ 180 thread xếp hàng `TIMED_WAITING` ở `ConcurrentBag.borrow` $\implies$ **`200/200` HTTP thread chết đứng toàn hệ thống!**

**2. Vì sao tăng Hikari lên 100 hoặc Tomcat lên 500 đều VÔ TÁC DỤNG?**
- Nếu tăng Hikari lên 100: 99 request tiếp theo vẫn mở xong DB connection rồi kéo nhau đi xếp hàng **`BLOCKED` ngay tại khóa `PromoCodeCache`** chờ `exec-200` mãi mãi $\to$ cạn tiếp `100/100` DB connections và Tomcat 500 thread cũng tắc sạch trong vài giây!

**3. 3 Biện pháp sửa triệt để:**
1. **Đặt Timeout cứng cho `HttpClient` (`connectTimeout` & `responseTimeout/readTimeout` ví dụ `2s`)** + Circuit Breaker cho API đối tác Promo.
2. **Cấm gọi HTTP bên trong `@Transactional` VÀ cấm gọi HTTP bên trong `synchronized` (`PromoCodeCache`):** Tải promo code bằng tác vụ async/nền trước khi vào transaction DB, hoặc áp dụng **Single-Flight `CompletableFuture`** / **Caffeine Cache** (`refreshAfterWrite`) để người đọc dùng tạm giá trị cũ (*stale-while-revalidate*) khi partner lỗi!
3. **Đặt `hikari.leakDetectionThreshold`** để cảnh báo ngay nếu connection bị giữ quá 5 giây trong tương lai.
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

- **`RUNNABLE`:** Đang thực thi Java/CPU **HOẶC** đang chờ OS đọc/ghi socket/file I/O (`SocketInputStream.socketRead0` — ăn 0% CPU nhưng đang kẹt mạng/DB!). Phân biệt qua stack frame + `cpu=ms`/`top -H` qua 3 dump.
- **`BLOCKED`:** Đang đợi để vào khối `synchronized` (`waiting to lock <0x...>`).
- **`WAITING`:** Chủ động ngủ không giới hạn thời gian (`wait()`, `LockSupport.park()`, `Semaphore.acquire()`).
- **`TIMED_WAITING`:** Ngủ hoặc chờ có timeout (`sleep(ms)`, `parkNanos`, `poll(timeout)`).
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

Lấy địa chỉ hex từ dòng **`- waiting to lock <0x...>`** của thread đang `BLOCKED`, sau đó tìm chuỗi **`- locked <0x...>`** trong cùng Thread Dump đó để xác định đúng thread Lock Owner đang giữ monitor đó và xem nó đang bị kẹt làm gì.
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

Có nghĩa toàn bộ các kết nối trong DB Pool đều đã bị chiếm hết chưa trả; 200 HTTP thread chỉ là **nạn nhân đứng xếp hàng xin connection**. 3 nguyên nhân gốc hay gặp nhất: **(1)** Slow SQL / missing index / DB lock làm connection quay vòng quá chậm; **(2)** Connection Leak (mượn connection thủ công quên `.close()`); **(3)** Gọi HTTP chậm hoặc giữ lock dài bên trong `@Transactional`.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

1 tấm ảnh đơn lẻ không chứng minh được **xu hướng theo thời gian**. Lấy **3 dump cách nhau 3–5 giây** giúp: **(1)** Phân biệt nghẽn/deadlock/treo I/O thật (đứng im tại cùng stack frame qua cả 3 dump) với thao tác thoáng qua 5ms; **(2)** Phát hiện CPU infinite loop (`RUNNABLE` kẹt mãi ở 1 chỗ với `cpu=ms` tăng nhanh); **(3)** Phân biệt lock owner thay đổi liên tục vs bị kẹt cố định.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Lấy ID luồng (LWP) ăn 100% CPU từ `top -H -p <pid>`, quy đổi số đó từ hệ thập phân sang **hệ thập lục phân (hex)** (`printf "%x\n" <lwp>`), rồi tìm **`nid=0x<hex>`** trong Thread Dump của `jstack` để đọc đúng stack trace dòng code đang đốt CPU.
</details>
