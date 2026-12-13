# PERF-01 · Bài tập — Phương pháp: đo trước, tối ưu sau

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 15' |
| 🟡 L2 — Apply | Viết code / phân tích tình huống cụ thể | 3 | 60–90' |
| 🔴 L3 — Deep | Debug, thiết kế, đo đạc, tình huống mở | 1 | 2–3h |
| 🏆 Challenge | Mini-project gắn với capstone | 1 | cuối tuần |

---

## 🟢 L1 — Recall

### E1. Mục tiêu nào dùng được?
Đánh giá từng mục tiêu: dùng được không, thiếu thành phần nào (SLI / ngưỡng / điều kiện tải / ràng buộc)?
1. "Trang checkout phải nhanh."
2. "Avg latency `POST /order` < 100ms."
3. "p99 `POST /order` < 400ms đo ở load balancer, ở 150 req/s, tỉ lệ lỗi < 0,5%."
4. "Giảm latency 50% so với tháng trước."

### E2. Avg nói dối
Một endpoint có 10.000 request: 9.800 request mất 2ms, 200 request mất 500ms.
Tính avg, p50, p99. Avg có phản ánh trải nghiệm của *bất kỳ* nhóm người dùng nào không?

### E3. Amdahl
Request 200ms gồm: DB 120ms, gọi service khác 50ms, business logic 25ms, serialize 5ms.
a) Serialize nhanh hơn 10 lần → request còn bao nhiêu ms?
b) DB nhanh hơn 2 lần → còn bao nhiêu?
c) Muốn request < 100ms mà chỉ được sửa một giai đoạn — giai đoạn nào khả thi?

### E4. RED hay USE?
Xếp mỗi chỉ số vào R, E, D (RED) hoặc U, S, E (USE) và ghi tài nguyên/dịch vụ tương ứng:
`hikaricp_connections_pending`, `http_server_requests_seconds{quantile="0.99"}`, `executor.queue.size()`, số request 5xx/giây, `% CPU`, số thread `BLOCKED` trên một monitor, `RejectedExecutionException`/phút, req/s của `GET /quote`.

### E5. p50 hay p99?
Sau deploy, dashboard cho thấy: (a) p50 từ 20→20ms, p99 từ 80→900ms; (b) p50 từ 20→60ms, p99 từ 80→240ms. Với mỗi trường hợp, nêu 2 nhóm nguyên nhân có khả năng và 2 nhóm ít khả năng.

---

## 🟡 L2 — Apply

### E6. Điều tra endpoint trong lab theo checklist
**Bối cảnh:** `OrderQuoteEndpoint` trong [lab](./lab/README.md) bị phàn nàn chậm.
**Yêu cầu:** Chạy lab, rồi viết vào `my-notes.md` một **báo cáo điều tra 1 trang** gồm: mục tiêu có số (tự đặt), baseline (p50/p99/max/n), bảng tỉ trọng giai đoạn, giả thuyết + dự đoán có số, kết quả sau thay đổi, kết luận.
**Tiêu chí hoàn thành:**
- [ ] Có dự đoán bằng số **trước** khi chạy từng cấu hình.
- [ ] Giải thích bằng Amdahl vì sao `renderFast` không giúp.
- [ ] Chỉ ra vì sao `loadCustomer` chiếm phần lớn **tổng** thời gian dù p50 của nó gần 0.

<details><summary>💡 Hint</summary>

Nhìn p50 vs p99 của tổng request: phần lớn request không gọi downstream. Phân phối lưỡng đỉnh → tỉ trọng tổng thời gian của một giai đoạn có thể đến từ một số ít request rất chậm.
</details>

### E7. Thêm phân rã cho giai đoạn `price`
**Bối cảnh:** Sau khi sửa cache, `price` trở thành giai đoạn lớn nhất.
**Yêu cầu:** Viết test JUnit trong `lab/solutions/` chứng minh: sau khi sửa cache (TTL 10 phút), `price` chiếm > 80% tổng thời gian và p99 tổng < 2ms. Sau đó đề xuất (không cần code) bước tối ưu tiếp theo và cách đo nó.
**Tiêu chí hoàn thành:**
- [ ] `mvn verify` chạy test mới và pass.
- [ ] Đề xuất có dự đoán số dựa trên Amdahl.

