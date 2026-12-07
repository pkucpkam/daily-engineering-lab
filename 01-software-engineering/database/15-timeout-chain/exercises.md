# DB-15 · Bài tập — Timeout chain: client → app → pool → DB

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

### E1. Ghép lỗi với nguyên nhân
| Lỗi | Nguyên nhân (chọn) |
| :--- | :--- |
| a. `57014 canceling statement due to statement timeout` | 1. `lock_timeout` |
| b. `57014 canceling statement due to user request` | 2. `idle_in_transaction_session_timeout` hoặc `socketTimeout` |
| c. `55P03 canceling statement due to lock timeout` | 3. `statement_timeout` |
| d. `08006 An I/O error occurred while sending to the backend` | 4. `setQueryTimeout` / `pg_cancel_backend` |
| e. `25P02 current transaction is aborted` | 5. quên rollback sau lỗi |

### E2. Đúng hay sai? Giải thích.
1. pgjdbc `socketTimeout=5` đảm bảo không query nào chạy quá 5 giây trên DB.
2. JTA transaction timeout trên JBoss sẽ dừng query đang chạy khi hết hạn.
3. `SET statement_timeout = 500` trong một request sẽ ảnh hưởng tới request sau dùng lại connection từ pool.
4. `lock_timeout` nên lớn hơn `statement_timeout`.
5. Đặt `statement_timeout = 2s` trong `postgresql.conf` là cách tốt nhất để bảo vệ DB.

### E3. Sắp xếp
Sắp xếp các timeout sau thành một chuỗi hợp lệ cho API có client timeout 10s: Nginx `proxy_read_timeout`, Hikari `connectionTimeout`, `statement_timeout`, pgjdbc `socketTimeout`, app request deadline, `lock_timeout`. Đề xuất giá trị.

### E4. Query "ma"
Định nghĩa query ma. Kể 3 cấu hình khác nhau tạo ra query ma và một câu SQL phát hiện chúng.

### E5. CancelRequest
Mô tả cơ chế PostgreSQL dùng để hủy một query đang chạy từ phía client (gợi ý: backend key data, kết nối thứ hai). Vì sao không thể gửi lệnh hủy trên chính connection đang chạy query?

---

## 🟡 L2 — Apply

### E6. Thêm retry vào chuỗi sai
**Yêu cầu:** Mở rộng `TimeoutLab.chain` để client retry tối đa 2 lần (mỗi lần 1s) khi timeout. Đo `wastedDb`, số query ma lớn nhất, và `drain` cho `WRONG` và `RIGHT`.
**Tiêu chí hoàn thành:**
- [ ] Bảng so sánh có/không retry cho cả hai cấu hình.
- [ ] Giải thích vì sao retry làm `WRONG` tệ đi nhiều lần nhưng gần như không đổi `RIGHT`.
- [ ] Đề xuất quy tắc retry (điều kiện, số lần, backoff, deadline).

<details><summary>💡 Hint</summary>

Ở `WRONG`, mỗi retry tạo thêm một request vào hàng đợi pool trong khi query cũ vẫn chạy → tổng công việc ma ×3. Ở `RIGHT`, các request bị từ chối nhanh, không tốn DB.
</details>

### E7. Deadline propagation
**Yêu cầu:** Viết `withDeadline(DataSource, long deadlineNanos, TxWork<T>)`: tính thời gian còn lại trừ biên an toàn, nếu ≤ 0 thì không gọi DB; nếu còn, mở transaction và `SET LOCAL statement_timeout`. Viết 3 test: (a) query chậm bị hủy trước deadline và không để lại query ma; (b) hết ngân sách → không chạm DB; (c) `SET LOCAL` không rò sang lần mượn connection sau.
**Tiêu chí hoàn thành:**
- [ ] 3 test xanh.
- [ ] Tổng thời gian request ở (a) < budget.
- [ ] Giải thích lựa chọn biên an toàn.

<details><summary>💡 Hint</summary>

`SET LOCAL` chỉ có hiệu lực trong transaction → phải `setAutoCommit(false)`. Pool 1 connection để chắc chắn test (c) dùng lại đúng connection đó.
</details>

