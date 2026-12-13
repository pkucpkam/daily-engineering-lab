# PERF-06 · Đáp án — Profiling: async-profiler & flame graph

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

| # | Loại | Lệnh | Frame dự đoán rộng nhất |
| :--- | :--- | :--- | :--- |
| 1 | **CPU** | `asprof -d 30 -e cpu -f cpu.html <pid>` / JFR `jfr view hot-methods` | code nghiệp vụ nặng: serialize JSON, regex, tính toán, hoặc GC thread nếu allocation cao |
| 2 | **Wall-clock** (lọc thread HTTP) | `asprof -d 30 -e wall -t -f wall.html <pid>` | `HikariPool.getConnection` → `ConcurrentBag.borrow` → `park`; và nhánh `SocketInputStream.read` (chờ DB) |
| 3 | **Allocation** | `asprof -d 30 -e alloc -f alloc.html <pid>` / `jfr view allocation-by-site` | `byte[]`/`char[]` từ `StringBuilder`, Jackson buffer, `ArrayList.grow`, boxing |
| 4 | **Wall-clock + lock** | `asprof -e lock` / JFR `JavaMonitorEnter` (hạ threshold) | một `synchronized`/`ReentrantLock` dùng chung; thread `BLOCKED` |

Quy tắc chọn: CPU cao → cpu; CPU thấp mà chậm/kẹt → wall/lock; GC nhiều → alloc.
</details>

### E2
<details><summary>Xem đáp án</summary>

Tổng 100 mẫu.

**(a) Inclusive:** `handle` = 30+5+25+30+2+8 = **100%**; `validate` = 30+5 = **35%**; `toJson` = 25+30 = **55%**.

**(b) Self:** `handle` = **8%** (dòng `main;handle 8` — handle ở đỉnh); `toJson` = **0%** (mọi mẫu của nó đều có con ở trên).

**(c) Phác:**
```text
[Pattern.compile 30][M 5][ObjectMapper.<init> 25][writeValueAsString 30][a2]
[      validate 35     ][            toJson 55                     ][a2]
[                          handle 100 (self 8)                            ]
[                          main 100                                       ]
```
(Trái/phải sắp alphabet, không phải thứ tự thời gian.) Hai plateau lớn nhất: `Pattern.compile` 30% và `writeValueAsString` 30% (ngang nhau), tiếp theo `ObjectMapper.<init>` 25%.

**(d)** Bỏ được `Pattern.compile` (30) và `ObjectMapper.<init>` (25) → tối đa **55%** CPU/request (CPU/request còn 45% → cùng CPU xử lý được ~2,2×). "Tối đa" vì: precompiled pattern vẫn phải `matches` (đã có trong 5 mẫu), shared mapper vẫn cần serialize (30); và đây chỉ là CPU — nếu request bị giới hạn bởi chờ (lock/DB) thì throughput không tăng (đúng như lab).
</details>

### E3
<details><summary>Xem đáp án</summary>

VisualVM Sampler dùng JVMTI `GetAllStackTraces` — chỉ lấy được stack khi thread ở **safepoint**. JIT chỉ đặt safepoint poll ở back-edge của vòng lặp và khi return/gọi method. Với **counted loop** (biến đếm `int`, giới hạn biết trước), C2 **bỏ poll** trong thân vòng lặp để tối ưu (từ JDK 10 có *loop strip mining* chia vòng lặp thành các đoạn có poll ở ngoài, giảm bớt nhưng không hết vấn đề). Khi sampler yêu cầu safepoint giữa vòng lặp, thread chạy tiếp tới poll gần nhất — thường là lúc thoát vòng lặp, ngay trước/khi vào `log()`. Stack chụp được vì vậy nằm ở `log()` → `log` bị gán 70%.

async-profiler ngắt bằng signal tại bất kỳ lệnh nào và gọi `AsyncGetCallTrace` không cần safepoint → mẫu rơi đúng vào vòng lặp → **async-profiler đúng** (98% ở `handle`). Một dấu hiệu nghi ngờ: method tầm thường (`log`, getter) mà chiếm CPU lớn.
</details>

### E4
<details><summary>Xem đáp án</summary>

