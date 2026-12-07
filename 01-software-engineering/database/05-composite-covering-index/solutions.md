# DB-05 · Đáp án — Composite & covering index

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án (Áp dụng quy tắc Equality $\to$ Sort / Range + Covering `INCLUDE`):**
1. `(tenant_id, status, created_at DESC) INCLUDE (id, amount)`: `tenant_id` & `status` đều lọc bằng `=` đứng đầu $\to$ `created_at DESC` phục vụ sắp xếp `LIMIT 20` không cần `Sort` $\to$ `INCLUDE (id, amount)` giúp `Index Only Scan` không chạm Heap!
2. `(tenant_id, status, created_at) INCLUDE (id)`: **PHẢI đẩy `status = 'FAILED'` lên trước `created_at >= ?`**! Vì nếu để `created_at` đứng trước, điều kiện `>=` mở ra một dải ngày rộng khiến `status` trong khoảng đó không xếp thành cụm liền kề nữa!
3. `(user_id, created_at) INCLUDE (amount)`: `user_id` là `=`, `created_at` là `BETWEEN` (Range), đưa `amount` vào `INCLUDE` đạt Index-Only Scan!
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. B-Tree `(a, b)` sắp xếp khóa ưu tiên cột đầu tiên **`a`** từ trái sang phải; cột **`b`** chỉ có thứ tự **cục bộ bên trong từng giá trị `a` bằng nhau**. Với `WHERE b = 5` (không cho biết `a`), các khóa `b = 5` nằm phân tán rải rác ở khắp mọi nút lá $\implies$ không thể đi từ Root xuống tìm trong $O(\log n)$.
2. **Ngoại lệ đánh lừa mắt dev:** Khi viết `SELECT count(*) FROM t WHERE b = 5`, vì mọi dữ liệu đều nằm trong cây index (nhỏ hơn bảng Heap), PostgreSQL đôi khi chọn `Index Only Scan using idx_a_b` nhưng thực chất là **đọc tuần tự TOÀN BỘ 100% các nút lá của cây index** (`cost` vẫn tỷ lệ $O(N)$ theo số trang index, không phải seek $O(\log N)$!).
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án (3 khác biệt giữa `(a, b, c)` và `(a, b) INCLUDE (c)`):**
1. **Cấu trúc Internal/Branch Nodes:** `(a, b) INCLUDE (c)` **KHÔNG** lưu cột `c` trong các nút điều hướng trên cao (chỉ lưu ở **Leaf Nodes**), giúp trang nhánh chứa được nhiều con trỏ hơn (B-Tree gọn và ít tốn RAM hơn).
2. **Ràng buộc `UNIQUE`:** `CREATE UNIQUE INDEX ... ON t (a, b) INCLUDE (c)` ép **duy nhất chỉ trên cặp `(a, b)`** nhưng vẫn cover được cột `c` cho `Index Only Scan`; còn `UNIQUE (a, b, c)` lại cho phép trùng `(a, b)` miễn khác `c` (sai nghiệp vụ!).
3. **Khả năng lọc tìm/sort bằng `c`:** Nếu query cần **`WHERE a = 1 AND b = 2 AND c > 10`** hoặc `ORDER BY c`, thì **`INCLUDE (c)` KHÔNG thể lọc trong khóa cây (chỉ làm Filter ở lá)**; khi đó phải dùng `(a, b, c)`.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- B-Tree `(a, b)` mặc định sắp xếp cả hai chiều tăng dần `(a ASC, b ASC)`. Một cây B-Tree hỗ trợ quét **thuận (`a ASC, b ASC`)** hoặc quét **ngược (`a DESC, b DESC`)**, nhưng **KHÔNG thể tự lật riêng 1 cột thành ngược chiều nhau (`a ASC, b DESC`)**! Vì vậy PostgreSQL vẫn phải lấy xong tập kết quả rồi thêm bước **`Sort`**.
- **Sửa chuẩn:** Khai báo chính xác chiều sắp xếp lúc tạo index:
  `CREATE INDEX idx_ab_mixed ON t (a ASC, b DESC);`
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án (4 cái giá phải trả của quá nhiều Index):**
1. **`INSERT`/`DELETE` chậm tuyến tính & phình WAL:** Phải cập nhật đủ 12 cây B-Tree cho 1 dòng chèn (`1 -> 6` index trong lab làm chậm ghi `5.3x` và WAL nổ `4.1x`!).
2. **Phá hỏng HOT Update:** Nếu sửa bất kỳ cột nào có mặt trong 12 index đó, HOT bị hủy và **cả 12 index đều phải ghi thêm entry mới**!
3. **Tranh chấp `shared_buffers` & RAM:** Hàng chục file index chiếm dụng RAM buffer, đẩy văng các bảng/index nóng thật ra khỏi bộ nhớ!
4. **Làm `VACUUM` chạy chậm hẳn lại:** Khi dọn dead tuples, `VACUUM` buộc phải quét dọn sạch con trỏ chết trên từng cây trong cả 12 index đó!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
Theo kết quả đo thật trong lab trên `80,000` dòng:
1. **Baseline (no secondary index):** `Seq Scan` + `Sort Method: top-N heapsort (28kB)` | **`1,143` shared hits** | `10.653 ms`.
2. **Composite `(merchant_id, status, created_at DESC)`:** `Index Scan` (loại bỏ hoàn toàn `Sort`!) | **`20` hits + `3` reads** | `0.113 ms`.
3. **Leftmost Prefix Trap (`WHERE status = 'FAILED'`):** Index khởi đầu bằng `merchant_id`, không seek được theo `status`, và câu query lấy cả cột `note` (ngoài index) $\implies$ PostgreSQL buộc phải **`Seq Scan`** toàn bảng (**`1,143` hits**, `11.186 ms`).
4. **Covering `INCLUDE (id, total_cents)` (sau `VACUUM ANALYZE`):** Chuyển thành **`Index Only Scan`**, **`Heap Fetches: 0`**, chỉ chạm **`1` hit + `3` reads (`4` blocks)** — giảm lượng page I/O gần **285x** so với Baseline!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
Kết quả đo thật khi chèn `50,000` dòng (`[2]`):
- **`1` index (PK only):** `210 ms` | WAL = **`6,684,672` bytes (`6.38 MB`)**.
- **`6` indexes (`PK` + 5 B-tree):** `1,119 ms` | WAL = **`27,557,888` bytes (`26.28 MB`)**.
- **Nhận xét:** Thêm `5` secondary index khiến thời gian `INSERT` **chậm gấp `~5.33x` (`1,119 / 210`)** và **lượng WAL sinh ra tăng gấp `~4.12x`** (bởi mỗi index leaf split và mỗi bản ghi B-Tree chèn đều ghi thêm WAL record — tương ứng với rủi ro bão WAL & I/O trong [DB-02](../02-wal-durability/README.md)!).
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Chạy `CompositeIndexBuilderGuide.java`:
   `CREATE INDEX CONCURRENTLY idx_merchant_orders_opt ON merchant_orders (merchant_id, status, created_at DESC) INCLUDE (id, total_cents);`
