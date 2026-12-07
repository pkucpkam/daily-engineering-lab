---
id: DB-03
title: "B-tree index internals"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-02]
related_lessons: []
related_existing: []
last_updated: 2026-11-28
---

# DB-03 · B-tree index internals

> **TL;DR** — PostgreSQL triển khai B-tree mặc định dưới dạng **Lehman-Yao B+Tree** trên block 8 KB (Metapage ở block `0`, node trung gian chỉ dẫn đường, **chỉ leaf page mới giữ `ctid` trỏ tới heap tuple**). Khi chạy truy vấn, planner ước lượng I/O theo **selectivity** và độ phân tán vật lý để chuyển mượt giữa **Index Scan** (vài dòng), **Bitmap Heap Scan** (tỷ lệ vừa, gom & sắp xếp block tăng dần), và **Seq Scan** (tỷ lệ lớn — đọc thẳng heap rẻ hơn nhảy ngẫu nhiên). Cuối cùng, **Index-Only Scan** chỉ tránh được việc chạm heap (`Heap Fetches: 0`) khi đồng thời có đủ 2 điều kiện: toàn bộ cột cần thiết nằm trong index **và** **Visibility Map (`_vm`)** được `VACUUM` đánh dấu `all-visible`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-02](../02-wal-durability/README.md) |

**Phạm vi bắt buộc**
- cấu trúc B+tree trong PG
- index scan vs bitmap scan vs seq scan
- selectivity
- index-only scan & visibility map

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao planner bỏ qua index dù có?
- Index-only scan cần điều kiện gì?

**Ý tưởng lab / demo**
- EXPLAIN 3 query cùng bảng, chuyển từ seq → bitmap → index-only scan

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

Một tình huống rất phổ biến trên production: bảng `events` có `50 triệu` dòng (`~8 GB`), API tra cứu theo `category` vừa được thêm `CREATE INDEX idx_events_category ON events(category)`, nhưng sáng hôm sau monitor báo **query vẫn mất `4.5 giây`**, `EXPLAIN ANALYZE` hiện **`Seq Scan`** đỏ rực — hoặc ngược lại chạy `SELECT COUNT(*)` tưởng "covering sẵn rồi" nhưng vẫn thấy **`Index Only Scan`** có **`Heap Fetches: 450,000`** khiến disk IOPS dựng đứng.

Nếu chỉ biết *"có cột trong `WHERE` là tạo index"* mà không hiểu cơ chế bên trong:
- Bạn sẽ đoán mò bằng cách bật `SET enable_seqscan = off` trong session/app (làm query 40% rows chậm gấp 5–10x).
- Bạn sẽ tạo thêm 4–5 index thừa (tăng WAL và ghi đĩa gấp nhiều lần — xem [DB-05](../05-composite-covering-index/README.md)) vì tưởng PG bị "lỗi optimizer".
- Bạn sẽ bỏ sót nguyên nhân thật sự khiến `Index-Only Scan` vẫn đọc heap hàng trăm nghìn lần: **`autovacuum` tụt hậu hoặc một transaction treo dài ngày ghim `OldestXmin`** làm Visibility Map không cập nhật được.

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung bảng PostgreSQL giống **một cuốn từ điển bách khoa toàn thư gồm các trang rời (`heap pages`) được nhét vào bất kỳ chỗ trống nào**, còn B-tree index giống **cuốn mục lục xếp theo vần A-Z đặt ở tủ kế bên**:
- Mỗi dòng trong mục lục không chứa nội dung bài viết; nó chỉ ghi `(từ khóa -> Trang số X, dòng số Y)` (`ctid`).
- Nếu bạn cần tìm **1 mục từ** (`id = 42`): mở mục lục vài trang (Metapage → Root → Leaf) rồi lật thẳng 1 trang trong sách (**Index Scan**).
- Nếu bạn cần đọc **20% toàn bộ cuốn sách** phân tán ở gần hết mọi trang: vừa đọc mục lục vừa nhảy qua nhảy lại giữa hàng trăm trang sách rất dễ rối. Khôn ngoan hơn là gạch bút đánh dấu tất cả các trang cần đọc vào một tờ giấy nháp (**Bitmap Index Scan**), sắp thứ tự trang từ nhỏ đến lớn rồi lật một lượt từ đầu tới cuối (**Bitmap Heap Scan**).
- Nếu bạn cần đọc **60% cuốn sách**: vứt tờ mục lục đi, đọc thẳng sách từ trang 1 đến trang cuối (**Seq Scan**) cho nhanh!

