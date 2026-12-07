---
id: DB-07
title: "Statistics & bad plans"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-06]
related_lessons: []
related_existing: []
last_updated: 2026-11-28
---

# DB-07 · Statistics & bad plans

> **TL;DR** — Planner PostgreSQL không tự nhìn thấy dữ liệu thật trên đĩa; nó mù hoàn toàn nếu **`pg_stats` (`pg_statistic`) bị cũ hoặc không nắm được mối tương quan giữa các cột**. Sau một đợt bulk load lệch dữ liệu (`skew`), thiếu `ANALYZE` làm Planner ước lượng `1` dòng thay vì `25,000` (`25,000×` underestimate!); ngay cả khi đã `ANALYZE`, giả sử độc lập cột đơn vẫn đoán sai 2× cho `country='VN' AND city='HCMC'` cho tới khi bạn tạo **`CREATE STATISTICS`** (`dependencies, mcv`). Ngoài ra, `PreparedStatement` dùng **5 custom plans trước khi cân nhắc generic plan** — một con dao hai lưỡi trên bảng có skew nặng nếu bạn không hiểu `plan_cache_mode`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-06](../06-explain-analyze-planner/README.md) |

**Phạm vi bắt buộc**
- ANALYZE, pg_stats, histogram, MCV
- extended statistics cho cột tương quan
- plan thay đổi đột ngột trên prod
- parameter sniffing/generic plan

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Query nhanh trên dev chậm 100× trên prod: 5 giả thuyết?
- Prepared statement có thể chọn plan tệ khi nào?

**Ý tưởng lab / demo**
- Tạo dữ liệu lệch (skew), quan sát plan đổi sau ANALYZE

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

Thứ Hai mọi thứ chạy `12 ms`. Sáng thứ Ba khách hàng doanh nghiệp lớn (`whale tenant`) chạy chiến dịch import `500,000` dòng hoặc một endpoint `PreparedStatement` bỗng nhiên chậm vọt từ **`15 ms` lên `2,400 ms`** dù **không ai deploy dòng code nào**.

Vì sao plan trên database thay đổi đột ngột mà code không đổi?
- Dữ liệu thật phát sinh **skew** hoặc **cột tương quan** vượt qua ngưỡng thống kê mặc định (`default_statistics_target = 100`), khiến `ANALYZE` dự đoán sai `100×–25,000×` (trong lab: `estRows=1` vs `actualRows=25,000`).
- `autovacuum` (tức `autoanalyze`) chưa kịp chạy vì ngưỡng mặc định `autovacuum_analyze_scale_factor = 0.1` (`10%`) quá lớn trên bảng hàng chục triệu dòng.
- Hoặc JDBC `PreparedStatement` sau **5 lần chạy đầu tiên** cân nhắc chuyển từ **Custom Plan** sang **Generic Plan** (tương tự *parameter sniffing* nhưng theo cơ chế riêng của PostgreSQL!).

---

## 2. Mô hình tư duy (mental model)

Hãy coi Planner giống **phi công lái máy bay bằng bản đồ radar (`pg_stats`), không nhìn ra cửa sổ trực tiếp**.
- Lệnh `ANALYZE` là chiếc máy bay trinh sát bay lấy mẫu ngẫu nhiên (mặc định ~`30,000` dòng với `default_statistics_target = 100`) để vẽ 3 thứ lên radar: **MCV** (*những giá trị phổ biến nhất*), **Histogram** (*các khoảng chia đều tần suất của phần còn lại*), và **Correlation** (*độ thẳng hàng giữa giá trị cột và thứ tự trang vật lý*).
- Mặc định radar này **vẽ từng cột riêng lẻ như các hòn đảo tách rời**. Nếu `50%` dòng ở `'VN'` và `50%` ở `'HCMC'`, radar tự nhân $0.5 \times 0.5 = 0.25$ dù thực tế 100% người `'HCMC'` đều ở `'VN'` (`50%`)! Chỉ `CREATE STATISTICS` mới vẽ được bản đồ kết hợp 2 cột.

