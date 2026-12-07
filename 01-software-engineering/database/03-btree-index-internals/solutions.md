# DB-03 · Đáp án — B-tree index internals

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:** **Không tăng tuyến tính — chỉ tăng theo logarit $O(\log_B N)$**, từ `treeLevel = 1` lên khoảng **`treeLevel = 2` (hoặc tối đa `3`)**.

**Giải thích:**
- Một page 8 KB (`8,192 bytes`) sau khi trừ page header và special space còn khoảng ~8 KB để chứa các cặp `(INT key + 6-byte downlink)` (khoảng 16–24 bytes/entry tính cả line pointer `ItemIdData`), tức mỗi internal page chứa được **hàng trăm (fan-out ~300–400+) nhánh con**.
- Ngoài ra từ PG 13+, B-tree bật mặc định **deduplication** giúp `idx_events_category` nén các giá trị `category` trùng nhau (0..4) lại thành posting list nên số key phân biệt trong internal node cực nhỏ. Ngay cả với key duy nhất `BIGINT`, fan-out 300 với `treeLevel = 2` (Root + 1 Internal + Leaf) đã phục vụ được $300^2 \times \text{leaf entries} \approx$ **hàng chục triệu dòng** chỉ trong **3–4 lần đọc page**.
- **Vì sao câu trả lời sai phổ biến sai:** Nhầm B-tree nhị phân (cây cao $\log_2(5{,}000{,}000) \approx 22$ tầng) với B+Tree trên block đĩa 8 KB (branching factor vài trăm).
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:** Cơ chế **High Key** kết hợp con trỏ phải **`btpo_next`** (thuật toán Lehman-Yao `nbtree`).

**Giải thích:**
1. Trước khi reader tới leaf page `P`, nếu một writer đã split `P` thành `P` (chứa các key nhỏ) và `P_right` (chứa các key lớn), writer cập nhật **High Key** của `P` thành chặn trên mới và nối `P.btpo_next = P_right`.
2. Khi reader đi theo downlink cũ xuống `P` và thấy `search_key > P.high_key`, nó biết ngay `P` vừa bị split mà chưa có downlink ở cha (hoặc đi trễ).
3. Reader thả latch trên `P` và **đi ngang sang `P.btpo_next`** để đọc tiếp ở `P_right` — gọi là *"moving right"* — nên **không bao giờ bỏ sót key** và **không cần giữ lock từ Root xuống Leaf trong suốt quá trình split**.
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Nếu dùng `Index Scan` trên 20% rows (`11,998` dòng) phân tán ngẫu nhiên qua `984` heap pages: executor đọc tuần tự leaf index → với mỗi `ctid` phải nhảy ngay qua heap page tương ứng → một heap page có ~12 dòng match sẽ bị nhảy tới **12 lần xen kẽ với hàng trăm page khác** (random I/O, mỗi bước nhảy tốn `random_page_cost` và buffer pin/unpin).
2. **`Bitmap Index Scan` + `Bitmap Heap Scan`** tách đôi pha đọc:
   - `Bitmap Index Scan` quét hết các leaf matching để dựng một **bitmap các heap block** (và tuple offsets) trong `work_mem`.
   - `Bitmap Heap Scan` duyệt bitmap theo **thứ tự số block tăng dần (`0 -> 983`)**, nhờ đó **mỗi heap page chỉ bị đọc đúng 1 lần duy nhất**, chuyển random I/O thành đọc tăng dần có thể prefetch của OS.
3. Vì bước 2 duyệt bảng heap theo thứ tự vật lý (`page 0, page 1, ...`) thay vì thứ tự key của index (`key A, key B, ...`), nên kết quả trả ra **mất hoàn toàn trật tự index**. Nếu query có `ORDER BY category` hoặc `ORDER BY region`, planner phải kẹp thêm node **`Sort`**.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:** **Sai.**

