# DB-14 · Bài tập — Connection pool: HikariCP sizing & exhaustion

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

### E1. Tính toán
1. DB server 8 core vật lý, dữ liệu nằm hết trong RAM. Điểm khởi đầu cho tổng số connection?
2. API cần 3.000 req/s, `hikaricp_connections_usage` p50 = 4ms, p99 = 20ms. Cần khoảng bao nhiêu connection? Dùng p50 hay p99, vì sao?
3. 12 pod, mỗi pod `maximumPoolSize = 15`, thêm 2 job batch mỗi job pool 10, Metabase 5. `max_connections = 200`, `superuser_reserved_connections = 3`. Có vấn đề gì không? Khi autoscale lên 16 pod thì sao?

### E2. Đúng hay sai? Giải thích.
1. Pool càng lớn thì hệ thống càng chịu tải tốt.
2. `leakDetectionThreshold = 500` sẽ báo mọi connection bị giữ quá 0,5 giây.
3. Khi pool cạn, DB chắc chắn đang quá tải.
4. `minimumIdle` nhỏ hơn `maximumPoolSize` giúp tiết kiệm tài nguyên mà không có nhược điểm.
5. Với PgBouncer transaction mode, `SET statement_timeout = '5s'` (không `LOCAL`) chỉ ảnh hưởng tới phiên của ứng dụng đặt nó.

### E3. Đọc thông điệp lỗi
```text
java.sql.SQLTransientConnectionException: order-pool - Connection is not available,
request timed out after 30004ms (total=20, active=20, idle=0, waiting=143)
```
Giải thích từng con số. Ba câu hỏi đầu tiên bạn sẽ hỏi/kiểm tra là gì?

### E4. Đọc bảng sizing
Với bảng CPU ở README §3.2, trả lời: (a) vì sao pool 2 có p50 = 51ms (nhanh hơn query chạy một mình 30ms + overhead?) nhưng p99 = 30s; (b) nếu SLA là p99 < 5s với 200 client thì pool nào thỏa? (c) vì sao kết luận đó không áp dụng trực tiếp cho production?

### E5. PgBouncer
Liệt kê 4 tính năng/thói quen trong code JDBC có thể hỏng khi chuyển sang PgBouncer transaction mode. Với mỗi cái, cách thay thế.

---

## 🟡 L2 — Apply

### E6. Tìm "đầu gối" trên máy của bạn
**Yêu cầu:**
1. Chạy `PoolLabRunner`, vẽ 2 đồ thị: req/s theo pool và p50/p99 theo pool (CPU và WAIT).
2. Thêm workload thứ ba "MIXED": 70% `CPU_SQL` + 30% `WAIT_SQL` (sửa `PoolLab.sizing` hoặc viết hàm mới). Tìm pool size tối ưu cho MIXED.
3. So sánh với công thức `core × 2 + spindles` và Little's Law (lấy thời gian giữ connection đo được).

**Tiêu chí hoàn thành:**
- [ ] 3 đường đo có ít nhất 6 điểm pool size mỗi đường, kèm cấu hình máy.
- [ ] Pool tối ưu cho MIXED và giải thích vì sao nó nằm giữa CPU và WAIT.
- [ ] Một đoạn 5 câu: công thức lệch bao nhiêu so với đo, và vì sao.

<details><summary>💡 Hint</summary>

Pool tối ưu cho MIXED thường lớn hơn số core một chút: trong lúc 30% connection đang "ngủ", CPU rảnh để phục vụ thêm. Little's Law: `connections ≈ throughput × E[thời gian giữ]`.
</details>

### E7. Sửa DAO rò connection (Java 6/7 style)
**Bối cảnh:** DAO legacy viết theo Java 6, không có try-with-resources, có nhiều nhánh `return` sớm và có thể ném exception.
**Yêu cầu:** Viết lại `findDiscount(DataSource, int)` để mọi đường thoát đều trả connection. Viết test: 1.000 lần gọi (có return sớm, có exception) trên pool 3 → không rò.
**Tiêu chí hoàn thành:**
- [ ] Sau 1.000 lần gọi: `active = 0`, `idle = total`.
- [ ] Đếm đúng số lần exception.
- [ ] Giải thích thứ tự đóng và vì sao `close()` lỗi không được che lỗi gốc.

<details><summary>💡 Hint</summary>

Khai báo `Connection/PreparedStatement/ResultSet` = `null` ngoài `try`, đóng trong `finally` theo thứ tự ngược lại, mỗi lệnh đóng bọc `try/catch` riêng.
</details>