**Chỗ ẩn dụ không còn đúng:**
1. **`ANALYZE` KHÔNG đọc toàn bảng:** Nó lấy mẫu thống kê (`300 × default_statistics_target` rows). Nếu bảng có `500` tenant mà bạn chỉ giữ `100` slot MCV, 400 tenant ít gặp hơn bị gộp chung vào một công thức bình quân đồng đều!
2. **PostgreSQL lấy *cận biên* B-tree ngay lúc lập kế hoạch (`get_actual_variable_range`):** Cho các điều kiện vượt ngoài giá trị max/min trong histogram (ví dụ dòng vừa `INSERT` vài giây trước cho `created_at > NOW() - interval '5 minutes'`), PG có thể ngó nhanh vào mép index thật, nhưng với tương quan giá trị hay `tenant_id` ở giữa bảng thì vẫn hoàn toàn phụ thuộc `pg_stats`.

```mermaid
flowchart TB
    Exec["Thực thi SQL qua JDBC PreparedStatement"] --> ServerPrep{"Đã đạt prepareThreshold để thành Named Prepared Statement?"}
    ServerPrep -- "Chưa (client-side bind / literal)" --> Custom["Tạo Custom Plan mới theo giá trị bind thật"]
    ServerPrep -- "Đã PREPARE trên server" --> Count{"Số lần thực thi < 5?"}
    Count -- "Lần 1..5" --> CustomRec["Chạy Custom Plan (dùng MCV/Histogram của $1 thật) + lưu avg(custom_cost)"]
    Count -- "Từ lần 6 trở đi (auto)" --> Compare{"avg(custom_cost) >= generic_cost (giả sử phân bố đều)?"}
    Compare -- "Đúng (generic rẻ hơn/bằng)" --> Generic["Dùng Generic Plan cached -> có thể CHẾT với whale tenant!"]
    Compare -- "Sai (custom rẻ hơn hẳn)" --> KeepCustom["Tiếp tục dùng Custom Plan (an toàn hơn, nhưng tốn CPU plan)"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 `ANALYZE`, `pg_stats`, Histogram & MCV

Khi chạy `ANALYZE table` (hoặc `autovacuum` worker tự kích hoạt khi số tuple thay đổi đạt `autovacuum_analyze_threshold + autovacuum_analyze_scale_factor * reltuples`, mặc định `50 + 0.10 * reltuples`), PostgreSQL điền số liệu vào `pg_statistic` (xem qua view thân thiện **`pg_stats`**):

- **`null_frac`:** Tỷ lệ giá trị `NULL` (quan trọng với `IS NULL` / `IS NOT NULL`).
- **`avg_width`:** Chiều rộng trung bình bytes (tính bộ nhớ `Hash` / `Sort`).
- **`n_distinct`:** Số giá trị phân biệt ước lượng (`> 0`: số tuyệt đối; `< 0`: tỷ lệ phần trăm của tổng dòng, VD `-1.0` = cột unique hoàn toàn).
- **`most_common_vals` (MCV) & `most_common_freqs` (MCF):** Mảng lưu tối đa `default_statistics_target` (`100`) giá trị xuất hiện nhiều nhất kèm xác suất. Trong lab: `country[n_distinct=4, mcv=VN,JP,KR,SG]`, `tenant_id[n_distinct=101, mcv=1,6,22,84]`.
- **`histogram_bounds`:** Chia *phần giá trị không nằm trong MCV* thành `100` bucket có số lượng dòng bằng nhau (*equi-depth histogram*), dùng ước lượng truy vấn khoảng (`>`, `<`, `BETWEEN`).
- **`correlation`:** Độ tương quan vật lý (`-1.0` đến `+1.0`) quyết định chi phí random I/O của `Index Scan` ([DB-03](../03-btree-index-internals/README.md)).

**Chuyện gì xảy ra khi chưa kịp `ANALYZE`?** Trong lab `[1a]`, sau khi seed 100 dòng (`ANALYZE` xong) rồi bulk load thêm `50,000` dòng lệch dữ liệu mà **không chạy `ANALYZE`**: PG vẫn dùng thống kê cũ 100 dòng (`'VN'` chưa từng tồn tại!), dẫn tới **`estRows=1` vs `actualRows=25,000`** (`25,000×` underestimate) và chọn nhầm `Index Scan`!

---

### 3.2 Extended Statistics cho cột tương quan (`CREATE STATISTICS`)

Mặc định, `pg_stats` giả sử các cột **độc lập thống kê** với nhau:
$$P(A \land B) = P(A) \times P(B)$$

Trong lab `[1b]` (sau `ANALYZE` đầy đủ trên `50,100` rows), bảng có `25,000` dòng `country='VN'` (`~50%`) và `25,000` dòng `city='HCMC'` (`~50%`) — luôn đi cặp với nhau! Vì tính độc lập giả định, PG nhân $0.5 \times 0.5 = 0.25$ → dự đoán **`estRows=12,467`** thay vì **`25,000`** thật (lệch 2× — với 3–4 cột tương quan, sai số nhân lên thành `8×`, `64×`, hoặc `1,000×`!).

Từ **PostgreSQL 10+ / 12+**, `CREATE STATISTICS` giải quyết dứt điểm với 3 loại (cần chạy `ANALYZE` sau khi tạo):
1. **`dependencies`:** Đo phụ thuộc hàm $P(\text{city} \mid \text{country})$ (PG 10+).
2. **`ndistinct`:** Tính chính xác số cặp giá trị phân biệt cho `GROUP BY col1, col2` (PG 10+).
3. **`mcv`:** Lưu danh sách các tổ hợp `(col1, col2)` phổ biến nhất kèm tần suất thực tế (PG 12+).

Kết quả trong lab `[1c]` sau `CREATE STATISTICS st_country_city (dependencies, mcv) ON country, city FROM skewed_events; ANALYZE skewed_events;`:
**`estRows=25,112` vs `actualRows=25,000`** (sai số co từ ~50% xuống còn **`< 0.5%`**!).

---

### 3.3 Query nhanh trên dev, chậm 100× trên prod — 5 giả thuyết (Câu hỏi sâu #1)

Khi một câu SQL chạy `< 10 ms` ở dev/staging nhưng vọt lên `1–10 giây` ở production:
1. **Dữ liệu bị lệch (Data Skew) & tương quan cột:** Dev sinh dữ liệu ngẫu nhiên đều hoặc ít dòng; Prod có `whale tenant` chiếm 80–90% bảng hoặc các cặp cột tương quan chặt (`country/city`, `status/archived_at`), làm Planner tính sai rows `100×` → chọn nhầm `Nested Loop` thay vì `Hash Join` (hoặc ngược lại).
2. **Thống kê `pg_stats` bị stale (hoặc `default_statistics_target` quá nhỏ):** Dev vừa seed xong chạy tay `ANALYZE`; Prod có `autovacuum_analyze_scale_factor = 0.1` trên bảng 100M dòng (chờ 10 triệu biến động mới `ANALYZE`), hoặc mới xóa/tạo partition hàng loạt chưa `ANALYZE` lại.
3. **Bloat & Cache hit ratio / Độ sâu dữ liệu khác biệt:** Dev 10,000 dòng nằm gọn trong `shared_buffers` (`0 read`, không có dead tuple); Prod 100M dòng kèm bloat 5x ([DB-09](../09-vacuum-bloat/README.md)) tràn khỏi RAM, mỗi lần `Heap Fetch` hoặc `Bitmap` trở thành `shared read` vật lý trên đĩa!
4. **Cơ chế Generic Plan của `PreparedStatement` (`pgjdbc` / ORM):** Test từng câu ở `psql` (literal) luôn dùng Custom Plan; App chạy qua connection pool lâu dài với `PreparedStatement` vượt ngưỡng chuẩn bị server-side → nhảy sang Generic Plan sai cho tham số cực đoan.
5. **Tham số môi trường & `work_mem` / `random_page_cost` / Lock contention:** Prod đồng thời nhiều query khiến `Sort`/`Hash` tràn `work_mem` (`Batches > 1`), hoặc có `idle in transaction` / row lock contention không hề xuất hiện ở máy dev 1 người dùng.

---

### 3.4 Parameter Sniffing / Generic Plan ở `PreparedStatement` (Câu hỏi sâu #2)

Khác với SQL Server/Oracle hay dùng *parameter sniffing* (cache cứng plan của **lần gọi #1**), **PostgreSQL 12+** dùng cơ chế **5 Custom + Cost Check**:
- Khi một câu SQL được `PREPARE` trên server (lưu ý: `pgjdbc` mặc định chỉ `PREPARE` lên server ở **lần gọi thứ 5** trên cùng một `Connection` qua thuộc tính `prepareThreshold = 5`!):
  - **5 lần thực thi đầu tiên:** PG dựng **Custom Plan** mới hoàn toàn dựa trên **giá trị tham số thật `$1`** (nhìn vào `MCV` & `Histogram`) và cộng dồn chi phí lập kế hoạch + thực thi (`planning_cost + exec_cost`).
  - **Từ lần thứ 6 trở đi (`plan_cache_mode = 'auto'` mặc định):** PG thử dựng **Generic Plan** (không biết giá trị `$1`, giả sử mọi giá trị đều đồng đều `1 / n_distinct`) **không mất thời gian lập kế hoạch về sau**. Nếu `generic_cost <= avg(5_custom_costs)` (tính cả chi phí planning), PG chuyển vĩnh viễn sang **Generic Plan**!

**Khi nào Prepared Statement chọn plan tệ?**
- **Kịch bản A (Phổ biến nhất ở multi-tenant):** `tenant_id` có 100 khách nhỏ (mỗi khách `10` dòng, nhưng tổng 5 khách đầu không thuộc MCV hoặc chi phí custom ≈ generic) → sau lần 5 PG chuyển sang Generic Plan (ví dụ giả sử đều `50,000 / 100 = 500` dòng = chọn `Bitmap Heap Scan` / `Index Scan`), rồi tới lượt **`whale tenant` chiếm 90% bảng** (`45,000` dòng) chạy **Generic Plan đó** → thực hiện 45,000 bước nhảy Index/Bitmap chậm gấp bội `Seq Scan`!
- **Kịch bản B (Ngược lại):** 5 lần đầu tiên gặp toàn giá trị tầm trung/lớn nên `avg(custom_cost)` cao → PG chọn Generic Plan `Seq Scan`, sau đó mọi khách hàng tí hon (`5` dòng) đều bị dính **`Seq Scan` toàn bảng 100 triệu dòng**!
- *(Lưu ý từ lab thực tế `[2a]..[2c]`)*: Trong dataset của lab (`tenant_id = 1` chiếm `90%`, `tenant 2..7` chỉ ~`50` dòng), khi test 7 lần với `prepareThreshold=1`, **`pg_prepared_statements` ghi nhận `customPlans=7, genericPlans=0`** vì custom cost cho `tenant 50` (Index Scan ~1–5 trang) rẻ hơn hẳn so với uniform generic cost (`50,100 / 101 ≈ 500` dòng) nên `auto` tự bảo vệ giữ lại `Custom Plan`! Nhưng nếu `plan_cache_mode = 'force_generic_plan'` (hoặc khi 5 lần đầu rơi vào phân bố bất lợi), thảm họa lập tức xảy ra.

---

## 4. Code minh họa

### 4.1 Quan sát `pg_stats`, `CREATE STATISTICS` và `pg_prepared_statements` trong Java 21

Trích từ [`StatisticsBadPlansLab.java`](./lab/src/main/java/com/lab/db/StatisticsBadPlansLab.java):

```java
// Trích StatisticsBadPlansLab.java — bật server-side PREPARE ngay từ lần 1 để kiểm tra generic_plans/custom_plans
try (PreparedStatement ps = conn.prepareStatement("SELECT id, payload FROM skewed_events WHERE tenant_id = ?")) {
    ps.unwrap(PGStatement.class).setPrepareThreshold(1);
    for (int tenantId : tenantSequence) {
        ps.setInt(1, tenantId);
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) { /* consume */ }
        }
    }
}
```

**Sai vs Đúng khi xử lý bảng có skew và nhiều cột tương quan:**

```sql
-- ❌ SAI: Chỉ giữ mặc định default_statistics_target = 100 và không tạo extended stats cho cặp cột phụ thuộc
-- PostgreSQL tự nhân P(country) * P(city) -> sai lệch gấp nhiều lần -> chọn sai thuật toán Join!
SELECT id, payload FROM skewed_events WHERE country = 'VN' AND city = 'HCMC';