**Chỗ ẩn dụ không còn đúng:**
1. **PostgreSQL không tin "một trang có chữ là đọc ngay được":** Vì MVCC (xem [DB-01](../01-storage-page-heap-toast/README.md)), một entry trong mục lục có thể trỏ tới dòng dữ liệu vừa bị transaction khác `DELETE`/`UPDATE` nhưng chưa `COMMIT` với snapshot của bạn. B-tree leaf **không lưu `xmin`/`xmax`**. Do đó dù chỉ đếm `COUNT(*)`, bình thường PG vẫn phải chạy sang trang sách để kiểm tra tính hợp lệ (`Heap Fetches`), **trừ khi** một bảng kiểm riêng gọi là **Visibility Map (`_vm`)** xác nhận trang đó "sạch sẽ với mọi người (`all-visible`)".
2. **Khác MySQL InnoDB:** Trong InnoDB, bảng chính là B+Tree theo khóa chính (*clustered index*). Trong PostgreSQL, heap là cấu trúc không sắp thứ tự (*heap file*), nên ngay cả khóa chính (`PRIMARY KEY`) cũng chỉ là một B-tree trỏ sang heap qua `ctid`.

```mermaid
flowchart TB
    Q["Query Planner: SELECT + WHERE"] --> Cov{"Mọi cột SELECT/WHERE đều nằm trong B-tree?"}
    Cov -- "Có" --> SelLow1{"Selectivity đủ nhỏ (< ngưỡng planner)?"}
    Cov -- "Không" --> Sel{"Tỷ lệ rows & pages cần chạm?"}

    SelLow1 -- "Có" --> IOS["Index-Only Scan"]
    IOS --> VM{"Visibility Map (_vm) đánh dấu all-visible?"}
    VM -- "Có (sau VACUUM)" --> Fast["Heap Fetches = 0 (chỉ đọc Index pages)"]
    VM -- "Không (chưa VACUUM / tx cũ ghim)" --> Slow["Heap Fetches > 0 (vẫn phải check Heap tuple)"]

    Sel -- "Rất thấp (~vài rows / < ~1%)" --> IS["Index Scan (Leaf ctid -> nhảy Heap ngay)"]
    Sel -- "Trung bình (~1% - 25%)" --> BM["Bitmap Index Scan -> Sort Block -> Bitmap Heap Scan"]
    Sel -- "Cao (> ~25% - 60%)" --> SEQ["Seq Scan (bỏ qua Index, đọc tuần tự Heap)"]
    SelLow1 -- "Không" --> SEQ
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Cấu trúc B+Tree trong PostgreSQL (Lehman-Yao `nbtree`)

PostgreSQL triển khai B-tree dựa trên biến thể **Lehman-Yao** (file `src/backend/access/nbtree/` trong mã nguồn PG), gồm 3 loại page 8 KB (`8,192 bytes`):

1. **Metapage (Block `0`):** Luôn nằm ở block đầu tiên của file index. Lưu metadata định tuyến:
   - `root`: block number của gốc thực tế.
   - `level`: chiều cao tính từ leaf (`0` = một tầng leaf kiêm root; `1` = 1 root + nhiều leaf; bảng 10–100 triệu dòng thường chỉ sâu `level = 2` hoặc `3` nhờ fan-out lớn trên page 8 KB).
   - `fastroot`: shortcut root khi các tầng trên chỉ còn 1 con trỏ hữu ích.
   - Trong lab thực tế trên `60,000` rows với index `idx_events_category(category)`:
     `bt_metap` trả về `rootBlock=3, treeLevel=1, fastRoot=3, pageSize=8192`.
2. **Internal pages:** Chỉ chứa `(key, downlink child_block)` — **không chứa `ctid` của heap**. Một internal page với key `INT`/`BIGINT` chứa được hàng trăm downlink, nên cây rất thấp.
3. **Leaf pages:** Chứa `(key, ctid)` được sắp xếp tăng dần. Từ **PostgreSQL 13+**, `nbtree` bật mặc định **B-tree deduplication**: các key trùng nhau (như cột `category = 1` xuất hiện 12,000 lần) được nén chung một key kèm danh sách posting `ctid`, giúp index nhỏ hơn đáng kể và tăng fan-out.

**Điểm tinh tế của Lehman-Yao — High Key & Sibling Pointers (`btpo_prev`, `btpo_next`):**
- Mọi page (trừ trang tận cùng bên phải ở mỗi tầng) đều chứa một **High Key** — giá trị chặn trên cho mọi key nằm trong page đó.
- Mỗi page giữ con trỏ hai chiều tới page anh em cùng tầng (`btpo_prev`, `btpo_next`).
- Khi một writer vừa **split page** giữa chừng nhưng chưa kịp cập nhật downlink lên page cha, một concurrent reader đi xuống page cũ sẽ thấy search key `> high key` → reader **không bị deadlock hay phải giữ lock cả cây**, mà chỉ cần đi ngang sang phải qua `btpo_next` cho đến đúng page cần tìm!

---

### 3.2 Index Scan vs Bitmap Scan vs Seq Scan

Cả 3 đều hợp lệ; planner chọn dựa trên công thức chi phí (đơn vị quy ước: `seq_page_cost = 1.0`, `random_page_cost = 4.0`, `cpu_tuple_cost = 0.01`):

| Chế độ scan | Cách hoạt động vật lý | Thứ tự trả kết quả | Chi phí điển hình |
| :--- | :--- | :--- | :--- |
| **Index Scan** | Metapage → Root → Leaf lấy từng `ctid` → **đọc ngay heap page tương ứng** trước khi qua `ctid` kế tiếp. | Giữ đúng thứ tự index (`ORDER BY` không cần Sort). | Rất nhanh cho 1–vài chục row (`0.029..0.030 ms`, `shared hit=6` với `WHERE id = 42`), **chậm thảm họa nếu đọc nhiều row nằm rải rác** (cùng 1 heap page có thể bị pin/đọc đi đọc lại nhiều lần). |
| **Bitmap Index Scan + Bitmap Heap Scan** | Pha 1 (`Bitmap Index Scan`): quét leaf index, **chỉ thu thập `ctid` (hoặc page ID)** vào một bitmap trong `work_mem`. Pha 2 (`Bitmap Heap Scan`): **duyệt heap page theo thứ tự số block tăng dần**, kiểm tra visibility & `Recheck Cond` trên mỗi block đúng 1 lần. | **Mất thứ tự index** (kết quả ra theo thứ tự vật lý heap; nếu có `ORDER BY` sẽ phải thêm bước `Sort`). | Cứu cánh khi match nhiều row (lab `category = 1`, `11,998 / 60,000` rows ≈ 20%: chạm `Heap Blocks: exact=984`, `shared hit=984 read=12`, mất `2.140 ms`). Có thể kết hợp nhiều index bằng `BitmapAnd` / `BitmapOr`. |
| **Seq Scan** | Đọc tuần tự heap page từ `0` đến `relpages - 1`, áp dụng `Filter` trực tiếp trên từng tuple. | Thứ tự vật lý trên đĩa. | Tối ưu khi chạm phần lớn số page của bảng (lab `category IN (1,2,3)`, `35,994 / 60,000` rows ≈ 60%: `shared hit=984`, `Rows Removed by Filter: 24006`, `7.221 ms`) — **tiết kiệm 100% chi phí đọc index page + dựng bitmap**. |

**Bitmap exact vs lossy:** Nếu số lượng page match vượt ngân sách `work_mem`, bitmap tự nén từ chế độ lưu từng offset (`exact`) sang **chỉ lưu block number** (`lossy`). Khi đó `Bitmap Heap Scan` vẫn đọc mỗi block 1 lần, nhưng phải chạy lại điều kiện `Recheck Cond` cho mọi tuple sống trong block đó.

---

### 3.3 Selectivity & Vì sao planner bỏ qua index dù có index?

**Selectivity** là tỷ lệ phần trăm số dòng (và quan trọng hơn là **tỷ lệ số heap page**) thỏa mãn predicate.

Giả sử một heap page chứa `61` dòng (trung bình của bảng `events_btree` trong lab: `60,000 rows / 984 pages ≈ 61 rows/page`). Nếu query match **10% số dòng** phân bố ngẫu nhiên (không cluster), xác suất một page cụ thể *không* chứa dòng nào khớp là $(1 - 0.1)^{61} \approx 0.0016$ — tức **99.84% tổng số heap page vẫn phải đọc**!

Đây là câu trả lời đầy đủ cho câu hỏi sâu **"Vì sao planner bỏ qua index dù có index?"**:

1. **Selectivity thấp / tỷ lệ chạm page quá cao:** Khi phần lớn heap page đều có ít nhất 1 dòng thỏa mãn (như `category IN (1,2,3)` = 60% dòng trên tất cả 984 page trong lab), `Seq Scan` rẻ hơn `Bitmap Scan` vì bỏ qua hoàn toàn bước đọc B-tree pages + dựng bitmap, và rẻ hơn gấp bội `Index Scan` vì không phát sinh hàng chục nghìn bước nhảy ngẫu nhiên (`random_page_cost = 4.0`).
2. **Physical correlation (`pg_stats.correlation`) gần `0`:** Nếu dữ liệu chèn lộn xộn theo thời gian nhưng lọc theo cột không khớp thứ tự đĩa, `Index Scan` biến thành pure random I/O. Ngược lại nếu `correlation ≈ ±1.0` (ví dụ `id` tự tăng trùng thứ tự insert), planner sẵn sàng dùng `Index Scan` ở selectivity cao hơn nhiều.
3. **Bảng quá nhỏ:** Với bảng vài page (ví dụ 2–5 block = 16–40 KB), đọc tuần tự vài block heap nhanh hơn đi Metapage → Root → Leaf → Heap.
4. **Predicate không sargable hoặc sai kiểu / sai collation:**
   - Gọi hàm lên cột: `WHERE lower(email) = ...` không dùng được B-tree trên `(email)` (cần **Expression Index** ở [DB-04](../04-index-types/README.md)).
   - Phép toán lên cột: `WHERE amount + 100 > 1000`.
   - Mismatch `COLLATE` giữa query và index hoặc dùng `LIKE '%abc'` (wildcard ở đầu không quét được prefix B-tree).
5. **Thống kê `pg_statistic` bị cũ (stale stats):** Chưa chạy `ANALYZE` sau bulk load/delete làm planner ước lượng sai `rows`, hoặc dữ liệu bị skew mạnh vượt quá bảng tần suất `most_common_vals` mặc định (`default_statistics_target = 100`).
6. **Chi phí cấu hình sai lệch:** Trên SSD NVMe hiện đại mà vẫn giữ `random_page_cost = 4.0` quá cao hoặc `effective_cache_size` quá nhỏ khiến planner bảo thủ chuyển về `Seq Scan` sớm hơn thực tế phần cứng.

---

### 3.4 Index-Only Scan & Visibility Map (`_vm`)

Câu hỏi sâu thứ hai: **"Index-Only Scan cần điều kiện gì?"**

Nhiều kỹ sư tưởng chỉ cần mọi cột nằm trong `SELECT` và `WHERE` đều thuộc về index (ví dụ `SELECT COUNT(*) FROM events_btree WHERE id <= 500`, hoặc covering index `INCLUDE` ở [DB-05](../05-composite-covering-index/README.md)) là đủ để không đọc bảng chính (`heap`). **Sai!**

Trong PostgreSQL, một **Index-Only Scan thực sự nhanh** đòi hỏi **đủ cả 3 điều kiện**:
1. **Điều kiện phủ cột (Column coverage):** Tất cả cột trong `SELECT`, `WHERE`, `JOIN`, `ORDER BY` đều có mặt trong index (key columns hoặc `INCLUDE` payload — lưu ý predicate chỉ có `WHERE` mới lọc trực tiếp trên leaf).
2. **Planner chọn `Index Only Scan`:** Chi phí ước lượng rẻ hơn `Seq Scan` dựa trên selectivity và tỷ lệ page đã `all-visible` (`pg_class.relallvisible / relpages`).
3. **Visibility Map (`_vm` fork) được bật bit `all-visible` bởi `VACUUM`:**
   - Vì B-tree leaf **không chứa `xmin`/`xmax` MVCC**, executor khi đọc một entry từ leaf phải hỏi: *"Dòng này có chắc chắn visible với snapshot của query không?"*
   - Thay vì nhảy sang heap đọc tuple header ngay lập tức, PostgreSQL nhìn vào **Visibility Map (`_vm`)** — chỉ tốn 2 bit cho mỗi 8 KB heap page (rất nhỏ, thường nằm gọn trong `shared_buffers`).
   - Nếu bit `all-visible` = `1`: bỏ qua heap hoàn toàn (**`Heap Fetches: 0`**).
   - Nếu bit `all-visible` = `0`: executor buộc phải đọc heap page đó để kiểm tra `xmin`/`xmax` (**`Heap Fetches > 0`**).

**Quy luật quan trọng của Visibility Map:**
- Mọi lệnh `INSERT`, `UPDATE`, `DELETE` mới chạm vào heap page nào sẽ **xóa bit `all-visible` của riêng page đó về `0`** ngay lập tức.
- Chỉ **`VACUUM` / `autovacuum`** mới quét các page bẩn, xác nhận mọi tuple sống trên page đều older than `OldestXmin` (không còn transaction nào đang mở có thể thấy phiên bản cũ), cập nhật hint bit và bật lại `all-visible = 1` trong `_vm`! (Chú ý: nếu còn một session giữ transaction mở quá lâu, `VACUUM` **không thể** nâng `relallvisible` — chính lỗi này được tái hiện trong lab khi chưa đóng connection cũ).

---

## 4. Code minh họa

### 4.1 Đo chuyển pha Scan Modes & tác động của `VACUUM` trong Java 21 + JDBC

Code hoàn chỉnh nằm ở [`BtreeInternalsLab.java`](./lab/src/main/java/com/lab/db/BtreeInternalsLab.java) và [`BtreeLabRunner.java`](./lab/src/main/java/com/lab/db/BtreeLabRunner.java). Điểm cốt lõi trong Java là vòng đời `Connection` khi test Visibility Map:

```java
// Trích BtreeLabRunner.java — tạo bảng 60,000 rows + B-tree index, đo 4 plan khác nhau
try (Connection conn = pg.getPostgresDatabase().getConnection()) {
    BtreeInternalsLab.setupDataset(conn, 60_000);
    // Chú ý: vừa INSERT xong => Visibility Map đang rỗng (relallvisible = 0)
    // Planner vẫn hiện "Index Only Scan", nhưng thực thi phải làm Heap Fetches: 500!
    printExplain(BtreeInternalsLab.explainAnalyze(
            conn, "[3a] Index-Only Scan BEFORE VACUUM (" + BtreeInternalsLab.readVisibilityStats(conn) + ")",
            "SELECT COUNT(*) FROM events_btree WHERE id <= 500"));
} // Đóng conn ở đây để giải phóng session/backend PG trước khi VACUUM!

