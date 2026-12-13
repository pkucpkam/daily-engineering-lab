# PERF-05 · Bài tập — Load testing với k6 / Gatling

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

### E1. Chọn loại test
Với mỗi câu hỏi, chọn load / stress / spike / soak / breakpoint test và mô tả profile tải (rate theo thời gian):
1. "Hệ thống có giữ p99 < 300ms ở tải cao điểm dự kiến 800 req/s không?"
2. "Có rò rỉ connection hay memory khi chạy cả đêm không?"
3. "Flash sale 20:00 tải nhảy từ 200 lên 3.000 req/s trong 10 giây — hệ có sống và hồi phục không?"
4. "Hệ thống chịu tối đa bao nhiêu trước khi SLO vỡ?"
5. "Khi vượt năng lực, hệ thống hỏng kiểu gì — từ chối gọn gàng hay sập dây chuyền?"

### E2. Open hay closed?
Với mỗi hệ thống, mô hình tải nào sát thực tế hơn? Giải thích.
1. Website bán hàng công khai.
2. 20 batch worker kéo job từ queue.
3. App nội bộ cho 50 nhân viên kế toán, mỗi người thao tác rồi đọc kết quả ~30 giây.
4. Mobile app gọi API khi người dùng mở app.

### E3. Little cho closed model
Closed model 40 VU, không think time. Server có throughput trần 500 req/s. Ở trạng thái bão hòa, latency trung bình k6 báo là bao nhiêu? Nếu thêm think time 2 giây cho mỗi VU, throughput là bao nhiêu (giả sử server chưa bão hòa, latency 30ms)?

### E4. `maxVUs` của k6
Chạy `constant-arrival-rate` 1.000 req/s với `preAllocatedVUs: 50, maxVUs: 100`. Server bắt đầu chậm, latency 500ms. Điều gì xảy ra với tải thực tế k6 tạo ra, và k6 báo hiệu điều đó thế nào? Hệ quả cho kết luận của bạn?

### E5. Ghép số client và server
Kể 5 metric phía server bạn cần xem cùng lúc với kết quả k6 khi tìm điểm gãy, và mỗi metric trả lời câu hỏi gì.

---

## 🟡 L2 — Apply

### E6. Tìm điểm gãy của SampleApi bằng k6
**Bối cảnh:** chạy `SampleApi` (lab) trên cổng 8080 và `scripts/find-knee.js`.
**Yêu cầu:** Chạy k6, đồng thời chạy `scripts/watch-metrics.*`. Vẽ (Excel) throughput đạt được và p99 theo arrival rate. Xác định knee point bằng hai tiêu chí: (a) throughput ngừng tăng theo tải, (b) p99 vượt 2× giá trị ở tải thấp. So với dự đoán Little (`4 / 20ms`).
**Tiêu chí hoàn thành:**
- [ ] Bảng 8 bậc: offered rate, achieved rate, p50, p99, lỗi %, `db_pool_waiting`.
- [ ] Knee point với số cụ thể, chênh lệch so với lý thuyết được giải thích.
- [ ] Nếu không có k6: dùng `LoadLabRunner` (Java) và ghi rõ.

<details><summary>💡 Hint</summary>

Ở mỗi bậc chỉ dùng số liệu sau khi đã giữ tải ≥ 20 giây (bỏ phần ramp). Quá điểm gãy, latency tăng **theo thời gian** chứ không ổn định — so p99 của nửa đầu và nửa sau bậc.
</details>

### E7. Closed model che điểm gãy
**Yêu cầu:** Chạy `scripts/closed-vus.js` với VUS = 4, 8, 16, 32, 64. Ghi throughput và p99. Giải thích vì sao closed model không bao giờ cho thấy lỗi hay latency "vô hạn" như open model ở tải 260 req/s, và vì sao latency tăng **tuyến tính** theo số VU sau điểm bão hòa.
**Tiêu chí hoàn thành:**
- [ ] Bảng VU / throughput / p50 / p99.
- [ ] Kiểm tra Little: `p50 ≈ VU / throughput` (sai lệch ≤ 20%).

