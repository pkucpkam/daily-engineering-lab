---
id: DB-06
title: "EXPLAIN ANALYZE & Query planner"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-05]
related_lessons: []
related_existing: []
last_updated: 2026-11-28
---

# DB-06 · EXPLAIN ANALYZE & Query planner

> **TL;DR** — `EXPLAIN` chỉ là **bản dự đoán (`cost`, `rows`)** dựa trên thống kê; chỉ `EXPLAIN (ANALYZE, BUFFERS)` mới cho thấy **số liệu thật (`actual time`, `rows`, `loops`, `shared hit/read`, `temp read/written`)**. PostgreSQL đọc cây plan **từ dưới lên trên / node con trước**; sai số `rows` ước lượng dẫn tới chọn nhầm thuật toán join (**Nested Loop** vs **Hash Join** vs **Merge Join**) hoặc cấp sai `work_mem` khiến `Hash Join` / `Sort` tràn đĩa (`temp read/written`). Nhìn `BUFFERS` (`shared` + `temp`) chính xác và ổn định hơn nhiều so với chỉ nhìn ms thời gian chạy.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-05](../05-composite-covering-index/README.md) |

**Phạm vi bắt buộc**
- đọc plan node
- cost vs actual time
- rows estimate vs actual
- join algorithms (nested loop, hash, merge)
- BUFFERS

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Ước lượng rows sai 100 lần dẫn đến gì?
- Khi nào nested loop tốt hơn hash join?

**Ý tưởng lab / demo**
- Bộ 5 query chậm có sẵn, đọc plan và sửa từng cái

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

Một endpoint báo cáo đơn hàng trên production mất **`8.5 giây`** (có lúc tăng vọt lên **`30+ giây`** khi nhiều người gọi cùng lúc). Khi nhìn bằng mắt thường vào câu SQL, đủ index trên PK và FK nên team tưởng query đã tối ưu. Nhưng khi chạy `EXPLAIN (ANALYZE, BUFFERS)`:
- Hoặc node `Hash` lộ ra **`Batches: 32`** với **`temp read=496 written=496`** (tràn ra ổ đĩa vì thiếu `work_mem`, làm query trong lab chậm vọt từ **`22.084 ms` → `531.965 ms`** — **gấp ~24 lần!**).
- Hoặc planner ước lượng sai `rows=10` thay vì `10,000` thực tế, dẫn đến chọn **`Nested Loop`** lặp `loops=10000` vào bảng con thay vì quét 1 lượt bằng **`Hash Join`**.
- Hoặc `OFFSET 60000 LIMIT 20` âm thầm đọc và vứt đi `60,000` dòng (`buffers=1,387`, `11.579 ms`) trong khi Keyset Pagination chỉ tốn **`5` buffers (`0.039 ms`)**.

Không biết đọc `EXPLAIN (ANALYZE, BUFFERS)` giống như debug performance mà tắt logging: bạn chỉ đoán mò theo cảm giác thay vì thấy thẳng từng phép toán bên trong database.

---

## 2. Mô hình tư duy (mental model)

Hãy xem Execution Plan như **dây chuyền lắp ráp dạng ống dẫn (Pull-based Volcano / Iterator Model)**:
- Node gốc trên cùng (`Limit`, `HashAggregate`, `Nested Loop`) kéo (`Pull / Next()`) từng dòng từ node con bên dưới nó (`<-` lùi đầu dòng).
- Node bên dưới có thể là **Blocking (pipeline breaker)** như `Sort` hoặc `Hash` (phải gom hết dữ liệu mới nhả dòng đầu tiên) hoặc **Streaming** như `Index Scan` / `Merge Join` (nhả ngay dòng đầu tiên chỉ sau vài ms).

