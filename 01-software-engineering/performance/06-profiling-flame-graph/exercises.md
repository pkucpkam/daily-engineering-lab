# PERF-06 · Bài tập — Profiling: async-profiler & flame graph

> Làm theo thứ tự. **Đừng mở [`solutions.md`](./solutions.md) trước khi tự làm xong.**
> Mỗi bài ghi rõ: Mục tiêu · Đầu vào · Yêu cầu · Tiêu chí đạt.

---

## Level 1 — Hiểu khái niệm

### E1. Chọn loại profile
- **Mục tiêu:** chọn đúng loại profile cho từng triệu chứng.
- **Đầu vào:** bốn tình huống:
  1. CPU pod 95%, p99 tăng dần theo tải.
  2. p99 = 2 giây, CPU 25%, Hikari `pending` thường > 0.
  3. Young GC 15 lần/giây, allocation rate 1,8 GB/s.
  4. Throughput kẹt ở 900 req/s dù thêm thread; CPU 35%.
- **Yêu cầu:** với mỗi tình huống chọn CPU / wall-clock / allocation / lock, kèm lệnh async-profiler hoặc JFR, và frame bạn *dự đoán* sẽ thấy rộng nhất.
- **Tiêu chí đạt:** chọn đúng loại cho cả 4; dự đoán frame hợp lý.

### E2. Đọc collapsed stacks bằng tay
- **Mục tiêu:** tính inclusive và self từ dữ liệu thô.
- **Đầu vào:** (CPU profile, 100 mẫu)
  ```text
  main;handle;validate;Pattern.compile 30
  main;handle;validate;Matcher.matches 5
  main;handle;toJson;ObjectMapper.<init> 25
  main;handle;toJson;writeValueAsString 30
  main;handle;audit 2
  main;handle 8
  ```
- **Yêu cầu:** (a) inclusive % của `handle`, `validate`, `toJson`; (b) self % của `handle` và `toJson`; (c) vẽ phác flame graph (gốc ở dưới) và chỉ ra 2 "plateau" lớn nhất; (d) nếu chuyển regex ra `static final Pattern` và dùng chung `ObjectMapper`, CPU mỗi request giảm tối đa bao nhiêu %?
- **Tiêu chí đạt:** số đúng; (d) có giải thích vì sao là "tối đa".

### E3. Safepoint bias
- **Mục tiêu:** giải thích được cơ chế bằng lời của mình.
- **Đầu vào:**
  ```java
  void handle(Request r) {
      long h = 0;
      for (int i = 0; i < 50_000_000; i++) h = h * 31 + r.payload[i & 1023];  // counted loop nóng
      log(h);                                                                // method nhẹ
  }
  ```
  VisualVM Sampler báo `log()` chiếm 70% CPU; async-profiler báo vòng lặp trong `handle` chiếm 98%.
- **Yêu cầu:** giải thích vì sao hai công cụ khác nhau, công cụ nào đúng, và vì sao *counted loop* làm vấn đề tệ hơn.
- **Tiêu chí đạt:** nêu được: API cần safepoint, poll ở đâu, C2 bỏ poll trong counted loop, mẫu bị gán cho điểm poll kế tiếp.

### E4. Đúng hay sai?
- **Mục tiêu:** sửa các hiểu lầm phổ biến về flame graph và profiling.
- **Đầu vào:** năm phát biểu:
  1. "Khung bên trái chạy trước khung bên phải."
  2. "Khung màu đỏ là khung nóng nhất."
  3. "Method không xuất hiện trên CPU flame graph thì không làm chậm request."
  4. "JFR an toàn để bật liên tục trên production."
  5. "Profiling bằng `jstack` mỗi 100ms trên production là vô hại vì chỉ đọc."
- **Yêu cầu:** đúng/sai + một câu giải thích.
- **Tiêu chí đạt:** 5/5.

---

## Level 2 — Áp dụng

### E5. Chạy lab: CPU vs wall-clock
- **Mục tiêu:** tự thấy wall-clock tìm ra thứ CPU profile bỏ qua.
- **Đầu vào:** [lab/](./lab/README.md), bước 1–2.
- **Yêu cầu:**
  1. Trước khi chạy, dự đoán % của `audit` trên CPU profile và wall profile.
  2. Chạy `ProfilingLabRunner`. Ghi bảng % 4 khung × 2 profile và throughput 4 cấu hình.
  3. Giải thích vì sao "chỉ sửa CPU" không đổi throughput và "chỉ sửa lock" tăng ~8 lần. Vì sao là ~8?
