# DB-12 · Bài tập — Row locks, FOR UPDATE, SKIP LOCKED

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

### E1. Ai chặn ai?
T1 đang giữ khóa ở cột trái. T2 thực hiện thao tác ở cột phải. T2 có bị chặn không? Giải thích bằng tên mức khóa.

| # | T1 (chưa commit) | T2 |
| :--- | :--- | :--- |
| a | `UPDATE customers SET tier='VIP' WHERE id=1` | `INSERT INTO orders (..., customer_id) VALUES (..., 1)` |
| b | `DELETE FROM customers WHERE id=3` (giả sử không có FK vi phạm) | `SELECT * FROM customers WHERE id=3 FOR KEY SHARE` |
| c | `SELECT * FROM customers WHERE id=1 FOR SHARE` | `SELECT * FROM customers WHERE id=1 FOR SHARE` |
| d | `SELECT * FROM customers WHERE id=1 FOR SHARE` | `UPDATE customers SET tier='VIP' WHERE id=1` |
| e | `SELECT * FROM customers WHERE id=1` | `UPDATE customers SET tier='VIP' WHERE id=1` |

### E2. Đúng hay sai? Giải thích.
1. `SELECT ... FOR UPDATE` là thao tác chỉ đọc nên không sinh WAL.
2. PostgreSQL tự nâng hàng nghìn row lock thành table lock để tiết kiệm bộ nhớ.
3. `NOWAIT` đảm bảo câu lệnh không bao giờ phải chờ bất kỳ khóa nào.
4. `SKIP LOCKED` phù hợp cho báo cáo "tổng doanh thu hôm nay" để tránh bị chặn.
5. `pg_blocking_pids(pid)` luôn trả về transaction gốc đang giữ khóa.

### E3. JOIN và khóa
Câu sau khóa những dòng nào? Viết lại để (a) chỉ khóa `orders`; (b) khóa `orders` ở mức `FOR UPDATE` và đảm bảo khách hàng không bị xóa trong lúc đó nhưng vẫn cho phép người khác cập nhật `tier`.
```sql
SELECT o.id, o.amount, c.tier
FROM orders o JOIN customers c ON c.id = o.customer_id
WHERE o.status = 'NEW' AND c.tier = 'VIP'
FOR UPDATE;
```

### E4. Đọc `pg_stat_activity`
```text
 pid  | state               | wait_event_type | wait_event    | blocked_by | query
------+---------------------+-----------------+---------------+------------+--------------------------------
 4101 | idle in transaction |                 |               | {}         | SELECT * FROM orders WHERE id=10 FOR UPDATE
 4102 | active              | Lock            | transactionid | {4101}     | UPDATE orders SET status='PAID' WHERE id=10
 4103 | active              | Lock            | tuple         | {4102}     | UPDATE orders SET amount=0 WHERE id=10
 4104 | active              | Lock            | tuple         | {4102}     | DELETE FROM orders WHERE id=10
```
Giải thích tình huống. Kill phiên nào để giải phóng tất cả? Vì sao không kill 4102?

### E5. Vì sao 4 mức?
Giải thích (5–8 câu) vì sao PG 9.3 phải thêm `FOR KEY SHARE` và `FOR NO KEY UPDATE`. Nêu một tình huống deadlock/tắc nghẽn phổ biến trước 9.3 mà thiết kế mới tránh được.

---

## 🟡 L2 — Apply

### E6. Queue với lease — xử lý ngoài transaction
**Bối cảnh:** Job gửi báo cáo PDF mất 20–60 giây/job. Kiểu A (giữ khóa trong lúc xử lý) làm 20 connection *idle in transaction* hàng phút.
**Yêu cầu:**
1. Thiết kế bảng `jobs` với cột lease; viết câu claim theo lô (batch) dùng `SKIP LOCKED` trong một transaction ngắn.
2. Câu đánh dấu hoàn thành sao cho worker "sống lại" sau khi lease hết hạn không ghi đè kết quả của worker khác.
3. Viết test: 300 job, 4 worker; một worker "chết" sau khi claim 10 job (lease 1 giây). Chứng minh mọi job đều xong, và 10 job kia được claim lại.

**Tiêu chí hoàn thành:**
- [ ] Mọi job `DONE`, mỗi job hoàn thành đúng 1 lần (`done_count = 1`).
- [ ] Đúng 10 job có `attempts = 2`.
- [ ] Không có phiên nào `idle in transaction` sau khi chạy.
- [ ] Ghi rõ ngữ nghĩa giao hàng của thiết kế (at-most / at-least / exactly-once) và hệ quả với code xử lý.

<details><summary>💡 Hint</summary>

`UPDATE ... WHERE id IN (SELECT id ... ORDER BY id LIMIT :n FOR UPDATE SKIP LOCKED) RETURNING id`. Điều kiện chọn job: `status='PENDING' OR (status='RUNNING' AND lease_until < now())`. Lưu ý `now()` cố định trong một transaction — với claim trong autocommit thì không sao; nếu cần thời gian thực trong transaction dài, dùng `clock_timestamp()`.
</details>

### E7. Deadlock khi chuyển tiền hai chiều
**Bối cảnh:** `transfer(from, to)` khóa tài khoản nguồn rồi tài khoản đích bằng 2 câu `FOR UPDATE`.
**Yêu cầu:** Viết test tái hiện deadlock khi chạy đồng thời `transfer(1,2)` và `transfer(2,1)` (dùng `CyclicBarrier` để cả hai giữ dòng đầu trước khi xin dòng thứ hai). Sửa và chứng minh không còn deadlock qua 5 lần chạy.
**Tiêu chí hoàn thành:**
- [ ] Bản lỗi: một bên `OK`, bên kia `40P01`; ghi lại thời gian từ lúc chờ tới lúc nhận lỗi (so với `deadlock_timeout`).
- [ ] Bản sửa: 5/5 lần `OK, OK`; tổng số dư 2 tài khoản không đổi.

