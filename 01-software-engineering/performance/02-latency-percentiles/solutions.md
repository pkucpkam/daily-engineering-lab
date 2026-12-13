# PERF-02 · Đáp án — Latency percentiles & coordinated omission

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. **Sai.** Percentile không trung bình được. Pod tệ bị "pha loãng"; nếu lưu lượng không đều thì sai càng nặng. Phải gộp histogram (E6 đo được: avg các p99 = 215ms, p99 thật = 800ms).
2. **Sai** (nói chung). p99 của tổng ≤ p99(A) + p99(B) khi đuôi độc lập — hai sự kiện 1% hiếm khi trùng; có thể *lớn hơn* nếu đuôi tương quan dương mạnh theo cách đặc biệt. Chỉ có thể tính đúng từ phân phối của tổng (đo trực tiếp end-to-end).
3. **Sai.** Max thường **đúng** — request chờ qua pause vẫn được ghi. CO làm sai các percentile (thiếu mẫu xấu), không làm sai max. Vì vậy "max ≫ p99.9" là dấu hiệu nghi ngờ.
4. **Sai.** Closed loop gửi dồn sau pause để bù, vẫn đạt throughput trung bình (lab: đúng 12.000 request) — chính việc "bù" bằng các request nhanh làm percentile đẹp giả.
5. **Sai.** Filter chỉ bắt đầu đếm khi worker thread nhận request. Thời gian chờ trong accept queue/backlog TCP, trong hàng đợi của connector khi pool worker cạn, không được tính.
</details>

### E2
<details><summary>Xem đáp án</summary>

- Tổng = 3+4+4+5+5+6+7+9+120+2000 = 2.163 → **avg = 216,3ms**
- p50 = v[ceil(0,5 × 10)] = v[5] = **5ms**
- p90 = v[ceil(0,9 × 10)] = v[9] = **120ms**
- max = **2.000ms**

Avg 216ms gợi ý "request điển hình ~200ms" — sai: 8/10 request < 10ms. Đồng thời che mất rằng có request 2 giây (gấp 9 lần avg). Hai thông tin quan trọng nhất (đa số rất nhanh; có đuôi cực dài) đều biến mất.
</details>

### E3
<details><summary>Xem đáp án</summary>

`1 − 0,99^N`:
- N = 5 → **4,9%**
- N = 20 → **18,2%**
- N = 50 → **39,5%**

N = 20: p99 trang là `x` với `P(L ≤ x)^20 = 0,99` → `P(L ≤ x) = 0,99^(1/20) ≈ 0,9995` → **p99.95** của backend.

Sai phổ biến: "p99 trang = 80ms vì chạy song song". Song song làm latency = **max**, không phải một mẫu bất kỳ — max của nhiều mẫu luôn bị kéo về phía đuôi.
</details>

### E4
<details><summary>Xem đáp án</summary>

Dấu hiệu: p99.9 = 22ms nhưng max = 3.400ms — gấp 155 lần, không có gì ở giữa. Một cú dừng 3,4 giây trong tải 500 req/s mà chỉ đúng vài mẫu ghi nhận nó → closed loop đã ngừng gửi trong lúc dừng.

Open model 500 req/s: trong 3,4 giây có ~**1.700** request lẽ ra đến, với latency trải đều từ ~3,4s xuống ~0. Trên 50.000 mẫu đó là 3,4% → p99 lẽ ra nằm trong vùng hàng giây (cỡ `3,4 × (1 − 1/3,4) ≈ 2,4s`), chứ không phải 19ms.

Với 20 thread closed loop: chỉ tối đa 20 mẫu (mỗi thread 1) ghi nhận cú dừng → 0,04% → không chạm tới p99.9.
</details>

### E5
<details><summary>Xem đáp án</summary>

HdrHistogram lưu **số đếm theo bucket** — phép gộp là cộng từng bucket, kết quả y hệt như thể mọi mẫu được ghi vào một histogram. Summary lưu **quantile đã tính sẵn** (p99 = 120ms) — không còn thông tin về phân phối để kết hợp; không có phép toán đúng nào biến 4 giá trị p99 thành p99 chung.

