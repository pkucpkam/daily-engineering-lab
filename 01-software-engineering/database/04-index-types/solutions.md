# DB-04 · Đáp án — Hash, GIN, GiST, BRIN, partial & expression index

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. B-Tree sắp xếp từ điển bắt đầu từ ký tự đầu tiên (`index 0`). Khi dùng `LIKE '%postgresql%'`, ký tự đầu chuỗi có thể là bất kỳ chữ cái nào từ `a` tới `z`, nên cây B-Tree không biết nhánh nào để rẽ vào và phải đọc hết bảng.
2. Extension **`pg_trgm` + GIN** cắt mọi chuỗi `bio` thành các đoạn 3 ký tự liền kề (*trigram*, ví dụ `"  p"`, `" po"`, `"pos"`, ..., `"sql"`) và đánh chỉ mục đảo **GIN (`gin_trgm_ops`)**. Khi tìm `LIKE '%postgresql%'`, PG chỉ việc tra các dòng xuất hiện giao nhau của mọi trigram thuộc `"postgresql"` (tốn **`0.073 ms`** trên `30,000` dòng trong lab!) rồi recheck lại chuỗi thật.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **BRIN** chia bảng thành từng khối `pages_per_range` trang liền kề (mặc định 128 trang $\approx 1\text{ MB}$) và chỉ lưu vỏn vẹn **`[min_val, max_val]`** cho mỗi khối.
- Trên cột **`audit_logs.created_at`** (chèn tăng dần tự nhiên, **`pg_stats.correlation ≈ 1.0`**): khối 0 chứa ngày `1/1..2/1`, khối 1 chứa `2/1..3/1` $\implies$ lọc 5 phút chỉ khớp 1–2 khối, bỏ qua sạch 99.8% khối còn lại!
- Trên cột **`users.uuid`** (sinh ngẫu nhiên `UUID v4`, **`pg_stats.correlation ≈ 0.0`**): trong MỌI khối `1 MB` đều có lẫn từ UUID `0001...` tới `ffff...`! Thế nên `[min, max]` của khối nào cũng trùm qua mọi truy vấn $\implies$ BRIN không loại được khối nào, bắt buộc quét toàn bộ 100% bảng!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
Partial Index `WHERE status = 'PENDING'` **CHỈ chứa dữ liệu những dòng thỏa chính xác `status = 'PENDING'`!** Do đó:
1. `WHERE status IN ('PENDING', 'PROCESSING')`: Có thể dính dòng `'PROCESSING'` vốn **không có mặt** trong `idx_pending` $\implies$ Planner **KHÔNG THỂ dùng `idx_pending`**, buộc phải bỏ qua!
2. `WHERE id = 500` (không có điều kiện `status = 'PENDING'`): Planner không chứng minh được dòng `id = 500` không nằm ở trạng thái `'DONE'` nên **cũng KHÔNG dùng được `idx_pending`**! Muốn ăn Partial Index, câu `WHERE` bắt buộc phải có `AND status = 'PENDING'`!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Nguyên nhân:** Chỉ mục `idx_email` lưu chuỗi **`email` nguyên bản** (ví dụ `'Admin@Company.com'`). Khi bạn viết `WHERE LOWER(email) = ...`, hàm `LOWER(...)` làm biến đổi giá trị cột trước khi so sánh $\implies$ B-Tree gốc `'Admin...'` không còn đúng thứ tự tìm kiếm đối với chữ thường `'admin...'` nên Planner từ chối dùng `idx_email`!
2. **Sửa DDL bằng Expression Index:**
   ```sql
   CREATE INDEX idx_users_email_lower ON users (LOWER(email));
   ```
   *(Kiểm chứng chạy `Index Scan using idx_users_email_lower` trong `0.057 ms` ở lab!)*
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Trùng lịch `tstzrange && ...`: **`GiST`** (rất mạnh về giao cắt khoảng *range overlap*, dùng kết hợp được cả constraint `EXCLUDE USING gist`).
2. Lọc JSONB `@> '{"region": "vn"}'`: **`GIN`** (`jsonb_ops` hoặc `jsonb_path_ops`).
3. Tìm kiếm gốc từ tiếng Anh: **`GIN`** trên cột `tsvector`.
4. Lọc nhóm nhỏ 0.2% chưa thanh toán: **`Partial B-Tree Index`** (`WHERE status = 'UNPAID'`).
5. Tìm chính xác `=` + `<` + `ORDER BY`: **`B-Tree`** tiêu chuẩn.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
Theo số liệu đo thật trong lab trên `300,000` dòng log (`22.97 MB`):
- **`B-tree`:** `6,758,400 bytes` (`6.45 MB`) | `exec = 0.129 ms`.
- **`BRIN (pages_per_range=32)`:** `24,576 bytes` (`24.0 KB` — **nhỏ hơn `275.0x`!**) | `exec = 0.458 ms`.
- **Giải thích `Heap Blocks: lossy=32` & `Rows Removed by Index Recheck: 3124`:** Vì BRIN **chỉ đánh dấu tới cấp độ từng dải 32 trang (`lossy`)** chứ không nhớ từng `ctid` dòng cụ thể như B-Tree! Do đó ở khối chứa mốc ranh giới `12:00` và `12:05`, Bitmap Heap Scan phải đọc cả `32` trang heap đó lên (gồm tổng `3,424` dòng) rồi dùng bộ lọc `Recheck Cond` loại bỏ `3,124` dòng nằm ngoài khung 5 phút để giữ lại đúng `300` dòng chuẩn xác!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
Kết quả đo từ mục `[2]` (`30,000` dòng):
1. - **`GIN pg_trgm` (`LIKE '%postgresql arch%'`):** `6,045,696 B`, `0.073 ms` (`Bitmap Index Scan on idx_users_bio_trgm_gin`) — kiểm khớp chính xác chuỗi ký tự con bất kể vị trí.
   - **`GIN FTS` (`tsvector @@ to_tsquery`):** `3,948,544 B`, `0.032 ms` (`Bitmap Index Scan on idx_users_bio_fts_gin`) — để ý dòng `Recheck Cond: (bio_tsv @@ '''distribut'' & ''architect'''::tsquery)` tự động quy đổi `'distributed'` về gốc từ `'distribut'` theo từ điển tiếng Anh!