1. **Sai.** Trục x sắp alphabet để gộp stack; không phải thời gian (đó là flame *chart*).
2. **Sai.** Màu thường chỉ loại frame (Java/native/kernel/inlined) hoặc ngẫu nhiên trong dải ấm; độ nóng = **độ rộng**.
3. **Sai.** CPU flame graph chỉ có thread đang chạy trên CPU; chờ lock/DB/pool không hiện nhưng có thể là phần lớn latency → wall-clock.
4. **Đúng (với điều kiện).** `settings=default` overhead < 1%, thiết kế cho production; giới hạn `maxage/maxsize`, và nhớ file `.jfr` chứa dữ liệu nhạy cảm (env, system properties).
5. **Sai.** Mỗi `jstack` cần một **safepoint toàn JVM** — mọi thread dừng; với nhiều thread và stack sâu, mỗi lần có thể vài–vài chục ms. 10 lần/giây = pause định kỳ lên chính production.
</details>

### E5
<details><summary>Xem đáp án</summary>

**Kết quả của người soạn** (JDK 21.0.10, Windows 11, 12 logical CPU, 8 thread worker, sampler 5ms):

| Khung (inclusive) | CPU profile | Wall-clock profile |
| :--- | ---: | ---: |
| regex (`Pattern.compile`) | 3,0% | 0,1% |
| `new ObjectMapper()` | 15,2% | 0,4% |
| Jackson serialize | 66,7% | 6,9% |
| audit (lock + I/O) | 3,0% | **92,2%** |

| Cấu hình | Throughput |
| :--- | ---: |
| SLOW | 531 đơn/s |
| chỉ sửa CPU | 521 đơn/s |
| chỉ sửa lock | **4.235 đơn/s** |
| FIXED | 4.175 đơn/s |

(Lần chạy khác: regex 11,9%, serialize 54,2%, audit wall 92,6% — CPU % dao động vì mẫu CPU ít, wall ổn định.)

**Giải thích:** mọi đơn phải qua `synchronized(AUDIT_LOCK)` giữ ~`T_audit`. Lock là tài nguyên `c = 1` → trần throughput = `1 / T_audit` bất kể CPU (Little/PERF-03). 531 đơn/s → mỗi lần giữ lock thực tế ≈ **1,9ms** (park 300µs được Windows làm tròn lên do độ phân giải timer — trên Linux gần 0,3ms hơn, trần sẽ cao hơn nhưng hình dạng kết quả giống). Sửa CPU giảm thời gian *ngoài* lock — không ảnh hưởng trần. Bỏ lock → 8 thread chờ I/O **song song** → trần ≈ `8 / T_audit` ≈ 8 × 531 ≈ 4.250 — khớp 4.235. Amdahl: phần tuần tự là ~100% thời gian → song song hóa phần đó cho speedup ≈ số thread.

Wall profile cho thấy điều đó trực tiếp: 92% thời gian của thread ở `audit`, trong đó self `audit` (BLOCKED) : `park` (đang giữ lock) ≈ 8.464 : 1.277 ≈ **7 : 1** — 7 thread chờ, 1 thread làm.
</details>

### E6
<details><summary>Xem đáp án</summary>

**Kết quả của người soạn** (`profile-jfr.sh`, 20 giây SLOW):

- `hot-methods`: chủ yếu `java.util.regex.Pattern.*` (`atom`, `escape`, `BnM.optimize`, `compile`, …) và Jackson `RootNameLookup.<init>`, `ObjectMapper.<init>` — các frame dựng lại pattern/mapper mỗi lần. Chỉ ~211 mẫu trong 20 giây: hầu hết thời gian thread không ở trên CPU (đang BLOCKED) — bản thân con số ít mẫu đã là một manh mối.
- `allocation-by-site`: `Arrays.copyOf`, Jackson `ByteQuadsCanonicalizer$TableInfo.createInitial`, `Method.copy` (reflection khi introspect), `Pattern.compile`, `ObjectMapper.<init>` — dựng mapper mỗi lần vừa tốn CPU vừa tạo rác. (`Thread.dumpThreads` là allocation của chính `PoorMansSampler` — profiler cũng có chi phí.)
- `contention-by-site`: **`OrderService.audit` — 10.427 lần, trung bình 13,2ms, max 28ms.** Trung bình ~13ms ≈ 7 thread đứng trước × ~1,9ms mỗi lần giữ.

