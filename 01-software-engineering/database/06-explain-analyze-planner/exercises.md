# DB-06 · Bài tập — EXPLAIN ANALYZE & Query planner

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 20' |
| 🟡 L2 — Apply | Đọc plan, sửa SQL & đo hiệu năng | 3 | 60–90' |
| 🔴 L3 — Deep | Debug plan sai & OOM/Temp spill thực tế | 1 | 2h |

---

## 🟢 L1 — Recall

### E1. `cost`, `actual time`, `rows`, `loops` và `BUFFERS`
Cho đoạn output thật dưới đây:
```text
Nested Loop  (cost=0.58..129.13 rows=15 width=29) (actual time=0.008..0.022 rows=15 loops=1)
  Buffers: shared hit=48
  ->  Index Scan using planner_orders_pkey on planner_orders o  (cost=0.29..8.56 rows=15 width=16) (actual time=0.003..0.005 rows=15 loops=1)
        Buffers: shared hit=3
  ->  Index Scan using planner_customers_pkey on planner_customers c  (cost=0.29..8.04 rows=1 width=29) (actual time=0.001..0.001 rows=1 loops=15)
        Buffers: shared hit=45
```
Hãy tính:
1. Tổng số dòng thực tế node `planner_customers` đã trả về cho `Nested Loop`.
2. Số `shared hit` trung bình cho mỗi lần tra cứu `planner_customers_pkey` (chỉ từ `45` và `loops=15`).
3. Ý nghĩa của cặp số `0.29..8.56` ở `planner_orders_pkey` (nó có phải `0.29 ms .. 8.56 ms` không?).

### E2. Tại sao `Nested Loop` thắng `Hash Join` ở truy vấn `LIMIT 20`?
Đúng hay Sai + Giải thích: *"Hash Join luôn có độ phức tạp $O(N + M)$ nên luôn nhanh hơn Nested Loop với mọi truy vấn JOIN."*

### E3. Khi `rows` bị ước lượng sai 100× (nhỏ hơn thực tế)
Nếu một node Outer thực tế trả về **`20,000` dòng** nhưng Planner ước lượng nhầm chỉ có **`200` dòng** (sai 100×), nêu ít nhất **2 quyết định sai lầm** Planner có thể mắc phải ở các node cấp cha phía trên.

### E4. Sự cố `Batches: 32` và `temp read/written`
Trong lab `[Q5]`, khi đổi `work_mem` từ `'16MB'` xuống `'64kB'`, thời gian query nhảy từ **`22.084 ms` lên `531.965 ms`**, đồng thời hiện dòng `Buckets: 1024  Batches: 32  Memory Usage: 46kB` và `temp read=496 written=496`.
Giải thích **Grace Hash Join** làm gì khi `Batches > 1` khiến query chậm đi ~24× dù dữ liệu vẫn hoàn toàn y hệt?

### E5. Bẫy `EXPLAIN ANALYZE` trên câu `DELETE`
Kỹ sư A nghi ngờ câu `DELETE FROM audit_logs WHERE created_at < '2026-01-01'` chạy chậm nên gõ thẳng `EXPLAIN ANALYZE DELETE FROM audit_logs WHERE created_at < '2026-01-01';` trên `psql` kết nối tới Production DB. Chuyện gì xảy ra, và cách làm đúng là gì?

---

## 🟡 L2 — Apply

### E6. Tối ưu 1 query mới theo quy trình chuẩn `EXPLAIN (ANALYZE, BUFFERS)`
**Bối cảnh:** Sử dụng dataset trong [`PlannerLab.java`](./lab/src/main/java/com/lab/db/PlannerLab.java) (`20,000` customers, `80,000` orders), sếp vừa yêu cầu API mới lấy danh sách đơn hàng của khách hàng `'VIP'` kèm sắp xếp theo `total_cents DESC`:
```sql
SELECT o.id, c.email, o.total_cents
FROM planner_orders o
JOIN planner_customers c ON c.id = o.customer_id
WHERE c.tier = 'VIP'
ORDER BY o.total_cents DESC
LIMIT 25;
```
**Yêu cầu:**
1. Chạy `EXPLAIN (ANALYZE, BUFFERS)` ban đầu (khi chưa có index trên `c.tier` và `o.total_cents`), ghi lại Plan Node, `Buffers`, và `Execution Time`.
2. Đề xuất thiết kế lại index (`CREATE INDEX ...`) sao cho tối ưu join + filter + `LIMIT 25` (thử nghiệm ít nhất 2 phương án index khác nhau — ví dụ index trên `c(tier)` + `o(customer_id, total_cents DESC)` vs `o(total_cents DESC)` — và đo kết quả bằng JUnit test hoặc `psql` / [`scripts/five-slow-queries.sql`](./lab/scripts/five-slow-queries.sql)).
**Tiêu chí hoàn thành:**
- [ ] Ghi rõ `Buffers` & `Execution Time` BEFORE vs AFTER
- [ ] Giải thích vì sao một phương án index có `Sort` còn phương án khác bỏ được `Sort` (hoặc giảm tối đa `Buffers`)

