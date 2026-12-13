# PERF-05 · Đáp án — Load testing với k6 / Gatling

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. **Load test** — ramp 5–10 phút lên 800 req/s (open model), giữ 30–60 phút, threshold p99 < 300ms.
2. **Soak test** — ~70% năng lực (ví dụ 560 req/s nếu knee ≈ 800), giữ 8–12 giờ; theo dõi heap sau GC, số connection, FD, đĩa.
3. **Spike test** — nền 200 req/s → 3.000 req/s trong 10 giây, giữ 1–3 phút, về 200; đo thời gian để p99 về lại mức nền.
4. **Breakpoint test** — tăng theo bậc (ví dụ +10% mỗi 2–3 phút) tới khi achieved < offered hoặc SLO vỡ.
5. **Stress test** — giữ ở 1,5–2× tải mục tiêu; quan sát: lỗi trả nhanh (503) hay timeout dài, có cascade sang service khác không, khi bỏ tải có tự hồi phục không.

Sai phổ biến: gọi mọi thứ là "stress test". Loại test quyết định profile tải và tiêu chí pass/fail; nhầm loại là hỏi sai câu hỏi.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Open.** Người dùng internet đến độc lập, không chờ server rảnh.
2. **Closed.** Đúng 20 worker; mỗi worker chỉ lấy job mới khi xong job cũ.
3. **Closed với think time.** 50 người, mỗi người thao tác–chờ–đọc 30 giây. `X ≈ 50 / (R + 30s)` ≈ 1,7 req/s — tải không bao giờ vượt ngưỡng đó dù server chậm.
4. **Open** (chủ yếu). Lượt mở app đến theo hành vi người dùng; nhưng *trong một phiên*, các request nối tiếp nhau (closed nhỏ). k6 có thể mô hình bằng arrival-rate cho phiên + nhiều request tuần tự trong một iteration.
</details>

### E3
<details><summary>Xem đáp án</summary>

Bão hòa: `X = X_max = 500` → `R = N / X = 40 / 500 = 80ms` (không think time).

Think time 2s, R = 30ms: `X = N / (R + Z) = 40 / 2,03 ≈ 19,7 req/s` — server rất rảnh. Muốn tạo 500 req/s với Z = 2s cần `N ≈ 500 × 2,03 ≈ 1.015` VU.

Đây là lý do "số VU" không phải thước đo tải: 40 VU có thể là 500 req/s hoặc 20 req/s tùy think time và latency.
</details>

### E4
<details><summary>Xem đáp án</summary>

Little: để giữ 1.000 req/s khi mỗi request mất 500ms cần `1.000 × 0,5 = 500` VU đang bận. k6 chỉ có tối đa 100 → mỗi giây chỉ gửi được `100 / 0,5 = 200` request. 800 iteration/giây không được gửi.

k6 báo bằng cảnh báo *"Insufficient VUs, reached 100 active VUs and cannot initialize more"* và metric **`dropped_iterations`** > 0. `http_reqs` (r/s) thấp hơn rate cấu hình.

Hệ quả: bạn **không còn test open model** — k6 đã thành closed 100 VU. Latency đo được thấp hơn thực tế (server không bị dồn đủ), và kết luận "chịu được 1.000 req/s" là sai. Đặt threshold `dropped_iterations: ['count==0']` để bài test tự fail khi điều này xảy ra.
</details>

### E5
<details><summary>Xem đáp án</summary>

1. **CPU app (và DB)** — tài nguyên CPU có phải nút cổ chai không? (U)
2. **Pool pending / active** (Hikari `_pending`, `_active`) — có đang xếp hàng chờ connection không? (S của pool)
3. **Busy threads vs max** của HTTP connector — request có kẹt trước khi vào app không?
4. **GC pause & heap sau GC** — đuôi latency có trùng GC không? Heap có tăng dần (rò rỉ) không?
5. **DB: active sessions, lock wait, query chậm** (`pg_stat_activity`, `pg_stat_statements`) — DB có bão hòa / có lock contention không?

Thêm: **CPU của máy load generator** — để chắc chắn không đo chính công cụ.
</details>

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:** chạy `SampleApi` (`mvn -q compile exec:java -Dexec.mainClass=lab.performance.load.SampleApi`), rồi `k6 run scripts/find-knee.js` và `scripts/watch-metrics.*` song song. Xuất `--out csv=knee.csv`, lọc theo thời gian từng bậc, bỏ 10 giây ramp.

