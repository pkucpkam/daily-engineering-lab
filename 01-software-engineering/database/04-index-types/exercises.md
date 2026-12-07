# DB-04 · Bài tập — Hash, GIN, GiST, BRIN, partial & expression index

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chọn đúng loại Index: GIN (`pg_trgm`/`FTS`), BRIN, GiST, Partial & Expression | 5 | 25' |
| 🟡 L2 — Apply | Đo tỷ lệ dung lượng `B-tree` vs `BRIN`, thử `pg_trgm`, `Partial` & `lower(email)` | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Query `LIKE '%code%'` làm DB 100% CPU & Bảng Log 800 triệu dòng hết RAM | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao đánh B-tree lên cột `bio` không tăng tốc được `WHERE bio LIKE '%postgresql%'` — và cách sửa bằng `pg_trgm`?
1. Giải thích lý do cấu trúc B-Tree bó tay trước ký tự `%` ở đầu mẫu tìm kiếm.
2. Mô tả cách extension `pg_trgm` + GIN chia từ `'postgresql'` ra thành các đoạn 3 ký tự để tra cứu được.

---

### E2. Tại sao **BRIN** tuyệt vời cho bảng `audit_logs (created_at)` nhưng lại THẢM HẠI cho bảng `users (uuid)`?
Giải thích khái niệm **`pg_stats.correlation`** (`~1.0` vs `~0.0`) và cấu trúc lưu `(min, max)` theo từng `pages_per_range` của BRIN Index.

---

### E3. Hai sai lầm hay gặp khi dùng **Partial Index** (`WHERE status = 'PENDING'`)
Cho index: `CREATE INDEX idx_pending ON jobs (id) WHERE status = 'PENDING';`. Giải thích chuyện gì xảy ra với các câu query:
1. `SELECT id FROM jobs WHERE status IN ('PENDING', 'PROCESSING');`
2. `SELECT id FROM jobs WHERE id = 500;` (không nhắc tới `status`)

---

### E4. Tìm lỗi khiến câu SQL Login không ăn Index dù đã đánh `CREATE INDEX idx_email ON users (email)`
```sql
SELECT id, password_hash FROM users WHERE LOWER(email) = 'admin@company.com';
```
1. Giải thích nguyên nhân câu truy vấn này vẫn chạy `Seq Scan`.
2. Viết lại DDL đúng để Planner chạy **`Index Scan`**.

---

### E5. Chọn đúng 1 loại Index (`B-Tree`, `Hash`, `GIN`, `GiST`, `BRIN`, `Partial`) cho 5 bài toán sau
1. Kiểm tra trùng lịch đặt phòng họp (`WHERE room_id = 5 AND period && '[2026-11-28 10:00, 11:00)'::tstzrange`).
2. Lọc key bên trong cột cấu hình JSONB (`WHERE metadata @> '{"region": "vn"}'`).
3. Tìm kiếm tài liệu tiếng Anh theo gốc từ (`distributed` khớp `distributing`).
4. Chỉ theo dõi top các đơn hàng chưa thanh toán (`0.2%` tổng bảng `orders`).
5. Tìm chính xác `order_code = 'ORD-9921'` (`=`, `<`, `ORDER BY`).

---

## 🟡 L2 — Apply