**Giải thích:**
- **Phủ cột (`Index Only`) là điều kiện CẦN nhưng CHƯA ĐỦ** để tránh đọc heap.
- Leaf entry của B-tree PostgreSQL chỉ lưu `(key, ctid)` — **không chứa `xmin`/`xmax` hay commit status** của MVCC. Executor không thể tự kết luận chỉ bằng B-tree rằng một tuple có đang visible với snapshot hiện tại hay đã bị transaction khác `DELETE`/`UPDATE`.
- Để bỏ qua heap (`Heap Fetches: 0`), trang heap tương ứng phải được **`VACUUM`** kiểm tra trước đó và bật bit **`all-visible`** trong **Visibility Map (`_vm`)**. Trước khi chạy `VACUUM` (như bước `[3a]` của lab với `relallvisible=0`), PostgreSQL buộc phải lấy `ctid` chạy sang heap kiểm tra từng dòng (`Heap Fetches: 500`).
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **`12` vs `4` ở `Buffers: shared hit` là tổng số lượt chạm buffer** (kể cả Index pages + Visibility Map pages + Heap pages được đếm lại khi đọc):
  - Sau `VACUUM` (`[3b]`): `Heap Fetches: 0` → `shared hit=4` chính là **3–4 page của B-tree** (Metapage/Root + vài Leaf pages chứa `id = 1..500`) + **1 page Visibility Map (`_vm`)**. Tổng truy cập chỉ `4` buffer hits!
  - Trước `VACUUM` (`[3a]`): ngoài `4` page index kia, PostgreSQL phải kiểm tra Visibility Map (`all-visible = 0`) rồi đụng vào **các heap page chứa `id = 1..500`** (`500` dòng đầu tiên được insert tuần tự nên nằm gói gọn trên **khoảng 8 heap pages đầu tiên** → `4 + 8 ≈ 12` buffer hits!).
- **Vì sao không vọt lên `500` buffers:** `500` trong `Heap Fetches: 500` là **số lần hàm kiểm tra heap tuple được gọi (per-tuple)**! Do `id = 1..500` nằm co cụm liên tiếp trên ~8 heap pages đầu tiên và các page đó đang nằm sẵn trong `shared_buffers`, mỗi lượt ping tuple vào cùng một buffer block làm tổng `shared hit` chỉ là **`12`** (nếu 500 dòng nằm rải ở **500 heap pages khác nhau** như trường hợp bảng lớn hay random key trong bài E9, `shared hit/read` lúc đó sẽ vọt lên tới **~500**!).
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
1. Thí nghiệm thực tế với 2 connection trong PostgreSQL (`READ COMMITTED` không ghim snapshot cả transaction, phải dùng **`REPEATABLE READ`** hoặc giữ một `SELECT` chạy dở / `REPEATABLE READ` + đã chạy 1 câu đọc để lấy `BackendXmin`):
   ```sql
   -- Session 1 (giữ mở, KHÔNG COMMIT):
   BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ;
   SELECT COUNT(*) FROM events_btree; -- giữ transaction snapshot Xmin cũ

   -- Session 2:
   VACUUM (FREEZE) events_btree;
   SELECT relpages, relallvisible FROM pg_class WHERE relname = 'events_btree';
   EXPLAIN (ANALYZE, BUFFERS) SELECT COUNT(*) FROM events_btree WHERE id <= 500;
   ```
2. Hoặc trong `BtreeLabRunner.java`: thử xóa dấu `}` đóng `conn`, dùng chính `conn.setAutoCommit(false)` chạy `SET TRANSACTION ISOLATION LEVEL REPEATABLE READ; SELECT COUNT(*) FROM events_btree;`, rồi mở `conn2` gọi `BtreeInternalsLab.runVacuum(conn2)`.

**Kết quả mong đợi:**
- `VACUUM (FREEZE)` hoàn thành mà **không báo lỗi**, nhưng `relallvisible` **vẫn bằng `0`** (không nhảy lên `984` như lúc đóng `conn`!).
- `EXPLAIN (ANALYZE, BUFFERS)` cho `SELECT COUNT(*) FROM events_btree WHERE id <= 500` vẫn báo **`Heap Fetches: 500`** và `Buffers: shared hit=12`!
- **Lý do:** Vì Session 1 đang giữ một `xmax`/`xmin` snapshot cũ hơn `xmin` của `60,000` dòng vừa insert. PostgreSQL bắt buộc bảo toàn khả năng Session 1 có thể quay lại hỏi về quá khứ, nên `OldestXmin` bị ghim kẹt ở mốc cũ; `VACUUM` không được phép coi trang đó là *visible với tất cả transaction đang sống*, dẫn tới bit `all-visible` trong `_vm` giữ nguyên bằng `0`. Ngay khi Session 1 `COMMIT`/`ROLLBACK` và chạy lại `VACUUM`, `relallvisible` lập tức nhảy lên `984` và `Heap Fetches` về `0`.
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải & Kết quả tham khảo (cùng dataset `60,000` rows, `payload = 80B`, `984` pages):**