**Chỗ ẩn dụ không còn đúng:**
1. **Con số `cost=A..B` KHÔNG phải millisecond:** `A` là *startup cost* (chi phí tới khi trả dòng đầu), `B` là *total cost* (trả toàn bộ dòng), tính theo đơn vị quy ước tương đối (`seq_page_cost = 1.0`), **không phải ms thực tế**.
2. **`rows` và `actual time` trong các node con đi qua `loops`:** Tổng thời gian thực của một node con không chỉ là `actual time=...` mà là **`actual time × loops`**! (Ví dụ một inner `Index Scan` trong `Nested Loop` ghi `actual time=0.001..0.001 rows=1 loops=15` nghĩa là gọi 15 lần, trung bình mỗi lần 0.001 ms, tổng 15 dòng).

```mermaid
flowchart TB
    Join["Join Optimizer: chọn thuật toán"] --> Size{"Outer nhỏ (vài chục - vài trăm rows) & Inner có Index?"}
    Size -- "Có / cần LIMIT nhanh dòng đầu" --> NL["Nested Loop (lặp qua Outer, tìm Index Inner -> startup gần 0)"]
    Size -- "Không" --> Sorted{"2 luồng đầu vào đã Sort sẵn theo Join Key?"}
    Sorted -- "Có (Index Scan / ít CPU hash)" --> MJ["Merge Join (trộn 2 stream song song, nhớ 1 dòng/bên)"]
    Sorted -- "Không (bảng lớn chưa sort)" --> HJ["Hash Join (build Hash Table bên nhỏ trong work_mem, probe bên lớn)"]
    HJ --> Spill{"Hash Table vượt work_mem?"}
    Spill -- "Không" --> FastHash["Batches: 1 (thuần RAM -> rất nhanh)"]
    Spill -- "Có" --> SlowHash["Batches: 4..32+ (temp write/read trên đĩa -> chậm gấp bội)"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Cách đọc 1 node trong `EXPLAIN (ANALYZE, BUFFERS)`

Ví dụ node trích trực tiếp từ lab:
```text
->  Index Scan using planner_customers_pkey on planner_customers c
      (cost=0.29..8.04 rows=1 width=29) (actual time=0.001..0.001 rows=1 loops=15)
      Index Cond: (id = o.customer_id)
      Buffers: shared hit=45