### E6. Thực nghiệm đo dung lượng và tốc độ `B-tree` vs `BRIN` trên `300,000` dòng log
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B verify exec:java` trong `./lab/` và xem mục `[1]` của `IndexTypesLabRunner.java`. Quan sát `Heap Blocks: lossy=32` và `Rows Removed by Index Recheck: 3124` trong `BRIN Plan`!

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu dung lượng và tốc độ của `B-tree` (`6.45 MB`, `0.129 ms`) vs `BRIN` (`24.0 KB`, `0.458 ms`).
3. Giải thích ý nghĩa dòng **`Heap Blocks: lossy=32`** và **`Rows Removed by Index Recheck: 3124`** xuất hiện trong `EXPLAIN` của BRIN (mà không có ở B-Tree!).

---

### E7. Chạy `EXPLAIN ANALYZE` chứng minh sức mạnh của `pg_trgm`, `FTS`, `lower(email)` & `Partial Index`
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem mục `[2]` trong `IndexTypesLabRunner.java`. Để ý tên index trong `Bitmap Index Scan` / `Index Only Scan` và kích thước của Partial Index (`16,384 B`) so với Full Hash Index (`1,662,976 B`).

</details>

Ghi lại đủ 4 mức kích thước và tên node trong `EXPLAIN` ở mục `[2]`:
1. So sánh sự khác nhau giữa plan của `GIN pg_trgm` và `GIN Full-Text Search` (đặc biệt để ý cách PG stem chữ `'distributed'` $\to$ `'distribut'`!).
2. Giải thích vì sao **`Partial Index` (`16 KB`)** lại nhỏ hơn gấp **`~101x`** so với full Hash index (`1.66 MB`) và thậm chí chạy được **`Index Only Scan`** (mà Hash index không làm được!).

---

### E8. Thực hành viết bộ chọn Index (`IndexSelectorMatrix`)
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [IndexSelectorMatrix.java](./lab/solutions/IndexSelectorMatrix.java).

</details>

Chạy `java .\solutions\IndexSelectorMatrix.java`, sau đó giải thích một câu hỏi hóc búa cho hệ thống thanh toán thực tế:
Nếu bảng `transactions` cần tìm nhanh **cả** `LIKE '%ABC%'` lẫn khoảng ngày `created_at` trên 1 tỷ dòng, bạn sẽ tách hay gộp index thế nào?

---

## 🔴 L3 — Deep

### E9. Ticket Production: Ô tìm kiếm khách hàng `%phone%` làm 100% CPU DB & Bảng Log 800 triệu dòng ngốn 65 GB Index
Bạn tiếp nhận 2 yêu cầu tối ưu khẩn trên cụm **PostgreSQL 14**:

**Sự cố 1 (CRM Customer Search):**
- Bảng `customers (id PK, full_name TEXT, email TEXT, phone TEXT)` có `5` triệu dòng.
- Support team gõ vào ô tìm kiếm khách hàng gọi xuống query:
  ```sql
  SELECT id, full_name, email, phone FROM customers
  WHERE lower(email) = lower($1) OR phone LIKE '%' || $2 || '%';
  ```
- Mặc dù đã có `CREATE INDEX idx_cust_email ON customers (email);` và `CREATE INDEX idx_cust_phone ON customers (phone);`, DB vẫn chạy **`Seq Scan` đọc 100% 5 triệu dòng**, ăn 100% CPU suốt giờ hành chính!

**Sự cố 2 (Bảng `gateway_audit_logs` — 800 triệu dòng, append-only theo thời gian):**
- Có `CREATE INDEX idx_audit_created_btree ON gateway_audit_logs (created_at);` rộng tới **`21 GB`**, vượt quá cả `shared_buffers = 16 GB` của server! Mỗi lần có báo cáo quét log cuối ngày, index đẩy hết cache dữ liệu giao dịch nóng ra ngoài!

**Yêu cầu:**
1. Chỉ ra **3 lý do** khiến cả 2 index hiện có ở Sự cố 1 bị vô hiệu hóa hoàn toàn (`lower(email)`, `LIKE '%...%'`, và câu **`OR`** giữa 2 điều kiện!). Đề xuất bộ index + viết lại câu query (hoặc tách truy vấn) tối ưu chạy `< 5 ms`.
2. Giải thích vì sao **BRIN** là cứu tinh cho Sự cố 2 (`21 GB` $\to$ vài chục MB), kiểm tra điều kiện tiên quyết (`pg_stats.correlation`), và lưu ý cách chỉnh `pages_per_range` + nhắc nhớ chạy `VACUUM` / `brin_summarize_new_values`.

<details><summary>💡 Hint</summary>

- **Sự cố 1:** **(1)** `idx_cust_email` bị vô hiệu hóa bởi `lower(email)` $\to$ thay bằng Expression Index `(lower(email))`; **(2)** `idx_cust_phone` bị vô hiệu hóa bởi `%` đầu chuỗi (`LIKE '%...'`) $\to$ thay bằng `CREATE EXTENSION pg_trgm; CREATE INDEX idx_cust_phone_trgm ON customers USING gin (phone gin_trgm_ops);`; **(3)** Khi cả 2 vế của `OR` đều có index thích hợp, PostgreSQL có thể dùng **`BitmapOr`** gộp `Index Scan`/`Bitmap Scan` của cả hai (hoặc tách thành 2 query ở app nếu điều kiện tách biệt: tìm theo email hay theo phone!).
- **Sự cố 2:** Tạo `CREATE INDEX CONCURRENTLY idx_audit_created_brin ON gateway_audit_logs USING brin (created_at) WITH (pages_per_range = 64);`, xác nhận `pg_stats.correlation` sát `1.0`, sau đó `DROP INDEX CONCURRENTLY idx_audit_created_btree;` để giải phóng ngay `21 GB` RAM/đĩa!

</details>