| Mốc Selectivity | Điều kiện thử nghiệm | Plan với `random_page_cost = 4.0` | Plan với `random_page_cost = 1.1` | Giải thích |
| :--- | :--- | :--- | :--- | :--- |
| `0.017%` (10 rows) | `WHERE category = 999` | `Index Scan` | `Index Scan` | Quá ít row, không có gì đánh đổi. |
| `1%` (600 rows) | `WHERE region = 1` | `Bitmap Heap Scan` (hoặc sát ranh `Index Scan` tùy heap blocks) | Thường chuyển/giữ `Index Scan` lâu hơn | Với `1%` dòng phân tán (~600 blocks trên tổng 984 blocks = >60% page!), `random_page_cost = 4.0` đẩy sang `Bitmap` ngay. |
| `5%` (3,000 rows) | `WHERE region BETWEEN 1 AND 5` | `Bitmap Heap Scan` (`Heap Blocks: ~940`) | `Bitmap Heap Scan` | 3,000 dòng ngẫu nhiên chạm gần toàn bộ 984 pages! |
| `20%` (12,000 rows) | `WHERE category = 1` | `Bitmap Heap Scan` (`~2.14 ms`) | `Bitmap Heap Scan` | Tối ưu CPU loại bỏ 48k rows không khớp thay vì Seq Filter toàn bảng. |
| `30%–60%` (18k–36k rows) | `WHERE region BETWEEN 1 AND 30` / `category IN (1,2,3)` | `Seq Scan` (`~7.22 ms` ở 60%) | `Seq Scan` (hoặc ngưỡng dịch nhẹ lên cao hơn chút nếu còn index filter rẻ) | Chạm 100% heap pages nên `Seq Scan` thắng tuyệt đối ở ngưỡng cao. |

