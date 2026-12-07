---
id: DB-01
title: "Storage: page, heap tuple, TOAST"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: []
related_lessons: [DB-02, DB-08, DB-09]
related_existing: []
last_updated: 2026-11-28
---

# DB-01 · Storage: page, heap tuple, TOAST

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |

**Phạm vi bắt buộc**
- 8KB page layout
- tuple header
- fillfactor
- TOAST cho giá trị lớn
- ctid

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao UPDATE trong PostgreSQL thực chất là INSERT?
- fillfactor ảnh hưởng HOT update thế nào?

**Ý tưởng lab / demo**
- Dùng pageinspect xem tuple trước/sau UPDATE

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

Nếu bạn chuyển từ MySQL InnoDB hay Oracle sang PostgreSQL mà chỉ biết SQL bề mặt, 3 hiện tượng "kỳ dị" trên production sẽ làm bạn choáng váng:

1. **Một bảng chỉ có `100,000` bản ghi không hề `INSERT` thêm dòng nào, chỉ chạy `UPDATE status` liên tục mà dung lượng phình từ `15 MB` lên `1.2 GB` và query tụt dốc thảm hại (*Table & Index Bloat*):** Vì mỗi lệnh `UPDATE` trong PostgreSQL **không ghi đè tại chỗ**, mà tạo thêm một phiên bản dòng mới hoàn toàn (`tuple`), để lại phiên bản cũ thành "rác chết" (*dead tuple*)!
2. **Định kỳ tăng index trên bảng hay `UPDATE` làm tốc độ ghi chậm gấp bội:** Với `fillfactor = 100` mặc định, mỗi trang 8KB đã chật kín nên mọi `UPDATE` đều nhảy sang trang mới (`HOT = 0` trong lab!) và ép PostgreSQL **cập nhật toàn bộ mọi index** dù bạn chẳng sửa cột có index!
3. **Lưu JSON/HTML dài `38 KB` vào cột `TEXT` không làm chậm thao tác `SELECT count(*)` hay `WHERE status = ...`:** Nhờ cơ chế **TOAST** tự nén và đẩy phần payload nặng sang bảng phụ ngoài trang Heap chính (`mainHeapBytes = 8,192` vs `toastBytes = 81,920` trong lab).

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung bảng (*Heap File*) của PostgreSQL là một **cuốn sổ gồm vô số trang giấy chuẩn đúng `8,192 bytes` (`8 KB`)**. Khác với InnoDB (lưu bảng theo *Clustered Index B-Tree* theo Primary Key và có *Undo Log* để ghi đè dòng tại chỗ), **Heap trong PostgreSQL hoàn toàn không sắp xếp thứ tự dòng**, và mỗi trang 8KB được bố trí 2 đầu tăng trưởng hướng vào giữa:

- **Đầu trang (`lower` tiến xuống):** `PageHeaderData` (`24 bytes`) + mảng **`Line Pointer` (`ItemId`, mỗi pointer 4 bytes)** đánh số `1, 2, 3...`.
- **Cuối trang (`upper` lùi lên):** Dữ liệu thật của các dòng (**Heap Tuple**) được nhồi ngược từ cuối trang lên.
- **`ctid` (*Current Tuple ID*):** Cặp `(block_number, offset_number)` như `(0, 1)` chính là **tọa độ vật lý chính xác** (Trang số `0`, Line Pointer số `1`) để mọi B-Tree Index trỏ thẳng tới vị trí dòng trong file đĩa!