2. **`Partial Index` (`16,384 B`) vs `Full Hash Index` (`1,662,976 B`):** Nhỏ hơn **~101x** vì chỉ lưu duy nhất `150` dòng `'PENDING_REVIEW'` thay vì toàn bộ `30,000` dòng! Hơn nữa Partial Index mặc định là **B-Tree nên hỗ trợ `Index Only Scan`** (`cost=0.14..8.16`), còn Hash Index thì **không hỗ trợ `Index Only Scan`** (vì trong index chỉ lưu mã hash 32-bit, không lưu giá trị gốc để trả ra không cần heap)!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mẫu ở [IndexSelectorMatrix.java](./lab/solutions/IndexSelectorMatrix.java).
Với bảng `transactions` 1 tỷ dòng cần tìm cả `LIKE '%ABC%'` lẫn khoảng ngày `created_at`:
- **KHÔNG gộp chung** cột chuỗi dài `pg_trgm` vào BRIN! Hãy tạo **`BRIN (created_at)`** riêng (tốn vài chục MB, bảo vệ bộ nhớ cho truy vấn dải ngày), kết hợp thêm **Partial hoặc Partition theo tháng/ngày** + đánh **`GIN (col gin_trgm_ops)` trên từng Partition tháng gần nhất** (thay vì giữ GIN khổng lồ trên 1 tỷ dòng lịch sử ít tìm!).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Sự cố 1 (3 nguyên nhân vô hiệu hóa cả 2 Index ở CRM Customer Search):**
1. **`lower(email) = lower($1)`:** Phá vỡ `idx_cust_email (email)` vì bọc hàm `lower(...)` lên cột bảng.
2. **`phone LIKE '%' || $2 || '%'`:** Có ký tự đại diện `%` ở đầu $\implies$ vô hiệu hóa hoàn toàn B-Tree `idx_cust_phone`!
3. **Toán tử `OR` giữa 2 cột khác nhau:** Chỉ cần **1 trong 2 vế của `OR`** không dùng được index (chỉ cần 1 vế bắt buộc `Seq Scan`) thì toàn bộ câu `WHERE A OR B` **bị ép chạy `Seq Scan` toàn bảng**!

