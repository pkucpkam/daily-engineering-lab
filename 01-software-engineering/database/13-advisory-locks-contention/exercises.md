# DB-13 · Bài tập — Advisory locks & lock contention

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

### E1. Thao tác nào chặn `SELECT`?
Phiên A đang chạy (chưa commit) từng thao tác dưới đây trên bảng `orders`. Phiên B chạy `SELECT count(*) FROM orders`. B có bị chặn không?
1. `UPDATE orders SET status = 'PAID' WHERE id = 1`
2. `CREATE INDEX orders_status_idx ON orders(status)`
3. `CREATE INDEX CONCURRENTLY orders_status_idx ON orders(status)` *(A không ở trong transaction block)*
4. `ALTER TABLE orders ADD COLUMN note TEXT`
5. `VACUUM orders`
6. `TRUNCATE orders`

### E2. Đúng hay sai? Giải thích.
1. Session advisory lock được tự động nhả khi transaction `ROLLBACK`.
2. `pg_advisory_unlock(k)` gọi một lần luôn nhả khóa `k` hoàn toàn.
3. Advisory lock giống row lock ở chỗ không giới hạn số lượng.
4. Một `ALTER TABLE` đang *chờ* khóa (chưa được cấp) không thể chặn ai cả.
5. `pg_cancel_backend` đủ để giải phóng khóa của một phiên `idle in transaction`.

### E3. Đọc log
```text
LOG:  process 2231 still waiting for AccessExclusiveLock on relation 16402 of database 16384 after 1000.081 ms
DETAIL:  Process holding the lock: 2190. Wait queue: 2231, 2240, 2241, 2244, 2250.
STATEMENT:  ALTER TABLE invoice ADD COLUMN tax_code text
```
Ai là gốc? 2240–2250 có thể đang chạy câu gì? Vì sao chúng nằm trong `Wait queue` của một khóa `AccessExclusiveLock` mà chúng không xin?

### E4. Advisory key
Team A dùng `pg_advisory_lock(customerId)` để khóa khách hàng; team B dùng `pg_advisory_lock(orderId)` để khóa đơn hàng. Hai team chạy trên cùng database. Vấn đề gì có thể xảy ra? Đề xuất quy ước khóa.

### E5. Session hay xact?
Chọn mức (session/xact) và hàm (`lock`/`try_lock`) cho từng nhu cầu, giải thích:
1. Job đồng bộ dữ liệu chạy 20 phút qua 200 transaction, chỉ được 1 node chạy.
2. Cấp số thứ tự theo ngày trong một transaction INSERT.
3. Màn hình "Duyệt hồ sơ": nếu người khác đang duyệt hồ sơ này thì báo ngay "đang được xử lý".

---

## 🟡 L2 — Apply

### E6. Công cụ trực sự cố: blocking tree + auto-terminate
**Bối cảnh:** Đội vận hành muốn một truy vấn chạy được lúc 3 giờ sáng mà không cần hiểu sâu.
**Yêu cầu:**
1. Tạo đồng thời 2 chuỗi blocking độc lập: (A) phiên idle in transaction giữ row lock ← 2 UPDATE; (B) phiên đang chạy câu lệnh dài giữ advisory lock ← 2 phiên chờ advisory lock.
2. Viết/dùng truy vấn cây blocking → phải ra đúng **2 gốc**, mỗi gốc `blocked_total = 2`.
3. Viết truy vấn **chỉ** terminate những gốc `idle in transaction` lâu hơn N giây. Chứng minh gốc (A) bị kết thúc, gốc (B) không bị đụng, và 2 UPDATE ở (A) chạy tiếp.

**Tiêu chí hoàn thành:**
- [ ] Test JUnit xanh với các khẳng định trên.
- [ ] Giải thích vì sao không nên auto-terminate gốc `active`.

<details><summary>💡 Hint</summary>

Điều kiện gốc: `blocker NOT IN (SELECT pid FROM edges)`. Thời gian ở trạng thái hiện tại: `now() - state_change`.
</details>

### E7. Mutex theo khóa nghiệp vụ
**Bối cảnh:** Số hóa đơn phải tuần tự, không lỗ hổng, **theo từng khách hàng** (`1, 2, 3...` cho mỗi khách). Code hiện tại: `SELECT max(no)+1 ... ; INSERT ...`. Khách mới chưa có hóa đơn nào → không có dòng nào để `FOR UPDATE`.
**Yêu cầu:** Viết test 6 thread × 30 hóa đơn cho 3 khách: (a) không khóa → chứng minh có số trùng; (b) dùng advisory xact lock theo `(namespace, customer_id)` → không trùng, không lỗ hổng.
**Tiêu chí hoàn thành:**
- [ ] (a) số cặp `(customer_id, no)` trùng > 0.
- [ ] (b) trùng = 0 và với mỗi khách `count(*) = max(no)`.
- [ ] Nêu một cách khác không dùng advisory lock và so sánh.

<details><summary>💡 Hint</summary>

`SELECT pg_advisory_xact_lock(1001, ?)` — đặt **trước** câu `SELECT max(no)`. Cách khác: bảng `invoice_counter(customer_id PK, last_no)` + `INSERT ... ON CONFLICT DO UPDATE SET last_no = last_no + 1 RETURNING last_no`.
</details>