**Không hạ threshold:** `settings=profile` ghi `jdk.JavaMonitorEnter` chỉ khi chờ ≥ **10ms** (`default`: 20ms). Ở đây nhiều lần chờ vẫn > 10ms nên *một phần* sự kiện còn thấy, nhưng count giảm mạnh và avg bị lệch lên. Trên Linux (giữ lock ~0,3ms, chờ ~2ms) gần như **không** sự kiện nào vượt 10ms → view trống dù lock là nút cổ chai. Bài học: event JFR có ngưỡng; "không thấy" ≠ "không có".

JMC → Method Profiling → Flame View (JMC 8.3+/9) cho cùng thông tin như `hot-methods` nhưng có ngữ cảnh caller; *Lock Instances* trong JMC tương ứng `contention-by-site`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../SelfTimeSolutionTest.java`](./lab/solutions/lab/performance/profiling/solutions/SelfTimeSolutionTest.java).

```java
static Map<String, Double> selfPercent(Map<String, Integer> collapsed) {
    int total = collapsed.values().stream().mapToInt(Integer::intValue).sum();
    Map<String, Double> self = new HashMap<>();
    collapsed.forEach((stack, n) -> {
        String leaf = stack.substring(stack.lastIndexOf(';') + 1);   // frame trên cùng = đỉnh flame graph
        self.merge(leaf, 100.0 * n / total, Double::sum);
    });
    return self;
}
```

**Kết quả của người soạn** (SLOW, 3 giây):

```text
CPU  self top-5: [OrderService.handle=28.6, Pattern.atom=14.3, System.identityHashCode=14.3, TypeFactory._fromAny=14.3, ByteQuadsCanonicalizer.createRoot=14.3]
WALL self top-5: [OrderService.audit=80.3, Unsafe.park=12.1, Class.getRecordComponents0=2.9, Class.isRecord0=0.4, TypeFactory._fromAny=0.4]
```

Đọc kỹ CPU: mọi giá trị là bội của 14,3% → chỉ có **~7 mẫu CPU** trong 3 giây. Thread hầu như không bao giờ `RUNNABLE` (7/8 đang BLOCKED, 1 đang park) nên CPU profile gần như rỗng — một kết luận dựa trên 7 mẫu không đáng tin (sai số thống kê cỡ ±35%). Hai bài học: (1) **số mẫu** là thông tin — CPU profile ít mẫu trong khi app "bận" nghĩa là thread đang chờ; (2) muốn CPU profile đáng tin cần đủ mẫu (vài trăm trở lên): chạy lâu hơn hoặc tăng tần số. Wall: `audit` 80% + `Unsafe.park` 12% (thread đang giữ lock) ≈ 92% — khớp E5.

Vì sao self là `audit`: thread `BLOCKED` đang dừng **tại lệnh `monitorenter`** bên trong `audit` — JVM xử lý chờ monitor trong code native của VM, không có frame Java nào của "lock" ở trên. Với `ReentrantLock` thì khác: bạn sẽ thấy `ReentrantLock.lock → AbstractQueuedSynchronizer.acquire → LockSupport.park → Unsafe.park` ở đỉnh, và self rơi vào `Unsafe.park` — phải đi xuống stack để thấy `audit`.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**1. Profile gì, chạy thế nào:**
- **Wall-clock**, lọc thread `http-nio-*`, cộng **lock** profile. CPU 30% + thread dump cho thấy chờ → CPU profile sẽ gần như vô ích.
- Không có `SYS_ADMIN` → async-profiler không dùng được `perf_events`; dùng `-e wall` (dựa trên signal, không cần perf) hoặc `-e itimer` cho CPU; hoặc **JFR** (không cần quyền gì): `jcmd 1 JFR.start duration=60s settings=profile filename=/tmp/rec.jfr` sau khi `jfr configure` hạ `jdk.JavaMonitorEnter#threshold` và `jdk.ThreadPark#threshold` xuống 1ms.
- **60 giây, trên 1 pod** đang nhận traffic thật lúc p99 cao (hoặc trong load test tái hiện). Báo on-call; copy file ra ngoài, không chia sẻ thô (chứa env).