// Mở conn2 chạy VACUUM (FREEZE) + ANALYZE: OldestXmin tiến lên, VM được bật toàn bộ (relallvisible = 984)
try (Connection conn2 = pg.getPostgresDatabase().getConnection()) {
    BtreeInternalsLab.runVacuum(conn2);
    printExplain(BtreeInternalsLab.explainAnalyze(
            conn2, "[3b] Index-Only Scan AFTER VACUUM (" + BtreeInternalsLab.readVisibilityStats(conn2) + ")",
            "SELECT COUNT(*) FROM events_btree WHERE id <= 500"));
}
```

**Sai vs Đúng khi xử lý query bỏ qua index:**

```sql
-- ❌ SAI: Ép planner trong code/session khiến mọi query trên connection pool bị random I/O
SET enable_seqscan = off;
SELECT id, payload FROM events_btree WHERE category IN (1, 2, 3);

-- ✅ ĐÚNG: Kiểm tra thống kê, visibility, và đọc buffers thực tế trước khi sửa
ANALYZE events_btree;
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, payload FROM events_btree WHERE category = 999; -- selectivity cao -> tự chọn Index Scan
```

### 4.2 Legacy corner (Java 7 / Hibernate / Oracle & MySQL InnoDB)

_(Ghi chú: các điểm đối chiếu Oracle/MySQL bên dưới là phân tích kiến trúc tham chiếu từ tài liệu chuẩn, không chạy benchmark trực tiếp trong lab `EmbeddedPostgres` này.)_

- **Khác biệt cơ bản khi migrate từ MySQL InnoDB / Oracle sang PostgreSQL:**
  - **MySQL InnoDB:** Bảng chính là **Clustered Index** theo `PRIMARY KEY`. Secondary index lưu `(col, PK)`, nên nếu query cần cột ngoài index phải tra B+Tree **2 lần** (secondary → PK B+Tree). Nhưng InnoDB không dùng Visibility Map tách rời kiểu PG để quyết định `Heap Fetches` như `relallvisible` của PG.
  - **Oracle:** B-tree index lưu `(key, ROWID)` tương tự `(key, ctid)` của PG, nhưng cơ chế undo segment xử lý MVCC khác; lập trình viên chuyển từ Oracle sang PG thường bất ngờ khi thấy **`VACUUM` ảnh hưởng trực tiếp tới tốc độ `SELECT COUNT(*)`** (`Index-Only Scan`).
- **Bẫy JDBC Java 7 / Hibernate legacy:**
  - Nếu cột trong DB là `VARCHAR` nhưng code Java 7/Hibernate truyền số hoặc dùng `PreparedStatement.setString()` vào cột `BIGINT` (hoặc ngược lại thiếu type match trên ORM cũ), PostgreSQL có thể chèn ép kiểu ngầm (`CAST(col AS text)`), biến predicate thành **không sargable** và rơi về **`Seq Scan`** im lặng dù cột đã đánh B-tree.
  - Hibernate sinh câu `IN (?1, ?2, ..., ?500)` với list dài hoặc `Criteria` có `LOWER(col)` làm planner chuyển đột ngột từ `Index Scan` sang `Bitmap` hoặc `Seq Scan` tùy kích thước tham số bind từng request.

---

## 5. Quan sát & đo đạc

Chạy lab thật qua Maven (tự khởi chạy PostgreSQL 14.15 qua `EmbeddedPostgres`, cài extension `pageinspect`):

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\BtreeScanDecisionGuide.java
```

