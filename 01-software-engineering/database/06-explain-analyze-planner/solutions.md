# DB-06 · Đáp án — EXPLAIN ANALYZE & Query planner

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Tổng số dòng trả về từ `planner_customers`:** `rows × loops = 1 × 15 = 15 dòng` (`actual time` và `actual rows` trong `EXPLAIN ANALYZE` luôn là trung bình mỗi lần gọi, KHÔNG phải tổng).
2. **`shared hit` trung bình mỗi lần tra PK:** `Buffers` đã là **tổng cộng dồn trên tất cả các vòng `loops`** (`45` pages cho `15` vòng) → trung bình mỗi lần tra B-tree PK tốn **`45 / 15 = 3` buffer hits** (chính là Root → Internal → Leaf/Heap).
3. **`cost=0.29..8.56`:** **KHÔNG phải millisecond**! Đây là đơn vị chi phí quy ước tương đối: `0.29` là *startup cost* (đi từ Metapage/Root xuống trang Leaf đầu tiên), `8.56` là *total cost* dự kiến để đọc xong cả `15` dòng từ `planner_orders_pkey`.

**Vì sao câu trả lời sai phổ biến sai:** Nhiều người nhân `Buffers: 45 × 15 = 675` pages (sai quy tắc tích lũy của `BUFFERS`), hoặc tưởng `cost=129.13` là query mất `129 ms` (trong khi thực tế chỉ mất `0.022 ms`!).
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:** **Sai.**

**Giải thích:**
- Độ phức tạp $O(N + M)$ của `Hash Join` nghĩa là **dù bạn chỉ cần `LIMIT 20` dòng**, `Hash Join` vẫn phải đọc **toàn bộ $M$ dòng của bảng Build side** để dựng bảng băm trước khi có thể ghép dòng đầu tiên (*pipeline breaker*). Nếu bảng Build side lớn (ví dụ 20,000–5,000,000 dòng), startup cost sẽ rất cao.
- Ngược lại, nếu bảng Outer đã được lọc/giới hạn nhỏ (`LIMIT 20` qua index) và bảng Inner có index trên khóa join (`id`), **`Nested Loop`** chỉ tra cây $20 \times O(\log M)$ → dừng ngay ở dòng thứ 20 trong `< 0.1 ms` (trong lab `[Join 1]`: `48` buffers, **`0.04 ms`** so với `1,706` buffers, `31.5 ms` của `Hash Join`!).
- Ngoài ra, `Hash Join` **không hỗ trợ điều kiện phi đẳng thức** (`<`, `>`, `BETWEEN`), chỉ `Nested Loop` mới xử lý được mọi phép join tổng quát.
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:** Khi Outer thực tế lớn gấp **100 lần** ước lượng (VD `actual = 20,000` vs `est = 200`):
1. **Chọn nhầm `Nested Loop` thay vì `Hash Join` / `Merge Join`:** Planner nghĩ chỉ phải lặp 200 lần vào bảng con nên tưởng cực rẻ; thực tế Executor chạy `loops = 20,000` tra cây B-tree ngẫu nhiên hàng chục nghìn lần, gây bùng nổ CPU và random heap I/O.
2. **Đặt sai bảng Build vào `Hash Join` và cấp sai bộ nhớ `Hash` / `Sort`:** Nếu node bị underestimate nằm ở phía Build side của `Hash Join` cha, Planner sẽ nhét bảng thực tế khổng lồ vào bảng băm với số bucket tí hon (`Buckets: 1024`), dẫn tới **tràn `work_mem` → `Batches: 16..128` → ghi/đọc file tạm ra đĩa**.
3. *(Bổ sung)* **Không kích hoạt Parallel Workers** hoặc chọn nhầm thứ tự join 3–4 bảng (join bảng lớn trước khi thu hẹp).
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:** **Grace Hash Join chia dữ liệu sang nhiều partition trên đĩa (temp files).**

