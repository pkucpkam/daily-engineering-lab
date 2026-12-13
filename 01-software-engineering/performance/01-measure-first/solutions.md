# PERF-01 · Đáp án — Phương pháp: đo trước, tối ưu sau

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. **Không dùng được.** Thiếu cả 4: không SLI, không ngưỡng, không tải, không ràng buộc. Không có điểm dừng.
2. **Dùng kém.** Có SLI và ngưỡng nhưng SLI là avg (giấu đuôi), không có điều kiện tải (100ms ở 1 req/s là vô nghĩa), không ràng buộc lỗi (trả 500 sau 5ms cũng "đạt").
3. **Dùng được.** Đủ SLI (p99, đo ở LB — thấy cả thời gian chờ trước app), ngưỡng, tải, ràng buộc lỗi. Có thể bổ sung kích thước dữ liệu.
4. **Không dùng được như mục tiêu cuối.** Tương đối với một baseline không rõ điều kiện; "50%" của avg hay p99? Có thể dùng làm *hướng*, không làm *tiêu chí nghiệm thu*.

Sai phổ biến: coi (2) là đủ vì "có số". Có số nhưng sai chỉ số thì vẫn tối ưu sai.
</details>

### E2
<details><summary>Xem đáp án</summary>

- avg = (9.800 × 2 + 200 × 500) / 10.000 = (19.600 + 100.000) / 10.000 = **11,96ms**
- p50 = **2ms** (phần tử thứ 5.000)
- p99 = phần tử thứ `ceil(0,99 × 10.000) = 9.900` > 9.800 → **500ms**

Avg ≈ 12ms **không đúng với ai**: 98% người dùng thấy 2ms (nhanh hơn avg 6 lần), 2% thấy 500ms (chậm hơn avg 40 lần). Cải thiện "avg 12ms → 8ms" có thể đến từ việc cắt 200 request chậm xuống 300ms — vẫn tệ — hoặc từ tăng tốc 98% đã nhanh; avg không phân biệt được.
</details>

### E3
<details><summary>Xem đáp án</summary>

a) 200 − 5 + 0,5 = **195,5ms** (nhanh hơn 2,3%). Amdahl: p = 0,025, s = 10 → 1/(0,975 + 0,0025) ≈ 1,023.
b) 200 − 120 + 60 = **140ms** (nhanh hơn 1,43 lần).
c) Cần cắt ≥ 100ms. Bỏ hẳn service call (50ms) → 150ms; bỏ hẳn logic → 175ms. **Chỉ DB** đủ lớn: phải đưa DB từ 120ms xuống < 20ms (nhanh hơn ≥ 6 lần) — khả thi nếu nguyên nhân là thiếu index/N+1, không khả thi nếu query vốn đã tối ưu (khi đó phải đổi thiết kế: cache, song song hóa DB và service call → `max(120, 50)` thay vì `120 + 50`).

Sai phổ biến: chọn "serialize" vì dễ làm. Dễ làm ≠ có tác dụng.
</details>

### E4
<details><summary>Xem đáp án</summary>

| Chỉ số | Loại | Tài nguyên / dịch vụ |
| :--- | :--- | :--- |
| `hikaricp_connections_pending` | USE — **S** | connection pool |
| `http_server_requests_seconds{quantile="0.99"}` | RED — **D** | endpoint |
| `executor.queue.size()` | USE — **S** | executor nội bộ |
| request 5xx/giây | RED — **E** | dịch vụ |
| `% CPU` | USE — **U** | CPU |
| thread `BLOCKED` trên monitor | USE — **S** | lock |
| `RejectedExecutionException`/phút | USE — **E** | executor |
| req/s `GET /quote` | RED — **R** | endpoint |

Điểm hay nhầm: `queue.size()` là **Saturation**, không phải Utilization — utilization của executor là `activeCount / poolSize`.
</details>

### E5
<details><summary>Xem đáp án</summary>

**(a) p50 giữ nguyên, p99 tăng 11 lần** → phần lớn request không đổi; thứ gì đó **thỉnh thoảng** xảy ra.
- Khả năng cao: cache miss mới (TTL ngắn hơn, key đổi), lock contention / chờ pool khi tải đỉnh, GC pause dài hơn, retry/timeout với downstream.
- Ít khả năng: code đường chính chậm đi (sẽ đẩy p50), plan DB đổi cho query chính (đẩy p50).

