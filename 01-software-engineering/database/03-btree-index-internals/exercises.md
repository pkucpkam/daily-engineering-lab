# DB-03 · Bài tập — B-tree index internals

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 20' |
| 🟡 L2 — Apply | Phân tích `EXPLAIN` & thực hành trên lab | 3 | 60–90' |
| 🔴 L3 — Deep | Điều tra sự cố production thực tế | 1 | 2h |

---

## 🟢 L1 — Recall

### E1. Metapage và độ cao của B+Tree
Trong lab với `60,000` rows, `bt_metap('idx_events_category')` báo `rootBlock=3, treeLevel=1, fastRoot=3`.
Nếu bảng tăng lên `5,000,000` rows (vẫn cột `category INT`), chiều cao `treeLevel` của B+Tree có tăng tuyến tính theo số dòng hay không? Ước lượng khoảng bao nhiêu tầng và giải thích tại sao.

### E2. High Key và tránh deadlock khi split page
Trong kiến trúc Lehman-Yao của PostgreSQL `nbtree`, điều gì xảy ra nếu một truy vấn `SELECT` đang đọc xuống leaf page `P`, đúng lúc một transaction `INSERT` vừa thực hiện **split page `P` → `P + P_right`** mà chưa kịp cập nhật con trỏ ở internal page cha? Cơ chế nào giúp reader không trả thiếu dữ liệu và không cần lock toàn cây?

### E3. Bitmap Heap Scan giải quyết vấn đề gì của Index Scan?
Cho câu truy vấn `SELECT id, payload FROM events_btree WHERE category = 1` khớp `11,998 / 60,000` rows (`~20%`) nằm rải đều trên `984` heap page:
1. Nếu ép dùng `Index Scan`, điều gì làm I/O tệ đi?
2. `Bitmap Index Scan` + `Bitmap Heap Scan` thay đổi thứ tự truy cập đĩa như thế nào?
3. Vì sao kết quả của `Bitmap Heap Scan` không còn giữ thứ tự của index nữa?

### E4. Vì sao `Index Only Scan` vẫn báo `Heap Fetches: 500`?
Đúng hay Sai + Giải thích: *"Chỉ cần tất cả cột trong `SELECT` và `WHERE` đều nằm trong B-tree index (ví dụ `SELECT COUNT(*) FROM events_btree WHERE id <= 500`) thì PostgreSQL chắc chắn thực hiện 0 lần đọc bảng chính (`heap`)."*

### E5. Đọc thông số `EXPLAIN (ANALYZE, BUFFERS)`
Trong log thật của `DB-03` ([BtreeLabRunner](./lab/src/main/java/com/lab/db/BtreeLabRunner.java)):
- Khi chưa `VACUUM`: `relpages=984, relallvisible=0`, `Buffers: shared hit=12`, `Heap Fetches: 500`.
- Sau khi `VACUUM (FREEZE)`: `relpages=984, relallvisible=984`, `Buffers: shared hit=4`, `Heap Fetches: 0`.
Con số **`12` vs `4`** ở `shared hit` đại diện cho những page nào (bên Index, Visibility Map hay Heap), và tại sao `Heap Fetches = 500` lại không làm `shared hit` vọt lên `500` page mới?

---

## 🟡 L2 — Apply

### E6. Thực nghiệm giữ `OldestXmin` phá Visibility Map
**Bối cảnh:** Trong [`BtreeLabRunner.java`](./lab/src/main/java/com/lab/db/BtreeLabRunner.java), `conn` tạo dataset rồi được đóng lại trước khi `conn2` chạy `VACUUM (FREEZE)`.
**Yêu cầu:**
1. Thử sửa tạm code (hoặc mở 2 session trên `scripts/scan-transitions.sql`) sao cho **session 1** chạy `BEGIN; SELECT COUNT(*) FROM events_btree;` và **giữ nguyên transaction đó không commit** trước khi session 2 chạy `VACUUM (FREEZE) events_btree; ANALYZE events_btree;`.
2. Quan sát lại `relallvisible` và chạy `EXPLAIN (ANALYZE, BUFFERS) SELECT COUNT(*) FROM events_btree WHERE id <= 500`.
3. Giải thích cơ chế `OldestXmin` dựa trên số đo quan sát được (nhớ khôi phục file gốc sau khi test xong!).
**Tiêu chí hoàn thành:**
- [ ] Ghi được giá trị `relallvisible` và `Heap Fetches` trước/sau khi giữ transaction mở
- [ ] Giải thích chính xác tại sao `VACUUM` không nâng được `relallvisible` dù không báo lỗi

<details><summary>💡 Hint</summary>