2. **Tại sao bắt buộc `CONCURRENTLY` & bẫy Transaction:**
   - Lệnh `CREATE INDEX` thường giữ **`SHARE` lock** lên bảng suốt quá trình build cây (5–20 phút trên bảng trăm GB), **chặn chết toàn bộ lệnh `INSERT`, `UPDATE`, `DELETE`** $\implies$ sập dịch vụ ghi! **`CREATE INDEX CONCURRENTLY`** build làm 2 lượt quét nhẹ không chặn ghi bình thường.
   - PostgreSQL **CẤM chạy `CREATE INDEX CONCURRENTLY` bên trong một Transaction block (`BEGIN ... COMMIT`)** — nếu đưa vào script Flyway/Liquibase mặc định chạy trong transaction, nó sẽ lỗi ngay lập tức (`CREATE INDEX CONCURRENTLY cannot run inside a transaction block`)! Phải tách riêng ra migration file và tắt transaction wrapper (ví dụ `runInTransaction="false"` trong Liquibase).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Tối ưu câu Query `3.5 giây` trên `ledger_entries` (`wallet_id = 1`):**
- **Tại sao `idx_4 (wallet_id, created_at)` lại chậm `3.5s`?**
  Index `idx_4` sắp xếp mọi giao dịch của `wallet_id = 1` theo `created_at`, nhưng **KHÔNG chứa `entry_type`**. Khi `wallet_id = 1` có `800,000` dòng `'CREDIT'` mới nhất liên tiếp trước khi gặp `20` dòng `'DEBIT'`, PostgreSQL buộc phải lấy từng dòng từ `idx_4` theo thứ tự ngày giảm dần, **nhảy vào Heap fetch tận `800,000` lần** chỉ để kiểm tra `Filter: entry_type = 'DEBIT'` rồi vứt bỏ!