- **Tiêu chí đạt:** bảng số; giải thích "~8" bằng số thread và Little/Amdahl.

### E6. JFR trên máy của bạn
- **Mục tiêu:** dùng công cụ thật, có sẵn trong JDK, chạy được trên Windows.
- **Đầu vào:** `lab/scripts/profile-jfr.sh` (hoặc `.ps1`).
- **Yêu cầu:**
  1. Chạy script. Đọc ba view: `hot-methods`, `allocation-by-site`, `contention-by-site`.
  2. Chạy lại **không** có `jfr configure ... threshold=1 ms` (dùng `settings=profile` thẳng). `contention-by-site` còn thấy `audit` không? Vì sao?
  3. Mở `target/slow.jfr` bằng JDK Mission Control (nếu có) → *Method Profiling* → flame graph. So với `hot-methods`.
- **Tiêu chí đạt:** chụp/ghi 3 view; giải thích được ngưỡng event.

### E7. Tính self time từ collapsed stacks
- **Mục tiêu:** hiểu "đỉnh flame graph" bằng code.
- **Đầu vào:** `PoorMansSampler.stacks(Mode)` trả `Map<String, Integer>` dạng collapsed.
- **Yêu cầu:** viết hàm `selfPercent(Map<String,Integer>) → Map<String, Double>` (frame lá → % mẫu), in top-5 cho CPU và WALL của cấu hình SLOW. Viết test assert frame self lớn nhất của WALL là `OrderService.audit`.
- **Tiêu chí đạt:** test xanh; giải thích vì sao frame self của thread đang `BLOCKED` là `audit` chứ không phải một method của lock.

---

## Level 3 — Tình huống thực tế

### E8. Điều tra "API chậm mà máy rảnh"
- **Mục tiêu:** dẫn một cuộc điều tra từ triệu chứng tới nguyên nhân bằng profiler.
- **Đầu vào:**
  - `POST /orders` p99 1,8s (SLO 500ms), p50 400ms; CPU pod 30%; GC < 1%.
  - Spring Boot 3, JDK 17, Tomcat 200 thread, Hikari 10, chạy trên Kubernetes (Linux, container không có `SYS_ADMIN`).
  - Thread dump một lần (rút gọn): 140 thread `TIMED_WAITING` ở `HikariPool.getConnection`; 10 thread `RUNNABLE` ở `SocketInputStream.read` (PostgreSQL); 30 thread `BLOCKED` ở `InvoiceNumberService.next` (`synchronized`); 20 thread `WAITING` ở pool idle.
- **Yêu cầu:**
  1. Bạn chạy loại profile nào, bằng lệnh gì, trong bao lâu, trên bao nhiêu pod? Xử lý chuyện không có `SYS_ADMIN` thế nào?
  2. Dự đoán flame graph wall-clock (lọc thread `http-nio-*`): 3 nhánh rộng nhất và % xấp xỉ.
  3. Tại sao `InvoiceNumberService.next` có thể là nguyên nhân gốc của *cả* 140 thread chờ connection? (Gợi ý: nó làm gì bên trong lock?)
  4. Đề xuất sửa và cách xác nhận bằng profile trước/sau + load test.
- **Tiêu chí đạt:** chọn wall-clock/lock + cách chạy an toàn; giải thích chuỗi nhân quả lock → giữ connection → pool cạn; có kế hoạch xác nhận bằng số.

---

## 🏆 Challenge (tùy chọn)

- Chạy `lab/scripts/async-profiler.sh` trong WSL2 hoặc container Linux. So flame graph `-e cpu` của async-profiler với CPU profile của `PoorMansSampler` (safepoint-biased): frame nào khác biệt? Thử thêm một counted loop nóng vào `OrderService.validate` để làm bias lộ rõ.
- Viết một differential flame graph thô: từ CPU collapsed stacks của SLOW (`target/profile-slow-cpu.collapsed`) và của FIXED (tự ghi bằng `writeCollapsed` sau một lần `run(FIXED, …, true)`), in các frame có self % thay đổi nhiều nhất.

---
➡️ Đáp án: [solutions.md](./solutions.md)