### E8. Migration an toàn
**Bối cảnh:** Bảng `orders` 50 triệu dòng, 2.000 query/giây. Cần: (1) thêm cột `note TEXT NULL`; (2) thêm index trên `customer_id`; (3) thêm FK `customer_id → customers(id)`.
**Yêu cầu:** Viết script migration cho từng bước sao cho không có bước nào giữ khóa chặn đọc/ghi quá 2 giây. Với mỗi bước ghi rõ: mức khóa, lệnh, cách xử lý khi `lock_timeout` hết hạn.
**Tiêu chí hoàn thành:**
- [ ] Mỗi bước có `lock_timeout`.
- [ ] Index dùng `CONCURRENTLY`; xử lý trường hợp index `INVALID`.
- [ ] FK dùng `NOT VALID` + `VALIDATE CONSTRAINT` và giải thích mức khóa của từng lệnh.
- [ ] Tái hiện ít nhất bước (1) trên Docker với một phiên idle in transaction song song, chứng minh migration thất bại nhanh còn `SELECT` không bị chặn.

<details><summary>💡 Hint</summary>

`ALTER TABLE ... ADD CONSTRAINT ... FOREIGN KEY ... NOT VALID` cần khóa ngắn; `VALIDATE CONSTRAINT` quét bảng nhưng với khóa `SHARE UPDATE EXCLUSIVE` (không chặn đọc/ghi). Tra bảng khóa trong PG Docs `ALTER TABLE` để kiểm chứng.
</details>

---

## 🔴 L3 — Deep

### E9. Sự cố: "Deploy 10:00 làm API 502 trong 4 phút"
**Tình huống (ticket):**
> *INC-2026-031 — 10:00:02 bắt đầu deploy v4.12 (Flyway migration `V87__add_invoice_tax_code.sql`). 10:00:05 p99 `/api/invoices` từ 90ms lên 30s (timeout); HikariCP `pending threads` 200; LB trả 502. CPU DB 6%, IO bình thường. 10:04:10 SRE restart toàn bộ pod → hồi phục. Migration hoàn tất lúc 10:04:11. Không có thay đổi nào khác.*

Dữ liệu thu thập lúc 10:02:
```text
 pid  | application_name | state               | wait_event | blocked_by | xact_age | query
------+------------------+---------------------+------------+------------+----------+------------------------------
 5120 | Metabase         | idle in transaction |            | {}         | 00:21:40 | SELECT ... FROM invoice JOIN ...
 5301 | flyway           | active              | relation   | {5120}     | 00:02:00 | ALTER TABLE invoice ADD COLUMN tax_code text
 5302 | api-7f9c         | active              | relation   | {5301}     | 00:01:58 | SELECT * FROM invoice WHERE customer_id=$1 ...
 ...  (196 dòng tương tự 5302)
```

**Yêu cầu:**
1. ≥ 3 giả thuyết, cách loại trừ từng cái bằng dữ liệu trên.
2. Root cause + causal chain. Vì sao "restart toàn bộ pod" lại có vẻ sửa được? Vì sao migration hoàn tất đúng lúc 10:04:11? *(Gợi ý: restart pod có đóng phiên 5120 không?)*
3. Đề xuất fix ngay (runbook) và phòng ngừa dài hạn (ít nhất 4 biện pháp ở các tầng khác nhau: DB config, quy trình migration, quyền truy cập BI, giám sát).
4. Tái hiện sự cố trong lab (dùng `AdvisoryLocksLab.ddlPileUp` hoặc tự viết) và chứng minh biện pháp phòng ngừa chính.

**Tiêu chí hoàn thành:**
- [ ] Causal chain ≥ 5 mắt xích, mỗi mắt xích chỉ ra bằng chứng trong dữ liệu.
- [ ] Giải thích được mâu thuẫn "restart pod" vs "migration xong lúc 10:04:11".
- [ ] Số đo trước/sau biện pháp phòng ngừa từ lab.

<details><summary>💡 Hint</summary>

Restart pod đóng các phiên của API — và cả phiên Flyway nếu Flyway chạy bên trong pod lúc khởi động. Nhưng phiên 5120 (Metabase) thì không. Migration chỉ có thể hoàn tất khi 5120 kết thúc. Bạn cần dữ liệu gì để biết 5120 kết thúc lúc nào và vì sao? (`log_disconnections`, log Metabase, `flyway_schema_history.installed_on`...)
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** Project trong `04-projects/` có migration và job nền.
**Mô tả:** (1) Thêm vào pipeline migration: `lock_timeout` + retry có giới hạn, kiểm tra không có `CREATE INDEX` thiếu `CONCURRENTLY` (lint đơn giản bằng grep). (2) Viết endpoint/CLI "lock report" trả JSON cây blocking. (3) Singleton job bằng `pg_try_advisory_xact_lock`.
**Definition of Done:** Test tích hợp: một phiên idle giữ khóa → migration thất bại sau ≤ 2s, retry thành công sau khi phiên kết thúc; lock report trả đúng gốc; chạy 3 instance job → mỗi chu kỳ đúng 1 instance chạy.