**Kết quả mong đợi** (từ `LoadLabRunner` trên máy soạn — xem [lab/README.md §4](./lab/README.md)): tới 190 req/s achieved = offered, p99 ≈ 21ms, `db_pool_waiting` = 0; ở 200 req/s p99 = 33ms (bắt đầu có hàng đợi: pool chờ = 2); ở 220 req/s achieved kẹt 199, p99 = 826ms và **tăng theo thời gian trong bậc**, `db_pool_waiting` chạm trần 60 (= 64 worker − 4 đang dùng DB; phần dư xếp hàng trong queue vô hạn của executor — không có metric); 260 req/s → p99 2,4s. Knee ≈ **200 req/s**, khớp Little `4 / 20ms = 200`.

Chênh lệch so với lý thuyết thường do: thời gian CPU 0,2ms/request, overhead HTTP, và — trên Windows — **độ phân giải timer**: `parkNanos(20ms)` có thể thành ~31ms (timer 15,6ms), kéo trần xuống `4 / 31ms ≈ 129 req/s`. Lab đã xử lý bằng `PreciseSleep` (park + spin); nếu bạn bỏ nó, bạn sẽ thấy knee tụt về ~130 — một ví dụ thật về "trần lý thuyết dựa trên S giả định; phải đo S".

Hai tiêu chí cùng chỉ một điểm: (a) achieved/offered < 0,97 lần đầu ở bậc ~200; (b) p99 > 2× mức tải thấp ở cùng bậc.
</details>

### E7
<details><summary>Xem đáp án</summary>

**Kết quả mong đợi** (closed, không think time): với 4 VU throughput 191 req/s (gần trần, mỗi VU một request 21ms); từ 8 VU trở đi throughput **phẳng 199,5 req/s**, p50 = `VU / 200` gần như chính xác: lab đo 8 VU → 40,1ms, 16 → 80,2ms, 32 → 160,4ms (64 → dự đoán ~320ms). **Không có lỗi** ở bất kỳ mức nào.

Vì sao không thấy điểm gãy: số request đồng thời ≤ số VU. Với 64 VU, tối đa 64 request trong hệ — đúng bằng số worker, 4 đang dùng DB, 60 chờ connection (< timeout 1s vì chờ tối đa `60 / 200 = 300ms`). Server không bao giờ bị ngập; hàng đợi có trần = N.

Vì sao tuyến tính: Little cho vòng lặp đóng `N = X × R`; X đã ở trần nên `R = N / X_max` — tăng N bao nhiêu, R tăng bấy nhiêu.

Bài học: closed model đo được **trần throughput** chính xác, nhưng **không** đo được latency người dùng thật thấy khi tải vượt trần.
</details>