Hoặc kết nối trực tiếp vào PostgreSQL qua `scripts/scan-transitions.sql` (nếu dùng Docker Compose port `5434`).

**Output thực đo ghi nhận từ `BtreeLabRunner` (PostgreSQL 14.15, 60,000 rows, `8,192 bytes`/page):**

```text
=== DB-03: PostgreSQL B-Tree Internals & Scan Modes Lab ===
[1] B+Tree Metapage (idx_events_category on 60,000 rows):
    BtreeMetaView[rootBlock=3, treeLevel=1, fastRoot=3, pageSize=8192]

[2a] Primary Key lookup (1 row / 60k) -> Index Scan:
  Index Scan using events_btree_pkey on events_btree  (cost=0.29..8.31 rows=1 width=93) (actual time=0.029..0.030 rows=1 loops=1)
    Index Cond: (id = 42)
    Buffers: shared hit=6

[2b] Moderate selectivity (20% rows) -> Bitmap Heap Scan (sorted physical pages):
  Bitmap Heap Scan on events_btree  (cost=136.02..1267.97 rows=11836 width=89) (actual time=0.471..2.140 rows=11998 loops=1)
    Recheck Cond: (category = 1)
    Heap Blocks: exact=984
    Buffers: shared hit=984 read=12
    ->  Bitmap Index Scan on idx_events_category  (cost=0.00..133.06 rows=11836 width=0) (actual time=0.381..0.381 rows=11998 loops=1)

[2c] Low selectivity (60% rows) -> Seq Scan (Planner ignores index!):
  Seq Scan on events_btree  (cost=0.00..1809.00 rows=35814 width=89) (actual time=0.015..7.221 rows=35994 loops=1)
    Filter: (category = ANY ('{1,2,3}'::integer[]))
    Rows Removed by Filter: 24006
    Buffers: shared hit=984

[3a] Index-Only Scan BEFORE VACUUM (relpages=984, relallvisible=0, row1_infomask=0x902):
  Aggregate  (cost=30.55..30.56 rows=1 width=8) (actual time=0.087..0.087 rows=1 loops=1)
    Buffers: shared hit=12
    ->  Index Only Scan using events_btree_pkey on events_btree  (cost=0.29..29.27 rows=513 width=0) (actual time=0.006..0.065 rows=500 loops=1)
          Index Cond: (id <= 500)
          Heap Fetches: 500
          Buffers: shared hit=12

[3b] Index-Only Scan AFTER VACUUM (relpages=984, relallvisible=984, row1_infomask=0xb02):
  Aggregate  (cost=18.97..18.98 rows=1 width=8) (actual time=0.049..0.050 rows=1 loops=1)
    Buffers: shared hit=4
    ->  Index Only Scan using events_btree_pkey on events_btree  (cost=0.29..17.63 rows=534 width=0) (actual time=0.006..0.031 rows=500 loops=1)
          Index Cond: (id <= 500)
          Heap Fetches: 0
          Buffers: shared hit=4
```