```mermaid
flowchart TB
    subgraph "Một Heap Page chuẩn 8,192 Bytes (8 KB)"
        direction TB
        HDR["PageHeaderData (24B): pd_lsn, pd_lower, pd_upper, pd_special"]
        LP["Line Pointers (4B mỗi slot) — tăng từ trên xuống ↓<br/>[1] -> Tuple(0,1) | [2] -> Tuple(0,2) ..."]
        FREE["~ Khoảng trống tự do (Free Space = pd_upper - pd_lower) ~<br/>Quản lý bởi fillfactor & tái sử dụng bởi HOT Update!"]
        TUP["Heap Tuples — chèn ngược từ đáy trang lên ↑<br/>Tuple Header (23B+) | User Data (cols...)"]
        HDR --> LP --> FREE --> TUP
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Cấu trúc 8KB Page & Tuple Header (`t_xmin`, `t_xmax`, `t_ctid`, `t_infomask`)

Mỗi `HeapTuple` lưu trong trang đều mang phần **Header tối thiểu `23 bytes` (+ padding lên `24 bytes`)** phía trước dữ liệu các cột của bạn:
- **`t_xmin` (4 bytes):** ID của transaction đã **sinh ra** phiên bản dòng này (`INSERT` hoặc phiên bản mới của `UPDATE`). Trong lab `[1a]`, `t_xmin = 735`.
- **`t_xmax` (4 bytes):** ID của transaction đã **xóa hoặc thay thế** phiên bản dòng này (`0` nghĩa là dòng vẫn đang sống!). Trong lab `[1b]` sau `UPDATE`, dòng cũ mang `t_xmax = 736`.
- **`t_ctid` (6 bytes):** Tọa độ `(page, offset)` trỏ tới **chính nó** (nếu là bản mới nhất) hoặc trỏ tới **phiên bản kế tiếp** sau khi bị `UPDATE` (`(0,1)` $\to$ `(0,2)` trong lab!).
- **`t_infomask` & `t_infomask2` (2 + 2 bytes):** Bit cờ tối ưu hóa trạng thái commit (*Hint Bits*: `HEAP_XMIN_COMMITTED`, `HEAP_XMAX_INVALID`, và 2 bit vàng cho HOT update: `0x4000 HEAP_HOT_UPDATED` / `0x8000 HEAP_ONLY_TUPLE`).
- *(Hệ quả bộ nhớ cần nhớ: một bảng chỉ có 1 cột `SMALLINT` `2 bytes` vẫn ngốn tối thiểu `24 bytes header + 2 bytes data + alignment + 4 bytes line pointer ≈ 32 bytes` cho mỗi dòng!)*

### 3.2 Trả lời câu hỏi sâu #1: Vì sao `UPDATE` trong PostgreSQL thực chất là `INSERT`?

PostgreSQL chọn kiến trúc **Multi-Version Concurrency Control (MVCC) không dùng Undo Log rời** (khác với Oracle/MySQL InnoDB vốn ghi đè dữ liệu tại chỗ trong trang và đẩy giá trị cũ sang *Undo Segment*):
1. Khi Transaction #736 chạy `UPDATE demo_orders SET status = 'PAID' WHERE id = 1`:
   - Có thể vẫn còn Transaction #734 đang mở `REPEATABLE READ` cần nhìn thấy `'PENDING'`, nên **tuyệt đối không được ghi đè mất bản cũ `'PENDING'`!**
   - PostgreSQL đánh dấu **`t_xmax = 736`** lên phiên bản cũ ở `(0, 1)` (báo *"bản này hết hiệu lực kể từ sau Tx #736"*), giữ nguyên dữ liệu `'PENDING'` trong đó.
   - Đồng thời ghi một **Heap Tuple hoàn toàn mới** chứa `'PAID'` ở `(0, 2)` với **`t_xmin = 736, t_xmax = 0`**, và sửa **`t_ctid` của bản cũ `(0,1)` trỏ sang `(0,2)`**!
2. Về mặt vật lý bên trong trang 8KB, một lệnh `UPDATE` trong PostgreSQL tương đương **`DELETE logic` bản cũ (`set xmax`) + `INSERT` bản mới**! Nếu Transaction #736 sau đó chạy `ROLLBACK`, PostgreSQL **không cần tốn công hoàn tác gì vào data** — chỉ đơn giản để nguyên bản `(0, 1)` (vì Tx #736 đã abort!) và đánh dấu rác trên `(0, 2)` cho `VACUUM` (`DB-09`) thu dọn sau!

### 3.3 Trả lời câu hỏi sâu #2: `fillfactor` ảnh hưởng HOT Update thế nào?

Khi một bản ghi bị `UPDATE` **CHỈ ở các cột KHÔNG có index** (ví dụ cập nhật `counter`, `last_login`, `status` khi index nằm ở `id`):
- **Trường hợp tệ (`fillfactor = 100` mặc định):** Trang 8KB đã bị `INSERT` nhồi chặt 100% không còn chỗ trống! Khi `UPDATE`, phiên bản mới bắt buộc phải nhảy sang **một trang khác (`page N+1`)**. Lúc này **mọi B-Tree/GIN/Hash Index** trên bảng đều đang trỏ tới `ctid` cũ `(page 0, offset k)` — nên PostgreSQL **BUỘC phải chèn thêm entry mới vào TẤT CẢ các index** trỏ sang `(page N+1, ...)` (**non-HOT update**, ghi cực nặng và gây *Index Bloat*!).
- **Cơ chế HOT (*Heap-Only Tuple*) với `fillfactor < 100` (ví dụ `fillfactor = 70`):**
  - Đặt `WITH (fillfactor = 70)` giữ lại **`30%` không gian trống trên chính trang 8KB đó** lúc `INSERT`.
  - Khi `UPDATE` cột không đánh index và đủ chỗ trống ngay trên cùng trang: phiên bản mới được lưu **trên chính trang hiện tại**, gắn cờ **`HEAP_ONLY_TUPLE` (`0x8000`)**, bản cũ gắn **`HEAP_HOT_UPDATED` (`0x4000`)** với `t_ctid` trỏ sang line pointer mới ngay trong trang đó!
  - **Kỳ tích hiệu năng:** **TẤT CẢ các index GIỮ NGUYÊN KHÔNG PHẢI SỬA DÙ CHỈ 1 BYTE**! Khi truy vấn qua Index tới `(0, 1)`, PostgreSQL tự đi theo dây xích `t_ctid` nội bộ trên cùng trang RAM `8KB` đó mà tìm ra bản sống `(0, 2)`, đồng thời có thể dọn nóng (*Page Pruning*) không đợi `VACUUM`!
  - *(Đo chứng minh ngay trong lab `[2]`: cập nhật `25%` số dòng mỗi trang trên bảng có PK `id`: `fillfactor = 100` $\to$ **`HOT = 0`**, còn `fillfactor = 70` $\to$ **`HOT = 125 / 125 (100% HOT!)`**! Lưu ý toán học thực tế: nếu một lệnh `UPDATE` sửa **100%** số dòng trên 1 trang trong cùng 1 transaction thì cần tối thiểu `50%` chỗ trống (`fillfactor <= 48`), nên hãy chọn `fillfactor = 70..85` phù hợp với tỷ lệ dòng nóng thay đổi giữa các chu kỳ `VACUUM`!)*

### 3.4 TOAST (*The Oversized-Attribute Storage Technique*) cho giá trị lớn

Một Heap Tuple **không thể nằm vắt ngang qua 2 trang 8KB** (kích thước tối đa 1 tuple trên trang chính xấp xỉ `~2 KB` *`TOAST_TUPLE_THRESHOLD`*). Khi cột dạng *varlena* (`TEXT`, `JSONB`, `BYTEA`, mảng lớn) làm dòng vượt quá **`~2,000 bytes`**, PostgreSQL kích hoạt **TOAST** qua 4 chiến lược cột (*Column Storage Strategy*):
- **`EXTENDED` (mặc định của `TEXT`, `JSONB`):** Thử **nén** (mặc định `pglz` hoặc `lz4` từ PG 14+); nếu vẫn vượt ~2KB thì cắt thành từng khúc `~2 KB` đẩy sang bảng ẩn **`pg_toast.pg_toast_<oid>`** và chỉ để lại một **TOAST Pointer (`18 bytes`)** nằm trên trang Heap chính!
- **`EXTERNAL`:** Đẩy ra bảng TOAST nhưng **không nén** (nhanh hơn khi đọc cắt lát chuỗi `SUBSTRING(payload FROM 50000 FOR 100)` không phải giải nén từ đầu!).
- **`MAIN`:** Cố nén để giữ trong trang chính, chỉ đẩy ra ngoài khi bất khả kháng.
- **`PLAIN`:** Cấm nén lẫn đẩy ra ngoài (dùng cho `INT`, `TIMESTAMP`, kiểu cố định nhỏ).

*(Trong lab `[3]`, 1 dòng chứa `38,400` ký tự khó nén chỉ chiếm đúng **`8,192 bytes`** trên Heap chính `toast_docs`, còn toàn bộ dữ liệu lớn nằm gọn bên **`81,920 bytes`** của `pg_toast.pg_toast_16443`! Nhờ đó `SELECT id, status FROM toast_docs` siêu nhanh mà không phải kéo 38 KB JSON vào `shared_buffers`!)*

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/db/StoragePageLab.java](./lab/src/main/java/com/lab/db/StoragePageLab.java) và [inspect-storage.sql](./lab/scripts/inspect-storage.sql):

```sql
CREATE EXTENSION IF NOT EXISTS pageinspect;