### E8
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../AdmissionControlSolutionTest.java`](./lab/solutions/lab/performance/load/solutions/AdmissionControlSolutionTest.java) dùng `SampleApi.withMaxInflight(44)`.

Ngưỡng bằng Little: throughput trần ~200 req/s, chấp nhận chờ tối đa ~200ms → hàng đợi `200 × 0,2 = 40` + 4 đang dùng DB = **44** request trong hệ.

**Kết quả của người soạn** (260 req/s trong 5 giây):

| | achieved | lỗi | p99 request thành công |
| :--- | ---: | ---: | ---: |
| Hàng đợi vô hạn | 199 req/s | 0 (trong 5 giây; dài hơn sẽ timeout) | **1.525ms** |
| `maxInflight = 44` | 199 req/s | 263 (503 trả ngay) | **221ms** |

Vì sao tốt hơn: năng lực DB không đổi nên throughput không đổi — nhưng với hàng đợi vô hạn, *mọi* người dùng đều chờ lâu dần (và quá timeout client thì công sức server bỏ đi — "goodput" giảm). Với admission control, ~20% người dùng nhận 503 **ngay lập tức** (có thể retry có backoff, hoặc được LB chuyển sang instance khác), 80% còn lại được phục vụ trong ~200ms. Hệ thống ở trạng thái ổn định thay vì hàng đợi mọc vô hạn.

Biến thể nâng cao: thay ngưỡng cố định bằng **adaptive concurrency limit** (thuật toán kiểu TCP Vegas/AIMD — ví dụ thư viện Netflix `concurrency-limits`).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Lý do không đại diện (xếp theo ảnh hưởng):**

| # | Lý do | Cơ chế |
| :--- | :--- | :--- |
| 1 | 50 id cho 400.000 sản phẩm | cache ứng dụng + buffer pool PostgreSQL trúng ~100% → DB gần như không làm gì; production cache miss → query thật, I/O |
| 2 | Thiếu 25% `/search` và 15% `POST /cart` | endpoint đắt nhất (search: full-text/LIKE, sort) và endpoint ghi (lock, WAL) không được test; tài nguyên nghẽn thật nằm ở đó |
| 3 | Closed model 300 thread + CO | khi chậm, JMeter tự giảm tải; p99 180ms đẹp giả ([PERF-02](../02-latency-percentiles/README.md)) |
| 4 | Load generator 2 vCPU chạy 100% | "2.000 req/s" có thể là trần của JMeter; latency đo được gồm cả thời gian JMeter xếp hàng |
| 5 | Hikari `connectionTimeout` 30s | quá tải biểu hiện thành chờ 30 giây thay vì lỗi nhanh — test 10 phút có thể không đủ để thấy |
| 6 | 10 phút giữ tải | chưa thấy GC old gen, rò rỉ connection |

**2. Sửa:** (1) id ngẫu nhiên từ toàn bộ tập, phân phối Zipf theo access log; (2) mix 60/25/15 bằng 3 scenario arrival-rate tỉ lệ; (3) open model; (4) generator ≥ 4–8 vCPU hoặc phân tán, theo dõi CPU của nó, threshold `dropped_iterations`; (5) timeout chain hợp lý (Hikari ~1s) để quá tải hiện thành lỗi; (6) thêm soak 2–4 giờ.

**3. Kịch bản k6:**
- Ba scenario `ramping-arrival-rate`: `products` (60%), `search` (25%), `cart` (15%), tổng rate theo bậc 300 → 600 → 900 → 1.200 → 1.500 req/s, mỗi bậc ramp 1 phút + giữ 5 phút.
- Dữ liệu: `SharedArray` id sản phẩm lấy mẫu 50.000 từ 400.000 theo phân phối thật; từ khóa search từ log; mỗi VU giỏ hàng riêng.
- Thresholds: `http_req_failed rate<0.01`, `http_req_duration{scenario:products} p(99)<300`, `{scenario:search} p(99)<800`, `dropped_iterations count==0`.
- Metric server: CPU app/DB, Hikari active/pending, `pg_stat_activity`, `pg_stat_statements` top query, GC pause, heap sau GC, Tomcat busy threads, CPU máy k6.

**4. Dự đoán nút cổ chai:** DB — cụ thể là `/search` (query đắt, có thể không index tốt) và cache miss của `/products/{id}` làm tăng thời gian giữ connection. Little: 900 req/s × (thời gian giữ connection trung bình, giả sử 25ms) ≈ 22 connection bận — vượt pool (ví dụ 10/pod × 2 pod = 20) → pending tăng → với timeout 30s, request chờ rất lâu rồi lỗi — khớp lỗi `Connection is not available` trong production.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Load: tải mục tiêu, giữ — đạt SLO không. Stress: vượt mục tiêu, giữ — hỏng ra sao, hồi phục không. Spike: nhảy đột ngột rồi về — chịu đột biến, thời gian hồi phục. Soak: ~70% năng lực trong giờ — rò rỉ, suy giảm. Breakpoint: tăng theo bậc tới gãy — năng lực tối đa và tài nguyên nghẽn.
2. Closed: N user gửi–chờ–gửi; khi server chậm, tốc độ gửi giảm (phản hồi âm) → số request đồng thời ≤ N, không bao giờ ngập → không thấy điểm gãy; latency đo từ lúc gửi thật → CO. Open: λ độc lập với server; quá năng lực thì hàng đợi mọc vô hạn → thấy rõ điểm gãy.
3. `R = N / X = 32 / 130 ≈ 246ms` (Little cho vòng lặp đóng, X đã ở trần). Đối chiếu lab: trần 200 req/s, 32 VU → `32 / 200 = 160ms`, đo được 160,4ms.
4. Ước lượng trần bằng Little → tăng arrival rate theo bậc, mỗi bậc giữ ổn định → ghi offered, achieved, p50/p99, % lỗi, `dropped_iterations`, USE tài nguyên nghi ngờ → knee khi achieved < offered **và** p99 dựng đứng/tăng theo thời gian (kèm một tài nguyên U≈100%, S>0).
5. k6 không đủ VU để giữ lịch gửi → một phần iteration bị bỏ → tải thực tế thấp hơn cấu hình và mô hình đã thành closed → kết quả lạc quan, kết luận về năng lực không hợp lệ.
</details>