```
Từng thành phần cần kiểm tra theo đúng thứ tự kỹ thuật:
1. **Thứ tự đọc:** Đọc node **thụt vào sâu nhất (`<-`) trước**, hoặc node trên của nhánh `->` trước nhánh dưới tùy ngữ cảnh (trong `Hash Join`, PostgreSQL thực thi **nhánh `Hash` (build side)** hoàn chỉnh trước rồi mới kéo nhánh `Seq Scan` (probe side)).
2. **`cost=startup..total`:** `0.29` là chi phí đi hết đường cây B-tree đến dòng đầu; `8.04` là tổng chi phí dự kiến của **1 lần chạy**.
3. **`rows=1` (estimate) vs `actual ... rows=1 loops=15`:** Con số `actual time` và `actual rows` luôn là **trung bình trên mỗi vòng `loops`**, tổng dòng node này nhả ra = `rows × loops` (`1 × 15 = 15`). Riêng `Buffers` là **tổng cộng dồn trên tất cả các vòng `loops`** (`shared hit=45`, không nhân thêm `loops`)!
4. **`width=29`:** Kích thước trung bình (bytes) của 1 dòng output. Rất quan trọng cho `Sort` và `Hash` — `SELECT *` làm `width` phình to, khiến `Hash` tràn `work_mem` sớm hơn nhiều.
5. **`BUFFERS`:**
   - `shared hit`: đọc page 8 KB từ `shared_buffers` (RAM PostgreSQL).
   - `shared read`: phải gọi OS `read()` (từ OS page cache hoặc disk thật).
   - `temp read / written`: **`Sort` hoặc `Hash` tràn khỏi `work_mem` phải ghi file tạm ra `base/pgsql_tmp`** — dấu hiệu đỏ trực tiếp!
   - `Planning: Buffers: ...`: từ PG 13+, `EXPLAIN (ANALYZE, BUFFERS)` tách riêng số page đọc lúc lập kế hoạch (từ catalog + `get_actual_variable_range` của B-tree).

---

### 3.2 Ba thuật toán Join cốt lõi (Nested Loop vs Hash Join vs Merge Join)

Trong lab `20,000` customers × `80,000` orders (`PlannerLabRunner`), ta đo trực tiếp cả 3:

1. **Nested Loop Join:**
   - *Cơ chế:* Quét bảng ngoài (**Outer**), với mỗi dòng lấy khóa join đi tìm ngay trong bảng trong (**Inner**, thường qua `Index Scan`).
   - *Khi nào **Nested Loop tốt hơn Hash Join** (Câu hỏi sâu #2):*
     1. **Tập Outer rất nhỏ** (vài dòng đến vài trăm dòng) và **Inner có Index** trên join key: trong lab `[Join 1]` (`o.id <= 15`), `Nested Loop` chỉ tốn **`48` buffers, `0.04 ms`**! Ngược lại `Hash Join` dù có chạy nhanh vẫn phải đọc toàn bộ bảng customers (`20,000` dòng = `167` pages) để dựng bảng băm trước khi trả được dòng đầu tiên.
     2. **Query có `LIMIT N` nhỏ cần *startup time* thấp:** `Nested Loop` là thuật toán streaming, trả xong dòng thứ 15 là dừng ngay. `Hash Join` là pipeline breaker — bắt buộc dựng xong 100% bảng băm bên build trước khi trả dù chỉ 1 dòng.
     3. **Điều kiện join không phải dấu `=`** (ví dụ `a.created_at BETWEEN b.start_at AND b.end_at`, `<`, `>`): `Hash Join` và `Merge Join` **chỉ hỗ trợ equality (`=`)**, mọi join theo khoảng/bất đẳng thức đều dùng `Nested Loop` (hoặc GiST/range).

2. **Hash Join:**
   - *Cơ chế:* Planner chọn bảng nhỏ hơn (theo estimated rows × width) làm **Build side (`Hash`)** đưa vào RAM (`work_mem`), sau đó quét tuần tự **Probe side** kiểm tra khớp từng bucket băm. Độ phức tạp trung bình $O(N + M)$.
   - *Khi dùng:* Join lượng dòng trung bình đến lớn khi chưa có sẵn thứ tự sắp xếp (lab `[Join 2]`: 80,000 × 20,000 rows → **`Batches: 1, Memory Usage: 24kB`**, `buffers=1,706`, `31.509 ms`).
   - *Rủi ro chí tử:* Nếu `work_mem` quá nhỏ so với thực tế Build side (`[Q5]`: `64kB`), PG chia thành nhiều **Grace Hash Batches (`Batches: 32`)**, ghi cả build và probe partitions xuống temp file trên đĩa → thời gian tăng vọt từ **`22.084 ms` lên `531.965 ms`**!

3. **Merge Join:**
   - *Cơ chế:* Đòi hỏi **cả 2 luồng đầu vào đã sắp xếp tăng dần** theo join key (nhờ quét `Index Scan` hoặc node `Sort`). Dùng 2 con trỏ chạy song song qua 2 stream, tốn cực ít RAM (`O(1)` hoặc bộ đệm nhỏ cho key trùng).
   - *Khi dùng:* Cả 2 bảng đều cực lớn (bảng băm vượt nhiều lần RAM) hoặc bản thân các luồng đã có index sắp sẵn theo join key (`[Join 3]` `ORDER BY c.id LIMIT 500`: `buffers=505`, `0.297 ms`, **chỉ đọc `125` customers và `500` orders rồi dừng**!).

---

### 3.3 Ước lượng `rows` sai 100 lần dẫn đến gì? (Câu hỏi sâu #1)

Mọi phép chọn thuật toán ở trên đều đặt cược vào **`estimated rows`** (tính từ `pg_stats` — xem sâu ở [DB-07](../07-statistics-bad-plans/README.md)). Khi con số dự đoán lệch **100 lần** (ví dụ `est=50` vs `actual=5,000`, hay tệ hơn `est=200` vs `actual=20,000`):

1. **Sai hướng Underestimate (ước lượng quá thấp → thực tế lớn gấp 100×):**
   - **Chọn nhầm `Nested Loop` cho 50,000 dòng:** Planner tưởng chỉ lặp `loops=50`, thực tế chạy `loops=50,000` vào index con → biến query 30 ms thành **15–30 giây** do hàng trăm nghìn lần tra cây B-tree ngẫu nhiên!
   - **Chọn sai bên Build của `Hash Join` và cấp sai số buckets:** Planner đưa nhầm bảng thực tế *to gấp 100 lần* vào `Hash` table → tràn `work_mem`, nổ `Batches: 32..256` tràn xuống ổ đĩa (`temp written/read`).
   - **Bật Parallelism thiếu hoặc không bật:** Tưởng ít dòng nên dùng 1 worker chạy đơn lẻ.
2. **Sai hướng Overestimate (ước lượng quá cao → thực tế ít gấp 100×):**
   - Planner tưởng kết quả tới `100,000` dòng nên **bỏ qua Index Scan + Nested Loop**, chuyển sang `Seq Scan` toàn bảng lớn + `Hash Join` nặng nề cho một truy vấn thực tế chỉ trả về `10` dòng!

Trong lab `[Q4 BEFORE]`, bọc filter qua `WITH picked AS MATERIALIZED (... length(tier) > 2 ...)` khiến `HashAggregate` chỉ ước lượng `rows=200` trong khi thực tế là **`rows=5000` (sai `25×`)**, đẩy CTE ra `temp read=186 written=186` và tăng tổng thời gian lên **`45.514 ms`** so với **`15.521 ms`** (`0` temp spill) khi viết query sargable.

---

## 4. Code minh họa

### 4.1 Đo `EXPLAIN (ANALYZE, BUFFERS)` trong Java 21 + kiểm soát `SET LOCAL` an toàn

Xem đầy đủ ở [`PlannerLab.java`](./lab/src/main/java/com/lab/db/PlannerLab.java) và [`PlannerLabRunner.java`](./lab/src/main/java/com/lab/db/PlannerLabRunner.java):

```java
// Trích PlannerLab.java — bọc EXPLAIN + SET LOCAL trong transaction để KHÔNG rò rỉ work_mem ra connection pool
boolean prevAuto = conn.getAutoCommit();
conn.setAutoCommit(false);
try (Statement st = conn.createStatement()) {
    for (String s : setupSql) { // VD: "SET LOCAL work_mem = '16MB'"
        st.execute(s);
    }
    try (ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + sql)) {
        while (rs.next()) {
            lines.add(rs.getString(1));
        }
    }
    conn.commit(); // SET LOCAL tự hết hiệu lực sau commit -> an toàn tuyệt đối cho HikariCP!
}
```

**Sai vs Đúng khi sửa query Deep Pagination (`Q3` trong lab):**

```sql
-- ❌ SAI: OFFSET 60000 buộc PG đọc & đếm tuần tự 60,020 entries (1,387 buffers, 11.579 ms)
SELECT id, created_at FROM planner_orders
ORDER BY created_at, id OFFSET 60000 LIMIT 20;