**Giải thích:**
- Ở mức `work_mem = '16MB'` (`[Q5 AFTER]`), toàn bộ `19,900` khách hàng (`1,500 kB`) nằm gọn trong RAM (`Batches: 1, Buckets: 32768`), Probe side (`80,000` orders) chỉ đọc tuần tự 1 lần và lookup $O(1)$ ngay trong RAM (`22.084 ms`).
- Khi hạ `work_mem = '64kB'` (`[Q5 BEFORE]`), bảng băm vượt ngưỡng `64 KB` ngay giữa lúc nạp Build side! PostgreSQL buộc phải chuyển sang **multi-batch Grace Hash Join (`Batches: 32`)**:
  1. Hash key của dòng Build không vừa batch `0` trong RAM đều bị **serialize và ghi xuống đĩa (`temp written`)**.
  2. Khi đọc 80,000 orders ở Probe side, mọi order có hash bucket thuộc batch `1..31` cũng bị **ghi tạm xuống đĩa (`temp written`)** chứ chưa được join ngay!
  3. Kết thúc lượt quét đầu, PostgreSQL phải lần lượt đọc từng cặp batch `1..31` từ ổ đĩa lên RAM (`temp read=496`) để nạp hash table và probe lại! Chi phí system call + serialize/deserialize + ghi đọc temp blocks khiến thời gian nhảy từ **`22.084 ms` lên `531.965 ms`** (~24×).
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:** **CẢNH BÁO ĐỎ — toàn bộ các dòng `created_at < '2026-01-01'` trên Production đã bị XÓA THẬT (và `COMMIT` nếu đang auto-commit)!**

**Giải thích:**
- Khác với `EXPLAIN` thuần (chỉ lập kế hoạch), `EXPLAIN ANALYZE` **thực thi hoàn chỉnh câu lệnh SQL** bên trong Engine để đo được `actual time`, `rows`, và `BUFFERS` thực tế!
- **Cách làm đúng khi phân tích DML (`INSERT`/`UPDATE`/`DELETE`):** Luôn bọc bên trong transaction thủ công và `ROLLBACK`:
  ```sql
  BEGIN;
  EXPLAIN (ANALYZE, BUFFERS) DELETE FROM audit_logs WHERE created_at < '2026-01-01';
  ROLLBACK;
  ```
  *(Lưu ý phụ: bất kỳ side-effect non-transactional nào như `nextval()` sequence hoặc gọi `pg_notify` vẫn giữ hiệu lực dù `ROLLBACK`, và câu `DELETE` trong transaction vẫn giữ row lock trên các dòng đó trong lúc chạy `EXPLAIN ANALYZE`!)*
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
1. **Before (không có `idx_cust_tier` và index phụ trên orders):** Planner quét tuần tự cả `planner_customers` + `planner_orders`, thực hiện `Hash Join` trên `400` dòng kết quả rồi chạy `Sort (top-N heapsort)` (~`1,700+` buffers).
2. **So sánh 2 phương án Index:**
   - **Phương án A:** Tạo `CREATE INDEX idx_cust_tier ON planner_customers (tier)` + `CREATE INDEX idx_orders_cust_total ON planner_orders (customer_id, total_cents DESC)` (`ANALYZE` cả 2 bảng).
     - Nhờ `tier = 'VIP'` chỉ có `100 / 20,000 = 0.5%` customers, Planner dùng `Index Scan` (hoặc `Bitmap`) tìm `100` khách VIP → `Nested Loop` vào `idx_orders_cust_total` lấy ra ~400 orders (`Buffers` tụt từ ~`1,700` xuống còn ~`100–350` buffers!), sau đó chạy `top-N heapsort` nhẹ trên chỉ ~400 dòng để lấy `LIMIT 25` (< `1 ms`).
   - **Phương án B (bẫy phổ biến):** Chỉ tạo `CREATE INDEX idx_orders_total ON planner_orders (total_cents DESC)` mà không giúp lọc `tier = 'VIP'`.
     - Nếu đọc ngược từ `idx_orders_total` (`80,000` orders giảm dần theo tiền), với mỗi đơn hàng phải nhảy qua kiểm tra `c.tier = 'VIP'`. Nếu phần lớn đơn giá trị cao không thuộc khách VIP (chỉ `0.5%` là VIP!), Postgres phải quét hàng nghìn đơn hàng mới gom đủ `LIMIT 25` → tệ hơn hẳn Phương án A nếu filter selectivity thấp ở bảng join!
     - *(Ghi nhớ quy tắc: Khi có `JOIN` + `WHERE` chọn lọc ở bảng A + `ORDER BY ... LIMIT` ở bảng B, lọc tập nhỏ ở A trước thường thắng quét ngược theo `ORDER BY` của B trừ khi tỷ lệ match trên B rất cao.)*
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải & Kết quả tham khảo (`19,900` customers, `width=29`, tổng hash table thực = `1,500 kB`):**
- Vì Hash Table trên PG tiêu tốn khoảng ~`1,500 kB` (`~77 bytes/row` bao gồm minimal tuple header + bucket pointers, gấp `~2.6×` so với `width=29` bytes thuần):
  - `work_mem = '512kB'` → thường cần **`Batches: 4`**, vẫn phát sinh `temp written / read`.
  - `work_mem = '1MB'` → sát ngưỡng `1,500 kB` → thường vẫn bị **`Batches: 2`** (spill phần thừa).
  - `work_mem = '2MB'` và `'4MB'` → đủ chứa `1,500 kB` + overhead hash buckets → **`Batches: 1, temp = 0`** (`execMs` rơi từ `~530 ms` xuống `~20–25 ms`).