### E8. Bulkhead: báo cáo không được giết API
**Bối cảnh:** 12 người dùng chạy báo cáo, mỗi query 2 giây, cùng pool `10` với API OLTP (query 5ms, `connectionTimeout = 1s`).
**Yêu cầu:** Viết test đo tỉ lệ timeout của API khi (a) dùng chung pool 10; (b) tách pool báo cáo 3 + pool API 7.
**Tiêu chí hoàn thành:**
- [ ] (a) có timeout của API (ghi số); (b) `0` timeout.
- [ ] Trả lời: tổng số connection không đổi (10) — vì sao (b) tốt hơn hẳn?
- [ ] Nêu 2 cách khác để đạt cùng mục tiêu (không phải tách pool).

<details><summary>💡 Hint</summary>

Pool chung: 12 báo cáo chiếm hết 10 connection mỗi lần 2 giây. Request API phải chờ > 1s → timeout. Bulkhead giới hạn "vùng ảnh hưởng" của tải chậm.
</details>

---

## 🔴 L3 — Deep

### E9. Sự cố: "Pool cạn lúc 11:30 mỗi ngày"
**Tình huống (ticket):**
> *PERF-518 — Từ thứ Hai, 11:25–11:40 hằng ngày, API `/checkout` p99 từ 300ms lên 30s, lỗi 500 tăng lên 8%. 6 pod, mỗi pod HikariCP `maximumPoolSize = 20`, `connectionTimeout` mặc định. DB 16 core, CPU lúc sự cố 22%. Đội dev đề xuất tăng pool lên 60. Release tuần trước: tích hợp cổng thanh toán mới (gọi HTTP đồng bộ).*

Metric lúc 11:32 (mỗi pod):
```text
hikaricp_connections_active   20
hikaricp_connections_pending  85
hikaricp_connections_usage_seconds{quantile="0.5"}   1.9
hikaricp_connections_usage_seconds{quantile="0.99"}  12.4
http_server_requests{uri="/checkout"} rate           ~9 req/s
payment_gateway_latency_seconds{quantile="0.99"}     11.8
```
`pg_stat_activity` lúc 11:32: 120 phiên app, 104 phiên `idle in transaction`, 16 `active`.

Code (rút gọn):
```java
@Transactional
public Receipt checkout(Cart cart) {
    Order o = orderRepo.save(Order.from(cart));          // INSERT
    inventory.reserve(cart);                              // UPDATE ... (row lock)
    PaymentResult r = paymentClient.charge(o);           // HTTP, timeout 15s
    o.markPaid(r);
    return receiptRepo.save(Receipt.of(o, r));
}
```

**Yêu cầu:**
1. ≥ 3 giả thuyết, kiểm chứng bằng dữ liệu trên. Có cần tăng pool lên 60 không? Chứng minh bằng Little's Law (tính trước và sau khi tăng).
2. Root cause + causal chain (bao gồm vì sao chỉ 11:25–11:40, và ảnh hưởng của row lock giữ lâu lên các request khác).
3. Thiết kế lại luồng checkout: ranh giới transaction, trạng thái trung gian của order, idempotency khi gọi thanh toán, xử lý timeout.
4. Tính lại số connection cần sau thiết kế mới (giả sử thời gian giữ connection còn 6ms).
5. Đề xuất cấu hình Hikari mới và các alert.

**Tiêu chí hoàn thành:**
- [ ] Phép tính Little's Law đúng đơn vị, có kết luận rõ ràng về đề xuất "tăng pool 60".
- [ ] Causal chain ≥ 5 mắt xích.
- [ ] Thiết kế mới có sơ đồ (Mermaid sequence) và xử lý được: thanh toán thành công nhưng app chết trước khi lưu.

<details><summary>💡 Hint</summary>

`9 req/s × 1,9s ≈ 17` connection mỗi pod ở trung vị — gần sát 20. Với đuôi 12,4s, chỉ cần vài request chậm là cạn. Thời điểm 11:25–11:40 có thể là giờ cao điểm của cổng thanh toán (latency tăng), không phải của bạn.
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** Project trong `04-projects/` có API + DB.
**Mô tả:** Dựng dashboard (Prometheus + Grafana, hoặc log định kỳ) cho 5 metric Hikari ở README §5; chạy load test (k6/Gatling — PERF-05) ở 3 pool size; viết ADR ngắn chọn pool size có số liệu.
**Definition of Done:** Đồ thị throughput/p99 theo pool size; ADR có Little's Law với số đo thật; alert `pending > 0 trong 1 phút`.
