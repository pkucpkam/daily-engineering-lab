# DB-05 · Bài tập — Composite & covering index

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm quy tắc thứ tự cột, Leftmost Prefix, `INCLUDE` covering & Write Amplification | 5 | 25' |
| 🟡 L2 — Apply | Tối ưu `EXPLAIN` query lọc+sort+limit với `INCLUDE` & đo Write cost 1 vs 6 indexes | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Tách index trùng tiền tố bảng 10 triệu dòng & Sửa câu query chậm vì đặt sai thứ tự `Range -> Equality` | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Xếp thứ tự cột tối ưu cho 3 câu truy vấn khác nhau trên bảng `orders (id, tenant_id, user_id, status, amount, created_at)`
Cho biết đúng thứ tự cột trong `CREATE INDEX` cho từng câu query độc lập sau (bao gồm cả `INCLUDE` nếu có lợi):
1. `SELECT id, amount FROM orders WHERE tenant_id = ? AND status = 'PAID' ORDER BY created_at DESC LIMIT 20`
2. `SELECT id, status FROM orders WHERE tenant_id = ? AND created_at >= ? AND status = 'FAILED'`
3. `SELECT amount FROM orders WHERE user_id = ? AND created_at BETWEEN ? AND ?`

---

### E2. Tại sao Index `(a, b)` KHÔNG dùng được cho `WHERE b = ?`, và trường hợp ngoại lệ đánh lừa mắt dev?
1. Giải thích cấu trúc sắp xếp nút lá của cây B-Tree `(a, b)` khiến tìm kiếm theo `b` không thể đi từ gốc cây xuống $O(\log n)$.
2. Tại sao đôi khi dev viết `SELECT count(*) FROM t WHERE b = 5` vẫn thấy `EXPLAIN` ghi chữ `Index Only Scan using idx_a_b` nên tưởng nó dùng được index ngon lành? Thực chất lúc đó nó đang quét bao nhiêu phần trăm cây?

---

### E3. So sánh `CREATE INDEX idx ON t (a, b, c)` vs `CREATE INDEX idx ON t (a, b) INCLUDE (c)`
Nêu **3 sự khác biệt kỹ thuật cốt lõi** giữa hai lệnh trên (liên quan tới nút nhánh B-Tree, ràng buộc `UNIQUE`, và điều kiện `WHERE c = ?`).

---

### E4. Hai lý do khiến `ORDER BY a ASC, b DESC LIMIT 20` vẫn bị `Sort` dù đã tạo `INDEX (a, b)`
Phân tích nguyên nhân B-Tree không đọc được trực tiếp thứ tự kết hợp trái chiều, và viết lại lệnh `CREATE INDEX` đúng chuẩn.

---

### E5. Bốn cái giá phải trả (*Write Amplification*) khi tạo quá nhiều Index lên một bảng
Một dev muốn tạo 12 cái B-tree index trên bảng `transactions` ("thêm cho yên tâm sau này đỡ thiếu"). Hãy liệt kê 4 tác hại trực tiếp lên hệ thống khi ghi và bảo trì bảng đó.

---

## 🟡 L2 — Apply