- Với `Sort` trên `80,000` rows có cột `note` (`80 bytes` mỗi dòng + tuple header ≈ `~9–10 MB`):
  - `work_mem = '2MB'` → `Sort Method: external merge Disk` (`temp written/read`).
  - `work_mem = '16MB'` → `Sort Method: quicksort Memory` (`temp = 0`).
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public class ExtendedJoinDecisionHelper {
    public static String decideJoin(long outerRows, boolean innerIndexed, boolean bothSorted,
                                    long buildEstimatedKb, long workMemKb, boolean hasSmallLimit) {
        if (hasSmallLimit && outerRows <= 500 && innerIndexed) {
            return "Nested Loop (uu tien startup nhanh cho LIMIT)";
        }
        if (bothSorted) {
            return "Merge Join (stream da sort, khong can Hash Table)";
        }
        if (buildEstimatedKb > workMemKb * 4 && bothSorted) {
            return "Merge Join (tranh Grace Hash spill nhieu Batches)";
        }
        if (buildEstimatedKb > workMemKb) {
            return "Hash Join SPILL WARNING -> can nâng SET LOCAL work_mem (uoc tinh ~" + buildEstimatedKb + " kB)";
        }
        return "Hash Join in-memory (Batches: 1)";
    }

    public static void main(String[] args) {
        System.out.println(decideJoin(15, true, false, 1500, 4096, true));
        System.out.println(decideJoin(80_000, true, false, 1500, 64, false));
        System.out.println(decideJoin(80_000, true, false, 1500, 4096, false));
        System.out.println(decideJoin(500_000, false, true, 50_000, 4096, false));
    }
}
```
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án phân tích sự cố PROD-2904:**

**1. Tối thiểu 3 bất thường lớn (Red Flags) và chuỗi nhân quả:**
- **Red Flag #1 — `settlement_batches` underestimate `14,200×` (`rows=10` est vs `actual=142,000`) + `Batches: 128`:**
  - Do thống kê bảng `settlement_batches` stale quá nặng (mới bulk load nhưng chưa `ANALYZE`), planner nghĩ chỉ có `10` dòng nên chỉ cấp `Buckets: 1024, Batches: 1 (originally 1)`. Khi chạy thật, 142,000 dòng tràn vọt khỏi `work_mem = 4MB`, ép Grace Hash Join chia gấp lên **`Batches: 128`** → tốn `~1.2 giây` và đổ **`temp read=48,120 / written=48,210` (~376 MB file tạm)**.
- **Red Flag #2 — `invoices` underestimate `~69×` (`rows=9,000` vs `620,000`) + `Hash Join` sai `4,111×` (`rows=45` vs `185,000`):**
  - Hai cột lọc `region = 'APAC' AND category = 'CLOUD'` có tương quan chặt nhưng PG mặc định giả sử độc lập (nhân xác suất với nhau nên đoán cực thấp). Sai số từ `invoices` và `settlement_batches` cộng hưởng làm output của `Hash Join` chỉ ước lượng **`45` dòng** thay vì **`185,000` dòng thật**!
- **Red Flag #3 — `Nested Loop` chạy `loops = 185,000` vào `invoice_items` (`20.35 giây`):**
  - Tin rằng bên trái chỉ có `45` dòng, Planner chọn `Nested Loop` thay vì `Hash Join` / `Merge Join` với `invoice_items`.
  - Hệ quả: `0.11 ms × 185,000 loops = 20,350 ms (~20.35 giây!)` và nuốt tới **`1,830,000 hit + 403,590 read` buffers** (~17 GB lượt truy cập page)!

**2. Kế hoạch sửa từng bước (`24.1s` → `< 100 ms`):**
1. **Cập nhật thống kê ngay (0 downtime):**
   ```sql
   ANALYZE settlement_batches;
   ANALYZE invoices;
   -- Tạo Extended Statistics cho cặp cột tương quan:
   CREATE STATISTICS st_invoices_region_cat (dependencies, mcv) ON region, category FROM invoices;
   ANALYZE invoices;
   ```
   *(Sau bước này `Hash Join` ước lượng đúng ~185,000 dòng, lập tức đổi `Nested Loop` thành `Hash Join` hoặc `Merge Join` với `invoice_items` và tránh đặt nhầm `142k` batch ở Build side nếu cần!)*
2. **Tối ưu Index & Sort cho `LIMIT 50`:**
   - Kiểm tra xem `invoices(region, category, issued_at DESC)` có phục vụ tốt bước lọc + `ORDER BY i.issued_at DESC LIMIT 50` không (hoặc composite `(category, region)` tùy độ chọn lọc thực tế). Nếu hầu hết invoice APAC/CLOUD khớp batch gần đây, quét ngược theo `issued_at DESC` + `Nested Loop` dừng ngay sau 50 dòng hợp lệ đầu tiên có thể kéo thời gian về vài chục ms!
3. **Chỉnh `work_mem` cục bộ cho job kế toán (không nâng global quá cao):**
   - Trong connection riêng chạy job đối soát mỗi 15 phút: chạy `SET LOCAL work_mem = '64MB'` bên trong transaction job (đủ chứa `142k` dòng `settlement_batches` trong RAM với `Batches: 1`, triệt tiêu 376 MB temp disk spill).
4. **Phòng ngừa dài hạn:** Bật `autovacuum_analyze_scale_factor = 0.02` cho các bảng ingest hàng loạt (`settlement_batches`, `invoices`) để thống kê không bị tụt hậu.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **`cost` vs `actual` vs `loops` vs `BUFFERS`:** `cost` là chi phí ước lượng quy ước (không phải ms); `actual time` và `actual rows` là giá trị trung bình **trên 1 vòng `loops`**, tổng thời gian = `actual × loops`; riêng `BUFFERS` đã là **tổng cộng dồn trên toàn bộ các vòng `loops`**, không nhân lại lần nữa.
2. **3 Join Algorithms:** `Nested Loop` duyệt Outer, tìm Inner qua index ($O(\text{Outer} \log \text{Inner})$, startup ~0); `Hash Join` nạp bên nhỏ vào bảng băm trong `work_mem` rồi quét bên lớn ($O(N + M)$); `Merge Join` chạy 2 con trỏ qua 2 stream đã sort sẵn. `Nested Loop` thắng `Hash Join` khi Outer nhỏ + Inner có index + cần `LIMIT` dòng đầu nhanh, hoặc join phi đẳng thức (`<`, `>`, `BETWEEN`).
3. **Underestimate `rows` 100×:** Planner chọn nhầm `Nested Loop` (lặp hàng chục nghìn lần vào Inner thay vì `Hash Join`), đặt nhầm bảng lớn làm Build side cho `Hash`, hoặc cấp bucket `work_mem` quá nhỏ dẫn tới `Batches > 1` tràn temp disk.
4. **`OFFSET 60000` vs Keyset:** `OFFSET 60000 LIMIT 20` vẫn bắt index scan đi tuần tự từ entry `1` đến `60,020` để đếm và vứt bỏ 60,000 dòng (nếu cần heap visibility còn phát sinh hàng chục nghìn `Heap Fetches`). Keyset `(created_at, id) > ...` nhảy $O(\log N)$ trực tiếp xuống lá cây chứa bản ghi `60,001`.
5. **Rủi ro đặt `work_mem` global quá cao:** `work_mem` cấp cho **từng node `Sort`/`Hash` riêng lẻ trong mỗi query**, không phải giới hạn theo connection hay theo toàn server. Một query phức tạp có 4–5 node Hash/Sort chạy đồng thời trên 100 connection có thể ngốn hàng trăm GB RAM → kích hoạt Linux OOM Killer giết cả PostgreSQL process.
</details>
