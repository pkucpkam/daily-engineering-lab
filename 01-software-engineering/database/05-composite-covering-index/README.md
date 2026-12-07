---
id: DB-05
title: "Composite & covering index"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-04]
related_lessons: [DB-03, DB-04, DB-06]
related_existing: []
last_updated: 2026-11-28
---

# DB-05 · Composite & covering index

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-04](../04-index-types/README.md) |

**Phạm vi bắt buộc**
- thứ tự cột
- leftmost prefix
- INCLUDE columns
- index cho ORDER BY + LIMIT
- chi phí ghi của index

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Index (a,b) có dùng được cho WHERE b=? không?
- Thêm index làm chậm hệ thống khi nào?

**Ý tưởng lab / demo**
- Tối ưu query lọc + sort + phân trang bằng composite index, đo trước/sau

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

Trong thực tế hầu hết các câu truy vấn API backend không chỉ lọc đúng `WHERE a = ?`, mà là **lọc nhiều điều kiện + sắp xếp + phân trang (`ORDER BY ... LIMIT 20`)**:
```sql
SELECT id, total_cents, created_at
FROM merchant_orders
WHERE merchant_id = 7 AND status = 'PAID'
ORDER BY created_at DESC
LIMIT 20;
```
Tối ưu thiếu hiểu biết về Index đa cột (*Composite & Covering Index*) gây ra 3 sai lầm đắt giá trên production:
1. **Đánh mỗi cột một B-tree index rời (`idx(merchant_id)`, `idx(status)`, `idx(created_at)`):** Chạy vẫn dính `Sort Method: top-N heapsort` hoặc gộp bitmap tốn hàng trăm block I/O. Đảo sai thứ tự cột `(created_at, status, merchant_id)` cũng làm `WHERE merchant_id = ?` bất lực!
2. **Đoán bừa rằng có `INDEX (a, b)` là query `WHERE b = ?` cũng tự ăn index:** Trên PostgreSQL, query `WHERE status = 'FAILED'` nhảy thẳng sang **`Seq Scan`** đọc sạch cả bảng (`1,143` blocks trong lab!).
3. **Đụng câu query nào cũng bấm `CREATE INDEX` tràn lan (bảng có 10–15 index):** Khi chèn 50,000 dòng, chuyển từ `1` index lên `6` index làm **thời gian `INSERT` chậm gấp `5.3x` (`210 ms -> 1,119 ms`)** và **tăng WAL sinh ra gấp `4.1x` (`6.38 MB -> 26.28 MB`)** trong lab!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung **Composite Index `(a, b, c)`** giống như một **danh bạ điện thoại sắp xếp theo `(Tỉnh/Thành phố, Quận/Huyện, Tên người)`**:

1. **Sắp xếp phân cấp (*Leftmost Prefix*):** Toàn bộ trang sách được xếp theo `Tỉnh` trước; bên trong cùng `Tỉnh` mới xếp theo `Quận`; bên trong cùng `Tỉnh + Quận` mới xếp theo `Tên`.
2. **Quy tắc vàng *Equality $\to$ Sort / Range*:**
   - Muốn tìm *tất cả người họ "Nguyễn" ở Quận 1, TP.HCM* $\implies$ đứng đúng tại vùng **`(TP.HCM, Quận 1)`** (cả 2 đều lọc bằng `=` *Equality*) là tự động thấy danh sách tên đã **xếp sẵn thứ tự** không cần `Sort`!
   - Nhưng nếu đặt điều kiện **khoảng (`created_at > ...`) ĐỨNG TRƯỚC cột `status = 'PAID'`**, thì trong phạm vi nhiều ngày khác nhau, giá trị `'PAID'` nằm rải rác không còn xếp liên tục nữa $\implies$ không dùng được trọn vẹn index!