**Cách đọc các chỉ số quan trọng trong output:**
- **`Heap Fetches: 500` → `0`:** Chú ý `Buffers: shared hit` giảm từ **`12` xuống `4`** (giảm 3 lần số page phải chạm!) và thời gian node scan giảm hơn một nửa (`0.065 ms` → `0.031 ms`). Ở quy mô vài triệu row hoặc heap chưa cache RAM, chênh lệch này là hàng chục ms vs vài giây.
- **`relallvisible: 0` → `984` & `row1_infomask: 0x902` → `0xb02`:** Bit `0x200` (`HEAP_XMIN_FROZEN` = `HEAP_XMIN_COMMITTED | HEAP_XMIN_INVALID`) được `VACUUM (FREEZE)` bật, đồng thời toàn bộ `984` page đều vào Visibility Map.
- **Tại `[2b]` vs `[2c]`:** Cả hai đều đọc `984` block heap (`exact=984`), nhưng ở 20% rows (`[2b]`) planner chọn `Bitmap` để tránh evaluate filter trên 48,000 rows thừa (`actual time=2.140 ms`); ở 60% rows (`[2c]`), đọc tuần tự + filter CPU (`7.221 ms`) vẫn thắng tổng cost của việc scan index + tạo bitmap lớn!

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cơ chế Scan | Được gì | Mất gì | Phù hợp khi |
| :--- | :--- | :--- | :--- |
| **Index Scan** | Latency rất thấp (`O(log N)`), giữ thứ tự `ORDER BY` + tối ưu `LIMIT k`. | Random I/O nếu trả về nhiều dòng; mỗi dòng đều chạm index + heap. | Selectivity rất cao (vài dòng đến `< ~1%`), PK/Unique lookup, pagination `LIMIT 20`. |
| **Bitmap Heap Scan** | Gom page trước, đọc heap theo thứ tự tăng dần; kết hợp nhiều index bằng `BitmapAnd`/`BitmapOr`. | Mất thứ tự sắp xếp (cần `Sort` nếu có `ORDER BY`); tốn `work_mem`, vượt ngưỡng sẽ thành `lossy`. | Selectivity trung bình (`~1%–25%`), filter `IN (...)` hoặc `OR` trên nhiều index riêng lẻ. |
| **Seq Scan** | I/O tuần tự nhanh tối đa, prefetch OS hiệu quả, không tốn công đọc page index. | Phải đọc toàn bộ heap + lọc CPU trên từng tuple. | Selectivity thấp (`> ~25%–60%`), bảng rất nhỏ, đọc báo cáo full-table aggregation. |
| **Index-Only Scan** | Tránh đọc heap (`Heap Fetches: 0`) nếu Visibility Map sạch. | Phụ thuộc chặt vào `VACUUM`; bảng update liên tục sẽ làm mất bit `all-visible`, lại rơi về heap fetch. | Bảng append-only / ít update, dashboard `COUNT(*)`, covering lookup (`INCLUDE`). |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **`Heap Fetches` tăng vọt biến `Index-Only Scan` thành `Index Scan` trá hình** — *Triệu chứng:* Đã tạo covering index cho `COUNT(*)` nhưng `shared read`/`iowait` vẫn cao và `EXPLAIN` báo `Heap Fetches: 250000`. *Nguyên nhân:* Tỷ lệ `UPDATE`/`DELETE` liên tục xóa bit `all-visible` trên `_vm` trong khi `autovacuum_vacuum_scale_factor = 0.2` (20%) quá lớn trên bảng trăm triệu dòng, hoặc có long-running transaction (`idle in transaction` / analytics query / `hot_standby_feedback`) ghim `OldestXmin`. *Cách tránh:* Hạ `autovacuum_vacuum_scale_factor` (ví dụ `0.01–0.02` cho hot table), đặt `idle_in_transaction_session_timeout`, và theo dõi `pg_class.relallvisible / relpages`.
2. **Ép `SET enable_seqscan = off` để "sửa query chậm"** — *Triệu chứng:* Test trên 1 query thấy nhanh hơn, đẩy lên production thì pool connection dính biến session làm các query đọc 40% bảng dùng `Index Scan`, CPU/IOPS sập. *Nguyên nhân:* `enable_seqscan = off` chỉ cộng thêm penalty `1e10` vào `Seq Scan`, phá hỏng bộ chọn tự động của optimizer; nếu dùng chung connection pool (HikariCP / PgBouncer transaction mode), lệnh `SET` (không phải `SET LOCAL`) có thể rò rỉ sang request khác. *Cách tránh:* Không bao giờ tắt `enable_seqscan` ở app; sửa nguyên nhân gốc bằng `ANALYZE`, `random_page_cost` hợp lý cho SSD (`1.1`–`1.5`), hoặc viết lại predicate/index.
3. **Bitmap Heap Scan bị `lossy` do `work_mem` thấp** — *Triệu chứng:* `EXPLAIN (ANALYZE, BUFFERS)` hiện `Heap Blocks: exact=12000 lossy=48000` kèm `Rows Removed by Index Recheck` rất lớn, CPU 100%. *Nguyên nhân:* Bitmap vượt quá `work_mem` mặc định (`4 MB`), PG phải vứt thông tin từng offset và chỉ nhớ số block. *Cách tránh:* Kiểm tra `EXPLAIN ANALYZE` dòng `Heap Blocks: lossy=...`, tối ưu query/index hẹp hơn (composite index — xem [DB-05](../05-composite-covering-index/README.md)) hoặc tăng `work_mem` cục bộ bằng `SET LOCAL work_mem` cho báo cáo nặng.
4. **B-tree index bloat sau mass delete hoặc random UUIDv4** — *Triệu chứng:* `treeLevel` không cao nhưng số index pages phình gấp 3–4x dữ liệu thực, `shared hit` của `Index Scan` tăng mạnh theo thời gian. *Nguyên nhân:* B-tree page split với key ngẫu nhiên (UUIDv4) để page trung bình chỉ đầy ~50–69%; khi xóa hàng loạt key cũ, nhiều leaf page rỗng một phần vẫn nằm trong cây cho đến khi toàn trang trống được `VACUUM` thu hồi. *Cách tránh:* Ưu tiên key tăng dần (UUIDv7 / Snowflake / `BIGINT` identity) và kiểm tra bloat định kỳ, xử lý online bằng `REINDEX INDEX CONCURRENTLY`.

