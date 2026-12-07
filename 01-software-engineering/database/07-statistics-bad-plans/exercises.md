# DB-07 · Bài tập — Statistics & bad plans

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 20' |
| 🟡 L2 — Apply | Soi `pg_stats`, tạo Extended Stats & test Prepared Plans | 3 | 60–90' |
| 🔴 L3 — Deep | Điều tra sự cố production thay đổi plan đột ngột | 1 | 2h |

---

## 🟢 L1 — Recall

### E1. MCV và Histogram trong `pg_stats`
Nếu cột `status` có 4 giá trị (`PAID` 70%, `PENDING` 20%, `FAILED` 9%, `REFUNDED` 1%) và `default_statistics_target = 100`:
1. Giá trị nào nằm trong **`most_common_vals`**?
2. **`histogram_bounds`** lúc này có chứa dữ liệu nào không? Tại sao?

### E2. Vì sao `ANALYZE` xong vẫn đoán sai 2× ở `WHERE country = 'VN' AND city = 'HCMC'`?
Trong lab `[1b]`, ngay sau khi vừa chạy `ANALYZE skewed_events`, Planner vẫn dự đoán `estRows = 12,467` cho thực tế `25,000`. Nếu có thêm cột `currency = 'VND'` (100% đi kèm `'VN'`, chiếm `50%` bảng) thì `ANALYZE` đơn cột sẽ đoán sai bao nhiêu lần cho `WHERE country = 'VN' AND city = 'HCMC' AND currency = 'VND'`?

### E3. Phân biệt 3 tùy chọn trong `CREATE STATISTICS`
Mục đích khác biệt giữa `dependencies`, `ndistinct`, và `mcv` là gì? Nếu câu query hay chạy `SELECT country, city, COUNT(*) FROM users GROUP BY country, city;`, tùy chọn nào quan trọng nhất?

### E4. Cơ chế Custom Plan vs Generic Plan của PostgreSQL
Đúng hay Sai + Giải thích: *"Giống SQL Server, PostgreSQL cache cứng execution plan dựa trên tham số của lần chạy đầu tiên (lần #1), nên nếu lần #1 truyền vào một tenant khổng lồ thì mọi tenant nhỏ chạy sau đó đều phải xài lại plan của tenant khổng lồ đó."*

### E5. Bảng 100 triệu dòng không thấy `autoanalyze` chạy
Tại sao sau khi thêm **5 triệu dòng mới** có dữ liệu hoàn toàn mới (ngày hôm nay) vào bảng `orders` `100 triệu` dòng có bật `autovacuum = on`, nhưng `pg_stat_user_tables.last_autoanalyze` vẫn báo cách đây 2 tuần không chạy?

---

## 🟡 L2 — Apply

### E6. Tái hiện & sửa sai số nhân 3 cột tương quan (`100×` underestimate)
**Bối cảnh:** Trong [`StatisticsBadPlansLab.java`](./lab/src/main/java/com/lab/db/StatisticsBadPlansLab.java), dataset mới chỉ có 2 cột tương quan `(country, city)`.
**Yêu cầu:**
1. Thêm cột `currency TEXT` (cặp cố định `'VN' + 'HCMC' + 'VND'` = 50% rows, `'JP' + 'TYO' + 'JPY'` = 30%, `'KR' + 'SEL' + 'KRW'` = 20% — hoặc thêm bảng thử nghiệm riêng qua `scripts/skew-stats-demo.sql`).
2. Chạy `ANALYZE` (chưa tạo Extended Statistics) rồi `EXPLAIN ANALYZE` câu `WHERE country = 'VN' AND city = 'HCMC' AND currency = 'VND'`: đo độ lệch `estRows` vs `actualRows`.
3. Tạo `CREATE STATISTICS ... (dependencies, ndistinct, mcv) ON country, city, currency FROM ...`, chạy `ANALYZE`, và ghi nhận `estRows` sau sửa.
**Tiêu chí hoàn thành:**
- [ ] Đo được độ lệch trước `CREATE STATISTICS` (~`4×`–`8×` underestimate) và độ chính xác sau `CREATE STATISTICS`
- [ ] Kiểm tra `pg_stats_ext` / `pg_statistic_ext_data` xác nhận thống kê đa biến đã sinh

<details><summary>💡 Hint</summary>