**Cách sửa chuẩn `< 5 ms`:**
```sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX CONCURRENTLY idx_cust_email_lower ON customers (lower(email));
CREATE INDEX CONCURRENTLY idx_cust_phone_trgm  ON customers USING gin (phone gin_trgm_ops);
```
- Khi **cả 2 vế của `OR` đều có index tốt**, PostgreSQL tự chạy **`BitmapOr`** ghép `Bitmap Index Scan` của `idx_cust_email_lower` + `idx_cust_phone_trgm` siêu nhanh (hoặc nếu giao diện UI biết user đang nhập email hay số ĐT thì tách thành 2 câu query riêng rẽ càng gọn hơn nữa; chú ý đảm bảo `$2` ít nhất 3 ký tự!).

**2. Sự cố 2 (Bảng Log `800` triệu dòng, B-tree `created_at` nặng `21 GB`):**
- **Kiểm tra tiên quyết:** Chạy `SELECT correlation FROM pg_stats WHERE tablename='gateway_audit_logs' AND attname='created_at';` — vì bảng là *append-only*, `correlation` sẽ $\approx 0.999..1.0$, đủ chuẩn vàng cho **BRIN**!
- **Triển khai zero-downtime:**
  ```sql
  CREATE INDEX CONCURRENTLY idx_audit_created_brin
  ON gateway_audit_logs USING brin (created_at) WITH (pages_per_range = 64);
  -- Kiểm tra EXPLAIN ANALYZE đạt yêu cầu SLA báo cáo (thường vài ms - vài chục ms),
  -- sau đó gỡ B-Tree 21 GB ra khỏi RAM/đĩa:
  DROP INDEX CONCURRENTLY idx_audit_created_btree;
  ```
- **Lưu ý bảo trì BRIN:** Với dữ liệu mới chèn vào trang cuối chưa khép kín `pages_per_range`, `autovacuum` (hoặc gọi `SELECT brin_summarize_new_values('gateway_audit_logs');`) sẽ tổng hợp dải mới vào BRIN (từ PG 10+ có `autosummarize = on` tùy chọn). Kết quả: dung lượng index tụt từ **`21 GB` xuống chỉ còn khoảng vài chục MB**, trả lại sạch `shared_buffers` 16 GB cho các bảng giao dịch nóng!
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

Dùng extension **`pg_trgm`** + **`GIN Index (col gin_trgm_ops)`**. Chuỗi được cắt thành từng nhóm 3 ký tự (*trigram*) và đưa vào chỉ mục đảo GIN, cho phép tra `LIKE '%abc%'` trong chưa tới `0.1 ms` thay vì `Seq Scan`.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

**BRIN** lưu duy nhất cặp `(min, max)` cho mỗi dải gồm `pages_per_range` trang heap liền kề (mặc định 128 trang = 1MB), nên kích thước nhỏ hơn B-Tree hàng trăm lần (`24 KB` vs `6.45 MB` trong lab) và ghi cực nhẹ. Nó **chỉ phù hợp khi dữ liệu có `abs(correlation) ~ 1.0`** theo thứ tự vật lý (như `created_at` bảng log append-only); hoàn toàn **vô dụng** cho `UUID`, `email`, hoặc cột bị xáo trộn khi `UPDATE`.
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

Vì mỗi dòng văn bản tách ra thành hàng chục từ/gốc từ (*tokens*): **GIN** (chỉ mục đảo ngược) ánh xạ `1 token -> danh sách hàng loạt ctid dòng chứa token đó`, nên giải quyết truy vấn `@@` tổ hợp nhiều từ (`&`, `|`) cực nhanh. `tsvector` hiểu ngữ nghĩa/ngôn ngữ (loại stop-word, stemming gốc từ `'distributed' -> 'distribut'`), còn `pg_trgm` thuần túy cắt chuỗi theo ký tự 3-gram để tìm substring chính xác.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

**Partial Index** (`WHERE condition`) chỉ đánh index đúng lát cắt dữ liệu thỏa điều kiện (ví dụ `0.5%` dòng `'PENDING'`), giúp kích thước index nhỏ hơn ~`100x` (`16 KB` vs `1.66 MB`), giữ gọn trong RAM `shared_buffers`, không tốn chi phí sửa index cho 99.5% dòng kia, và vẫn cho phép **HOT Update** trên các dòng không thỏa điều kiện `WHERE`.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Vì chỉ mục trên `(email)` lưu giá trị gốc còn phân biệt hoa thường, nên `WHERE lower(email) = ...` làm sai lệch điều kiện tìm B-Tree và gây `Seq Scan`. Khắc phục bằng **Expression Index**: `CREATE INDEX idx ON users (lower(email));` và viết câu query giữ nguyên `lower(email) = lower(?)`.
</details>