---

## 8. Liên hệ thực tế công việc

Khi gặp một query Java/JDBC hoặc Hibernate bị phản ánh *"đã có index nhưng chạy vẫn chậm"* trong tuần này, bạn hãy thực hiện đúng **checklist 4 bước** trước khi gõ lệnh `CREATE INDEX` mới:
1. Lấy câu SQL thật kèm bind parameters từ log chậm (`pg_stat_statements` hoặc JDBC driver logger).
2. Chạy `EXPLAIN (ANALYZE, BUFFERS) <sql>`: nhìn vào **Node Scan** (`Seq Scan`, `Bitmap Heap Scan`, `Index Scan`, `Index Only Scan`), **tỷ lệ `rows` thực tế vs `Rows Removed by Filter`**, **`Heap Blocks: exact vs lossy`**, và **`Heap Fetches`**.
3. Nếu planner chọn `Seq Scan` một cách hợp lý (trả về `> 20%–30%` rows hoặc không sargable), hãy xem lại thiết kế endpoint (thêm phân trang / composite index) thay vì ép index.
4. Nếu thấy `Index Only Scan` nhưng `Heap Fetches > 0`, chạy ngay:
   `SELECT relname, relpages, relallvisible FROM pg_class WHERE relname = '<ten_bang>';`
   nếu `relallvisible` gần `0`, kiểm tra `autovacuum` và các session đang mở giao dịch dài (`pg_stat_activity`).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Không có đáp án ở đây; đáp án nằm trong [solutions.md](./solutions.md).)