3. **`INCLUDE (x, y)` (*Covering Index*):** Giống việc **viết luôn số tiền và mã đơn ra ngoài bìa mục lục danh bạ** (tại các trang lá *Leaf Nodes* của B-Tree), giúp đọc xong khỏi cần lật ngược vào trang hồ sơ gốc (*Heap*) (`Index Only Scan` + `Heap Fetches: 0`)!

```mermaid
flowchart LR
    Q["Query: WHERE a=? AND b=? ORDER BY c DESC LIMIT 20<br/>SELECT id, total_cents, c"] --> OPT["Tối ưu 3 tầng trên Composite Index"]
    OPT --> T1["1. Cột khóa Equality trước: (a, b)"]
    OPT --> T2["2. Cột Sort / Range theo sau: c DESC<br/>-> Khử hoàn toàn node Sort!"]
    OPT --> T3["3. Cột chỉ cần SELECT đưa vào INCLUDE (id, total_cents)<br/>-> Nằm ở Leaf Page thôi, đạt Index Only Scan (Heap Fetches: 0)!"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Quy tắc sắp xếp thứ tự cột trong Composite Index (`Equality -> Sort -> Range`)

Khi thiết kế một index đa cột cho câu query cụ thể, hãy xếp cột khóa từ trái sang phải theo công thức:
1. **Nhóm lọc bằng `=` (`Equality`):** Xếp đầu tiên (nếu đều là `=`, cột nào thường xuất hiện trong nhiều query đứng độc lập hơn nên xếp trước!).
2. **Cột vừa dùng để `ORDER BY ... LIMIT` (không có range khác trước nó) HOẶC cột lọc khoảng (`Range: >, <, BETWEEN`):**
   - Trong câu query `WHERE merchant_id = 7 AND status = 'PAID' ORDER BY created_at DESC LIMIT 20`: cả `merchant_id` và `status` đều cố định bằng `=`, nên ngay bên dưới lát cắt `(7, 'PAID')`, toàn bộ khóa `created_at DESC` đã nằm sẵn thành **một dải liên tiếp đã sắp xếp ngược**! PostgreSQL đọc đúng `20` phần tử đầu rồi dừng ngay (`Limit` short-circuit)!
   - Lưu ý **Range cắt đứt Sort/Equality đứng sau:** Nếu index là `(merchant_id, created_at, status)` và query có `WHERE merchant_id = 7 AND created_at > '2026-01-01' AND status = 'PAID'`: vì `created_at > ...` là một khoảng rộng, các giá trị `status` bên trong khoảng đó không còn gộp lại thành dải liên tiếp theo `status` được nữa $\to$ cột `status = 'PAID'` phải dùng *Index Filter* kiểm tra thủ công nhiều hàng dư thừa!

### 3.2 Trả lời câu hỏi sâu #1: Index `(a, b)` có dùng được cho `WHERE b = ?` không?

**Câu trả lời chuẩn xác:**
1. **Không thể thực hiện tìm kiếm nhánh cây hiệu quả (*B-Tree Seek*) trên `(a, b)` khi chỉ lọc `WHERE b = ?`!** Bởi vì khóa `b` chỉ được sắp xếp cục bộ *bên trong* từng giá trị `a` giống nhau; trên toàn cục bảng, giá trị `b = 'FAILED'` nằm rải rác ở khắp mọi nút lá từ đầu đến cuối cây!
2. Do đó trong đa số trường hợp (như lab `[1.3]`: `SELECT id, note FROM merchant_orders WHERE status = 'FAILED'` khi index là `(merchant_id, status, created_at DESC)`), Planner **bỏ qua hẳn index và chạy `Seq Scan`** đọc toàn bộ bảng (`1,143` blocks)!
   *(Ngoại lệ nhỏ dễ gây hiểu lầm: nếu viết `SELECT count(*) FROM t WHERE b = ?` và bảng có kích thước vật lý lớn hơn nhiều kích thước file index, PostgreSQL có thể làm `Index Only Scan` quét **100% toàn bộ các nút lá của index** — vẫn là quét tuyến tính $O(N)$ chứ không phải seek $O(\log N)$! Nếu query `WHERE b = ?` thực sự quan trọng, bắt buộc tạo thêm index riêng bắt đầu bằng `b`.)*

### 3.3 `INCLUDE` Columns (Covering Index từ PostgreSQL 11+)

Từ PostgreSQL 11, cú pháp `CREATE INDEX idx ON tbl (a, b, c) INCLUDE (x, y)` cho phép nhét thêm các cột không tham gia tìm kiếm vào **CHỈ phần dữ liệu của Leaf Nodes**:
- **3 ưu thế vượt trội so với viết gộp thành `(a, b, c, x, y)`:**
  1. **Giữ nhánh trên (*Internal/Branch Nodes*) của B-Tree cực gọn nhẹ:** Vì `x, y` không nằm trong các nút nhánh điều hướng, B-Tree giữ được độ cao thấp (`fan-out` cao) và dễ vừa `shared_buffers`.
  2. **Tương thích `UNIQUE` constraint:** Bạn có thể tạo **`CREATE UNIQUE INDEX ... ON orders (tenant_id, order_code) INCLUDE (total_cents)`** — vẫn đảm bảo duy nhất theo cặp `(tenant_id, order_code)`, đồng thời phục vụ được **Index-Only Scan** khi query cần thêm `total_cents` (điều không thể làm nếu gộp vào cột khóa!).
  3. **Không cần cài Operator Class B-Tree cho cột payload:** Có thể đưa cả cột ít khi so sánh thứ tự vào `INCLUDE`.
- *(Trong lab `[1.4]`, chuyển từ `(merchant_id, status, created_at DESC)` sang thêm `INCLUDE (id, total_cents)` sau `VACUUM ANALYZE` giúp giảm tiếp từ **`23` blocks** xuống còn đúng **`4` blocks** — **`1` shared hit + `3` read**, **`Index Only Scan` với `Heap Fetches: 0`** và biến mất luôn `Sort`!)*

### 3.4 Trả lời câu hỏi sâu #2: Thêm Index làm chậm hệ thống khi nào? (*Write Amplification*)

Không phải cứ thêm Index là "chỉ tốn thêm chút dung lượng đĩa"! Mỗi Index bổ sung đánh thẳng vào **4 chi phí hệ thống khi ghi và chạy ổn định**:
1. **Chi phí `INSERT` & `DELETE` (nhân tuyến tính theo số index):** Thêm 1 dòng vào bảng có `6` indexes buộc PostgreSQL phải chèn vào Heap **CỘNG THÊM 6 cây B-Tree khác nhau**, có thể gây split trang ở bất kỳ cây nào! *(Đo thật trong lab `[2]` khi chèn 50,000 dòng: **`1` index = `210 ms` (`6.38 MB WAL`)** vs **`6` indexes = `1,119 ms` (`26.28 MB WAL`)** — chậm gấp `5.3x` và WAL nổ gấp `4.1x`!)*
2. **Chi phí `UPDATE` & Giết chết HOT Update (`DB-01`):** Mọi B-tree index thừa bọc lên các cột hay thay đổi (`updated_at`) sẽ **chặn đứng cơ chế HOT Update**, bắt PostgreSQL cập nhật lại **TOÀN BỘ các index** ở mỗi câu `UPDATE`!
3. **Tranh chấp RAM (`shared_buffers`) & Disk Cache:** Quá nhiều index ít dùng bị đun nóng vào RAM đẩy văng các trang dữ liệu thực sự quan trọng (*cache eviction*).
4. **Chi phí `VACUUM`:** Càng nhiều index, thời gian `VACUUM` quét dọn các dead tuples khỏi từng index càng lâu.

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/db/CompositeCoveringLab.java](./lab/src/main/java/com/lab/db/CompositeCoveringLab.java) và [covering-index.sql](./lab/scripts/covering-index.sql):

```sql
-- Tối ưu truy vấn lọc + sort + phân trang không chạm Heap & không Sort:
CREATE INDEX CONCURRENTLY idx_mo_covering
ON merchant_orders (merchant_id, status, created_at DESC)
INCLUDE (id, total_cents);