-- Kiểm tra tuple trước/sau UPDATE trên trang 0:
SELECT lp, lp_flags, lp_len, t_xmin, t_xmax, t_ctid, t_infomask, t_infomask2
FROM heap_page_items(get_raw_page('demo_orders', 0));

-- Bật fillfactor=70 cho bảng nhiều UPDATE trạng thái/bộ đếm (cột không đánh index):
CREATE TABLE orders_hot (
    id BIGINT PRIMARY KEY,
    status INT NOT NULL,
    updated_at TIMESTAMPTZ
) WITH (fillfactor = 70);
```

### 4.1 Legacy corner (Java 7 / JDBC / JPA Hibernate & đối chiếu Oracle)

1. **Khi lập trình trên Java 7 / Hibernate / JPA kết nối PostgreSQL:**
   Một bẫy cực lớn ở Hibernate mặc định là sinh câu **`UPDATE table SET col1=?, col2=?, indexed_col3=?, ... WHERE id=?`** cập nhật lại **TOÀN BỘ MỌI CỘT** dù code Java chỉ sửa mỗi trường `lastLoginAt`! Dù về sau PostgreSQL có kiểm tra giá trị mới của `indexed_col3` có thực sự đổi hay không để cố giữ HOT, việc gắn **`@DynamicUpdate`** trên Entity ghi nhiều cột giúp Hibernate chỉ gửi `UPDATE ... SET last_login_at = ?`, giảm lượng WAL sinh ra và tránh ghi nhầm cột!
2. **Đối chiếu nếu dự án legacy đang chạy Oracle / SQL Server:** Oracle dùng **Undo Segment** để ghi đè *in-place* (do đó không có khái niệm dead tuple bloat nặng như PostgreSQL, ngược lại câu `SELECT` dài có thể vấp lỗi `ORA-01555: snapshot too old` khi undo bị ghi đè!). Chuyển sang PostgreSQL thì không còn `ORA-01555`, nhưng phải hiểu **`ctid`, `fillfactor` và `VACUUM` (`DB-09`)** để tránh sập hiệu năng vì bloat!

---

## 5. Quan sát & đo đạc

Chạy lab trực tiếp trên **PostgreSQL 14.15 thật (EmbeddedPostgres 2.1.0)** trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`StorageLabTest`):** **3/3 tests pass** (`8.093 s`).
2. **`pageinspect` xem Tuple Header trước & sau `UPDATE` (`[1a]` $\to$ `[1b]`):**
   - Trước `UPDATE`: `lp=1, lpLen=40, tXmin=735, tXmax=0, tCtid=(0,1), tInfomask=2050, tInfomask2=3`
   - Sau `UPDATE`:
     - `lp=1`: `tXmin=735, tXmax=736, tCtid=(0,2), tInfomask=2, tInfomask2=16387` (`16384 = HEAP_HOT_UPDATED`!)
     - `lp=2`: `tXmin=736, tXmax=0, tCtid=(0,2), tInfomask=10242, tInfomask2=32771` (`32768 = HEAP_ONLY_TUPLE`!)
3. **Thí nghiệm `fillfactor = 100` vs `fillfactor = 70` (`125` lệnh `UPDATE` cột không index, rải đều `25%` mỗi trang):**
   - `fillfactor=100`: **`HOT = 0` | `non-HOT (nhảy trang + cập nhật B-Tree index) = 125`**
   - `fillfactor=70`: **`HOT = 125` | `non-HOT = 0`** (**100% HOT Update!**)
4. **TOAST Out-of-line Storage (`[3]`):**
   - Chèn 1 dòng `payloadChars = 38,400`: trang chính `toast_docs` giữ đúng **`mainHeapBytes = 8,192`** (1 trang với 18-byte pointer), dữ liệu thực nằm ở **`toastRel = pg_toast.pg_toast_16443`** (`toastBytes = 81,920`).

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cấu hình / Tùy chọn | Được gì | Mất / Đánh đổi gì | Khi nào dùng / KHÔNG dùng |
| :--- | :--- | :--- | :--- |
| **`fillfactor = 70..85`** | Đạt tỷ lệ **HOT Update** cực cao, bỏ qua toàn bộ Index writes khi sửa cột thường | Kích thước bảng ban đầu tăng **`18%–43%`** trên đĩa & RAM (`shared_buffers`), `Seq Scan` chậm hơn nhẹ | Dùng cho bảng **`UPDATE` thường xuyên các cột không index** (session, quota, status); **KHÔNG dùng cho bảng Append-Only** (log/event chỉ `INSERT`, hãy giữ `100`!) |
| **Lưu JSON/Blob thẳng bằng TOAST** | Tách cột lớn khỏi Heap chính, `SELECT` các cột metadata nhỏ cực nhanh | Khi phải đọc hoặc lọc bên trong cột TOAST làm nảy sinh nhiều I/O phụ sang `pg_toast` + chi phí giải nén | Nếu JSON luôn truy vấn từng key nhỏ thường xuyên, cân nhắc tách cột rời (hoặc GIN trên `JSONB`), còn lưu archive raw payload hãy để nguyên TOAST |
| **Gắn Index lên cột thay đổi liên tục (`updated_at`, `counter`)** | Tìm theo cột đó nhanh hơn | **Vô hiệu hóa hoàn toàn HOT Update** trên cả bảng cho các giao dịch đụng cột đó! | Tránh đánh index lên mọi cột thay đổi mỗi vài giây trừ khi thực sự có query cần lọc |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Đánh Index lên một cột ít dùng nhưng lại nằm trong câu `UPDATE` nóng (`updated_at`)** — *Triệu chứng:* Dù đã chỉnh `fillfactor = 70`, bảng vẫn phình Index và disk IOPS vọt cao! *Nguyên nhân:* Một điều kiện bắt buộc của **HOT Update** là **KHÔNG được có bất kỳ cột nào thuộc bất kỳ index nào bị thay đổi giá trị**! Chỉ cần đánh thêm 1 index lên `updated_at`, mỗi `UPDATE SET status = ..., updated_at = NOW()` lập tức mất HOT vĩnh viễn! *Cách tránh:* Hạn chế đánh index trên cột `updated_at` hoặc tách bảng log riêng nếu không cần sort/filter trực tiếp trên nó.
2. **Dùng `ctid` làm khóa ngoại / mã tham chiếu cố định ở tầng Application hoặc Redis** — *Triệu chứng:* App cache `ctid = '(0, 1)'` để lấy lại dòng cho nhanh (`WHERE ctid = '(0, 1)'`); chạy một hồi lấy nhầm **dòng của user khác** hoặc không tìm thấy dòng! *Nguyên nhân:* `ctid` thay đổi sau **MỖI lần `UPDATE`**, sau **`VACUUM FULL`**, hoặc sau khi slot cũ bị ghi đè! *Cách tránh:* `ctid` chỉ là con trỏ vật lý nhất thời (chỉ dùng cho script dọn xóa batch nội bộ `DELETE ... WHERE ctid IN (SELECT ctid ... LIMIT 1000)`!), không bao giờ lưu ra ngoài.
3. **Chọn `SELECT *` trên API danh sách khi bảng có cột TOAST lớn (`payload_json`, `html_body`)** — *Triệu chứng:* Latency API liệt kê 100 dòng tốn hàng trăm millisecond và network database bão hòa dù UI chỉ hiển thị `id`, `title`, `created_at`! *Nguyên nhân:* `SELECT *` ép PostgreSQL giải nén và chui sang bảng `pg_toast_*` kéo hàng chục MB mỗi lần phân trang! *Cách tránh:* Luôn chỉ định rõ cột cần thiết ở `SELECT` (*projection*).

---

## 8. Liên hệ thực tế công việc

1. Kiểm tra ngay các bảng **trạng thái đơn hàng / thanh toán / số dư ví (`UPDATE` dày)** trong schema PostgreSQL của dự án: xem `fillfactor` đang là `100` mặc định hay đã hạ xuống `70–85`, và xem bảng có đang bị index thừa lên `updated_at` giết chết **HOT update** không (`pg_stat_user_tables`: đối chiếu `n_tup_upd` vs `n_tup_hot_upd`).
2. Rà soát các câu query JPA (`findAll()` hoặc `SELECT *`) trên các bảng có cột `TEXT`/`JSONB` lớn để tránh kéo theo `pg_toast` I/O ngoài ý muốn.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Vẽ lại cấu trúc của một **8KB Heap Page** trong PostgreSQL (`pd_lower`, `pd_upper`, `Line Pointer`, `Heap Tuple`) và giải thích ý nghĩa 3 trường trong Tuple Header: **`t_xmin`**, **`t_xmax`**, **`t_ctid`**.
2. Giải thích **vì sao một lệnh `UPDATE` trong PostgreSQL thực chất là `DELETE logic + INSERT`**, và điều gì xảy ra khi transaction đó bị `ROLLBACK`?
3. Trình bày cơ chế **HOT Update (Heap-Only Tuple)** và giải thích **2 điều kiện bắt buộc** để xảy ra HOT Update + tác động của **`fillfactor`**.
4. **TOAST** hoạt động ra sao khi bạn `INSERT` một chuỗi JSON `40 KB` vào bảng, và vì sao `SELECT id, status` không bị chậm bởi chuỗi `40 KB` đó?
5. Tại sao tuyệt đối không được lưu **`ctid`** ra cache/URL để tra cứu bản ghi lâu dài?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **8KB Page Layout** | `PageHeader (24B)` + `Line Pointers (4B)` tăng xuống $\leftrightarrow$ `Heap Tuples (24B header + cols)` chèn từ đáy lên |
| **Tuple Header & `ctid`** | `t_xmin` (tx tạo) · `t_xmax` (tx xóa/sửa, `0` = sống) · `t_ctid` (`(page, offset)` hiện tại hoặc trỏ tới bản `UPDATE` mới) |
| **`UPDATE = INSERT`** | MVCC giữ bản cũ (`set xmax`), append bản mới (`new xmin`), nối `t_ctid`; **`ROLLBACK` siêu nhanh** vì không cần Undo log |
| **HOT Update & `fillfactor`** | Điều kiện: **(1) cùng 8KB page có chỗ trống** (`fillfactor 70-85`) + **(2) KHÔNG sửa cột thuộc bất kỳ index nào** $\implies$ bỏ qua cập nhật mọi index! |
| **TOAST (`~2 KB` threshold)** | Tự nén + cắt mảnh đẩy sang `pg_toast_<oid>`, giữ con trỏ `18B` ở Heap chính; tránh `SELECT *` nếu không cần cột TOAST |

---

## 11. Tài liệu tham khảo

- PostgreSQL Documentation, [*Chapter 73: Database Page Layout & TOAST*](https://www.postgresql.org/docs/current/storage-page-layout.html).
- Hironobu Suzuki, [*The Internals of PostgreSQL — Chapter 1 & 5 (Database Cluster, Pages, MVCC & HOT)*](https://www.interdb.jp/pg/).
- Alex Petrov, *Database Internals* — Part I (*Storage Engines*).
- PostgreSQL `pageinspect` Extension Docs, [*`heap_page_items` & `bt_page_stats`*](https://www.postgresql.org/docs/current/pageinspect.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DB-02 · WAL, checkpoint & durability](../02-wal-durability/README.md)
