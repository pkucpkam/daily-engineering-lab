---
id: DB-04
title: "Hash, GIN, GiST, BRIN, partial & expression index"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-03]
related_lessons: [DB-03, DB-05, DB-06]
related_existing: []
last_updated: 2026-11-28
---

# DB-04 · Hash, GIN, GiST, BRIN, partial & expression index

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-03](../03-btree-index-internals/README.md) |

**Phạm vi bắt buộc**
- khi nào dùng từng loại
- full-text với GIN
- BRIN cho time-series
- partial index
- expression index (lower(email))

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Tìm kiếm LIKE '%abc%' tăng tốc thế nào?
- BRIN phù hợp dữ liệu nào?

**Ý tưởng lab / demo**
- So sánh kích thước và tốc độ B-tree vs BRIN trên bảng log 10 triệu dòng

**Tài liệu gốc gợi ý**
- PostgreSQL Docs
- Database Internals (Petrov)
- Use The Index, Luke (use-the-index-luke.com)
- The Internals of PostgreSQL (interdb.jp)

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

B-Tree không phải công cụ duy nhất (và nhiều khi là công cụ sai!) trong PostgreSQL. Dùng B-Tree cho mọi bài toán tạo ra 3 thảm họa production kinh điển:

1. **Đánh B-Tree lên cột `created_at` của bảng log / lịch sử `500` triệu dòng (`append-only`):** Chỉ riêng cây B-Tree `created_at` đã tốn **`~11 GB` RAM/đĩa** và làm chậm mỗi lệnh `INSERT` — trong khi một **BRIN Index** đạt đúng mục tiêu lọc khoảng thời gian mà dung lượng nhỏ hơn tới **`275x`** (`24.0 KB` vs `6.45 MB` trong lab `300,000` dòng)!
2. **Tìm kiếm chuỗi chứa ở giữa `WHERE bio LIKE '%postgresql%'` hoặc không phân biệt hoa thường `WHERE lower(email) = ...` với B-Tree thường:** B-Tree hoàn toàn **vô dụng** với ký tự đại diện `%` ở đầu chuỗi (`%abc%`) hoặc biểu thức bọc hàm `lower(...)`, ép PostgreSQL quét tuần tự **toàn bộ bảng (`Seq Scan`)**!
3. **Đánh B-Tree đầy đủ 10 triệu dòng lên cột `status` chỉ để query định kỳ đúng `150` dòng `'PENDING_REVIEW'`:** Gây lãng phí dung lượng index gấp **hơn `100x`** (`16 KB` Partial Index vs `1.66 MB` Full Index trong lab!) và làm nặng thêm tất cả mọi `INSERT`/`UPDATE` của 99.99% dòng `'COMPLETED'`!

---

## 2. Mô hình tư duy (mental model)

Mỗi loại Index trong PostgreSQL được thiết kế cho một cấu trúc toán học / truy vấn hoàn toàn riêng:

- **B-Tree:** Cân bằng theo thứ tự `<, <=, =, >=, >`, `BETWEEN`, `IS NULL`, prefix `LIKE 'abc%'`.
- **Hash Index:** Chỉ làm đúng phép so sánh bằng `=` (*chú ý*: từ PostgreSQL 10+ đã được ghi WAL crash-safe! Nhưng thường ít vượt trội so với B-Tree trừ cột chuỗi cực dài như URL/UUID dài).
- **GIN (*Generalized Inverted Index*):** Cấu trúc "chỉ mục đảo ngược" (*1 từ khóa / phần tử $\to$ danh sách mọi dòng chứa nó*), tối ưu cho **Full-Text Search (`tsvector`)**, **JSONB (`@>`)**, **Mảng (`&&`, `@>`)**, và **Trigram (`LIKE '%abc%'`)**.
- **GiST (*Generalized Search Tree*):** Cây cân bằng đa chiều cho dữ liệu hình học (**PostGIS**), **khoảng chồng chéo (`tstzrange` overlap `&&`)**, và tìm gần đúng (**k-NN `<->`**).
- **BRIN (*Block Range Index*):** KHÔNG lưu từng dòng! Chỉ ghi vỏn vẹn **`(min_val, max_val)` cho mỗi nhóm `N` trang 8KB liền kề nhau** (mặc định `pages_per_range = 128`, tức `1 MB`) $\implies$ siêu nhỏ nhưng đòi hỏi dữ liệu phải xếp tuần tự tự nhiên theo trang!