-- ✅ ĐÚNG: Keyset Seek tận dụng B-tree (created_at, id) nhảy thẳng tới trang tiếp theo (5 buffers, 0.039 ms!)
SELECT id, created_at FROM planner_orders
WHERE (created_at, id) > (TIMESTAMPTZ '2026-01-01 16:40:00Z', 60000)
ORDER BY created_at, id LIMIT 20;
```

### 4.2 Legacy corner (Java 7 / JBoss / JDBC & Oracle/DB2)

- **Nếu quen `EXPLAIN PLAN FOR ...` trên Oracle hoặc DB2 (`db2exfmt`):** Lưu ý Oracle mặc định cho phép đặt **optimizer hints** (`/*+ USE_HASH(a b) */`) ngay trong SQL. **PostgreSQL core KHÔNG có optimizer hints kiểu comment** (trừ cài extension `pg_hint_plan`); triết lý PG là sửa thống kê (`ANALYZE`, `CREATE STATISTICS`), viết lại SQL sargable hoặc tạo index đúng ([DB-04](../04-index-types/README.md), [DB-05](../05-composite-covering-index/README.md)).
- **Trong Java 7 / JDBC thuần trên JBoss AS 7:** Không bao giờ log hay chạy `EXPLAIN ANALYZE` cho lệnh `INSERT`/`UPDATE`/`DELETE` ở production nếu **không bọc trong `BEGIN; EXPLAIN ANALYZE DELETE ...; ROLLBACK;`**, vì `EXPLAIN ANALYZE` **thực sự thi hành câu DML và sửa dữ liệu thật**!

---

## 5. Quan sát & đo đạc

Chạy bộ 3 Join + 5 Slow Queries trên lab:

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\SlowQueryFixes.java
```