**(b) p50 tăng 3 lần, p99 tăng 3 lần** → **mọi** request chậm đi đều.
- Khả năng cao: thêm công việc trên đường chính (query mới, plan DB tệ hơn, thuật toán đổi), CPU bị chia sẻ (ít core hơn, noisy neighbor), logging đồng bộ thêm vào.
- Ít khả năng: sự kiện hiếm như GC pause riêng lẻ hay cache miss lẻ tẻ (chỉ đẩy đuôi).
</details>

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**

1. Mục tiêu ví dụ: *p99 `quote` < 5ms trong tải lab, không lỗi*.
2. Baseline (số người soạn): `avg = 2,84ms`, `p50 = 0,04ms`, `p90 = 0,07ms`, `p99 = 47,4ms`, `max = 52ms`, n = 10.000. Avg nằm trong "khoảng trống" giữa đỉnh hit (~0,04ms) và đỉnh miss (~47ms).
3. Tỉ trọng: `loadCustomer` 98,5%, `price` 1,5%, `render` 0,1%; 6% request gọi customer-service.
4. Vì sao `loadCustomer` p50 ≈ 0 mà chiếm đa số tổng: chỉ 6% request bị miss, nhưng mỗi miss ≈ 47ms ≈ 1.000 lần một request hit. `0,06 × 47ms ≈ 2,8ms` mỗi request trung bình — gần bằng toàn bộ avg.
5. `renderFast`: p (render) ≈ 0,001, s ≈ 5–10 → speedup ≈ 1,001. Dự đoán: không thay đổi quá nhiễu đo. Kết quả: avg 2,84 → 2,83ms. Khớp.
6. TTL 10 phút: dự đoán miss = 0 sau warmup, avg giảm > 50%, p99 về cỡ thời gian `price`. Kết quả: avg 0,04ms, p99 0,10ms, 0 lời gọi downstream. Khớp → giả thuyết đúng.

Số cụ thể của người soạn: xem [lab/README.md §4](./lab/README.md).

Sai phổ biến: kết luận "loadCustomer chậm, cần làm nhanh hàm loadCustomer". Hàm không chậm; **tỉ lệ miss** cao. Fix là cấu hình cache (TTL, warmup, refresh-ahead), không phải code nhanh hơn.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/lab/performance/measure/solutions/PriceDominatesSolutionTest.java`](./lab/solutions/lab/performance/measure/solutions/PriceDominatesSolutionTest.java).

Điểm mấu chốt: phải **làm nóng cache cho toàn bộ 200 khách một cách tất định** trước khi đo. Warmup mặc định gọi 2.000 lần với khách ngẫu nhiên — xác suất sót ít nhất một khách là `≈ 200 × e^-10 ≈ 1%`. Chỉ một lần miss (40ms) trong pha đo đã bằng tổng thời gian `price` của hàng trăm request → test chập chờn 1/100 lần. Đây chính là bẫy "baseline không cùng điều kiện cache": số đo phụ thuộc trạng thái cache mà bạn không kiểm soát. Test cũng assert `downstreamCalls() == 0` để chứng minh điều kiện đó.

Bước tiếp theo: `price` là CPU thuần (~vòng 40.000 phép tính). Lựa chọn: (1) cache kết quả giá theo `(sku, tier)` — chỉ có 300 × 2 tổ hợp → p (price) ≈ 0,9 với s rất lớn → speedup ≈ 10 lần; (2) tối ưu thuật toán — cần JMH ([PERF-04](../04-jmh-microbenchmark/README.md)) và profiler ([PERF-06](../06-profiling-flame-graph/README.md)) để biết nên sửa gì. Dự đoán trước khi làm (1): avg từ ~0,1ms xuống ~0,01ms.
</details>

### E8
<details><summary>Xem đáp án</summary>

```java
// Java 7, Servlet 3.0 (JBoss AS 7)
public class TimingFilter implements Filter {
    private static final Logger LOG = Logger.getLogger("access-timing");

    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        long start = System.nanoTime();
        HttpServletResponse http = (HttpServletResponse) res;
        int status = 500;                           // nếu chain ném exception, coi như 500
        try {
            chain.doFilter(req, res);
            status = http.getStatus();
        } finally {
            long micros = (System.nanoTime() - start) / 1000;
            LOG.info(((HttpServletRequest) req).getRequestURI() + " " + status + " " + micros);
        }
    }
    public void init(FilterConfig c) { }
    public void destroy() { }
}
```

Tính percentile theo URI (Git Bash), log dạng `... /quote 200 1834`:

```bash
# p50, p99, max, n cho một URI
grep ' /quote ' access-timing.log | awk '{print $NF}' | sort -n \
 | awk '{v[NR]=$1} END {
     p50=v[int(NR*0.50 + 0.999999)]; p99=v[int(NR*0.99 + 0.999999)];
     printf "n=%d p50=%dus p99=%dus max=%dus\n", NR, p50, p99, v[NR] }'