<details><summary>💡 Hint</summary>

Để PostgreSQL lọc `c.tier = 'VIP'` cực chọn lọc (`100 / 20,000` customers = `0.5%`!), index `idx_cust_tier ON planner_customers (tier)` giúp tìm nhanh 100 khách VIP. Sau đó nếu có `idx_orders_cust_total ON planner_orders (customer_id, total_cents DESC)` (hoặc `INCLUDE`), join sẽ chỉ chạm `~400` đơn hàng của khách VIP thay vì quét toàn bộ 80,000 orders! So sánh buffers của cách này với `Seq Scan` toàn bảng!
</details>

### E7. Tìm ngưỡng tràn `work_mem` của `Sort` và `Hash` trong lab `[Q5]`
**Bối cảnh:** Trong [`PlannerLabRunner.java`](./lab/src/main/java/com/lab/db/PlannerLabRunner.java), truy vấn `[Q5]` build bảng băm trên `19,900` customers (`width=29`) với `work_mem = '64kB'` (`Batches: 32`) và `work_mem = '16MB'` (`Batches: 1, Memory Usage: 1500kB`).
**Yêu cầu:**
1. Hãy dự đoán (trước khi chạy!) cần bao nhiêu `work_mem` tối thiểu để giữ `Batches: 1` (dựa trên con số `Memory Usage: 1500kB`!).
2. Thử nghiệm các mức `work_mem` (`'512kB'`, `'1MB'`, `'2MB'`, `'4MB'`) bằng `PlannerLab.explainAnalyze` và ghi lại bảng `Batches | Memory Usage | temp written | execMs`.
3. Làm tương tự với một câu query có `Sort` lớn: `SELECT id, note FROM planner_orders ORDER BY note, id;` ở mức `work_mem = '2MB'` vs `'16MB'` để quan sát `Sort Method: external merge Disk` chuyển sang `quicksort Memory`.
**Tiêu chí hoàn thành:**
- [ ] Bảng đo 4 mức `work_mem` cho `Hash Join` và 2 mức cho `Sort`
- [ ] Giải thích vì sao overhead hash table khiến `1MB` vẫn có thể bị `Batches: 2` dù `19,900 × 29 bytes ≈ 577 KB`

<details><summary>💡 Hint</summary>

Mỗi dòng trong Hash Table của PostgreSQL không chỉ tốn `width = 29` bytes dữ liệu; nó còn gánh **HeapTuple / MinimalTuple header (24 bytes) + con trỏ bucket `HashJoinTupleData` (16 bytes)** + padding alignment! Nên `19,900` dòng tốn thực tế **`1,500 kB`** RAM chứ không phải `577 kB`!
</details>

### E8. Mở rộng `SlowQueryFixes.java` tính toán khi nào `Sort + Merge Join` vs `Hash Join`
**Bối cảnh:** [`solutions/SlowQueryFixes.java`](./lab/solutions/SlowQueryFixes.java) hiện mới xét `outerRows`, `innerHasIndexOnJoinKey`, `bothAlreadySorted`.
**Yêu cầu:**
1. Mở rộng hàm mô phỏng (trên bản nháp mới hoặc chạy test standalone) bổ sung thêm `workMemKB`, `buildSideEstimatedKB`, và `hasLimitClause`.
2. Nếu `Hash Join` bị ước lượng `buildSideEstimatedKB > workMemKB` (tức sẽ spill nhiều batches ra đĩa) VÀ có `LIMIT`, quyết định của trình phân tích chuyển hướng thế nào? Chạy kiểm chứng in ra 4 kịch bản đại diện.
**Tiêu chí hoàn thành:**
- [ ] Biên dịch & chạy được bằng JDK 21 (`java ...`)
- [ ] Thể hiện đủ case spill `work_mem` và case ưu tiên `LIMIT`

<details><summary>💡 Hint</summary>

Khi bảng nhỏ hơn có `buildSideEstimatedKB > workMemKB` rất lớn (VD `500 MB` vs `work_mem = 4 MB`) nhưng 2 luồng có thể đi `Merge Join` hoặc query chỉ cần `LIMIT 10` (nếu tỷ lệ match cao / có index trên outer+inner), tránh dựng Hash Table tràn nhiều Batch sẽ giảm mạnh I/O temp disk!
</details>

---

## 🔴 L3 — Deep