1. Hãy vẽ lại từ trí nhớ cấu trúc 3 tầng page trong B+Tree của PostgreSQL (`Metapage`, `Internal`, `Leaf`), chỉ ra **chỉ tầng nào chứa `ctid`** và giải thích High Key + sibling link giải quyết vấn đề concurrency nào?
2. Giải thích vì sao với cùng một query `WHERE category = X` trên bảng `events_btree`, khi tỷ lệ row tăng từ `0.02%` → `20%` → `60%`, PostgreSQL lần lượt chuyển từ `Index Scan` → `Bitmap Heap Scan` → `Seq Scan`?
3. Kể ra ít nhất **4 lý do** khiến PostgreSQL Planner chủ động **bỏ qua B-tree index** dù index đã tồn tại trên cột được query.
4. Một câu `SELECT COUNT(*) FROM events_btree WHERE id <= 500` chạy trên `PRIMARY KEY` có bị đọc heap không? Điều kiện nào giúp `Heap Fetches` thực sự bằng `0`, và vì sao một transaction treo dài ở session khác có thể phá hỏng mục tiêu này?
5. So sánh sự khác biệt giữa **Secondary Index trong PostgreSQL** (trỏ `ctid`) và **Secondary Index trong MySQL InnoDB** (trỏ Clustered `PK`) khi tìm kiếm một dòng không có trong index.