PostgreSQL không thể đánh dấu một trang là `all-visible` (hoặc `freeze` tuple) nếu còn tồn tại bất kỳ backend/transaction nào có snapshot chứa `xid` nhỏ hơn `xmin` của các tuple vừa insert trên trang đó (`BackendXmin` / `OldestXmin`). Transaction của session 1 chạy `BEGIN; SELECT ...` ở chế độ mặc định `READ COMMITTED` chưa tạo snapshot kéo dài vĩnh viễn cho mọi câu mới, NHƯNG nếu chạy `BEGIN ISOLATION LEVEL REPEATABLE READ; SELECT 1;` (hoặc chạy truy vấn giữ transaction snapshot ở `REPEATABLE READ`), snapshot cũ sẽ ghim `OldestXmin` cứng ngắc! Hãy thử nghiệm với `REPEATABLE READ` + một câu query trên bất kỳ bảng nào!
</details>

### E7. Xác định điểm gãy (crossover point) của Planner giữa Index / Bitmap / Seq Scan
**Bối cảnh:** Mở [`BtreeLabRunner.java`](./lab/src/main/java/com/lab/db/BtreeLabRunner.java) và [`scripts/scan-transitions.sql`](./lab/scripts/scan-transitions.sql). Hiện tại `events_btree` có `60,000` rows, `category = 999` (`10` rows ≈ `0.017%`), `category = 1` (`~20%`), `category IN (1,2,3)` (`~60%`), và `region = g % 100` (`600` rows/giá trị ≈ `1%`).
**Yêu cầu:**
1. Dự đoán trước với `BtreeScanDecisionGuide.java` rồi viết thêm truy vấn đo `EXPLAIN (ANALYZE, BUFFERS)` trên `region` (`WHERE region = 1` (~1%), `WHERE region IN (1,2,3,4,5)` (~5%), `WHERE region BETWEEN 1 AND 30` (~30%)) — chú ý tạo index `idx_events_region` trong `setupDataset` tạm hoặc qua `psql`.
2. Ghi lại bảng so sánh tại từng mốc selectivity (`0.017%`, `1%`, `5%`, `20%`, `30%`, `60%`): **Plan Node thực tế**, **`Buffers`**, và **`actual time`**.
3. Thay đổi `SET LOCAL random_page_cost = 1.1` (mô phỏng NVMe SSD) và xem ngưỡng chuyển pha giữa `Index Scan` ↔ `Bitmap Scan` ↔ `Seq Scan` dịch chuyển như thế nào.
**Tiêu chí hoàn thành:**
- [ ] Bảng số đo đủ 5–6 mốc selectivity kèm `random_page_cost = 4.0` vs `1.1`
- [ ] Chỉ ra ngưỡng chuyển pha quan sát được trên máy của bạn

<details><summary>💡 Hint</summary>

Nhớ chạy trong cùng 1 transaction `conn.setAutoCommit(false)` khi test `SET LOCAL random_page_cost = 1.1;`, hoặc `SET random_page_cost = 1.1` rồi `RESET random_page_cost;` sau đó, và gọi `ANALYZE events_btree` sau khi tạo `idx_events_region`.
</details>

### E8. Mở rộng `BtreeScanDecisionGuide.java` phản ánh `Heap Blocks` & `Correlation`
**Bối cảnh:** Trong [`solutions/BtreeScanDecisionGuide.java`](./lab/solutions/BtreeScanDecisionGuide.java), hàm `predictScanPlan` hiện chỉ nhận 3 tham số thô (`selectivityFraction`, `onlyIndexedColumns`, `vmAllVisible`) mà chưa xét đến **Physical Correlation** (`pg_stats.correlation`) và **`random_page_cost`**.
**Yêu cầu:**
1. Viết một class/hàm mở rộng (hoặc sửa bản sao để luyện tập) nhận thêm `double physicalCorrelation` (`-1.0..1.0`) và `double randomPageCost` (ví dụ `1.1` vs `4.0`) + `int rowsPerPage` (~60).
2. Tính **ước lượng xác suất page bị chạm** theo công thức $P(\text{page hit}) = 1 - (1 - s)^k$ khi `|correlation|` gần `0` (dữ liệu phân tán), so với xấp xỉ $s$ khi `|correlation| >= 0.9` (dữ liệu xếp tuần tự như `id` tự tăng).
3. Chạy so sánh 2 trường hợp cùng `selectivity = 5%`: cột ngẫu nhiên `region` (`correlation ≈ 0`) vs cột tăng dần `id` (`correlation = 1.0`).
**Tiêu chí hoàn thành:**
- [ ] Hàm chạy được với JDK 21 (`java ...`)
- [ ] Giải thích vì sao cùng `5%` rows nhưng cột `id` có thể dùng `Index Scan` trong khi cột `region` lại bị đẩy sang `Bitmap` hoặc `Seq Scan`

<details><summary>💡 Hint</summary>

Với `k = 60` rows/page và `s = 0.05` (5% rows), khi `correlation ≈ 0`, xác suất 1 page có ít nhất 1 dòng match là $1 - (1 - 0.05)^{60} \approx 95.4\%$ tổng số page! Ngược lại khi `correlation = 1.0`, `5%` rows chỉ nằm gọn trên đúng `5%` số page liên tiếp. Vì thế cùng `5%` số dòng, chi phí I/O khác nhau một trời một vực!
</details>