Hệ quả: dashboard nhiều pod phải dùng Prometheus **histogram** (`_bucket`) và `histogram_quantile(0.99, sum by (le) (rate(..._bucket[5m])))`. Dùng summary thì chỉ xem được từng pod riêng; `avg(...{quantile="0.99"})` là con số vô nghĩa.
</details>

### E6
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../PercentileMergeSolutionTest.java`](./lab/solutions/lab/performance/latency/solutions/PercentileMergeSolutionTest.java).

**Kết quả của người soạn:** `avg(p99 từng pod) = 215,0ms`, `p99 gộp = 800,3ms` — gấp 3,7 lần.

Giải thích: pod tệ chiếm 25% lưu lượng, 10% trong số đó chậm → 2,5% toàn bộ request mất 800ms. 2,5% > 1% → p99 toàn cục nằm trong vùng 800ms. Avg các p99 "pha" 800ms với ba con số ~20ms, ra 215ms — một latency mà **không request nào có** (lại là bài học avg của [PERF-01](../01-measure-first/README.md)).
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../HedgedRequestSolutionTest.java`](./lab/solutions/lab/performance/latency/solutions/HedgedRequestSolutionTest.java), `H = 100ms` (≈ p99 backend).

**Kết quả của người soạn:** fan-out 10, p99 không hedge = **463ms**, có hedge = **189ms**; lời gọi thêm = **1,00%**.

Vì sao: chỉ 1% lời gọi vượt 100ms → chỉ 1% bị nhân bản. Bản sao có 99% khả năng xong trong 10–100ms → latency hiệu dụng ≤ 200ms trừ khi *cả hai* đều chậm (0,01%). Đuôi của từng backend bị cắt từ ~500ms xuống ~200ms, nên max của 10 cũng bị cắt.

Vì sao không `H = p50` (~55ms): 50% lời gọi bị nhân bản → tải backend tăng 1,5 lần → chính backend chậm đi (utilization tăng, xem [PERF-03](../03-littles-law-queueing/README.md)), đuôi có thể *tệ hơn*. Hedging chỉ rẻ khi đặt ở đuôi.

Biến thể nâng cao: hedge chỉ cho request idempotent (GET) — hedge một `POST /payment` là tạo thanh toán hai lần.
</details>

### E8
<details><summary>Xem đáp án</summary>

| Trường hợp | Closed p99 | Open p99 (dự đoán thô) |
| :--- | :--- | :--- |
| Gốc: pause 500ms/10s, 100 req/s | 1ms | ~410ms |
| (a) pause 2.000ms/10s, 100 req/s | **1ms** | **~1,9s** — ~22% request bị ảnh hưởng (2s pause + ~0,2s xả hàng 200 request) |
| (b) pause 500ms/10s, 20 req/s | **1ms** (nhưng p99.9 xấu: 11 mẫu / 2.400 = 0,46%) | **~450ms** — vẫn ~5% request bị ảnh hưởng |

Quy luật:
- **Open:** tỉ lệ mẫu xấu ≈ `(pause + thời gian xả) / chu kỳ` — phụ thuộc **hành vi server**, gần như không phụ thuộc rate (trừ phần xả hàng đợi). Đúng với điều người dùng trải nghiệm.
- **Closed:** tỉ lệ mẫu xấu ≈ `số pause × số thread / tổng số mẫu` — phụ thuộc **cấu hình load generator**. Rate càng cao, càng nhiều mẫu "tốt" pha loãng → percentile càng đẹp giả. Pause dài hơn **không** làm closed p99 xấu đi — đó là phần nguy hiểm nhất.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Giả thuyết:**