- **Thiết kế 1 Index tối ưu tuyệt đối (Equality $\to$ Sort/Range $\to$ Covering):**
```sql
CREATE INDEX CONCURRENTLY idx_ledger_wallet_type_date_cov
ON ledger_entries (wallet_id, entry_type, created_at DESC)
INCLUDE (id, amount);
```
*(Đưa `entry_type` lên **trước** `created_at DESC` + `INCLUDE (id, amount)`: nhảy thẳng tới đúng lát `(wallet_id=1, entry_type='DEBIT')`, lấy 20 entry đầu tiên theo `Index Only Scan` với `Heap Fetches: 0` — hoàn thành trong **< 1 ms** thay vì 3.5 giây!)*

**2. Kế hoạch dọn dẹp Index dư thừa giảm Write Amplification:**
- **`DROP INDEX CONCURRENTLY idx_1` `(merchant_id)`:** Thừa 100% vì là Leftmost Prefix của `idx_3 (merchant_id, entry_type, created_at DESC)` (và mọi `idx_scan = 0`).
- **`DROP INDEX CONCURRENTLY idx_2` `(merchant_id, created_at)`:** Nếu thống kê `pg_stat_user_indexes` báo `idx_scan = 0` trong 6 tháng (do các query đều lọc theo `merchant_id + entry_type` dùng `idx_3`), xóa ngay lập tức!
- **`DROP INDEX CONCURRENTLY idx_6` `(entry_type)`:** Cột có cardinality quá thấp (chỉ vài giá trị `'DEBIT'/'CREDIT'/'REFUND'`), selectivity cực kém (~30–50% bảng) nên planner luôn chọn `Seq Scan` bỏ qua nó (`idx_scan = 0`), giữ lại chỉ tổ làm nặng thêm mỗi `INSERT`!
- **`DROP INDEX CONCURRENTLY idx_4` `(wallet_id, created_at)`** *(sau khi đã tạo xong `idx_ledger_wallet_type_date_cov` và kiểm tra không còn query nào chỉ lọc `wallet_id + created_at` không cần `entry_type` — nếu vẫn cần query không có `entry_type`, chỉ giữ khi `idx_scan` chứng minh có dùng!).*
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

Thứ tự chuẩn: **Equality (`=`) đứng đầu $\to$ Sort (`ORDER BY`) / Range (`>, <, BETWEEN`) đứng sau** (tránh đặt cột khoảng `Range` trước cột `Equality` hoặc cột `ORDER BY` vì khoảng rộng cắt đứt thứ tự liên tục của các cột sau!). Ví dụ `WHERE a = ? AND b = ? ORDER BY c DESC` $\implies$ `(a, b, c DESC)`.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

**KHÔNG.** Cây B-Tree `(a, b)` sắp xếp toàn cục theo `a` trước, `b` chỉ xếp cục bộ bên trong từng `a` giống nhau nên tìm `WHERE b = ?` không thể seek từ Root ($O(\log n)$) và planner rơi về `Seq Scan`. Ngoại lệ duy nhất đánh lừa mắt: `SELECT count(*) FROM t WHERE b = ?` có thể dùng `Index Only Scan` quét **100% toàn bộ các nút lá của index** (vẫn là $O(N)$ chứ không nhanh kiểu B-Tree seek!).
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

`INCLUDE (x, y)` **chỉ lưu `x, y` ở tầng Leaf Nodes** (nút lá cuối cây), không lưu ở nút nhánh (*Internal Nodes*). **3 ưu điểm:** **(1)** Nút nhánh gọn nhẹ, fan-out cao; **(2)** Giữ được ràng buộc `UNIQUE` chỉ trên `(a, b)` mà vẫn cover đủ `x, y`; **(3)** Đạt `Index Only Scan (Heap Fetches: 0)` sau khi `VACUUM` cập nhật Visibility Map.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

Mỗi lệnh `INSERT`/`DELETE` phải sửa **toàn bộ mọi index** trên bảng (`1 -> 6` index làm chậm ghi `~5.3x` và WAL tăng `~4.1x` trong lab); các index thừa lên cột hay `UPDATE` làm tắt hoàn toàn **HOT Update**; ngốn `shared_buffers` RAM đẩy trang nóng ra ngoài; và buộc `VACUUM` mất gấp nhiều lần thời gian dọn rác trên từng index.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Vì `CREATE INDEX` mặc định khóa **`SHARE` lock** chặn đứng toàn bộ `INSERT/UPDATE/DELETE` suốt quá trình dựng index (gây downtime ứng dụng ghi). `CONCURRENTLY` dựng index qua 2 lượt quét không chặn ghi bình thường. Lưu ý: PostgreSQL **cấm chạy `CONCURRENTLY` bên trong block `BEGIN ... COMMIT`**, nên trong Liquibase/Flyway phải tách file tắt transaction wrapper.
</details>