---

## 🔴 L3 — Deep

### E9. Điều tra sự cố production: Bảng `orders` 45M rows chậm vọt 50x dù đã có Covering Index
**Tình huống (Ticket PROD-2418):**
Hệ thống e-commerce chạy **PostgreSQL 15** có bảng `orders` (`45,000,000` rows, `~12 GB` heap) phục vụ dashboard đối soát cho merchant theo query chạy mỗi `200ms`:

```sql
SELECT COUNT(*), SUM(total_cents)
FROM orders
WHERE merchant_id = $1 AND status = 'PAID';
```

Trước đây đội DB đã tạo covering index `CREATE INDEX idx_orders_m_status_inc ON orders (merchant_id, status) INCLUDE (total_cents);`, latency **p99 bình thường là `18 ms`**.
Hai ngày nay, sau một chiến dịch flash sale + rollout job export báo cáo mới, p99 vọt lên **`940 ms`**, Read IOPS tăng 8x. Kỹ sư trực hệ thống chạy nhanh `EXPLAIN` (không `ANALYZE`) thấy vẫn ghi `Index Only Scan using idx_orders_m_status_inc`, nên khẳng định *"không phải lỗi index"* và định nâng cấp RDS instance.

Khi bạn xin chạy thêm kiểm tra chi tiết (`EXPLAIN (ANALYZE, BUFFERS)` + catalog), bạn nhận được snapshot sau:
- Với một `merchant_id` lớn (`~35,000` rows khớp):
  ```text
  Aggregate  (actual time=912.40..912.41 rows=1 loops=1)
    Buffers: shared hit=18420 read=14890
    ->  Index Only Scan using idx_orders_m_status_inc on orders (actual time=0.41..895.12 rows=35120 loops=1)
          Heap Fetches: 35120
          Buffers: shared hit=18420 read=14890
  ```
- Truy vấn `pg_class`: `relpages = 1572864`, `relallvisible = 412000` (tụt từ `1,560,000` tuần trước!).
- Truy vấn `pg_stat_user_tables` cho `orders`: `n_dead_tup = 2,150,000`, `last_autovacuum` chạy xong cách đây 6 phút **nhưng `relallvisible` gần như đứng yên**, và `autovacuum_vacuum_scale_factor` đang là mặc định `0.2`.

**Yêu cầu:**
1. Đưa ra **≥ 3 giả thuyết** giải thích vì sao `Index Only Scan` bỗng nhiên bị `Heap Fetches: 35120` và `last_autovacuum` mới chạy mà `relallvisible` không hồi phục được.
2. Ghi rõ các câu SQL chẩn đoán trên `pg_stat_activity`, `pg_replication_slots`, `pg_stat_user_tables` để **kiểm chứng từng giả thuyết** (không đoán mò).
3. Kết luận **root cause** nhiều khả năng nhất kết nối đủ cả 3 dữ kiện: flash sale, job export báo cáo mới, và `relallvisible` không tăng sau `autovacuum`.
4. Đề xuất kế hoạch **sửa ngay (mitigation)** + **phòng ngừa dài hạn** mà không cần downtime hay nâng cấp RDS vô ích.

**Tiêu chí hoàn thành:**
- [ ] Có đủ ≥ 3 giả thuyết tách bạch và lệnh SQL kiểm chứng cho từng giả thuyết
- [ ] Phân tích đúng tương tác giữa MVCC (`OldestXmin`), Visibility Map và `autovacuum_vacuum_scale_factor`
- [ ] Có giải pháp an toàn cho production (chú ý timeout, PgBouncer, autovacuum tuning)

<details><summary>💡 Hint</summary>

1. Hãy tính thử `0.2 * 45,000,000` bằng bao nhiêu dead tuple trước khi `autovacuum` mặc định tự kích hoạt (`n_dead_tup = 2.15M` là chưa đạt ngưỡng auto bình thường nếu không phải wraparound, hoặc vừa bị tụt lại!).
2. Quan trọng hơn: tại sao `last_autovacuum` đã chạy (có thể là anti-wraparound hoặc manual) cách đây 6 phút **mà `relallvisible` vẫn thấp (`412k / 1.57M`)**? Nghĩ tới **"job export báo cáo mới"** chạy lâu mở transaction snapshot cũ, hoặc logical/physical replication slot (`hot_standby_feedback`), hoặc `autovacuum_work_mem` / insert/update rate cực cao làm VM bị clear liên tục!
3. Vì sao 35,120 `Heap Fetches` lại phát sinh tới `18,420 hit + 14,890 read = 33,310` buffer accesses (gần 1 buffer access cho mỗi dòng)? Hãy giải thích bằng `ctid` phân tán trên heap!
</details>
