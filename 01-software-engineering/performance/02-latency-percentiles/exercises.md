# PERF-02 · Bài tập — Latency percentiles & coordinated omission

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

### E1. Đúng hay sai? Giải thích.
1. p99 của dịch vụ = trung bình p99 của 4 pod chạy dịch vụ đó.
2. Nếu A có p99 = 50ms và B có p99 = 30ms thì request gọi A rồi B tuần tự có p99 = 80ms.
3. Closed-loop load generator cho max latency sai.
4. Load test đạt đúng throughput mục tiêu thì không thể bị coordinated omission.
5. Đo latency bằng `Filter` servlet tránh được coordinated omission vì đo ở server.

### E2. Tính tay
10 mẫu latency (ms): `3, 4, 4, 5, 5, 6, 7, 9, 120, 2000`. Tính avg, p50, p90 (nearest-rank), max. Nếu chỉ báo avg, người đọc sẽ hiểu sai gì?

### E3. Fan-out
Một trang gọi song song N backend độc lập, mỗi backend p99 = 80ms. Tính tỉ lệ lượt tải trang có ít nhất một backend > 80ms với N = 5, 20, 50. Với N = 20, p99 của trang tương ứng percentile nào của backend?

### E4. Chữ ký của CO
Kết quả load test: `n=50.000, p50=12ms, p99=19ms, p99.9=22ms, max=3.400ms`, throughput đạt 500 req/s đúng mục tiêu, closed loop 20 thread. Vì sao bạn nghi ngờ? Ước lượng (thô) số mẫu lẽ ra phải chậm trong cú 3,4 giây đó nếu tải là open 500 req/s.

### E5. HdrHistogram
Vì sao HdrHistogram gộp được (`add`) còn Prometheus `summary` (quantile tính sẵn ở client) thì không? Hệ quả cho dashboard nhiều pod?

---

## 🟡 L2 — Apply

### E6. Chứng minh "trung bình các p99" sai
**Bối cảnh:** dashboard lấy p99 mỗi pod rồi tính avg.
**Yêu cầu:** Viết test JUnit trong `lab/solutions/` tạo 4 histogram "pod": 3 pod khỏe (latency 5–20ms), 1 pod bị GC dài (10% request 800ms) với **lưu lượng như nhau**. So sánh avg của 4 p99 với p99 của histogram gộp.
**Tiêu chí hoàn thành:**
- [ ] Test pass, assert p99 gộp > 3 × avg các p99.
- [ ] Ghi vào `my-notes.md` hai con số và giải thích bằng lời.

<details><summary>💡 Hint</summary>

Pod tệ chiếm 1/4 traffic, 10% request của nó chậm → 2,5% toàn bộ request chậm → p99 gộp nằm trong vùng 800ms. Còn avg của p99 = (3 × ~20 + 800)/4.
</details>

### E7. Hedged request giảm đuôi fan-out
**Bối cảnh:** dùng `FanOut` trong lab (backend p99 = 100ms, p99.9 ≈ 460ms, fan-out 10 → p99 ≈ 459ms).
**Yêu cầu:** Mô phỏng hedging: nếu một lời gọi chưa xong sau `H` ms, gửi bản sao (latency độc lập), lấy kết quả về trước. Chọn `H` hợp lý, đo p99 fan-out mới và **% lời gọi thêm**.
**Tiêu chí hoàn thành:**
- [ ] p99 fan-out-10 giảm xuống < 250ms.
- [ ] Số lời gọi thêm < 3% tổng số lời gọi.
- [ ] Giải thích vì sao không hedge ở `H = p50`.

<details><summary>💡 Hint</summary>

Latency có hedge = `min(L1, H + L2)` nếu `L1 > H`. Chọn `H` gần p99 của backend.
</details>

### E8. Đổi tham số, dự đoán trước
**Yêu cầu:** Trong `LatencyLabRunner`, lần lượt đổi (a) pause 500ms → 2.000ms, (b) tải 100 → 20 req/s. **Trước khi chạy**, dự đoán p99 của closed loop và open loop cho từng trường hợp. Chạy và so sánh.
**Tiêu chí hoàn thành:**
- [ ] Bảng dự đoán / thực tế 4 ô × 2 trường hợp.
- [ ] Giải thích quy luật: tỉ lệ mẫu xấu của open loop phụ thuộc gì? Của closed loop phụ thuộc gì?

<details><summary>💡 Hint</summary>

Open: tỉ lệ request bị ảnh hưởng ≈ (thời gian pause + thời gian xả hàng đợi) / chu kỳ pause. Closed: 1 mẫu mỗi pause / tổng số mẫu.
</details>

---

## 🔴 L3 — Deep

### E9. Ticket: "Load test pass, production fail"
**Tình huống:**
> Load test trước Black Friday (JMeter, 200 thread, 15 phút, ramp 2 phút): `GET /catalog` p99 = 140ms, max = 2,9s, 1.150 req/s. SLO: p99 < 300ms. Ký duyệt.
> Black Friday, Nginx log `$request_time`: p99 = 2,1s trong khung 20:00–20:15, traffic 1.100 req/s. GC log app: G1, young pause 20–40ms, **mixed/Full GC 1,8–2,6s khoảng mỗi 3 phút** từ 19:50. `/catalog` gọi song song 6 service nội bộ.

**Yêu cầu:**
1. Đưa ra ≥ 3 giả thuyết vì sao load test và production lệch nhau, mỗi cái kèm cách kiểm chứng.
2. Ước lượng (thô, có công thức) p99 mà load test **lẽ ra** phải báo nếu đo open model, dựa trên tần suất và độ dài GC.
3. Fan-out 6: nếu mỗi service có xác suất 1% rơi vào pause độc lập, tỉ lệ request `/catalog` dính ít nhất một pause là bao nhiêu?
4. Đề xuất thay đổi quy trình load test (công cụ, thời lượng, chỉ số ký duyệt) và thay đổi hệ thống.

**Tiêu chí hoàn thành:** có công thức + số cho câu 2 và 3; đề xuất có tiêu chí ký duyệt mới đo được.

<details><summary>💡 Hint</summary>

Pause 2,2s mỗi 180s ≈ 1,2% thời gian. Với open model, người dùng đến trong pause chờ trung bình nửa pause. 15 phút load test có bao nhiêu Full GC — hay heap chưa kịp đầy?
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** [Project 1 — Distributed backend system](../../../04-projects/01-distributed-backend-system/MILESTONES.md)
**Mô tả:** Thêm Micrometer `Timer` với `publishPercentileHistogram()` cho endpoint chính, dashboard Grafana p50/p99/p99.9 **gộp bucket đúng cách** (`sum by (le)`), và panel `max`. Chạy k6 `constant-arrival-rate` và so p99 của k6 với p99 của dashboard.
**Definition of Done:** chênh lệch giữa k6 và dashboard được giải thích (CO trong app, bucket nội suy, cửa sổ thời gian).