<details><summary>💡 Hint</summary>

Dùng lại `MeasureFirstRunner.run(new OrderQuoteEndpoint(600_000, 40, false), n)` và `stageShare()`. Chú ý: cache lạnh lúc đầu — warmup trong `run` gọi 2.000 request với 2.000 khách ngẫu nhiên, chưa chắc phủ hết.
</details>

### E8. RED cho app legacy không có Micrometer
**Bối cảnh:** App Java 7 trên JBoss AS 7, chỉ có log file.
**Yêu cầu:** Viết một `javax.servlet.Filter` (Java 7, không lambda) ghi một dòng log mỗi request: `uri`, `status`, `durationMicros`. Rồi viết lệnh Git Bash (`grep`/`awk`/`sort`) tính p50, p99, max và số request theo `uri` từ file log.
**Tiêu chí hoàn thành:**
- [ ] Filter dùng `System.nanoTime()` và ghi cả request lỗi (`finally`).
- [ ] Lệnh tính percentile chạy được trên file log mẫu 1.000 dòng bạn tự tạo.

<details><summary>💡 Hint</summary>

Percentile thứ `q` của `n` giá trị đã sort tăng dần là phần tử ở vị trí `ceil(q × n)`. `sort -n` + `awk` với mảng là đủ. Status: dùng `HttpServletResponseWrapper` vì Servlet 3.0 đã có `getStatus()`.
</details>

---

## 🔴 L3 — Deep

### E9. Ticket: "Báo cáo xuất Excel chậm sau khi lên version 3.2"
**Tình huống:**
> Từ thứ Hai, `GET /report/export?month=…` mất 25–40 giây (trước đây ~6 giây). Dev đã thử: tăng heap từ 2G lên 4G (không đổi), đổi thư viện Excel sang SXSSF streaming (nhanh hơn 10% trong test local). Version 3.2 thêm cột "hạng khách hàng" lấy từ customer-service. Dữ liệu tháng 11 nhiều hơn tháng 10 khoảng 8%.
> Log mẫu: `export month=2026-11 rows=48210 took=31544ms`.

**Yêu cầu:**
1. Liệt kê ≥ 3 giả thuyết. Với mỗi cái: dự đoán số đo nếu nó đúng, và cách kiểm chứng rẻ nhất.
2. Chỉ ra những anti-method team đã dùng.
3. Thiết kế bảng time budget cho request này (giai đoạn nào, đo bằng gì).
4. Giả sử bảng cho thấy `fetchCustomerTier` chiếm 78%, mỗi lời gọi ~0,5ms, 48.210 lời gọi. Kết luận root cause, đề xuất fix, dự đoán latency sau fix, và cách phòng ngừa.

**Tiêu chí hoàn thành:** mỗi giả thuyết có dự đoán định lượng; kết luận dùng Amdahl; có cả fix và phòng ngừa (test/metric/alert).

<details><summary>💡 Hint</summary>

8% dữ liệu không giải thích được 5 lần thời gian. Heap không đổi → không phải GC. "Thêm cột lấy từ service khác" + "48.210 dòng" → đếm số lời gọi ra ngoài.
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** [Project 1 — Distributed backend system](../../../04-projects/01-distributed-backend-system/MILESTONES.md)
**Mô tả:** Viết `PERFORMANCE.md` cho project: mục tiêu SLO cho 3 endpoint chính (đủ 4 thành phần), bảng RED + USE bạn sẽ đo (metric cụ thể), và quy trình baseline lặp lại được (lệnh chạy tải, dữ liệu seed, số lần chạy).
**Definition of Done:** người khác đọc `PERFORMANCE.md` có thể chạy lại baseline và ra số trong ±10% của bạn.