-- Sau khi tạo, chạy VACUUM ANALYZE (hoặc đợi autovacuum) để Visibility Map bật all-visible:
VACUUM ANALYZE merchant_orders;

EXPLAIN (ANALYZE, BUFFERS)
SELECT id, total_cents, created_at
FROM merchant_orders
WHERE merchant_id = 7 AND status = 'PAID'
ORDER BY created_at DESC
LIMIT 20;
```

### 4.1 Legacy corner (Java 7 / JDBC / So sánh Oracle & PostgreSQL cũ)

1. **PostgreSQL cũ (< 11) hoặc Oracle / MySQL trong hệ thống legacy:** Tính năng **`INCLUDE (...)`** chỉ mới xuất hiện từ **PostgreSQL 11 (2018)**! Nếu dự án cũ còn chạy PostgreSQL 9.x/10 hoặc MySQL InnoDB 5.7/8.0, cách duy nhất làm Covering Index là đưa cột cần đọc vào cuối danh sách khóa (`CREATE INDEX ... ON t (merchant_id, status, created_at DESC, total_cents)` — tuy nhiên cẩn trọng nếu index là `UNIQUE`, không nhồi `total_cents` vào khóa unique được!). Oracle hỗ trợ cú pháp tương tự qua non-unique index kết hợp `CONSTRAINT UNIQUE ... USING INDEX` trên tập cột prefix.
2. **Trên Java 7 / Spring JPA `@Table(indexes = ...)` / Liquibase / Flyway:** Khi thêm index mới lên bảng `10+` triệu dòng ở production, **KHÔNG BAO GIỜ** chạy `CREATE INDEX ...` thường (sẽ giữ `SHARE` lock chặn đứng mọi `INSERT/UPDATE/DELETE` trong suốt vài phút dựng cây B-Tree!) — luôn dùng **`CREATE INDEX CONCURRENTLY ...`** (trong Liquibase/Flyway phải tách script với `runInTransaction="false"` vì `CONCURRENTLY` không chạy được bên trong block `BEGIN ... COMMIT`!).

---

## 5. Quan sát & đo đạc

Chạy lab trực tiếp trên **PostgreSQL 14.15 thật (EmbeddedPostgres 2.1.0)** trên **Windows 11 Home · Intel Core i5-11400H · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo đạc thực tế trên **`80,000` dòng (`merchant_orders`)**:

| Kịch bản Query (`WHERE merchant_id=7 AND status='PAID' ORDER BY created_at DESC LIMIT 20`) | Plan PostgreSQL chọn | Shared Hit / Read Blocks | Thời gian (`exec`) |
| :--- | :--- | :---: | :---: |
| **1) Chưa có secondary index** | `Seq Scan` + `Sort (top-N heapsort 28kB)` | **`1,143` hits** | `10.653 ms` |
| **2) Composite `(merchant_id, status, created_at DESC)`** | `Index Scan` (bỏ được `Sort`!) | `20` hits + `3` read | `0.113 ms` |
| **3) Lọc cột sau `(WHERE status='FAILED')`** *(Leftmost trap)* | **`Seq Scan`** (bỏ qua `idx_mo_comp`!) | **`1,143` hits** | `11.186 ms` |
| **4) Covering `... INCLUDE (id, total_cents)` sau `VACUUM`** | **`Index Only Scan`** (`Heap Fetches: 0`, không `Sort`) | **`1` hit + `3` read** (`4` blocks!) | `0.395 ms` *(lần chạy đầu chạm 3 cold reads, **ít block nhất ~285x** so với `Seq Scan`!)* |

**Đo Chi phí Ghi (*Write Amplification*) khi chèn `50,000` dòng (`[2]`):**
- `1 index (PK only)`: **`210 ms`** | WAL sinh ra = **`6,684,672` bytes (`6.38 MB`)**
- `6 indexes (PK + 5 B-tree)`: **`1,119 ms`** (**chậm gấp `~5.3x`!**) | WAL sinh ra = **`27,557,888` bytes (`26.28 MB` — gấp `~4.1x` WAL!)**

**Unit Tests (`CompositeCoveringLabTest`):** **2/2 tests pass**. *(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Chiến lược Index | Được gì | Mất / Chi phí gì | Khi nào **KHÔNG** dùng |
| :--- | :--- | :--- | :--- |
| **Composite Index `(eq1, eq2, sortCol)`** | Gộp cả filter + sort thành `Index Scan` không tốn RAM sort, đọc đúng `LIMIT` là dừng | Phải khớp thứ tự **Leftmost Prefix**; thứ tự `ASC/DESC` giữa các cột sort phải đồng bộ | Khi 2 cột độc lập thường được lọc **riêng lẻ kiểu `a = ?` hoặc `b = ?`** (`OR`) — lúc đó cân nhắc 2 index đơn lẻ để PG kết hợp `BitmapOr` |
| **`INCLUDE (col1, col2)` Covering Index** | Đạt `Index Only Scan` (`Heap Fetches: 0`), giữ nhánh B-Tree nhẹ và giữ được `UNIQUE` prefix | Làm kích thước các Leaf Nodes index phình to hơn $\to$ tăng chi phí `INSERT`/WAL và **nếu cột trong `INCLUDE` bị `UPDATE` sẽ phá HOT Update!** | **KHÔNG nhồi hàng chục cột hay `TEXT` dài vào `INCLUDE`**, và tránh nhét cột bị `UPDATE` liên tục (như `status`/`counter`) vào `INCLUDE` của index lớn! |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Nhét cột hay bị `UPDATE` (`status`, `updated_at`) vào `INCLUDE (...)` với suy nghĩ *"nó không nằm trong key nên vô hại"*!** — *Triệu chứng:* Tỷ lệ HOT Update trên bảng tụt về `0%` ngay lập tức! *Nguyên nhân:* PostgreSQL **vẫn kiểm tra cả cột trong `INCLUDE`** khi quyết định HOT Update: hễ sửa bất kỳ cột nào nằm trong BẤT KỲ index nào (kể cả phần `INCLUDE`), cập nhật đó **không thể HOT** và phải sửa cả cây index đó! *Cách tránh:* Chỉ `INCLUDE` các cột ít/không thay đổi (như `total_cents`, `created_at`) hoặc thực sự cần thiết cho API nóng nhất.
2. **Đánh thứ tự ngược trong `ORDER BY a ASC, b DESC` khi index mặc định tạo là `(a ASC, b ASC)`** — *Triệu chứng:* Index đã có `(merchant_id, status, created_at)` nhưng query có `ORDER BY status ASC, created_at DESC` vẫn xuất hiện node **`Sort`**! *Nguyên nhân:* Index đứng một chiều cố định chỉ có thể quét **thuận `(ASC, ASC)`** hoặc **lùi hoàn toàn `(DESC, DESC)`**; không tự lộn chiều hỗn hợp `ASC` + `DESC` được! *Cách tránh:* Khai báo chính xác chiều `(status ASC, created_at DESC)` trong lệnh `CREATE INDEX` khớp với `ORDER BY`.
3. **Tạo dư thừa index trùng tiền tố (`idx(a)` + `idx(a, b)` + `idx(a, b, c)`)** — *Triệu chứng:* Bảng có 8–10 index, tốc độ ghi chậm thảm hại (`5x`), tốn hàng GB WAL. *Nguyên nhân:* `idx(a, b, c)` đã phục vụ luôn được cả query lọc theo `(a)` và `(a, b)` theo Leftmost Prefix, nên `idx(a)` và `idx(a, b)` (trừ khi `UNIQUE` ràng buộc khác nhau) gần như **thừa 100%**! *Cách tránh:* Rà định kỳ `pg_stat_user_indexes` tìm các index có **`idx_scan = 0`** hoặc bị bao phủ bởi tiền tố index khác rồi `DROP INDEX CONCURRENTLY`.

---

## 8. Liên hệ thực tế công việc

1. Kiểm tra ngay các bảng lớn có query phân trang `WHERE tenant_id = ? ... ORDER BY created_at DESC LIMIT ?`: soi `EXPLAIN (ANALYZE, BUFFERS)` xem còn dính node `Sort` hay `Heap Fetches` cao không $\to$ gộp thành **1 Composite Index `(equality..., sortCol DESC) INCLUDE (...)`** và xóa các index đơn lẻ bị trùng tiền tố!
2. Trước khi tạo thêm bất kỳ index nào trong migration Liquibase/Flyway: bắt buộc kiểm tra **số lượng index hiện có của bảng**, dùng **`CREATE INDEX CONCURRENTLY`** (nhớ `runInTransaction="false"`), và cân nhắc tác động tới lệnh `INSERT`/`UPDATE` nóng!

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Nêu quy tắc **thứ tự cột vàng** khi thiết kế Composite Index cho query có cả `=`, khoảng (`>/<`) và `ORDER BY ... LIMIT`, kèm ví dụ minh họa lý do.
2. Một bảng có index **`(a, b)`**: câu truy vấn `WHERE b = ?` có tận dụng được khả năng tìm kiếm $O(\log n)$ của index này không? Tại sao, và trường hợp ngoại lệ nhỏ duy nhất là gì?
3. Giải thích cơ chế của **`INCLUDE (x, y)`** (*Covering Index* từ PG 11+): nó lưu `x, y` ở đâu trong cây B-Tree, và có **3 ưu điểm gì** so với viết `(a, b, x, y)`?
4. Vì sao thêm nhiều index lại làm **chậm mạnh thao tác ghi** và ảnh hưởng cả **`VACUUM`** lẫn **HOT Update**?
5. Vì sao trên production luôn phải dùng **`CREATE INDEX CONCURRENTLY`** (kèm lưu ý trong Flyway/Liquibase)?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Thứ tự cột chuẩn** | **Equality (`=`) trước $\to$ Sort (`ORDER BY`) / Range (`>, <`) sau** (cẩn thận range cắt đứt sort/equality phía sau!) |
| **Leftmost Prefix** | Index `(a, b, c)` phục vụ `(a)`, `(a, b)`, `(a, b, c)`; **`WHERE b = ?` rơi về `Seq Scan`** (`1,143` blocks trong lab!) |
| **`INCLUDE (x, y)`** | Chỉ lưu ở **Leaf Nodes** $\to$ giữ Internal Nodes gọn, hỗ trợ `UNIQUE (a,b) INCLUDE (x)`, mở khóa **`Index Only Scan (Heap Fetches: 0)`** |
| **Chiều `ORDER BY`** | Index `(a ASC, b DESC)` đọc thuận hoặc đọc ngược `(a DESC, b ASC)` đều OK; lệch chiều hỗn hợp sẽ bật lại node `Sort`! |
| **Write Amplification** | `6` indexes chậm **`~5.3x` lúc INSERT (`1,119 ms vs 210 ms`)**, WAL tăng **`~4.1x`**, và mọi cột trong `INCLUDE` vẫn **khóa HOT Update**! |

---

## 11. Tài liệu tham khảo

- PostgreSQL Documentation, [*Multicolumn Indexes & Index-Only Scans / Covering Indexes (`INCLUDE`)*](https://www.postgresql.org/docs/current/indexes-multicolumn.html).
- Markus Winand, [*Use The Index, Luke — Composite Indexes, Concatenated Indexes & Sorting/Paging*](https://use-the-index-luke.com/sql/where-clause/the-equals-operator/concatenated-keys).
- Alex Petrov, *Database Internals* — Chapter 2 (*B-Tree Basics & Page Packing*).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DB-06 · EXPLAIN ANALYZE & Query planner](../06-explain-analyze-planner/README.md)
