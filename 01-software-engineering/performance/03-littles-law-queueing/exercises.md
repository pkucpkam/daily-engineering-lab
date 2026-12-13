# PERF-03 · Bài tập — Little's Law & queueing theory cơ bản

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

### E1. Little bằng tay
a) 300 req/s, latency trung bình 120ms. Trung bình bao nhiêu request đang được xử lý?
b) Pool 30 connection luôn đầy, mỗi query giữ connection 15ms. Throughput tối đa?
c) Hikari: trung bình 8 connection active, 400 query/s. Mỗi query giữ connection bao lâu?
d) Kafka consumer xử lý 2.000 msg/s, lag ổn định 60.000 message. Một message chờ bao lâu từ lúc vào topic tới lúc xử lý (xấp xỉ)?

### E2. Đường cong
Một service có S = 20ms (M/M/1). Tính W trung bình ở ρ = 0,5; 0,75; 0,9; 0,95. Nếu SLO là W trung bình < 100ms, utilization tối đa là bao nhiêu?

### E3. Đúng hay sai? Giải thích.
1. Little's Law chỉ đúng khi request đến theo phân phối Poisson.
2. Tăng gấp đôi số thread luôn tăng gấp đôi throughput nếu CPU còn dư.
3. Ở ρ = 0,5, request trung bình không phải chờ.
4. Một hệ có λ > μ (tốc độ đến > tốc độ phục vụ) sẽ có latency trung bình rất cao nhưng ổn định.
5. Hai hệ cùng ρ = 0,8 có cùng latency nếu cùng S.

### E4. Tìm sự vô lý
Dashboard: 1.200 req/s; latency avg trong app 250ms; Tomcat `maxThreads = 200`, `busyThreads` dao động 180–200; latency avg đo ở LB 1,1 giây. Dùng Little giải thích các con số và chỉ ra hàng đợi nằm ở đâu.

### E5. Hàng đợi ẩn
Liệt kê các hàng đợi giữa "người dùng bấm nút" và "PostgreSQL thực thi query" trong một app Spring Boot + Hikari. Với mỗi cái, ghi metric/lệnh để thấy nó, hoặc "không có metric mặc định".

---

## 🟡 L2 — Apply

### E6. Định cỡ thread pool bằng Little
**Bối cảnh:** dùng `HiddenQueues` trong lab: CPU 2ms + DB 10ms, DB pool 20.
**Yêu cầu:** Tính bằng Little số thread **tối thiểu** để DB pool luôn bận. Viết test trong `lab/solutions/` chứng minh: thread = số đó đạt ≥ 97% throughput trần, ít hơn thì không, và gấp 8 lần cũng không hơn.
**Tiêu chí hoàn thành:**
- [ ] Công thức + con số trong `my-notes.md`.
- [ ] Test pass, in throughput của 3 cấu hình.

<details><summary>💡 Hint</summary>

Thread bị giữ trong `CPU + DB` = 12ms mỗi request. Throughput trần là của DB pool.
</details>

### E7. Một hàng chung hay nhiều hàng riêng?
**Bối cảnh:** 2 server, tổng tải ρ = 0,8, S = 10ms.
**Yêu cầu:** Mô phỏng (a) một hàng chung, server nào rảnh lấy việc; (b) mỗi server một hàng, request chia ngẫu nhiên. So W trung bình. Liên hệ: `ThreadPoolExecutor` 2 thread vs load balancer random tới 2 instance đơn luồng; quầy siêu thị.
**Tiêu chí hoàn thành:**
- [ ] Test pass, có hai con số W.
- [ ] Giải thích vì sao khác dù cùng utilization.

<details><summary>💡 Hint</summary>

Với hàng riêng, có lúc một server rảnh trong khi server kia có hàng — năng lực bị lãng phí. Lý thuyết: M/M/2 có `W = S / (1 − ρ²)`.
</details>

### E8. Capacity planning thô
**Bối cảnh:** đo ở tải thấp: mỗi request `GET /search` tốn 6ms CPU, giữ DB connection 4ms, gọi service gợi ý 1 lần (30ms, không giữ CPU). Pod 4 core, Hikari 20 connection/pod. DB `max_connections = 200`. Dự báo đỉnh: 3.000 req/s.
**Yêu cầu:** Tính số pod cần ở ngưỡng CPU 70%, có N+1. Kiểm tra connection DB và số thread HTTP cần mỗi pod (Little). Chỉ ra nút cổ chai tiếp theo nếu traffic gấp đôi.
**Tiêu chí hoàn thành:**
- [ ] Mọi con số có công thức.
- [ ] Có kết luận cụ thể về `max_connections` và thread/pod.

<details><summary>💡 Hint</summary>

Thread giữ trong suốt request: 6 + 4 + 30 = 40ms (cộng thêm chờ). Connection tổng = số pod × pool size — không phải số connection *bận*.
</details>

---

## 🔴 L3 — Deep

### E9. Ticket: "Tăng thread pool, hệ thống còn chậm hơn"
**Tình huống:**
> Sau sự cố tuần trước (p99 `POST /order` 4 giây lúc 20:00), team tăng Tomcat `maxThreads` 200 → 600 và Hikari `maximumPoolSize` 20 → 60 trên cả 6 pod. Tối nay cùng giờ: p99 6 giây, PostgreSQL CPU 100% (16 core), `pg_stat_activity` có ~300 session `active`, nhiều `wait_event_type = LWLock` và `Lock`. Tải: 900 req/s (tuần trước 850). Trước thay đổi: DB CPU 85%, ~120 session active.
> Mỗi `POST /order` chạy 5 query, tổng ~12ms DB khi tải thấp.

**Yêu cầu:**
1. Dùng Little giải thích vì sao 300 session active và vì sao tăng pool làm DB chậm hơn.
2. Tính số connection "đủ" cho DB 16 core theo service demand (gợi ý: 12ms DB/request, 900 req/s → bao nhiêu connection bận trung bình nếu DB không chậm đi?).
3. Đề xuất cấu hình pool/thread mới và nơi đặt hàng đợi; dự đoán tác động lên p99.
4. Đề xuất cách kiểm chứng trước khi áp dụng.

**Tiêu chí hoàn thành:** có tính toán Little cho cả hai thời điểm; đề xuất có con số và lý do; có kế hoạch kiểm chứng.

<details><summary>💡 Hint</summary>

Ở DB, `L = λ × W_query`. Khi connection active vượt xa số core, W_query tăng vì tranh chấp CPU/lock → L tăng tiếp → vòng xoáy. Xem [DB-14](../../database/14-connection-pool-sizing/README.md).
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** [Project 1 — Distributed backend system](../../../04-projects/01-distributed-backend-system/MILESTONES.md)
**Mô tả:** Viết `CAPACITY.md` cho project: service demand đo được (CPU ms, DB ms, downstream ms) cho 3 endpoint, tính throughput trần từng tầng bằng Little, đề xuất `maxThreads`, pool size, bounded queue size, số replica cho tải mục tiêu; rồi xác nhận bằng load test ([PERF-05](../05-load-testing/README.md)).
**Definition of Done:** throughput trần dự đoán và đo được chênh nhau ≤ 20%, hoặc có giải thích chênh lệch.
