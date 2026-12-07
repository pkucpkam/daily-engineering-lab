# DB-07 · Đáp án — Statistics & bad plans

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Cả 4 giá trị (`PAID`, `PENDING`, `FAILED`, `REFUNDED`) đều nằm trong **`most_common_vals`** (MCV) vì cột chỉ có 4 giá trị phân biệt `<= 100` (`default_statistics_target`).
2. **`histogram_bounds` sẽ là `NULL` (trống)**!
   - **Giải thích:** Trong PostgreSQL, `histogram_bounds` chỉ chứa phân bố của các giá trị **không nằm trong MCV** (*"values other than MCVs"*). Vì toàn bộ 100% giá trị của cột đã nằm gọn trong MCV, không còn giá trị thừa nào để đưa vào Histogram nữa.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:** Với 3 cột đều có tần suất đơn lẻ `50%` (`0.5`) và luôn đi cùng nhau, `ANALYZE` đơn cột sẽ ước lượng:
$$P = 0.5 \times 0.5 \times 0.5 = 0.125 = 12.5\% \text{ (~6,262 dòng)}$$
trong khi thực tế là **`50%` (`25,000` dòng) → ước lượng sai thấp hơn thực tế `4×`!** (Nếu mỗi giá trị đơn lẻ chỉ chiếm `10%`, sai số sẽ phình thành $0.1 / 0.1^3 = 100\times$!).

**Vì sao sai:** Nếu bạn không tạo `CREATE STATISTICS`, mỗi điều kiện `AND` thêm vào trên một nhóm thuộc tính phụ thuộc sẽ tiếp tục nhân thêm một hệ số xác suất $< 1$, làm `estRows` tụt theo cấp số nhân cho tới khi chạm đáy `rows = 1`!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **`dependencies`:** Đo độ phụ thuộc chức năng giữa các cột (biết được nếu biết `col1` thì thu hẹp được xác suất chọn `col2`) → phục vụ điều kiện `WHERE col1 = X AND col2 = Y`.
- **`ndistinct`:** Lưu số lượng tổ hợp giá trị phân biệt thực tế của nhóm cột (VD `(country, city)` chỉ có `4` cặp thay vì `4 × 4 = 16` cặp) → **đây là tùy chọn quan trọng nhất cho `GROUP BY country, city`**, giúp cấp đúng bucket cho `HashAggregate`!
- **`mcv`:** Lưu trực tiếp bảng danh sách các cặp `(col1, col2)` phổ biến nhất kèm tần suất chính xác (rất mạnh khi một số cặp cực kỳ skew trong khi các cặp khác không phụ thuộc đều).
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:** **Sai.**

**Giải thích:**
- PostgreSQL **không cache cứng plan của lần chạy #1** như mô hình parameter sniffing cổ điển của SQL Server.
- Trên server-side `PreparedStatement` (sau ngưỡng `prepareThreshold` của client), PostgreSQL tạo **Custom Plan mới cho 5 lần chạy đầu tiên** (mỗi lần gắn đúng giá trị tham số `$1` thật).
- Bắt đầu từ **lần thứ 6** (`plan_cache_mode = auto`), PG mới tính **Generic Plan** và chỉ chuyển sang xài Generic Plan nếu `generic_cost <= avg(5 custom costs)`.
- Tuy nhiên, PG vẫn có thể chọn nhầm **Generic Plan xấu** nếu 5 lần đầu rơi vào tham số đắt (hoặc `generic_cost` giả định phân phối đồng đều trông rẻ hơn thực tế của một `whale tenant` hay tham số hiếm).
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:** **Chưa chạm tới ngưỡng `autovacuum_analyze_threshold + autovacuum_analyze_scale_factor * reltuples`!**