### E8. Lưới an toàn cho khóa
**Bối cảnh:** Code legacy mở transaction, `UPDATE stock`, rồi gọi SOAP (có thể treo hàng phút) trước khi commit.
**Yêu cầu:** Không sửa code app, chỉ cấu hình DB, đảm bảo người khác không bị chặn quá ~1 giây. Viết test chứng minh: người chờ khóa được chạy, phiên treo bị đóng, dữ liệu của phiên treo không được commit.
**Tiêu chí hoàn thành:**
- [ ] Cấu hình theo **role** (không toàn cục).
- [ ] Test đo thời gian người chờ được chạy.
- [ ] Nêu tác dụng phụ với app (app thấy lỗi gì khi "quay lại") và cách app nên xử lý.

<details><summary>💡 Hint</summary>

`ALTER ROLE app SET idle_in_transaction_session_timeout = '500ms'` — áp dụng cho connection mới của role.
</details>

---

## 🔴 L3 — Deep

### E9. Sự cố: "Retry storm lúc báo cáo cuối tháng"
**Tình huống (ticket):**
> *INC-0412 — 18:05 ngày 30, toàn bộ API chậm/timeout trong 25 phút. DB CPU 100%, 280/300 connection `active`. Mobile app timeout 8s và tự retry 3 lần. Nginx `proxy_read_timeout 60s`, `proxy_next_upstream error timeout` (retry sang upstream khác). JBoss: `blocking-timeout-millis=30000`, JTA `default-timeout=300`. PostgreSQL: không đặt `statement_timeout`. Màn hình "Tổng hợp doanh thu" ra mắt tuần trước, chạy 1 query ~45s cuối tháng.*

`pg_stat_activity` lúc 18:15 (rút gọn):
```text
 count | state  | left(query, 50)
-------+--------+-----------------------------------------------
   212 | active | SELECT b.region, sum(o.amount) FROM orders o JO
    51 | active | UPDATE orders SET status = $1 WHERE id = $2
    17 | idle in transaction |
```
Log Nginx: nhiều dòng `upstream timed out (110: Connection timed out) while reading response header`, sau đó cùng request được gửi tới upstream khác.

**Yêu cầu:**
1. Tính hệ số khuếch đại: 1 lần bấm của người dùng sinh tối đa bao nhiêu query báo cáo trên DB? (mobile retry × Nginx next_upstream × ...)
2. Causal chain từ "màn hình mới" tới "toàn bộ API chết", giải thích vì sao 51 `UPDATE` cũng chậm.
3. Thiết kế lại timeout chain cho toàn hệ thống (bảng tầng → giá trị → lý do), bao gồm role riêng cho báo cáo.
4. Các thay đổi không phải timeout: retry, bulkhead, cache/materialized view, async report.
5. Kế hoạch khắc phục **ngay trong sự cố** (5 phút đầu) bằng SQL.

**Tiêu chí hoàn thành:**
- [ ] Hệ số khuếch đại có phép tính.
- [ ] Bảng timeout chain thỏa bất biến "trong < ngoài".
- [ ] Lệnh SQL khắc phục cụ thể, có điều kiện lọc an toàn.

<details><summary>💡 Hint</summary>

Mobile 1 + 3 retry = 4 lần; mỗi lần Nginx có thể thử nhiều upstream (với 2 upstream = ×2). Mỗi query 45s nhưng mobile bỏ đi sau 8s. `pg_cancel_backend` với `WHERE query LIKE ... AND now() - query_start > '10s'`.
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** Project trong `04-projects/` có API + DB.
**Mô tả:** Thêm deadline propagation end-to-end: header `X-Request-Deadline` (hoặc gRPC deadline) → filter đặt deadline vào context → DAO dùng `SET LOCAL statement_timeout`; metric đếm `57014`, `55P03`, "client aborted"; load test với một endpoint chậm có chủ đích.
**Definition of Done:** Đồ thị so sánh `pg_stat_activity active` và `wasted DB time` trước/sau; README giải thích từng giá trị timeout.