### E6. Thực nghiệm biến câu Query `Seq Scan + Sort` (1,143 blocks) thành `Index Only Scan` (4 blocks!)
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B verify exec:java` trong `./lab/` và đối chiếu cả 4 bước `1) .. 4)` của phần `[1]` trong `CompositeCoveringLabRunner.java`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu trực tiếp các con số **`sharedHitBlocks`**, **`Sort Method`**, và **`Heap Fetches`** qua 4 bước từ Baseline $\to$ Composite `(merchant_id, status, created_at DESC)` $\to$ Leftmost Trap (`WHERE status = 'FAILED'`) $\to$ Covering `INCLUDE (id, total_cents)`.
3. Giải thích vì sao bước `3)` với truy vấn `SELECT id, note WHERE status = 'FAILED'` buộc phải đọc **`1,143` shared hit blocks (`Seq Scan`)**.

---

### E7. Đo Write Amplification thực tế giữa `1` Index vs `6` Indexes trên 50,000 `INSERT`
<details><summary>💡 Hint (mở nếu cần)</summary>

Đọc phần `[2]` trong `CompositeCoveringLabRunner.java` (`measureWriteCost`). Quan sát cả cột thời gian (`elapsedMs`) lẫn **`pg_wal_lsn_diff` (WAL bytes generated)**!

</details>

Ghi lại số liệu thực đo khi chèn `50,000` dòng ở phần `[2]`, tính **tỷ lệ đội thời gian ghi** và **tỷ lệ tăng dung lượng WAL**, rồi giải thích mối liên hệ trực tiếp tới bài [DB-02](../02-wal-durability/README.md).

---

### E8. Chuẩn hóa Migration Index an toàn Production (`CONCURRENTLY`)
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [CompositeIndexBuilderGuide.java](./lab/solutions/CompositeIndexBuilderGuide.java) và lưu ý về `CREATE INDEX CONCURRENTLY` trong transaction block của Flyway/Liquibase.

</details>

1. Chạy `java .\solutions\CompositeIndexBuilderGuide.java`.
2. Giải thích tại sao trên production bắt buộc dùng `CREATE INDEX CONCURRENTLY`, và điều gì xảy ra nếu bạn vô tình bỏ câu lệnh đó vào cùng file SQL có `BEGIN; ... COMMIT;` hoặc Flyway mặc định?

---

## 🔴 L3 — Deep

### E9. Ticket Production: Bảng giao dịch `120` triệu dòng bị nghẽn `INSERT` vào giờ cao điểm & Query lịch sử ví chậm 3.5 giây dù "đã có Composite Index"
Bạn kiểm tra bảng `ledger_entries` (120 triệu dòng, 45 GB) đang gặp 2 vấn đề lớn trên PostgreSQL 14:

**Danh sách Index hiện có trên `ledger_entries (id PK, merchant_id, wallet_id, entry_type, amount, created_at, note)`:**
1. `PK (id)`
2. `idx_1 (merchant_id)`
3. `idx_2 (merchant_id, created_at)`
4. `idx_3 (merchant_id, entry_type, created_at DESC)`
5. `idx_4 (wallet_id, created_at)`
6. `idx_5 (created_at)`
7. `idx_6 (entry_type)`

**Vấn đề 1 (API Lịch sử ví chậm `3.5 giây` dưới tải cao):**
Query hay gọi nhất (1,000 RPS):
```sql
SELECT id, amount, created_at
FROM ledger_entries
WHERE wallet_id = ? AND entry_type = 'DEBIT' AND created_at >= NOW() - INTERVAL '30 days'
ORDER BY created_at DESC
LIMIT 20;
```
Hiện tại query đang dùng `idx_4 (wallet_id, created_at)`, nhưng có những ví lớn (`wallet_id = 1`) có tới `800,000` giao dịch `'CREDIT'` gần nhất trước khi tìm được 20 dòng `'DEBIT'`, khiến DB phải lọc thủ công hàng trăm ngàn bản ghi từ Heap!

**Vấn đề 2 (Tốc độ `INSERT` vào `ledger_entries` giảm phân nửa & `pg_wal` tăng phi mã):**
Thống kê `pg_stat_user_indexes` cho thấy `idx_1`, `idx_2`, và `idx_6` có **`idx_scan = 0`** suốt 6 tháng qua hoặc trùng lắp hoàn toàn!

**Yêu cầu:**
1. Phân tích **tại sao `idx_4 (wallet_id, created_at)` lại chậm `3.5 giây`** với `wallet_id = 1` và thiết kế lại **1 Index duy nhất tối ưu tuyệt đối** (*Equality + Sort + Covering `INCLUDE`*, không Heap Fetch, không cần quét 800k dòng `'CREDIT'`)!
2. Đề xuất kế hoạch cắt tỉa toàn bộ tập index `idx_1..idx_6` (chi tiết index nào nên **`DROP INDEX CONCURRENTLY`**, index nào giữ/thay thế, lý do vì sao `idx_1` & `idx_2` thừa 100%, và chú ý tác động của `idx_6 (entry_type)`).

<details><summary>💡 Hint</summary>

- **Vấn đề 1:** Trên `idx_4 (wallet_id, created_at)`, điều kiện `entry_type = 'DEBIT'` KHÔNG nằm trong index $\implies$ PG lùi từ đỉnh `created_at DESC` của `wallet_id = 1`, nhảy tới Heap kiểm từng dòng `'CREDIT'` (tới 800,000 lần!) cho đến khi đủ 20 `'DEBIT'`! Thiết kế chuẩn: **`CREATE INDEX CONCURRENTLY idx_ledger_wallet_type_date_cov ON ledger_entries (wallet_id, entry_type, created_at DESC) INCLUDE (id, amount);`** (đưa `entry_type = 'DEBIT'` lên **trước** `created_at DESC`!).
- **Vấn đề 2:** `idx_1 (merchant_id)` và `idx_2 (merchant_id, created_at)` đều dư thừa (Leftmost Prefix của `idx_3`, hoặc gần như bị bao phủ nếu query lọc ngày trong 1 merchant; kiểm tra cẩn thận xem query `WHERE merchant_id = ? AND created_at > ?` không lọc `entry_type` có cần `idx_2` hay không — nếu `idx_scan = 0` trong 6 tháng thì drop ngay!). Còn `idx_6 (entry_type)` có selectivity cực thấp (~2-3 loại `DEBIT/CREDIT/REFUND`), `idx_scan = 0` vì planner luôn bỏ qua dùng `Seq Scan` $\implies$ xóa ngay bằng `DROP INDEX CONCURRENTLY`!

</details>