-- ✅ ĐÚNG: Tạo Extended Statistics (dependencies + MCV) và đặt statistics target cao hơn cho cột skew
CREATE STATISTICS st_country_city (dependencies, mcv) ON country, city FROM skewed_events;
ALTER TABLE skewed_events ALTER COLUMN tenant_id SET STATISTICS 500;
ANALYZE skewed_events;

-- ✅ ĐÚNG (khi cần ép plan custom cho query multi-tenant cực lệch): dùng transaction-scoped plan_cache_mode
BEGIN;
SET LOCAL plan_cache_mode = 'force_custom_plan';
EXECUTE tenant_lookup(1);
COMMIT;
```

### 4.2 Legacy corner (Java 7 / JBoss / JDBC)

- **Driver `postgresql` (PGJDBC) & `prepareThreshold`:** Ngay cả trên hệ thống Java 7 + JDBC thuần trên JBoss AS 7, khi `Connection` được tái sử dụng lâu dài trong pool, cùng một câu `PreparedStatement` vượt ngưỡng `prepareThreshold` (mặc định = `5`) sẽ kích hoạt server-side named statement (`Parse / Bind / Execute`). Nếu toàn bộ app bị **PgBouncer Transaction Pooling**, hãy cấu hình `prepareThreshold=0` trên JDBC URL nếu gặp lỗi duplicate/unknown prepared statement (`prepared statement "S_1" does not exist`) — đồng thời điều đó vô hiệu hóa luôn Generic Plan của server (giảm luôn rủi ro Kịch bản B ở §3.4!).
- **Không dùng Oracle Hints trong Postgres:** Code DAO/SQL cũ chuyển từ Oracle sang thường bỏ sót comment `/*+ INDEX(...) */` — PostgreSQL coi đó là **comment vô nghĩa**; giải pháp duy nhất bền vững là thống kê đúng + index đúng.

---

## 5. Quan sát & đo đạc

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\StatsAndPreparedPlanInspector.java
```

