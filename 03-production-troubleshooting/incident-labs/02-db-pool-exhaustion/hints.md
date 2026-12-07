# INC-02 · Gợi ý điều tra (Hints)

> Mở từng tầng một. Thử kiểm chứng lại trên lab trước khi mở tầng kế tiếp.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

"Pool cạn nhưng DB rảnh" nghĩa là connection bị **giữ** lâu chứ không phải DB làm chậm. Trong `pg_stat_activity` (dashboard), 58/60 phiên ở trạng thái gì? Phiên đó đang chờ ai? So `hikaricp_connections_usage_seconds` (thời gian giữ connection) giữa 19:30 và 20:45 với latency của dependency ngoài.
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

Mở [evidence/thread-dump.txt](./evidence/thread-dump.txt): có 3 nhóm thread. Hai nhóm lớn đang `TIMED_WAITING` ở `ConcurrentBag.borrow` — chờ **mượn** connection. Nhóm thứ ba (đúng 10 thread = kích thước pool) đang làm gì? Khung nào nằm **dưới** `HttpClientImpl.send` trong stack — tức là ai đang gọi HTTP, và lúc đó nó đang cầm cái gì?
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

`placeOrder` mở transaction (`setAutoCommit(false)`, tương đương `@Transactional` bao cả method), `INSERT` đơn, **gọi cổng thanh toán**, rồi `UPDATE` + `COMMIT`. Connection bị giữ suốt lời gọi HTTP. Little's Law mỗi pod: `60 checkout/s × 0,61s ≈ 37` connection cần > pool 10. Mọi request khác dùng chung pool (kể cả `GET /orders` và health check) phải chờ → timeout → readiness fail → dồn tải. Thay đổi `PAY-140` của v5.2.0 đưa lời gọi đồng bộ vào luồng này; cổng đối tác chậm từ 20:35 làm lỗi lộ ra.
</details>