**Bảng tổng hợp số đo thật (PostgreSQL 14.15, 20,000 customers + 80,000 orders):**

| Kịch bản trong lab | Plan BEFORE (`buffers`, `execMs`) | Plan AFTER (`buffers`, `execMs`) | Mức cải thiện thực đo |
| :--- | :--- | :--- | :--- |
| **`[Q1]` `lower(email)`** | `Seq Scan`, `167` bufs, **`8.393 ms`** | `Index Scan (idx_cust_lower_email)`, `3` bufs, **`0.052 ms`** | Giảm **~55.7×** buffers · **~161×** latency |
| **`[Q2]` `status='PAID' ORDER BY DESC LIMIT 20`** | `Seq Scan + Sort (top-N 26kB)`, `1,539` bufs, **`8.046 ms`** | `Index Scan (status, created_at DESC)`, `11` bufs, **`0.060 ms`** | Giảm **~140×** buffers · bỏ hẳn `Sort` |
| **`[Q3]` Deep Pagination `OFFSET 60000`** | `Index Only Scan (rows=60020)`, `1,387` bufs, **`11.579 ms`** | `Keyset (created_at, id) > ...`, `5` bufs, **`0.039 ms`** | Giảm **~277×** buffers · **~297×** latency |
| **`[Q4]` CTE `MATERIALIZED` vs Join trực tiếp** | `HashAggregate (est=200 vs act=5000)`, `1,782` bufs (`temp=186`), **`45.514 ms`** | `Hash Join (est=5000 vs act=5000)`, `1,596` bufs (`temp=0`), **`15.521 ms`** | Xóa sạch `temp spill` · **~2.9×** nhanh hơn |
| **`[Q5]` `work_mem='64kB'` vs `'16MB'`** | `Hash Join (Batches: 32, temp=496)`, `2,202` bufs, **`531.965 ms`** | `Hash Join (Batches: 1, Memory: 1500kB)`, `1,706` bufs, **`22.084 ms`** | Tránh đĩa tạm · **~24×** nhanh hơn |