**Output thực đo ghi nhận từ `StatisticsLabRunner` (PostgreSQL 14.15, 50,100 rows):**

```text
[1a] BEFORE ANALYZE (50,100 rows present, pg_stats still thinks 100 rows!):
  estRows=1 vs actualRows=25000 | root=Index Scan using idx_skew_city on skewed_events (cost=0.29..4.31 rows=1)

[pg_stats after ANALYZE]
  city[n_distinct=4, mcv=HCMC,TYO,SEL,SIN] country[n_distinct=4, mcv=VN,JP,KR,SG] tenant_id[n_distinct=101, mcv=1,6,22,84]

[1b] AFTER ANALYZE (independence assumption multiplies P(VN) * P(HCMC)):
  estRows=12467 vs actualRows=25000 | root=Bitmap Heap Scan on skewed_events (cost=278.85..1475.73 rows=12467)

[1c] AFTER CREATE STATISTICS (dependencies, mcv) + ANALYZE:
  estRows=25112 vs actualRows=25000 | root=Bitmap Heap Scan on skewed_events (cost=282.91..1481.59 rows=25112)

[2a] pg_prepared_statements (plan_cache_mode=auto after 7 calls):
  [PreparedPlanStats[name=S_1, genericPlans=0, customPlans=7]]
```