```mermaid
flowchart TD
    Q["Câu điều kiện WHERE cần tăng tốc?"] --> T1{"Toán tử chính?"}
    T1 -->|"=, <, >, BETWEEN, LIKE 'abc%'"| BT["B-Tree (Mặc định)"]
    T1 -->|"JSONB @>, Array, FTS, LIKE '%abc%'"| GIN["GIN (Inverted Index)<br/>+ pg_trgm (gin_trgm_ops)"]
    T1 -->|"Geo PostGIS, Range overlap &&, kNN"| GIST["GiST (Balanced Search Tree)"]
    T1 -->|"Time-Series Append-Only (hàng trăm triệu dòng)"| BRIN["BRIN (min..max / Block Range)<br/>Nhỏ hơn B-Tree ~275x!"]
    T1 -->|"Chỉ query 1 lát cắt nhỏ / biểu thức hàm"| PE["Partial Index (WHERE ...)<br/>hoặc Expression Index (lower(col))"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Trả lời câu hỏi sâu #1: Tìm kiếm `LIKE '%abc%'` tăng tốc thế nào?

B-Tree sắp xếp chuỗi theo thứ tự từ điển từ ký tự đầu tiên (`a -> z`). Vì thế `LIKE 'abc%'` chặn được đúng đoạn từ `'abc'` đến `'abd'`, còn **`LIKE '%abc%'` hoặc `ILIKE '%abc%'` hoàn toàn vô phương tìm kiếm trên B-Tree!**

Cách tăng tốc chuẩn trên PostgreSQL dùng extension có sẵn **`pg_trgm`** kết hợp **`GIN`** (hoặc `GiST`):
1. Bật extension: `CREATE EXTENSION IF NOT EXISTS pg_trgm;`
2. Cắt mỗi chuỗi thành các **Trigram** (nhóm 3 ký tự liên tiếp, thêm 2 khoảng trắng đầu và 1 cuối). Ví dụ `'arch'` $\to$ `{"  a", " ar", "arc", "rch", "ch "}`.
3. Lưu toàn bộ các trigram vào **GIN Index (`CREATE INDEX ... ON tbl USING gin (bio gin_trgm_ops)`)**.
4. Khi truy vấn `WHERE bio LIKE '%postgresql arch%'`, PostgreSQL tách chuỗi tìm kiếm thành các trigram, tra nhanh chỉ mục đảo GIN để lấy đúng tập dòng thỏa mọi trigram (`Bitmap Index Scan` trong **`0.073 ms`** trên `30,000` dòng trong lab!) rồi `Recheck Cond` kiểm khớp chuỗi chính xác.

*(⚠️ Lưu ý chuỗi quá ngắn `< 3` ký tự như `LIKE '%ab%'` có ít trigram đặc trưng nên hiệu quả kém hơn; đồng thời GIN ghi chậm hơn B-Tree nên PG có cơ chế **`fastupdate = on` Pending List** gộp các cập nhật nhỏ vào cuối file rồi chuyển định kỳ vào cây chính!)*

### 3.2 Full-Text Search với GIN (`tsvector @@ to_tsquery`)

Khác với `LIKE '%...%'` tìm chính xác chuỗi ký tự con, **Full-Text Search (`tsvector`)** chuẩn hóa ngôn ngữ: bỏ từ nối (*stop words*: `"on"`, `"the"`, `"a"`), đưa động từ/danh từ về gốc từ (*stemming*: `'distributed'` $\to$ `'distribut'`) và đánh index GIN:
- Tạo cột sinh sẵn (`PostgreSQL 12+`):
  `bio_tsv TSVECTOR GENERATED ALWAYS AS (to_tsvector('english', bio)) STORED`
- Đánh index: `CREATE INDEX idx_fts ON users_docs USING gin (bio_tsv);`
- Truy vấn bằng toán tử `@@`: `WHERE bio_tsv @@ to_tsquery('english', 'distributed & architect')` $\to$ chạy sạch trong **`0.032 ms`** trong lab!

### 3.3 Trả lời câu hỏi sâu #2: BRIN phù hợp với dữ liệu nào?

**BRIN (*Block Range Index*)** hoạt động bằng cách gom `pages_per_range` trang heap liền kề (mặc định `128` trang $\approx 1\text{ MB}$) thành 1 khoảng khối và **chỉ lưu đúng 1 bản ghi nhỏ ghi lại `(min_value, max_value)` của khoảng đó**!
- Khi tìm `created_at BETWEEN '2026-01-01 12:00' AND '12:05'`, PostgreSQL chỉ quét bảng `(min, max)` siêu nhỏ (`24.0 KB` cho `300,000` dòng trong lab — **nhỏ hơn `275x` so với B-tree `6.45 MB`**!), loại bỏ tức thì 99.8% các block range không giao với khoảng tìm kiếm, và chỉ đọc các heap pages nằm trong block range khả nghi (`Heap Blocks: lossy=32` + `Recheck Cond`)!
- **BRIN CHỈ PHÙ HỢP KHI:**
  1. Giá trị cột **tương quan vật lý cực chặt (*physical correlation $\approx \pm 1.0$*) với thứ tự chèn vào trang đĩa** — điển hình là **`created_at`**, **`log_id SERIAL`**, **`event_seq`** trong bảng **Append-Only (Time-Series / Audit Logs / IoT)** hàng chục triệu tới hàng tỷ dòng!
- **Khi nào BRIN HOÀN TOÀN VÔ DỤNG?**
  - Trên cột ngẫu nhiên như `user_id`, `email`, hay `UUID v4`: mỗi khối `1 MB` đều chứa đủ mọi giá trị từ nhỏ nhất tới lớn nhất $\implies$ `(min, max)` của mọi khối đều bao trùm giá trị tìm kiếm $\implies$ BRIN phải quét cả 100% bảng!
  - Bảng thường xuyên `UPDATE`/`DELETE` + `VACUUM` nhét dòng mới vào chỗ trống ngẫu nhiên ở trang cũ làm mất thứ tự vật lý!

### 3.4 Partial Index & Expression Index (`lower(email)`)

1. **Expression (Functional) Index:**
   - Nếu app viết `WHERE lower(email) = 'user@example.com'`, một `INDEX (email)` thông thường sẽ **BỊ BỎ QUA HOÀN TOÀN** (gây `Seq Scan`!) vì giá trị cột đã bị biến đổi bởi hàm `lower(...)`.
   - Phải tạo: `CREATE INDEX idx_users_email_lower ON users_docs (lower(email));` $\to$ Planner dùng ngay **`Index Scan`** (`0.057 ms` trong lab!). *(Hoặc dùng kiểu dữ liệu case-insensitive / non-deterministic collation trên PG 12+).*
2. **Partial Index (`WHERE <condition>`):**
   - Chỉ lập chỉ mục cho tập con dữ liệu thực sự hay truy vấn: ví dụ `CREATE INDEX idx_pending ON orders (id) WHERE status = 'PENDING_REVIEW';`.
   - **Lợi ích kép:** Kích thước index giảm **từ `1.66 MB` xuống chỉ còn `16 KB` (`~101x` nhỏ hơn!)**, nằm gọn trong RAM, tốc độ `Index Only Scan` siêu nhanh, **KHÔNG tốn chi phí cập nhật index** khi `99.9%` dòng kia ở trạng thái `'COMPLETED'` (và mở khóa **HOT Update** cho các bản ghi ngoài điều kiện `WHERE`!).
   - *(Cảnh báo: Câu `SELECT` PHẢI có chứa đúng điều kiện `WHERE status = 'PENDING_REVIEW'` khớp (hoặc suy luận được) thì Planner mới được phép dùng Partial Index này!)*

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/db/IndexTypesLab.java](./lab/src/main/java/com/lab/db/IndexTypesLab.java) và [index-types.sql](./lab/scripts/index-types.sql):

```sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 1. BRIN cho bảng Log / Time-Series tăng dần theo thứ tự vật lý:
CREATE INDEX idx_logs_created_brin
ON app_logs USING brin (created_at) WITH (pages_per_range = 32);