*Lưu ý:* Với bảng có `61 rows/page`, ngay ở selectivity `5%` trên cột phân tán ngẫu nhiên (`region`), gần `95%+` heap pages đã bị chạm — nên `Index Scan` rớt đài rất sớm, chỉ trụ lại được với `category = 999` (`0.017%`) hoặc PK `id = 42`.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public class ExtendedScanEstimator {
    public static double estimatedPageFraction(double selectivity, int rowsPerPage, double absCorrelation) {
        if (absCorrelation >= 0.90) {
            return selectivity; // Dữ liệu xếp gần như tuần tự theo key -> chạm đúng s% pages
        }
        double randomFraction = 1.0 - Math.pow(1.0 - selectivity, rowsPerPage);
        // Nội suy tuyến tính thô theo mức độ tương quan vật lý
        return absCorrelation * selectivity + (1.0 - absCorrelation) * randomFraction;
    }

    public static String estimatePlan(double selectivity, int rowsPerPage, double correlation,
                                      double randomPageCost, boolean covering, boolean allVisible) {
        double absCorr = Math.abs(correlation);
        double pageFrac = estimatedPageFraction(selectivity, rowsPerPage, absCorr);

        if (covering && selectivity <= 0.25 && allVisible) {
            return "Index-Only Scan (Heap Fetches: 0, pageFrac=" + String.format("%.2f", pageFrac) + ")";
        }
        // Index Scan hiệu quả khi số trang chạm thực tế rất nhỏ hoặc dữ liệu tuần tự + random cost thấp
        if (pageFrac <= 0.05 || (absCorr >= 0.95 && randomPageCost <= 1.5 && selectivity <= 0.15)) {
            return "Index Scan (pageFrac=" + String.format("%.2f", pageFrac) + ")";
        }
        if (selectivity <= 0.30) {
            return "Bitmap Heap Scan (chạm ~" + String.format("%.0f%%", pageFrac * 100) + " pages tuần tự)";
        }
        return "Seq Scan (tỷ lệ dòng & pages quá lớn)";
    }

    public static void main(String[] args) {
        System.out.println("id     (s=5%, corr=1.0, rpc=1.1): " + estimatePlan(0.05, 60, 1.0, 1.1, false, false));
        System.out.println("region (s=5%, corr=0.0, rpc=4.0): " + estimatePlan(0.05, 60, 0.0, 4.0, false, false));
    }
}
```

**Kết quả mong đợi:**
- `id (s=5%, corr=1.0)`: `pageFrac = 0.05` (`5%` pages) → giữ được **`Index Scan`**, đọc liền mạch và không cần Sort.
- `region (s=5%, corr=0.0)`: $1 - (1 - 0.05)^{60} \approx 0.9539$ (**`95%` pages bị chạm!**) → lập tức đẩy sang **`Bitmap Heap Scan`** (hoặc `Seq Scan` nếu lớn hơn). Đây là minh họa toán học rõ nhất lý do planner không dùng `Index Scan` cho 5% rows không cluster!
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án phân tích sự cố PROD-2418:**

**1. Các giả thuyết (≥ 3) & câu SQL kiểm chứng:**

- **Giả thuyết 1 — Job export báo cáo mới đang giữ một transaction/snapshot dài ngày (`OldestXmin` bị ghim):** Khi export mở `REPEATABLE READ` (hoặc một query chạy chậm kéo dài hàng giờ, thậm chí `idle in transaction`), `OldestXmin` đứng yên. Kết quả: `autovacuum` chạy xong cách đây 6 phút nhưng **bị kẹt, không được phép bật bit `all-visible`** trên Visibility Map cho mọi page bị flash sale sửa đổi!
  *Kiểm chứng:*
  ```sql
  SELECT pid, usename, application_name, state, backend_xmin, xact_start, now() - xact_start AS duration
  FROM pg_stat_activity
  WHERE backend_xmin IS NOT NULL OR state IN ('idle in transaction', 'active')
  ORDER BY age(backend_xmin) DESC NULLS LAST;
  ```
- **Giả thuyết 2 — Physical / Logical Replication Slot (hoặc `hot_standby_feedback = on` trên read replica) đang ghim `xmin`:** Nếu read replica cũng đang chạy "job export báo cáo mới" với `hot_standby_feedback = on`, replica báo `xmin` về primary khiến `VACUUM` trên primary không dọn được và không set được `relallvisible`.
  *Kiểm chứng:*
  ```sql
  SELECT slot_name, slot_type, active, xmin, catalog_xmin FROM pg_replication_slots;
  ```
- **Giả thuyết 3 — Flash sale ghi/cập nhật mật độ cao liên tục làm xóa bit `all-visible` nhanh hơn tốc độ `autovacuum` theo kịp, cộng thêm `autovacuum_vacuum_scale_factor = 0.2` quá lớn:** Với `45M` rows, ngưỡng 20% = **9,000,000 dead tuples** mới trigger normal autovacuum! Các page vừa có `INSERT`/`UPDATE` mới từ flash sale mất `all-visible`, và `VACUUM` bình thường không chạy thường xuyên trên phần dữ liệu đang nóng (insert-only vẫn có `autovacuum_vacuum_insert_scale_factor` từ PG 13+, mặc định `0.2` cũng là 9 triệu insert!).
  *Kiểm chứng:*
  ```sql
  SELECT relname, n_live_tup, n_dead_tup, n_ins_since_vacuum,
         last_vacuum, last_autovacuum, autovacuum_count
  FROM pg_stat_user_tables WHERE relname = 'orders';
  ```

**2. Kết luận Root Cause:**
- Kết hợp 3 dữ kiện:
  1. Chiến dịch **flash sale** chèn/update đơn hàng liên tục trên nhiều heap pages, làm **mất bit `all-visible`** (khiến `relallvisible` tụt từ `1.56M` xuống `412k`).
  2. **Job export báo cáo mới** mở long-running transaction (hoặc chạy trên replica có `hot_standby_feedback = on`) **ghim cứng `OldestXmin`**, làm `autovacuum` vừa chạy 6 phút trước **không thể cập nhật lại Visibility Map (`relallvisible` đứng yên)** và cũng không dọn được `2.15M dead_tup`.
  3. Hệ quả trực tiếp: dù query `COUNT(*) / SUM(total_cents)` vẫn có plan `Index Only Scan` (do có `INCLUDE (total_cents)`), nhưng **100% số dòng match (`35,120`) phải nhảy sang heap để kiểm tra MVCC (`Heap Fetches: 35120`)**. Vì các đơn hàng của merchant nằm rải rác khắp hàng chục nghìn heap page chưa cache RAM, nó gây ra **`18,420 hit + 14,890 read = 33,310` buffer access** (~912 ms!).

**3. Kế hoạch khắc phục & phòng ngừa (Zero-downtime):**
- **Mitigation ngay lập tức:**
  1. Kiểm tra `pg_stat_activity` / `pg_replication_slots`: tìm và ngắt (`pg_terminate_backend`) hoặc chuyển job export sang replica riêng không bật `hot_standby_feedback` (hoặc chia nhỏ export thành batch cursor ngắn dưới 1–2 phút).
  2. Ngay sau khi giải phóng `OldestXmin`, chạy tay `VACUUM (VERBOSE) orders;` (non-blocking với SELECT/INSERT/UPDATE!) để đẩy `relallvisible` quay về `~1.57M` → **`Heap Fetches` lập tức giảm về gần `0`, p99 trở lại `< 20 ms`** mà không cần restart hay scale RDS!
- **Phòng ngừa dài hạn:**
  1. Tinh chỉnh per-table autovacuum cho bảng lớn:
     ```sql
     ALTER TABLE orders SET (
         autovacuum_vacuum_scale_factor = 0.01,
         autovacuum_vacuum_insert_scale_factor = 0.01,
         autovacuum_vacuum_cost_limit = 2000
     );
     ```
  2. Bật `idle_in_transaction_session_timeout = '60s'` và `statement_timeout` phù hợp cho user ứng dụng / user export.
  3. Alert theo dõi **`pg_class.relallvisible::float / NULLIF(pg_class.relpages, 0)`** và **`max_tx_age` (`pg_stat_activity`)** trên dashboard Grafana thay vì chỉ nhìn latency RDS.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **Cấu trúc B+Tree & Lehman-Yao:** Block `0` là **Metapage** (`root`, `level`, `fastroot`), Internal pages chứa `(key, downlink)`, **chỉ Leaf pages mới chứa `(key, ctid)`** trỏ thẳng về `(heap_page, offset)`. High Key đặt chặn trên cho page + `btpo_prev`/`btpo_next` cho phép reader "đi ngang sang phải" nếu gặp page vừa bị split nhưng cha chưa cập nhật downlink, giúp không cần lock đọc toàn cây.
2. **Chuyển pha 0.02% → 20% → 60%:** Với `0.02%` (vài dòng), đọc 3–4 page index + vài heap page cực rẻ (`Index Scan`). Tới `20%` dòng phân tán trên 984 pages, `Index Scan` bị nhảy ngẫu nhiên lặp lại nên chuyển sang `Bitmap Heap Scan`: quét index dựng bitmap block ID, đọc mỗi page đúng 1 lần theo thứ tự tăng dần (`~2.14 ms`). Tới `60%`, đọc hết tất cả 984 page heap và lọc CPU trực tiếp (`Seq Scan`, `~7.22 ms`) lại rẻ hơn gánh thêm toàn bộ chi phí đọc index + dựng bitmap lớn.
3. **4+ lý do planner bỏ qua index:** (1) Selectivity thấp / tỷ lệ chạm heap page cao; (2) `pg_stats.correlation` gần 0 làm random I/O đắt (`random_page_cost`); (3) Bảng quá nhỏ (vài block); (4) Predicate không sargable (`lower(col)`, tính toán trên cột, sai kiểu dữ liệu); (5) `ANALYZE` bị stale / skew; (6) `NULL` hoặc `LIKE '%...'` không match operator class của B-tree.
4. **Điều kiện `Index-Only Scan` (`Heap Fetches = 0`):** Có, nếu thiếu **Visibility Map (`_vm`)** sạch. Cần đủ: (a) Toàn bộ cột trong query có ở index; (b) `VACUUM` đã kiểm tra và bật bit `all-visible` trong `_vm` cho các heap page liên quan. Nếu có transaction cũ mở dài ngày ghim `OldestXmin` (như `REPEATABLE READ` hoặc `idle in transaction`), `VACUUM` không thể nâng `relallvisible`, khiến `Heap Fetches > 0` kéo dài.
5. **PostgreSQL vs InnoDB Secondary Index:** Trong PostgreSQL, secondary index lưu `ctid` (vị trí vật lý trang+slot trên heap) → chỉ cần nhảy **1 lần** từ Leaf tới Heap (nhưng nếu `UPDATE` thay đổi `ctid` mà không phải HOT update thì tất cả index đều phải cập nhật). Trong MySQL InnoDB, bảng chính là Clustered B+Tree theo `PK`, secondary index lưu `PK` → phải tra B+Tree **2 lần** (secondary B+Tree lấy `PK` → PK B+Tree mới lấy row), bù lại khi row di chuyển page ở PK tree thì secondary index không phải sửa miễn `PK` giữ nguyên.
</details>