**Join Algorithms đo riêng ở Part 1:**
- `Nested Loop` (`id <= 15`): `buffers=48`, `execMs=0.040 ms` (`loops=15` trên inner PK index).
- `Hash Join` (`80k × 20k`): `buffers=1,706`, `execMs=31.509 ms`.
- `Merge Join` (`ORDER BY c.id LIMIT 500`, tắt Hash): `buffers=505`, `execMs=0.297 ms`.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn / Thuật toán | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`Nested Loop`** | Startup cực nhanh (`LIMIT`), không tốn RAM dựng bảng băm, hỗ trợ mọi toán tử (`<`, `>`, `BETWEEN`). | Độ phức tạp $O(\text{Outer} \times \log \text{Inner})$; thảm họa nếu Outer lớn. | Outer nhỏ (`< ~vài trăm` rows) và Inner có index trên join key, hoặc cần vài dòng đầu cực nhanh. |
| **`Hash Join`** | Tốc độ trung bình nhanh nhất cho join trung bình/lớn không có sẵn thứ tự ($O(N + M)$). | Tốn RAM (`work_mem`) cho Build side; pipeline breaker (phải hash xong mới trả dòng 1); chỉ dùng với `=`. | Join vừa/lớn trên equality (`=`), bảng Build vừa khít `work_mem`. |
| **`Merge Join`** | Tốn cực ít RAM (`O(1)`), ổn định với bảng hàng trăm GB nếu đã có index sắp sẵn. | Cần cả 2 phía đã Sort (nếu không có index, bước `Sort` rất đắt và tràn `temp`). | Cả 2 input lớn và đã có sẵn thứ tự (Index) hoặc output cần `ORDER BY join_key`. |
| **`EXPLAIN (ANALYZE, BUFFERS)`** | Thấy thực tế `actual time`, `rows`, `loops`, `temp` spill. | **Chạy thật câu SQL** (chịu I/O + giữ lock + ghi dữ liệu nếu là DML). | Audit query đọc, hoặc bọc DML trong `BEGIN ... ROLLBACK` trên môi trường an toàn. |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Chạy `EXPLAIN ANALYZE DELETE FROM ...` mà không bọc transaction `ROLLBACK`** — *Triệu chứng:* Dữ liệu production biến mất ngay sau khi chạy tool debug! *Nguyên nhân:* Có cờ `ANALYZE` thì PostgreSQL **thực sự thực thi plan** để đo `actual time`. *Cách tránh:* Với DML (`INSERT`/`UPDATE`/`DELETE`), luôn bọc trong `BEGIN; EXPLAIN (ANALYZE, BUFFERS) ...; ROLLBACK;` (chú ý trigger/sequence vẫn có tác dụng phụ nếu sequence đã `nextval`!).
2. **Đọc nhầm `actual time` mà quên nhân `loops`** — *Triệu chứng:* Thấy dòng inner `Index Scan (actual time=0.05..0.05 rows=1 loops=120000)` tưởng node đó chỉ tốn `0.05 ms` nên đi sửa chỗ khác. *Nguyên nhân:* `0.05 ms` là trung bình **1 vòng lặp**; `0.05 × 120,000 = 6,000 ms` (`6 giây`) nằm trọn ở chính node đó! *Cách tránh:* Luôn kiểm tra cột `loops` cạnh `actual time`, và đặt con trỏ tìm nguyên nhân ở node có `actual_total × loops` chênh lệch lớn so với node con của nó.
3. **Đo thời gian (`ms`) trên môi trường cache nóng mà bỏ qua `BUFFERS` (`shared` vs `temp`)** — *Triệu chứng:* Query ở staging đọc `85,000` pages từ `shared hit` chỉ mất `40 ms` nên cho qua; lên prod IOPS căng thẳng rơi sang `shared read` tăng vọt thành **`3.5 giây`**. *Nguyên nhân:* RAM cache che giấu độ phình I/O của plan. *Cách tránh:* Tiêu chuẩn vàng khi review query là **`Buffers: shared hit + read + temp written`**, không phải chỉ số `ms` ở lần chạy thứ 2 trên cache nóng.
4. **Đẩy `work_mem` global quá cao (ví dụ `256MB`) để dập `temp spill`** — *Triệu chứng:* Hết `temp read/written` tạm thời, nhưng lúc cao điểm toàn server bị Linux OOM Killer giết quá trình Postgres. *Nguyên nhân:* `work_mem` áp dụng cho **MỖI node `Sort`/`Hash` của MỖI query song song**, không phải mỗi connection! 200 connection × 3 node `Hash` × `256MB` = `150 GB RAM`! *Cách tránh:* Giữ global `work_mem` vừa phải (`8MB–32MB`) và nâng bằng `SET LOCAL work_mem` trong transaction riêng cho job báo cáo.

---

## 8. Liên hệ thực tế công việc