| Giả thuyết | Kiểm chứng |
| :--- | :--- |
| H1: CO — JMeter 200 thread closed loop không ghi nhận các request đến trong GC pause | max 2,9s trong load test nhưng p99 140ms; chạy lại bằng k6 `constant-arrival-rate` 1.150 req/s |
| H2: load test quá ngắn — 15 phút chưa đủ để old gen đầy, chưa có mixed/Full GC dài (production bắt đầu từ 19:50, sau nhiều giờ chạy) | GC log của lần load test: có pause > 1s không? Chạy soak test 2–4 giờ ([PERF-05](../05-load-testing/README.md)) |
| H3: dữ liệu/cache khác — production có catalog lớn hơn, cache nhiều object sống lâu → old gen lớn | so heap usage sau GC giữa test và prod; heap histogram |
| H4: fan-out 6 khuếch đại pause của các service con | tracing: request chậm có span con nào chậm? |

**2. Ước lượng p99 open model:** pause ~2,2s mỗi 180s → tỉ lệ thời gian dừng `f = 2,2/180 ≈ 1,2%`. Người dùng đến trong pause chờ đều từ 0 đến 2,2s. `P(latency > x) ≈ f × (1 − x/2,2)`. Đặt = 1%: `1 − x/2,2 = 0,01/0,012 ≈ 0,83` → `x ≈ 0,37s`. Chỉ riêng app đã cho **p99 ≈ 370ms > SLO 300ms** — load test lẽ ra phải fail (nếu đủ dài để có GC đó và đo open model).

**3. Fan-out 6:** `1 − 0,99^6 ≈ 5,9%` request `/catalog` dính ít nhất một pause → p99 của `/catalog` nằm sâu trong vùng pause, cỡ `2,2 × (1 − 0,01/0,059) ≈ 1,8s` — khớp quan sát 2,1s.

**4. Đề xuất:**
- Quy trình: open model (k6 `constant-arrival-rate` hoặc JMeter Arrivals Thread Group); thêm soak test ≥ 2 giờ ở tải cao điểm; tiêu chí ký duyệt: p99 **và** p99.9 **và** max, đo ở Nginx, kèm GC log không có pause > 500ms.
- Hệ thống: điều tra vì sao mixed/Full GC dài (heap sizing, object sống lâu trong cache → [JVM-06](../../java-jvm/06-gc-fundamentals-g1/README.md), [JVM-08](../../java-jvm/08-gc-log-analysis/README.md)); cân nhắc ZGC ([JVM-07](../../java-jvm/07-zgc-low-latency/README.md)); hedged request cho các lời gọi con idempotent; SLO các service con theo p99.9.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Percentile là thống kê thứ tự, không tuyến tính: trung bình làm mất phân phối và trọng số lưu lượng của mỗi pod. Cách đúng: gộp histogram (cộng bucket) rồi tính percentile — `histogram_quantile(0.99, sum by (le)(rate(x_bucket[5m])))`.
2. Service 1ms, pause 500ms, tải 100 req/s. Closed loop: request gửi lúc pause chờ 500ms (1 mẫu), 49 request lẽ ra gửi lúc t=10..490ms **không được gửi**; sau đó gửi dồn, mỗi cái ghi 1ms. Bị bỏ sót: 49 mẫu với latency 490, 480, …, 10ms. Kết quả p99 1ms thay vì ~410ms.
3. Ghi 500ms, rồi tự thêm 490, 480, …, 10ms (các mẫu > interval) — mô phỏng các request lẽ ra đã đến mỗi 10ms trong lúc chờ.
4. p99.9: `P(L ≤ x)^10 = 0,99` → `P(L ≤ x) = 0,99^0,1 ≈ 0,999`. Request chậm khi *bất kỳ* backend nào chậm, nên xác suất chậm cộng dồn ~10 lần.
5. Bucket theo lũy thừa 2 (độ lớn), mỗi bucket chia tuyến tính thành đủ sub-bucket cho số chữ số có nghĩa yêu cầu (3 chữ số → 2.048 sub-bucket). Sai số tương đối cố định ở mọi độ lớn; số bucket tăng theo log của phạm vi, không theo tuyến tính.
</details>