Với 3 cột đều chiếm `50%` và đồng biến, phép nhân độc lập cho ra $0.5 \times 0.5 \times 0.5 = 0.125$ (`12.5%`), trong khi thực tế là **`50%` (sai 4×)**. Nếu bạn chỉnh nhóm phụ tương quan chỉ chiếm **10%** (với `0.1 × 0.1 × 0.1 = 0.1%`, sai tới **100×**!), ví dụ `(country='TH', city='BKK', currency='THB')` chiếm 10% (`5,000` dòng trên `50,000` dòng), Planner sẽ đoán nhầm `0.1^3 = 50` dòng thay vì `5,000` (`100×` underestimate)!
</details>

### E7. Ép `PreparedStatement` kích hoạt Generic Plan trên `skewed_events`
**Bối cảnh:** Trong lab `[2a]` ([StatisticsLabRunner.java](./lab/src/main/java/com/lab/db/StatisticsLabRunner.java)), `pg_prepared_statements` báo `genericPlans=0, customPlans=7` vì `customPlan` cho `tenant=2..7` (`50` dòng) có chi phí nhỏ hơn `genericPlan` uniform (`500` dòng).
**Yêu cầu:**
1. Thử đổi 5 lần đầu tiên thành gọi trực tiếp vào **`tenant_id = 1` (whale tenant `45,000` dòng — `Seq Scan`, cost ~1448)** hoặc chạy với `SET plan_cache_mode = 'force_generic_plan'`, sau đó thực thi lại cho **`tenant_id = 50` (`~50` dòng)**.
2. In ra `pg_prepared_statements` (`generic_plans`, `custom_plans`) và `EXPLAIN (ANALYZE, BUFFERS) EXECUTE ...` cho `tenant_id = 50` để chứng minh hiện tượng **"Generic Plan ép tenant nhỏ đọc chậm"**!
**Tiêu chí hoàn thành:**
- [ ] Chỉ ra bằng output thật trường hợp `generic_plans >= 1` trên `tenant_id = 50`
- [ ] So sánh số `Buffers` và `Execution Time` của `tenant_id = 50` giữa `force_generic_plan` vs `force_custom_plan`

<details><summary>💡 Hint</summary>

Nếu 5 lần đầu chạy `tenant_lookup(1)` (chi phí `Seq Scan ≈ 1448`), trong khi uniform `generic_cost` dựa trên `n_distinct = 101` (`~496` dòng bằng `Bitmap Heap Scan`, cost ~`600`) **nhỏ hơn hẳn `avg(custom_cost = 1448)`** → từ lần thứ 6 (`auto`), PostgreSQL sẽ vui vẻ chuyển sang **Generic Plan (`Bitmap Heap Scan`)**! Hãy đo cả 2 chiều: chiều thứ 2 là tạo bảng có `tenant_id` chỉ có ~`10` distinct values nhưng skew cực mạnh (`80% / 0.1% / ...`) khiến `genericPlan` chọn `Seq Scan` rồi hủy diệt hiệu năng của tenant `0.1%`!
</details>

### E8. Viết trình phân tích ngưỡng `autoanalyze` & MCV Overflow
**Bối cảnh:** Từ [`solutions/StatsAndPreparedPlanInspector.java`](./lab/solutions/StatsAndPreparedPlanInspector.java).
**Yêu cầu:**
1. Viết chương trình nhỏ tính số lượng bản ghi thay đổi tối thiểu để `autovacuum` chạy `ANALYZE` cho bảng kích thước `10K`, `1M`, `50M`, `200M` rows với cấu hình mặc định `scale_factor = 0.1` vs per-table `0.01`.
2. Tính thêm sai số nếu một cột `tenant_id` có `500` tenants phân bố theo phân phối Zipf/skew nhưng `default_statistics_target` vẫn giữ `100` (400 tenants văng khỏi MCV).
**Tiêu chí hoàn thành:**
- [ ] Chạy được bằng JDK 21 (`java ...`)
- [ ] In ra bảng số rõ ràng theo từng quy mô bảng

<details><summary>💡 Hint</summary>

Công thức của PostgreSQL là: `analyze_threshold + analyze_scale_factor * reltuples` (mặc định: `50 + 0.10 * reltuples`). Với bảng `200M` rows, cần tới `20,000,050` dòng insert/update/delete mới chạy `ANALYZE` tự động!
</details>

---

## 🔴 L3 — Deep