<details><summary>💡 Hint</summary>

Ở closed model, số request đồng thời không bao giờ vượt số VU. Server không thể "bị ngập".
</details>

### E8. Thêm giới hạn hàng đợi và đo lại
**Bối cảnh:** `SampleApi` dùng `Executors.newFixedThreadPool(64)` — hàng đợi vô hạn trước worker.
**Yêu cầu:** Đổi thành `ThreadPoolExecutor` với `ArrayBlockingQueue` dung lượng `Q` và trả 503 ngay khi đầy (gợi ý: bắt `RejectedExecutionException` không đủ — `HttpServer` tự xử lý; cách đơn giản: đếm `inflight` và trả 503 nếu vượt ngưỡng). Chọn `Q` bằng Little để chờ tối đa ~200ms. Chạy lại bậc 260 req/s, so p99 của request **thành công** và tỉ lệ lỗi trước/sau.
**Tiêu chí hoàn thành:**
- [ ] Công thức chọn ngưỡng.
- [ ] Bảng trước/sau ở 260 req/s: achieved, p99 thành công, lỗi %.
- [ ] Giải thích vì sao từ chối sớm lại tốt hơn cho người dùng.

<details><summary>💡 Hint</summary>

Throughput trần ~200 req/s → chờ tối đa 200ms ứng với `200 × 0,2 = 40` request trong hàng. Ngưỡng inflight ≈ 4 (đang dùng DB) + 40.
</details>

---

## 🔴 L3 — Deep

### E9. Ticket: "Load test báo 2.000 req/s, production gãy ở 900"
**Tình huống:**
> Kết quả load test trước go-live (JMeter, 300 thread, ramp 60s, giữ 10 phút, chạy từ 1 máy ảo 2 vCPU trong cùng VPC): throughput đạt 2.000 req/s, p99 = 180ms, 0% lỗi, CPU app 55%. Production: ở 900 req/s p99 = 3s, lỗi 4% (`HikariPool-1 - Connection is not available, request timed out after 30000ms`).
> Kịch bản test: mỗi thread lặp `GET /products/{id}` với `id` lấy từ CSV 50 sản phẩm. Production: 60% `GET /products/{id}` trên 400.000 sản phẩm, 25% `GET /search?q=...`, 15% `POST /cart`.
> Máy chạy JMeter lúc test: CPU 100%.

**Yêu cầu:**
1. Liệt kê ≥ 5 lý do kết quả load test không đại diện, xếp theo mức ảnh hưởng.
2. Với mỗi lý do, cách sửa trong kịch bản/hạ tầng test.
3. Thiết kế lại kịch bản k6 (mô tả scenario, executor, mix, dữ liệu, thresholds, thời lượng) và danh sách metric server cần thu.
4. Dự đoán: khi test lại đúng cách, nút cổ chai đầu tiên có khả năng là gì? Lý do?

**Tiêu chí hoàn thành:** mỗi lý do có cơ chế; kịch bản có executor open model với rate cụ thể; có tiêu chí pass/fail bằng số.

<details><summary>💡 Hint</summary>

50 id → cache/buffer pool trúng 100%. Load generator CPU 100% → chính nó là nút cổ chai, và closed model + CO ([PERF-02](../02-latency-percentiles/README.md)). Không có `/search`. Hikari timeout 30s.
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** [Project 1 — Distributed backend system](../../../04-projects/01-distributed-backend-system/MILESTONES.md)
**Mô tả:** Viết bộ k6 cho project: một scenario `ramping-arrival-rate` tìm knee với mix endpoint theo tỉ lệ thật, dữ liệu sinh ngẫu nhiên đủ lớn, thresholds theo SLO; chạy kèm Prometheus/Grafana (RED + USE). Ghi `LOADTEST.md`: knee point, tài nguyên bão hòa đầu tiên, và capacity khuyến nghị (70% knee).
**Definition of Done:** chạy lại được bằng một lệnh; báo cáo có đồ thị throughput/p99 theo tải và metric server ở cùng trục thời gian.