Trong code Java JDBC / Hibernate của bạn tuần này:
- Mở slow query log (`log_min_duration_statement = 200ms` hoặc `pg_stat_statements` sắp xếp theo `shared_blks_read + temp_blks_written`), lấy top 3 câu SQL ngốn buffer nhiều nhất.
- Chạy `EXPLAIN (ANALYZE, BUFFERS)` cho từng câu trên staging có dữ liệu sát prod, đối chiếu từng node:
  - `actual rows` vs `estimated rows` lệch > `10×`? → Sang [DB-07](../07-statistics-bad-plans/README.md) (`ANALYZE` / `CREATE STATISTICS`).
  - `Sort Method: external merge Disk` hoặc `Hash Batches > 1` (`temp written > 0`)? → Cắt bớt cột thừa (`SELECT *`), thêm composite index khớp `ORDER BY`, hoặc nâng `SET LOCAL work_mem`.
  - `OFFSET > 1000`? → Đổi API phân trang sang **Keyset Seek `(created_at, id) < (?, ?)`**.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Không có đáp án ở đây; đáp án nằm trong [solutions.md](./solutions.md).)

1. Phân biệt rõ ý nghĩa của `cost=0.42..3507.70`, `actual time=0.041..0.049`, `rows=3947` vs `rows=20`, `loops=15`, và `Buffers: shared hit / read / temp written`. Khi có `loops=15`, ta có nhân `Buffers` lên `15` lần nữa không?
2. Kể lại cơ chế vận hành của **Nested Loop**, **Hash Join**, và **Merge Join**. Điều kiện nào khiến **`Nested Loop` đánh bại `Hash Join`**, và ngược lại?
3. Giải thích điều gì xảy ra bên trong Executor khi **`estimated rows` bị ước lượng sai nhỏ hơn thực tế 100 lần** trong một phép Join nhiều bảng.
4. Tại sao `OFFSET 60000 LIMIT 20` có `Index Only Scan` vẫn chậm gấp hàng trăm lần so với Keyset Pagination `(created_at, id) > (...) LIMIT 20`?
5. Tại sao đặt `work_mem = '512MB'` ở cấp cluster `postgresql.conf` cực kỳ nguy hiểm ngay cả khi server có 64 GB RAM?

---

## 10. Cheatsheet 1 trang

- **Lệnh soi plan chuẩn:** `EXPLAIN (ANALYZE, BUFFERS, VERBOSE, SETTINGS)` *(bọc `BEGIN ... ROLLBACK` nếu là DML!)*.
- **4 dấu hiệu đỏ ngay lập tức khi đọc Plan:**
  1. `actual rows` lệch `est rows` `> 10×` (dễ chọn sai `Nested Loop` / Build side).
  2. `temp read / temp written > 0` (`Sort external merge Disk` hoặc `Hash Batches > 1`).
  3. `Rows Removed by Filter` lớn gấp nhiều lần `rows` trả ra → thiếu index / predicate không sargable.
  4. `Buffers: shared hit + read` tính bằng hàng nghìn page chỉ để lấy vài chục dòng (`OFFSET` sâu, không dùng covering/composite index).
- **Join nhanh:**
  - Outer nhỏ + Inner index + `LIMIT` → **Nested Loop**.
  - Join lớn chưa sort, vừa `work_mem` → **Hash Join** (`Batches: 1`).
  - Input đã sort sẵn / quá lớn cho Hash RAM → **Merge Join**.

---

## 11. Tài liệu tham khảo

- [PostgreSQL Documentation — Using `EXPLAIN`](https://www.postgresql.org/docs/current/using-explain.html) — đặc tả chi tiết `cost`, `actual`, `loops`, `BUFFERS`, và `Plan Nodes`.
- [PostgreSQL Documentation — Planner/Optimizer](https://www.postgresql.org/docs/current/planner-optimizer.html) — cách planner tính chi phí các loại Scan & Join.
- [The Internals of PostgreSQL — Chapter 3: Query Processing (interdb.jp)](https://www.interdb.jp/pg/pgsql03.html) — giải thích chi tiết thuật toán `Nested Loop`, `Merge Join`, `Hash Join`.
- [Use The Index, Luke — Slow Pagination (`OFFSET` vs Keyset)](https://use-the-index-luke.com/no-offset) — phân tích I/O của deep `OFFSET` vs Seek method.
- Alex Petrov, *Database Internals* (O'Reilly) — Distributed/Storage Query Execution & Join implementations.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