---

## 10. Cheatsheet 1 trang

- **Cấu trúc B+Tree (`nbtree`):**
  - Block `0` = Metapage (`bt_metap`: `root`, `level`, `fastroot`).
  - Leaf page = `(key, ctid)` + High Key + `btpo_prev`/`btpo_next` (Lehman-Yao non-blocking split).
  - B-tree leaf **không chứa MVCC `xmin`/`xmax`**.
- **Ngưỡng quy tắc chọn Scan Mode (phụ thuộc thêm `correlation`, `random_page_cost`, `effective_cache_size`):**
  - Rất chọn lọc (`< ~1%`, vài row): **Index Scan** (giữ thứ tự, nhảy heap ngay).
  - Chọn lọc vừa (`~1%–25%`): **Bitmap Index Scan → Bitmap Heap Scan** (gom & sắp xếp page ID đọc 1 lượt; vượt `work_mem` → `lossy`).
  - Chọn lọc thấp (`> ~25%–60%`): **Seq Scan** (đọc tuần tự toàn bộ heap rẻ hơn).
- **Index-Only Scan tối ưu (`Heap Fetches: 0`):**
  - Đủ cột trong index (`key` hoặc `INCLUDE`) **+** trang heap đã được `VACUUM` bật bit `all-visible` trong **Visibility Map (`_vm`)**.
  - `INSERT` / `UPDATE` / `DELETE` xóa ngay bit `all-visible` của trang bị chạm.
- **Lệnh soi nhanh:**
  - `EXPLAIN (ANALYZE, BUFFERS) ...`
  - `SELECT root, level, fastroot FROM bt_metap('<index>');` (cần extension `pageinspect`)
  - `SELECT relpages, relallvisible FROM pg_class WHERE relname = '<table>';`

---

## 11. Tài liệu tham khảo

- [PostgreSQL Documentation — Indexes & B-Tree Internals](https://www.postgresql.org/docs/current/btree.html) — cấu trúc Lehman-Yao, deduplication, high key và concurrency.
- [PostgreSQL Documentation — Index-Only Scans and Covering Indexes](https://www.postgresql.org/docs/current/indexes-index-only-scans.html) — điều kiện Visibility Map và `Heap Fetches`.
- [PostgreSQL Documentation — `pageinspect`](https://www.postgresql.org/docs/current/pageinspect.html) — cách dùng `bt_metap`, `bt_page_stats`, `heap_page_items`.
- [The Internals of PostgreSQL — Chapter 1, 2 & Visibility Map (interdb.jp)](https://www.interdb.jp/pg/) — giải thích trực quan mối liên hệ giữa Heap, B-Tree, VM và `VACUUM`.
- [Use The Index, Luke — Slow Indexes & Index Scans](https://use-the-index-luke.com/sql/anatomy/slow-indexes) — phân tích I/O của `Index Scan` vs `Bitmap Scan` vs `Seq Scan`.
- Alex Petrov, *Database Internals* (O'Reilly) — Chương 2–4: B-Tree basics, Page layout và B-Tree concurrency (Lehman-Yao).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