### E9. Điều tra sự cố PROD-3109: "Lúc nhanh 5 ms, lúc đứng hình 4 giây dù cùng 1 SQL!"
**Tình huống (Ticket PROD-3109):**
Hệ thống fintech có API `GET /api/transactions?orgId=X&status=PENDING&limit=50` dùng câu SQL qua JDBC `PreparedStatement`:
```sql
SELECT id, amount, created_at
FROM ledger_tx
WHERE org_id = ? AND status = ?
ORDER BY created_at DESC
LIMIT 50;
```
Bảng `ledger_tx` có `30,000,000` rows (~18 GB), index `idx_ledger_org_status_created ON ledger_tx (org_id, status, created_at DESC)` và `idx_ledger_created ON ledger_tx (created_at DESC)`.
- Sáng thứ Tư, 99% `org_id` đều chạy `~4 ms`, nhưng đúng một số khách hàng lớn hoặc sau mỗi lần JDBC connection pool quay vòng mới lại **nhảy lên `3,800 ms`**!
- Khi QA copy SQL điền tham số chạy trên `psql`: chạy hết `3.8 ms` (`Index Scan using idx_ledger_org_status_created`).
- Nhưng trong log `auto_explain` bắt được plan lúc chậm của app:
  ```text
  Limit  (cost=0.56..142.10 rows=50 width=32) (actual time=3812.10..3845.22 rows=50 loops=1)
    Buffers: shared hit=42100 read=198200
    ->  Index Scan Backward using idx_ledger_created on ledger_tx  (cost=0.56..98200.40 rows=34500 width=32)
          Filter: ((org_id = $1) AND (status = $2))
          Rows Removed by Filter: 2480000
  ```

**Yêu cầu:**
1. Giải thích chính xác **tại sao `psql` dùng `idx_ledger_org_status_created` (`4 ms`), còn app Java lúc chậm lại dùng `idx_ledger_created` quét ngược `2,480,000` dòng (`3,845 ms`)** — chú ý sự có mặt của `$1`, `$2` trong log!
2. Đưa ra **≥ 3 giả thuyết** về dữ liệu & thống kê dẫn Planner đến việc chọn `idx_ledger_created` trong trường hợp có `$1, $2` hoặc giá trị `org_id`/`status` đặc biệt, và cách kiểm chứng từng giả thuyết bằng SQL (`pg_stats`, `pg_prepared_statements`, `PREPARE`).
3. Đề xuất **fix triệt để** (vừa ở SQL/Index/Statistics, vừa ở JDBC / `plan_cache_mode`) để 100% mọi `org_id` lẫn mọi lần tái sử dụng `PreparedStatement` không bao giờ rơi lại vào bẫy quét ngược `idx_ledger_created`.

**Tiêu chí hoàn thành:**
- [ ] Giải thích chính xác ký hiệu `$1, $2` (Generic Plan) + cơ chế optimizer đánh giá nhầm `LIMIT 50` trên `idx_ledger_created`
- [ ] Có phân tích Extended Statistics cho `(org_id, status)`
- [ ] Có câu lệnh `ALTER` / `CREATE STATISTICS` / cấu hình pool rõ ràng

<details><summary>💡 Hint</summary>

1. Nhìn `$1` và `$2`: Đây chính là **Generic Plan** của `PreparedStatement` sau lần thực thi thứ 5!
2. Tại sao Generic Plan nghĩ quét ngược `idx_ledger_created` rẻ (`cost=142.10` cho `LIMIT 50`)? Vì không biết `$1, $2` cụ thể, nó ước lượng đồng đều `org_id` (`1 / n_distinct`), giả sử khoảng `34,500` dòng match trên `30M` rows (`~1/870`), nên nghĩ chỉ cần đọc ngược `~870 × 50 ≈ 43,500` dòng mới nhất là đủ `LIMIT 50`, rẻ hơn cost tra composite index giả định! Thực tế `org_id` đó rất nhỏ (ít xuất hiện ở cuối bảng), khiến PG phải lội ngược **2.48 triệu dòng** mới gom đủ 50 dòng!
3. Ngoài Generic Plan, nếu `org_id` và `status` tương quan mạnh (VD: org lớn có 99.9% `'SETTLED'`, chỉ 0.01% `'PENDING'`), thiếu `CREATE STATISTICS (mcv, dependencies)` cũng lừa cả Custom Plan quét nhầm `idx_ledger_created`!
</details>