**2. Dự đoán wall flame graph** (từ thread dump: 200 thread HTTP, 20 idle bị lọc → 180 thread):
- `HikariPool.getConnection → ConcurrentBag.borrow → park`: ~140/180 ≈ **75–78%**
- `InvoiceNumberService.next` (BLOCKED): ~30/180 ≈ **17%**
- `PgStatement.execute → SocketInputStream.read` (chờ DB): ~10/180 ≈ **5–6%**

(Một thread dump là một mẫu; profile 60 giây cho tỉ lệ đáng tin hơn.)

**3. Vì sao lock là nguyên nhân gốc:** chỉ có 10 thread `RUNNABLE` đọc socket PostgreSQL = **đúng bằng pool 10** — mọi connection đang bận. Nếu `InvoiceNumberService.next` chạy **trong transaction** (đã lấy connection) rồi mới `synchronized` (hoặc bên trong lock lại đọc/ghi bảng sequence), thì các thread đang chờ lock **đang giữ connection** mà không dùng → pool cạn → 140 thread khác chờ connection. Một lock JVM trở thành giới hạn throughput của cả pool. Kiểm chứng: trong wall profile, stack của thread BLOCKED ở `next` có `TransactionInterceptor`/`DataSourceUtils.getConnection` ở dưới; Hikari `active = 10` liên tục trong khi DB CPU thấp.

**4. Sửa & xác nhận:**
- Thay lock JVM bằng **sequence của DB** (`nextval`) hoặc `UPDATE … RETURNING` atomic — không cần lock JVM (lock JVM cũng sai khi có nhiều pod!). Hoặc tối thiểu: lấy số hóa đơn **ngoài** transaction / không giữ connection khi chờ.
- Đặt `connectionTimeout` hợp lý (1–2s) để quá tải thành lỗi nhanh thay vì chờ.
- Xác nhận: profile wall trước/sau (nhánh `getConnection` và `next` biến mất / co lại), Hikari pending ≈ 0, rồi load test open model ([PERF-05](../05-load-testing/README.md)) cho thấy knee dời lên và p99 < 500ms ở tải mục tiêu.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Safepoint: trạng thái mọi thread Java dừng ở điểm có metadata nhất quán để JVM làm việc toàn cục. JIT chỉ đặt poll ở back-edge vòng lặp (trừ counted loop) và return. `GetAllStackTraces` cần safepoint → thread chạy tới poll kế tiếp rồi mới bị chụp → thời gian bị gán cho điểm poll, không phải chỗ nóng; còn gây pause. async-profiler ngắt bằng signal (perf_events/itimer) tại bất kỳ lệnh nào và duyệt stack bằng `AsyncGetCallTrace` — không cần safepoint.
2. **Wall-clock** (lọc thread worker), kèm lock profile. Kỳ vọng frame trên cùng: `Unsafe.park` dưới `HikariPool.getConnection`, `SocketInputStream.read`/`NioSocketImpl.read` (chờ DB/HTTP), method chứa `synchronized` (BLOCKED), `Thread.sleep`.
3. x = tỉ lệ số mẫu chứa frame (độ rộng), không phải thời gian; các frame cùng cha sắp alphabet để gộp stack giống nhau nên trái/phải vô nghĩa. Self time = phần rộng của frame không bị con nào phủ lên — đỉnh/plateau.
4. Giới hạn thời gian và dung lượng (`-d 30`, `duration`, `maxsize`); chạy trên 1 instance (canary) và báo on-call; dùng công cụ overhead thấp (JFR default, async-profiler sampling, không instrumenting); coi file kết quả là dữ liệu nhạy cảm (`jfr scrub`).
5. `jdk.JavaMonitorEnter` chỉ ghi khi thời gian chờ vượt ngưỡng (10ms `profile`, 20ms `default`); nhiều lần chờ ngắn không được ghi. Sửa: `jfr configure --input profile "jdk.JavaMonitorEnter#threshold=1 ms" --output my.jfc` rồi `settings=my.jfc`; hoặc dùng `asprof -e lock` (lấy mẫu theo thời gian chờ, không có ngưỡng cứng).
</details>