- Sai số `estRows`: **`1` (`25,000×` underestimate!)** → `ANALYZE`: **`12,467` (`2×` underestimate)** → `CREATE STATISTICS (dependencies, mcv)`: **`25,112` (chính xác `99.55%` so với `25,000` thực tế!)**.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cơ chế / Tham số | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`CREATE STATISTICS`** (`dependencies`, `mcv`) | Sửa triệt để sai số nhân chéo cột tương quan (`country/city`, `status/type`). | Tốn thêm chút CPU/RAM lúc chạy `ANALYZE` và dung lượng catalog nhỏ trong `pg_statistic_ext`. | Các cột thường xuyên xuất hiện chung trong `WHERE ... AND ...` hoặc `GROUP BY a, b`. |
| **`ALTER TABLE ... SET STATISTICS 500..1000`** | Mở rộng MCV + Histogram từ 100 lên 500–1,000 mẫu cho cột có skew / nhiều tenant. | `ANALYZE` đọc mẫu lớn hơn (tăng thời gian `ANALYZE` & thời gian Planning vài chục µs). | Chỉ bật trên **từng cột thực sự có skew/nhiều tenant**, không tăng toàn database. |
| **`plan_cache_mode = force_custom_plan`** | Luôn dùng giá trị thật trong MCV/Histogram cho mọi query. | Tốn thêm ~`0.05–0.3 ms` CPU lập kế hoạch ở mỗi lần gọi (đáng chú ý ở query OLTP 50,000 QPS siêu nhỏ). | Query multi-tenant có `whale tenant` lệch dữ liệu nặng hoặc partial index kén tham số. |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Sau migration/bulk load hàng triệu dòng nhưng không chạy `ANALYZE` bằng tay** — *Triệu chứng:* Cron vừa nạp 2 triệu dòng xong, API phụ thuộc bảng đó sập ngay trong 5–10 phút đầu dù `autovacuum` đang bật. *Nguyên nhân:* `autovacuum` worker kiểm tra theo chu kỳ (`autovacuum_naptime = 1min`), thậm chí bảng mới `CREATE TABLE ... INSERT` hay bị `Nested Loop` chạy loạn trước khi autoanalyze kịp kết thúc. *Cách tránh:* Luôn kết thúc mọi ETL/bulk script bằng lệnh **`ANALYZE <table_name>;`** tường minh.
2. **Đếm sai khi dùng `default_statistics_target = 100` cho bảng 5,000 tenants** — *Triệu chứng:* Top 100 tenants nằm trong MCV chạy cực nhanh, 4,900 tenants còn lại bị Planner ước lượng đồng đều hoặc lệch nặng, thỉnh thoảng chọn sai Join. *Nguyên nhân:* MCV mặc định chỉ chứa 100 phần tử (`default_statistics_target = 100`). *Cách tránh:* Tăng riêng `ALTER TABLE events ALTER COLUMN tenant_id SET STATISTICS 1000;` (tối đa `10000`) rồi `ANALYZE`.
3. **Đụng bẫy Generic Plan khi test câu query ở `psql` thấy nhanh mà app Java chậm** — *Triệu chứng:* Copy đúng câu query từ app dán vào `psql` chạy hết `2 ms`; app dùng `PreparedStatement` qua pool chạy tới phút thứ 5 tự nhiên chậm vọt lên `1,500 ms`. *Nguyên nhân:* Ở `psql` bạn gõ literal hoặc dưới 5 lần nên chạy Custom Plan; ở app Java qua JDBC pool, `prepareThreshold = 5` chuyển sang server-side `PREPARE` và đến lần thứ 6+ bị rơi sang Generic Plan. *Cách tránh:* Tái hiện trên `psql` đúng bằng **`PREPARE ... AS ...; EXECUTE ...;`** 6 lần, hoặc soi **`SELECT name, generic_plans, custom_plans FROM pg_prepared_statements;`**.