```

Lưu ý: (1) `status=500` mặc định + `finally` để request ném exception vẫn được ghi — bỏ qua chúng là bỏ đúng những request tệ nhất; (2) đo ở filter vẫn **không thấy** thời gian chờ trong accept queue của connector (xem [PERF-02](../02-latency-percentiles/README.md)); (3) dùng `int(x + 0.999999)` để mô phỏng `ceil`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Giả thuyết:**

| Giả thuyết | Dự đoán nếu đúng | Kiểm chứng rẻ nhất |
| :--- | :--- | :--- |
| H1: dữ liệu tăng | thời gian tăng ~8% (tuyến tính) hoặc hơn nếu O(n²) | so `rows` và `took` các tháng; chạy v3.2 trên dữ liệu tháng 10 |
| H2: cột mới gọi customer-service mỗi dòng (N+1 qua HTTP) | số lời gọi ≈ số dòng; thời gian thêm ≈ rows × latency/call | đếm request tới customer-service trong 1 lần export (access log của service đó) |
| H3: GC / heap | GC log có pause dài; % thời gian GC cao | đọc GC log — nhưng heap 2G→4G không đổi gì đã gần như loại trừ |
| H4: query DB đổi plan | thời gian trong DB tăng | timer quanh query chính / `EXPLAIN ANALYZE` |

**2. Anti-method:** tăng heap (random change, không có bằng chứng GC); đổi thư viện Excel (streetlight — chỗ quen thuộc, không đo tỉ trọng); đo cải thiện "10%" trên local với dữ liệu khác prod.

**3. Time budget:** `queryRows` (timer quanh JDBC), `fetchCustomerTier` (timer + **bộ đếm số lời gọi**), `buildWorkbook`, `writeResponse`. Thêm: tổng CPU time của thread (`ThreadMXBean.getCurrentThreadCpuTime`) so với wall time → biết bao nhiêu % là chờ.

**4. Kết luận:** 48.210 × 0,5ms ≈ 24 giây = khớp với phần tăng (6 → 30 giây). Root cause: **N+1 qua HTTP** — mỗi dòng một lời gọi đồng bộ. 8% dữ liệu tăng chỉ đóng góp ~0,5 giây.

Fix: số khách khác nhau trong báo cáo thường ít hơn nhiều số dòng → gom `distinct customerId`, gọi batch API (hoặc cache theo `customerId` trong phạm vi request). Giả sử 3.000 khách, batch 500/lần, ~20ms/batch → 6 lời gọi ≈ 0,12 giây. Dự đoán: 31,5 giây → ~7,6 giây (Amdahl: p = 0,78, s ≈ 200 → 1/(0,22 + 0,004) ≈ 4,5×).

Phòng ngừa: metric "số lời gọi downstream mỗi request" + alert khi > ngưỡng; test tích hợp assert số lời gọi tới stub ≤ k; checklist review: "vòng lặp nào gọi I/O?".
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. (a) Hỏi 5 câu: vì sao nghĩ chậm, từng nhanh không, đổi gì, đo bằng latency nào, ai bị. (b) Xem RED theo endpoint: p50 vs p99, req/s, lỗi — xác định đuôi hay toàn bộ. (c) Đối chiếu thời điểm với deploy/cấu hình/dữ liệu. (d) Đặt mục tiêu có số. (e) Lấy baseline và time budget (span/timer) để biết giai đoạn nào thống trị — rồi mới đọc code của giai đoạn đó.
2. Latency lưỡng đỉnh (hit 1ms / miss 40ms, 5% miss) có avg ≈ 3ms — giá trị không request nào có. Avg là trọng tâm khối lượng, không phải giá trị điển hình; với phân phối nhiều đỉnh hoặc đuôi dài nó rơi vào khoảng trống.
3. RED nhìn request (triệu chứng), USE nhìn tài nguyên (nguyên nhân). Saturation: connection pool → `pending`; executor → `queue.size()`; lock → số thread `BLOCKED`; HTTP thread pool → accept queue/backlog.
4. `1 / (0,99 + 0,01/100) = 1 / 0,9901 ≈ 1,01` → nhanh hơn tối đa ~1%.
5. Cùng tải và mix request, cùng dữ liệu, cùng trạng thái warmup (JIT + cache), cùng môi trường (CPU, JDK, flag), chạy lặp ≥ 3 lần và biết độ dao động; báo cáo phân phối (p50/p99/max/n), không chỉ avg.
</details>