### E9. Phân tích cây plan production dài 4 bảng JOIN bị timeout 25s
**Tình huống (Ticket PROD-2904):**
Dịch vụ kế toán chạy báo cáo đối soát hóa đơn mỗi 15 phút trên PostgreSQL 15 (`8 vCPU, 32 GB RAM, NVMe SSD, shared_buffers = 8GB, work_mem = 4MB`), bỗng hôm nay **timeout 25 giây**. Dưới đây là đoạn `EXPLAIN (ANALYZE, BUFFERS)` trích được:

```text
Limit  (cost=1205.11..2450.22 rows=50 width=64) (actual time=24112.45..24189.10 rows=50 loops=1)
  Buffers: shared hit=1842100 read=412090, temp read=48120 written=48210
  ->  Sort  (cost=1205.11..1208.86 rows=1500 width=64) (actual time=24112.44..24112.48 rows=50 loops=1)
        Sort Key: i.issued_at DESC
        Sort Method: top-N heapsort  Memory: 31kB
        Buffers: shared hit=1842100 read=412090, temp read=48120 written=48210
        ->  Nested Loop  (cost=15.40..1155.30 rows=1500 width=64) (actual time=12.10..24055.80 rows=185000 loops=1)
              Buffers: shared hit=1842100 read=412090, temp read=48120 written=48210
              ->  Hash Join  (cost=15.00..420.10 rows=45 width=40) (actual time=8.40..1890.30 rows=185000 loops=1)
                    Hash Cond: (i.batch_id = b.id)
                    Buffers: shared hit=12100 read=8500, temp read=48120 written=48210
                    ->  Seq Scan on invoices i  (cost=0.00..310.00 rows=9000 width=32) (actual time=0.02..410.10 rows=620000 loops=1)
                          Filter: (region = 'APAC' AND category = 'CLOUD')
                    ->  Hash  (cost=12.00..12.00 rows=10 width=16) (actual time=0.15..1210.40 rows=142000 loops=1)
                          Buckets: 1024 (originally 1024)  Batches: 128 (originally 1)  Memory Usage: 4096kB
                          ->  Index Scan using idx_batches_date on settlement_batches b  (actual time=0.05..245.10 rows=142000 loops=1)
              ->  Index Scan using idx_line_items_inv on invoice_items l  (cost=0.43..16.20 rows=1 width=28) (actual time=0.11..0.11 rows=1 loops=185000)
                    Index Cond: (l.invoice_id = i.id)
                    Buffers: shared hit=1830000 read=403590
```

**Yêu cầu:**
1. Chỉ ra **tối thiểu 3 bất thường lớn (red flags)** nằm trong từng node của plan trên kèm **con số cụ thể** chứng minh chúng gây ra `24.1 giây`.
2. Giải thích **chuỗi nhân quả (causal chain)**: tại sao một sai sót ở phần thống kê bên dưới lại kích hoạt đồng thời **3 thảm họa I/O** (`temp spill Batches: 128`, `Nested Loop 185,000 vòng`, và `top-N heapsort`)?
3. Đề xuất **từng bước sửa chữa** (cập nhật stats, index, và/hoặc `work_mem`) để đưa query về `< 100 ms` mà không làm sập RAM toàn hệ thống.

**Tiêu chí hoàn thành:**
- [ ] Tính đúng tổng thời gian ẩn trong nhánh `invoice_items` (`actual time × loops`)
- [ ] Giải thích chính xác `Batches: 128 (originally 1)` & `Buckets: 1024` nghĩa là gì
- [ ] Có giải pháp từng bước có thể kiểm chứng được

<details><summary>💡 Hint</summary>

1. Hãy nhìn **3 chỗ chênh lệch giữa `rows` ước lượng và `actual rows`**:
   - `settlement_batches b`: `est=10` vs **`actual=142,000`** (`14,200×` underestimate!) → node `Hash` chỉ cấp `Buckets: 1024, Batches: 1 (originally 1)`, khi tràn `work_mem = 4MB` phải chia vội lên tới **`Batches: 128`**, đổ **`48,210` pages (`~376 MB`)** xuống temp disk!
   - `invoices i`: `est=9,000` vs `actual=620,000` (hai cột tương quan `region = 'APAC' AND category = 'CLOUD'`, cộng với stale `ANALYZE`) → `Hash Join` nghĩ chỉ có `rows=45` nhưng thực tế ra **`185,000` rows**!
   - Vì `Hash Join` báo lên trên chỉ có `45` dòng, Planner chọn `Nested Loop` gọi `invoice_items l` **`loops=185,000`** lần (`0.11 ms × 185,000 = 20,350 ms = ~20.3 giây` riêng node này, nuốt **`1,830,000 hit + 403,590 read` buffers!**).
</details>