<details><summary>💡 Hint</summary>

Bản sửa không cần thay đổi logic nghiệp vụ — chỉ thay đổi *cách lấy khóa*. Một câu SQL, có `ORDER BY`.
</details>

### E8. Đo chi phí của `FOR UPDATE` lên WAL
**Yêu cầu:** Dùng Docker (PG 16). Tạo bảng 100.000 dòng. Đo số byte WAL sinh ra bởi: (a) `SELECT count(*) FROM t`; (b) `SELECT id FROM t FOR UPDATE` rồi `ROLLBACK`; (c) `SELECT id FROM t FOR SHARE` từ 2 transaction đồng thời rồi `ROLLBACK` cả hai.
**Tiêu chí hoàn thành:**
- [ ] Bảng 3 dòng: thao tác · byte WAL · byte WAL/dòng.
- [ ] Giải thích vì sao (c) có thể sinh WAL nhiều hơn (b) (gợi ý: MultiXact).

<details><summary>💡 Hint</summary>

```sql
SELECT pg_current_wal_lsn() AS before \gset
-- thao tác
SELECT pg_wal_lsn_diff(pg_current_wal_lsn(), :'before') AS wal_bytes;
```
</details>

---

## 🔴 L3 — Deep

### E9. Sự cố: "Hàng đợi gửi SMS bị kẹt"
**Tình huống (ticket):**
> *OPS-771 — 14:05 khách hàng báo không nhận được OTP. Bảng `sms_outbox` có 18.400 dòng `PENDING`, tăng ~300/phút. Có 6 instance worker (JBoss, Quartz job mỗi 2 giây). CPU DB 12%, CPU worker ~2%. Restart 6 worker lúc 14:20 → hàng đợi chạy lại bình thường ~3 phút rồi kẹt tiếp.*

Code worker (rút gọn, chạy trong 1 transaction do container quản lý):
```java
List<Sms> batch = jdbc.query(
    "SELECT * FROM sms_outbox WHERE status='PENDING' ORDER BY created_at LIMIT 50 FOR UPDATE", ...);
for (Sms s : batch) {
    gateway.send(s);           // HTTP tới nhà mạng, timeout cấu hình 60s
    jdbc.update("UPDATE sms_outbox SET status='SENT' WHERE id=?", s.id);
}
```
Kết quả truy vấn lúc 14:12:
```text
 pid  | state               | wait_event | blocked_by | xact_age | query
------+---------------------+------------+------------+----------+-------------------------------
 7001 | idle in transaction |            | {}         | 00:06:41 | UPDATE sms_outbox SET status='SENT' WHERE id=$1
 7002 | active              | transactionid | {7001}  | 00:06:39 | SELECT * FROM sms_outbox WHERE status='PENDING' ...
 7003 | active              | tuple      | {7002}     | 00:06:38 | SELECT * FROM sms_outbox WHERE status='PENDING' ...
 7004 | active              | tuple      | {7002}     | 00:06:30 | SELECT * FROM sms_outbox WHERE status='PENDING' ...
 7005 | active              | tuple      | {7002}     | 00:06:22 | SELECT * FROM sms_outbox WHERE status='PENDING' ...
 7006 | active              | tuple      | {7002}     | 00:06:11 | SELECT * FROM sms_outbox WHERE status='PENDING' ...
```

**Yêu cầu:**
1. ≥ 3 giả thuyết, cách kiểm chứng từng cái bằng dữ liệu trên (và dữ liệu cần thu thêm).
2. Root cause + causal chain đầy đủ (từ gateway chậm → OTP trễ). Vì sao restart chỉ đỡ 3 phút?
3. Thiết kế lại: SQL claim, ranh giới transaction, timeout, xử lý worker chết, đảm bảo không gửi trùng SMS "quá nhiều".
4. Chứng minh bằng test (có thể dựa vào lời giải E6) rằng 1 worker bị treo không làm kẹt 5 worker còn lại.
5. Đề xuất giám sát để phát hiện trong < 2 phút lần sau.

**Tiêu chí hoàn thành:**
- [ ] Causal chain có ít nhất 5 mắt xích, mỗi mắt xích chỉ ra bằng chứng.
- [ ] Test: worker "treo" (sleep 30s) không làm giảm thông lượng của các worker khác quá 25%.
- [ ] Danh sách metric/alert cụ thể (tên, ngưỡng).

<details><summary>💡 Hint</summary>

Ba điều cùng lúc sai: (1) không có `SKIP LOCKED`, (2) khóa 50 dòng và giữ suốt thời gian gọi HTTP, (3) `ORDER BY created_at LIMIT 50 FOR UPDATE` — mọi worker cùng nhắm vào 50 dòng cũ nhất.
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** Project trong `04-projects/` có xử lý bất đồng bộ (gửi mail, xuất file, đồng bộ dữ liệu).
**Mô tả:** Xây "outbox + worker" trên PostgreSQL: INSERT job trong cùng transaction với dữ liệu nghiệp vụ; worker claim bằng `SKIP LOCKED` + lease; `LISTEN/NOTIFY` để giảm độ trễ; dead-letter sau N lần thất bại; dashboard số job theo trạng thái và tuổi job cũ nhất.
**Definition of Done:** Test tải 10.000 job / 8 worker; p99 độ trễ từ INSERT đến DONE được đo và ghi lại; kill -9 một worker giữa chừng không làm mất job.