---

## 8. Liên hệ thực tế công việc

Việc cụ thể làm ngay tuần này với hệ thống Java/JDBC của bạn:
- Kiểm tra lịch sử `ANALYZE` trên bảng nóng:
  `SELECT relname, n_live_tup, n_mod_since_analyze, last_analyze, last_autoanalyze FROM pg_stat_user_tables ORDER BY n_mod_since_analyze DESC LIMIT 10;`
- Soi các cột nghi ngờ bị skew bằng:
  `SELECT tablename, attname, n_distinct, correlation, most_common_vals::text FROM pg_stats WHERE schemaname = 'public' AND tablename = '<table_name>';`
- Nếu thấy app chậm bất thường ở các câu query có **≥ 2 điều kiện `AND` trên cột liên quan nhau** (`province_id + district_id`, `brand + model`), hãy chạy thử `EXPLAIN ANALYZE` xem `est rows` và `actual rows` có lệch > 5× không — nếu có, tạo ngay `CREATE STATISTICS ... (dependencies, mcv)`.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Không có đáp án ở đây; đáp án nằm trong [solutions.md](./solutions.md).)

1. Trong `pg_stats`, phân biệt `most_common_vals` (MCV) và `histogram_bounds`. Một giá trị đã nằm trong MCV thì có nằm trong `histogram_bounds` nữa không?
2. Tại sao sau khi chạy `ANALYZE` đầy đủ trên bảng `50,100` rows mà câu `WHERE country = 'VN' AND city = 'HCMC'` vẫn ước lượng sai ~50% (`12,467` thay vì `25,000`), và `CREATE STATISTICS` giải quyết thế nào?
3. Nêu đầy đủ **5 giả thuyết** khi một query chạy rất nhanh trên dev nhưng **chậm 100× trên production**.
4. Mô tả quy tắc **5 lần custom plan + chuyển generic plan** của `PreparedStatement` trong PostgreSQL. Trong trường hợp nào chính quy tắc này tạo ra một **plan tệ hại** trên bảng multi-tenant?
5. Ở lớp JDBC (`pgjdbc`), thuộc tính `prepareThreshold` ảnh hưởng gì tới vòng đời của Generic Plan trên server PostgreSQL?