**Giải thích:**
- Mặc định `autovacuum_analyze_scale_factor = 0.1` (`10%`), `autovacuum_analyze_threshold = 50`.
- Trên bảng `100,000,000` dòng, `autoanalyze` chỉ tự động chạy sau khi có **`50 + 0.1 × 100,000,000 = 10,000,050` dòng bị thêm/sửa/xóa**!
- Mới nạp `5,000,000` dòng (`5%`) thì `n_mod_since_analyze` mới bằng một nửa ngưỡng kích hoạt → thống kê cho dữ liệu ngày hôm nay vẫn trống trơn cho tới khi bạn chạy tay `ANALYZE orders;` hoặc hạ `autovacuum_analyze_scale_factor` xuống `0.01` (`1%`) hay `0.005` (`0.5%`).
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```sql
ALTER TABLE skewed_events ADD COLUMN IF NOT EXISTS currency TEXT;
UPDATE skewed_events
SET currency = CASE country WHEN 'VN' THEN 'VND' WHEN 'JP' THEN 'JPY' WHEN 'KR' THEN 'KRW' ELSE 'SGD' END;

ANALYZE skewed_events;
-- Trước CREATE STATISTICS: 0.5 * 0.5 * 0.5 ≈ 12.5% (~6,262 rows) vs 25,000 rows thực (~4x underestimate!)
EXPLAIN ANALYZE SELECT id FROM skewed_events WHERE country = 'VN' AND city = 'HCMC' AND currency = 'VND';

CREATE STATISTICS st_geo_currency (dependencies, ndistinct, mcv)
ON country, city, currency FROM skewed_events;
ANALYZE skewed_events;

-- Sau CREATE STATISTICS: estRows hội tụ về ~25,000 rows!
EXPLAIN ANALYZE SELECT id FROM skewed_events WHERE country = 'VN' AND city = 'HCMC' AND currency = 'VND';
```
*(Nếu tạo thêm nhóm 10% `'TH'/'BKK'/'THB'`, trước khi có `CREATE STATISTICS` phép nhân $0.1^3 = 0.001$ chỉ dự đoán `50` dòng cho `5,000` dòng thật = sai `100×`.)*
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Nếu gọi 5 lần đầu với **whale `tenant_id = 1`** (`avg(custom_cost) = ~1448`, dùng `Seq Scan`), rồi lần 6–7 gọi `tenant_id = 50` (hoặc ép `SET plan_cache_mode = 'force_generic_plan'`):
- Ở lần thứ 6 trên `tenant_lookup`, `generic_cost` ước tính theo uniform `1 / 101 ≈ 496` dòng (`Bitmap Heap Scan`, cost ~`600`) **nhỏ hơn hẳn `1448`** → PG chuyển sang **Generic Plan (`generic_plans >= 1`)**!
- Khi lần thứ 7 truyền `tenant_id = 50` (`~50` dòng), thay vì dùng `Index Scan` nhẹ nhàng (`~5–10 buffers`, `< 0.1 ms`), Generic Plan ép cả `tenant_id = 50` phải chạy `Bitmap Heap Scan` / plan cồng kềnh hơn (hoặc nếu generic plan là `Seq Scan` trên bảng `n_distinct = 5`, `tenant_id = 50` sẽ đọc sạch toàn bộ `822` pages của bảng!).
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public class AutovacuumStatsPlannerCheck {
    public static void main(String[] args) {
        long[] sizes = {10_000L, 1_000_000L, 50_000_000L, 200_000_000L};
        for (long n : sizes) {
            long def = Math.round(50 + 0.10 * n);
            long tuned = Math.round(50 + 0.01 * n);
            System.out.printf("rows=%,11d | default(10%%)=%,10d | tuned(1%%)=%,9d%n", n, def, tuned);
        }
        System.out.println("MCV slots=100 vs 500 tenants -> 400 tail tenants share uniform remaining estimate ((1 - sum(MCV_freqs)) / 400).");
    }
}
```
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án sự cố PROD-3109:**

**1. Tại sao `psql` dùng composite index (`4 ms`) mà App Java dính `idx_ledger_created` (`3,845 ms`)?**
- Nhìn vào dòng `Filter: ((org_id = $1) AND (status = $2))`: xuất hiện `$1, $2` nghĩa là **Prepared Statement đã chuyển sang Generic Plan** (hoặc bị `pgjdbc` prepare trên server ở lần gọi thứ ≥ 5!).
- Ở `psql`, bạn điền literal `WHERE org_id = 42 AND status = 'PENDING'`: Planner đọc chính xác MCV/Histogram của `42` và `'PENDING'`, thấy rõ có thể ít dòng ở `idx_ledger_created` hoặc biết chắc composite index `(org_id, status, created_at DESC)` chỉ mất ~4 page lookup → chọn **`idx_ledger_org_status_created` (`4 ms`)**.
- Với **Generic Plan**, Planner **không biết `$1, $2`**, chỉ chia đều thống kê (`30M / n_distinct_org / n_distinct_status`), giả định bất kỳ `(org_id, status)` nào cũng có khoảng `34,500` dòng rải đều theo thời gian. Khi thấy `LIMIT 50` trên `ORDER BY created_at DESC`, Optimizer lạc quan tưởng chỉ cần quét ngược `idx_ledger_created` vài trăm đến vài nghìn dòng là nhặt đủ 50 dòng! Nhưng khi gặp `org_id` ít xuất hiện gần đây, nó lội ngược **`2,480,000` dòng** (`42k hit + 198k read` buffers ≈ `1.8 GB` đọc đĩa!) mất `3.84 giây`!

**2. Các giả thuyết & SQL kiểm chứng:**
- **Giả thuyết 1 (Generic Plan switching):** kiểm tra bằng `SELECT name, generic_plans, custom_plans, statement FROM pg_prepared_statements WHERE statement LIKE '%ledger_tx%';` và thử chạy `PREPARE ...; EXECUTE ...` 6 lần với một `org_id` có mật độ cao trước rồi đến `org_id` hiếm.
- **Giả thuyết 2 (Tương quan `(org_id, status)`):** kiểm tra `pg_stats` trên `org_id` và `status` xem có tổ chức nào 99.9% là `'SETTLED'`, cực hiếm `'PENDING'` không → nếu thiếu `CREATE STATISTICS (mcv, dependencies) ON org_id, status`, ngay cả Custom Plan vẫn ước lượng sai `rows` và dễ nhảy nhầm qua `idx_ledger_created`!
- **Giả thuyết 3 (Thống kê stale hoặc `n_distinct` tụt do sampling trên 30M rows):** kiểm tra `n_mod_since_analyze` trên `pg_stat_user_tables` và `n_distinct`, `most_common_vals` trong `pg_stats`.

**3. Fix triệt để không bao giờ tái phát:**
1. **Tạo Extended Statistics + tăng `STATISTICS` cho cột `org_id`:**
   ```sql
   ALTER TABLE ledger_tx ALTER COLUMN org_id SET STATISTICS 1000;
   CREATE STATISTICS st_ledger_org_status (dependencies, mcv) ON org_id, status FROM ledger_tx;
   ANALYZE ledger_tx;
   ```
2. **Ngăn bẫy Generic Plan trên `PreparedStatement`:**
   - Cách chuẩn sạch nhất ở PostgreSQL: cấu hình `SET LOCAL plan_cache_mode = 'force_custom_plan'` ở session/role cho app hoặc cấu hình trên JDBC URL **`prepareThreshold=0`** (hoặc `ALTER DATABASE <db> SET plan_cache_mode = 'force_custom_plan';` sau khi benchmark kỹ tác động CPU planning).
3. **Bẫy nâng cao trên `idx_ledger_created` (khi `org_id` hiếm + `LIMIT`):** Nếu không bao giờ muốn PG "đánh bạc" quét ngược `idx_ledger_created` cho câu SQL này, chỉ cần giữ `idx_ledger_org_status_created (org_id, status, created_at DESC)` — một khi Custom Plan biết chính xác độ chọn lọc của `(org_id, status)`, chi phí quét ngược `idx_ledger_created` sẽ bị loại hoàn toàn.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **MCV vs Histogram:** `most_common_vals` giữ tối đa `default_statistics_target` (`100`) giá trị lặp lại nhiều nhất kèm tần suất `most_common_freqs`. `histogram_bounds` lưu biên độ equi-depth của **chỉ phần giá trị còn lại KHÔNG nằm trong MCV**. Do đó giá trị đã ở trong MCV thì **không** xuất hiện trong mảng histogram.
2. **Vì sao `ANALYZE` xong vẫn đoán sai `50%` cho `(VN, HCMC)`:** Bởi `pg_stats` mặc định tính từng cột độc lập và nhân xác suất $P(\text{VN}) \times P(\text{HCMC}) = 0.5 \times 0.5 = 0.25$ (~`12,467` rows) dù thực tế cả hai luôn đi cặp `0.5` (`25,000` rows). `CREATE STATISTICS (dependencies, mcv)` ghi nhận xác suất đồng thời, đưa `estRows` về `25,112` trong lab.
3. **5 giả thuyết nhanh dev / chậm 100× prod:** (1) Skew dữ liệu & cột tương quan cao ở prod; (2) Thống kê `pg_stats` bị stale do `autoanalyze_scale_factor = 0.1` quá lớn hoặc mới bulk load; (3) Bloat & cold disk `shared read` thay cho RAM cache trên dev; (4) `PreparedStatement` chuyển sang Generic Plan qua connection pool; (5) `work_mem` temp spill / lock contention đa người dùng.
4. **Quy tắc 5 Custom + Generic Plan:** Server-side prepared statement chạy 5 lần đầu bằng Custom Plan dựa vào tham số thật; từ lần 6 so sánh `generic_cost <= avg(5 custom costs)`. Nếu `avg(custom_cost)` bị cao do 5 lần đầu trùng tenant lớn hoặc giá trị ngoại lai, PG chốt Generic Plan `Seq Scan` rồi làm toàn bộ các request tenant nhỏ về sau đều đọc full table! (Hoặc ngược lại generic tưởng ít dòng chọn `Index Scan`/wrong index gây thảm họa cho `whale tenant`).
5. **`prepareThreshold` ở `pgjdbc`:** Mặc định = `5` — nghĩa là driver chỉ gửi `PARSE` tạo server-side named statement sau khi cùng một `PreparedStatement` được thực thi 5 lần trên cùng một `Connection`. Đặt `prepareThreshold = 0` tắt hoàn toàn server-side prepare (an toàn với PgBouncer transaction pool và tránh Generic Plan), đặt `1` (như trong lab) bật ngay từ lần đầu.
</details>