-- 2. GIN Trigram cho tìm kiếm LIKE '%abc%':
CREATE INDEX idx_users_bio_trgm_gin
ON users_docs USING gin (bio gin_trgm_ops);

-- 3. Expression Index cho tìm kiếm không phân biệt hoa thường:
CREATE INDEX idx_users_email_lower ON users_docs (lower(email));

-- 4. Partial Index chỉ đánh dấu 0.5% tập dòng đang chờ xử lý:
CREATE INDEX idx_users_pending_partial ON users_docs (id)
WHERE status = 'PENDING_REVIEW';
```

### 4.1 Legacy corner (Java 7 / Hibernate / Đối chiếu Oracle & PG cũ)

1. **Khi chuyển sang Hibernate / Spring Data JPA trên PostgreSQL:** Hibernate JPQL / Criteria hay sinh `WHERE LOWER(e.email) = LOWER(:email)` hoặc `LIKE '%...%'`:
   - Nhớ gắn Expression Index `(lower(email))` trên PostgreSQL (nếu dùng Oracle cũ có khái niệm tương tự là **Function-Based Index**, còn MySQL 5.7 không hỗ trợ expression index trực tiếp phải tạo *Generated Stored Column*!).
   - Với `pg_trgm` hay `Partial Index`: luôn viết Native Migration (Flyway/Liquibase DDL SQL) thay vì phụ thuộc Hibernate auto-DDL `@Index`, vì JPA `@Index` không mô tả được `USING gin (col gin_trgm_ops)` hay `WHERE status = 'PENDING'`!
2. **PostgreSQL cũ (< 12) vs 12+ với Full-Text `TSVECTOR GENERATED ALWAYS AS ... STORED`:** Trên PostgreSQL cũ 9.x/10/11 chưa hỗ trợ `GENERATED ALWAYS`, dùng `TRIGGER BEFORE INSERT OR UPDATE` (`tsvector_update_trigger`) hoặc đánh trực tiếp `CREATE INDEX idx_fts ON tbl USING gin (to_tsvector('english', bio))` rồi trong `WHERE` viết lặp lại chính xác `WHERE to_tsvector('english', bio) @@ ...`!

---

## 5. Quan sát & đo đạc

Chạy lab trực tiếp trên **PostgreSQL 14.15 thật (EmbeddedPostgres 2.1.0)** trên **Windows 11 Home · Intel Core i5-11400H · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`IndexTypesLabTest`):** **2/2 tests pass** (`13.17 s`).
2. **B-tree vs BRIN trên `300,000` dòng log tuần tự (`table = 22,970,368 bytes`):**
   - `B-tree`: **`6,758,400` bytes (`6.45 MB`)** | query 5 phút (`300` rows): `exec = 0.129 ms`.
   - `BRIN (pages_per_range = 32)`: **`24,576` bytes (`24.0 KB`)** — **NHỎ HƠN GẤP `275.0x`!** | query 5 phút: `exec = 0.458 ms` (`Bitmap Index Scan on idx_logs_created_brin`, `Buffers: shared hit=37`, `Heap Blocks: lossy=32`).
3. **4 Loại Index chuyên dụng trên `30,000` dòng (`users_docs`):**

| Index | Kích thước | Plan dùng | Thời gian (`exec`) |
| :--- | :---: | :--- | :---: |
| **`GIN pg_trgm` (`LIKE '%postgresql arch%'`)** | `6,045,696 B` | `Bitmap Index Scan on idx_users_bio_trgm_gin` | `0.073 ms` |
| **`GIN FTS` (`tsvector @@ to_tsquery`)** | `3,948,544 B` | `Bitmap Index Scan on idx_users_bio_fts_gin` | `0.032 ms` |
| **`Expression Index` (`lower(email)`)** | `1,228,800 B` | `Index Scan using idx_users_email_lower` | `0.057 ms` |
| **`Partial Index` (`WHERE status='PENDING_REVIEW'`)** | **`16,384 B`** *(vs Hash full `1,662,976 B` — nhỏ hơn `~101x`!)* | `Index Only Scan using idx_users_pending_partial` | `0.105 ms` |

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Loại Index | Thế mạnh nổi bật | Điểm yếu / Chi phí | Khi nào **KHÔNG** dùng |
| :--- | :--- | :--- | :--- |
| **GIN (`pg_trgm` / `FTS` / `JSONB`)** | Tốc độ tìm kiếm trong chuỗi `%abc%`, từ khóa hay JSON key cực nhanh (`< 0.1 ms`) | File index nặng và **cập nhật khi ghi chậm** (`fastupdate` Pending List đôi khi gây spike latency nếu phải dọn đột xuất lúc đọc/ghi!) | Bảng ghi siêu dày đặc mà hiếm tìm kiếm; tìm `LIKE '%a%'` dưới 3 ký tự |
| **BRIN** | Nhỏ hơn B-Tree **`100x–1000x`**, gần như **0 tốn chi phí INSERT** | Cần **correlation vật lý $\approx \pm 1.0$**; đọc khối *lossy* quét nhiều trang thừa hơn B-Tree (~0.45ms vs 0.12ms) | Cột `UUID`, `email`, cột không theo thứ tự chèn đĩa, hoặc cần `Index Scan` trả về đúng **1 dòng duy nhất** theo PK |
| **Partial Index** | Nhỏ xíu (`16 KB`), loại bỏ overhead cho 99% dữ liệu rác/hoàn tất | Query **bắt buộc** khớp phần `WHERE` mới kích hoạt được | Khi điều kiện `WHERE` trong query không bao hàm hằng số phân tách của Partial Index |
| **Hash Index** | Hằng số `O(1)` cho phép `=` trên chuỗi dài (URL/Hash 256-bit) | Chỉ hỗ trợ duy nhất toán tử `=` (không `<, >, ORDER BY`, không `Index Only Scan`, không `UNIQUE`) | Hầu hết các trường hợp thông thường cứ dùng B-Tree cho đa năng |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng BRIN lên cột `UUID v4` hoặc bảng hay bị `UPDATE` phân mảnh vị trí vật lý** — *Triệu chứng:* BRIN index chỉ 48 KB nhưng query vẫn chậm y hệt `Seq Scan` toàn bảng! *Nguyên nhân:* `pg_stats.correlation` của `UUID v4` $\approx 0.0$, nên `(min, max)` của mỗi chunk 1MB chứa toàn bộ dải UUID! *Cách tránh:* Kiểm tra **`SELECT correlation FROM pg_stats WHERE tablename = ... AND attname = ...`** — BRIN chỉ hiệu quả khi `abs(correlation) > 0.9`!
2. **Viết `LIKE '%ab%'` (chỉ có `2` ký tự) hay dùng GIN `pg_trgm` trên bảng update liên tục mà quên chi phí Pending List** — *Triệu chứng:* Thỉnh thoảng một lệnh `INSERT` bỗng dưng giật lag 500 ms! *Nguyên nhân:* `fastupdate = on` tích tụ Pending List của GIN tới `gin_pending_list_limit` (mặc định `4 MB`), người đen đủi đụng ngưỡng phải gánh dọn dẹp hết đống pending vào cây GIN! *Cách tránh:* Bảng write-heavy có GIN cân nhắc `WITH (fastupdate = off)` để trả chi phí đều từng chút hoặc dựa `autovacuum` dọn nhỏ thường xuyên.
3. **Tạo Expression Index `lower(email)` nhưng câu SQL ở ORM lại lọc `WHERE email ILIKE ?` hoặc quên `lower(...)` hai vế** — *Triệu chứng:* Đã tạo index rồi nhưng `EXPLAIN` vẫn chọn `Seq Scan`! *Cách tránh:* Biểu thức bên vế trái trong `WHERE` phải **khớp cú pháp 1-1** với biểu thức trong `CREATE INDEX` (`lower(email) = lower(?)`).

---

## 8. Liên hệ thực tế công việc

1. Kiểm tra ngay các bảng lớn `audit_logs` / `webhook_events` hàng chục triệu dòng trong hệ thống: xem có B-tree index khổng lồ trên `created_at` không dùng `ORDER BY ... LIMIT 1` chính xác từng ms mà chỉ phục vụ query lọc theo ngày $\to$ thay bằng **BRIN** tiết kiệm hàng GB RAM/đĩa!
2. Rà soát các câu query lọc `status IN ('PENDING', 'FAILED')` trên bảng giao dịch lâu năm hoặc tìm kiếm theo `email`/`username` không phân biệt hoa thường $\to$ dùng **Partial Index** và **Expression Index `(lower(email))`**.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Làm thế nào PostgreSQL tăng tốc được truy vấn **`WHERE bio LIKE '%postgresql%'`** (dấu `%` ở đầu) khi B-Tree hoàn toàn bó tay?
2. Giải thích cơ chế lưu trữ bên trong **BRIN Index** (`min..max`, `pages_per_range`, `lossy` bitmap scan), và nêu rõ **khi nào BRIN nhỏ hơn B-Tree vài trăm lần vs khi nào BRIN vô dụng**!
3. Vì sao **Full-Text Search** (`tsvector @@ to_tsquery`) lại dùng **GIN Index**, và sự khác nhau giữa `tsvector` và `pg_trgm` là gì?
4. Nêu ưu thế của **Partial Index** (`WHERE status = 'PENDING'`) lên dung lượng index, `shared_buffers` và **HOT Update**.
5. Khi nào `CREATE INDEX idx ON users (email)` bị bỏ qua bởi `WHERE lower(email) = 'a@b.com'`, và khắc phục thế nào?

---

## 10. Cheatsheet 1 trang

| Loại Index | Tối ưu cho | Điểm mấu chốt cần nhớ |
| :--- | :--- | :--- |
| **`GIN (pg_trgm)`** | `LIKE '%abc%'`, `ILIKE`, regex | Cắt chuỗi thành **trigram 3 ký tự**; hiệu quả từ 3 ký tự trở lên (`0.073 ms` trong lab!) |
| **`GIN (tsvector)`** | Full-Text Search (`@@`) | Bỏ stop-words + stemming về gốc từ; tạo bằng `GENERATED ALWAYS AS (...) STORED` |
| **`BRIN`** | Time-Series / Log **Append-Only** | Chỉ lưu `(min, max)` per block range $\implies$ **nhỏ hơn `275x`** B-tree (`24 KB vs 6.45 MB`), đòi hỏi `abs(correlation) ~ 1.0` |
| **`Partial Index`** | Tỷ lệ nhỏ hay query (`WHERE pending`) | Nhỏ hơn `~101x` (`16 KB`), không tốn write cho 99% dòng kia, giữ được **HOT Update**! |
| **`Expression Index`** | `lower(email)`, `date_trunc(...)` | Biểu thức `WHERE` phải **khớp đúng công thức** lúc tạo index (`lower(email) = lower(?)`) |
| **`GiST` / `Hash`** | `GiST`: Geo/Range overlap `&&` · `Hash`: `=` chuỗi siêu dài | `Hash` từ PG 10+ đã crash-safe (WAL-logged), nhưng không hỗ trợ `< > ORDER BY` |

---

## 11. Tài liệu tham khảo

- PostgreSQL Documentation, [*Chapter 11: Indexes (Index Types: B-tree, Hash, GiST, GIN, BRIN, Partial, Expressions)*](https://www.postgresql.org/docs/current/indexes-types.html).
- PostgreSQL `pg_trgm` Documentation, [*Trigram Concepts & Index Support*](https://www.postgresql.org/docs/current/pgtrgm.html).
- PostgreSQL Docs, [*BRIN Indexes Introduction*](https://www.postgresql.org/docs/current/brin-intro.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DB-05 · Composite & covering index](../05-composite-covering-index/README.md)