---

## 10. Cheatsheet 1 trang

- **Thống kê cột đơn (`pg_stats`):**
  - `MCV + MCF` (tối đa `default_statistics_target` = `100` giá trị phổ biến nhất).
  - `Histogram` (chia phần **ngoài MCV** thành các bucket equi-depth).
  - Ngưỡng `autoanalyze` mặc định: `50 + 0.10 * reltuples` dòng thay đổi (`INSERT`/`UPDATE`/`DELETE`).
- **Tương quan đa cột:**
  - `CREATE STATISTICS s (dependencies, ndistinct, mcv) ON col1, col2 FROM tbl; ANALYZE tbl;`
- **Prepared Statement Plan Cache (PG 12+):**
  - `pgjdbc` `prepareThreshold` mặc định = `5` → server `PREPARE`.
  - 5 lần đầu: **Custom Plan**. Lần 6+: chuyển **Generic Plan** nếu `generic_cost <= avg(5 custom costs)`.
  - Fix khẩn cấp nếu kẹt Generic Plan xấu: `plan_cache_mode = 'force_custom_plan'` (ưu tiên `SET LOCAL` hoặc `prepareThreshold=0`).

---

## 11. Tài liệu tham khảo

- [PostgreSQL Documentation — Row Estimation Examples & `pg_stats`](https://www.postgresql.org/docs/current/row-estimation-examples.html) — công thức Planner dùng `MCV`, `Histogram`, và `n_distinct`.
- [PostgreSQL Documentation — Multivariate Statistics & `CREATE STATISTICS`](https://www.postgresql.org/docs/current/planner-stats.html#PLANNER-STATS-EXTENDED) — chi tiết `dependencies`, `ndistinct`, `mcv`.
- [PostgreSQL Documentation — `PREPARE` & `plan_cache_mode`](https://www.postgresql.org/docs/current/sql-prepare.html) — thuật toán chọn Custom vs Generic Plan.
- [The Internals of PostgreSQL — Query Processing & Cost Estimation (interdb.jp)](https://www.interdb.jp/pg/pgsql03.html) — phân tích thống kê `pg_statistic`.
- [pgjdbc Documentation — Server Prepared Statements (`prepareThreshold`)](https://jdbc.postgresql.org/documentation/server-prepare/) — tương tác giữa JDBC client và `pg_prepared_statements`.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
