# INC-06 · Phân tích & Đáp án — Query chậm đột ngột do statistics cũ / plan đổi

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 30 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Giả thuyết & kiểm chứng

| # | Giả thuyết | Kiểm chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | Code/cấu hình đổi | Không deploy 5 ngày | Loại |
| H2 | Bloat sau batch UPDATE 400k dòng | `VACUUM` đã chạy, không cải thiện; bloat không giải thích được ước lượng sai 800× | Phụ (làm index scan đọc nhiều trang hơn) |
| H3 | Thiếu index | Có `shipment_status_idx` nhưng planner **không dùng** | Loại |
| H4 | Thống kê cũ → planner chọn sai plan | `pg_stats`: PENDING = 39,8%; thực tế 500/1.000.000 (0,05%); `n_mod_since_analyze = 399.500`; `last_autoanalyze = null`; `reloptions = {autovacuum_enabled=false}` | **Root cause** |

## 2. Root cause

Planner ước lượng số dòng từ `pg_stats`. Thống kê chụp lúc tồn đọng (40% `PENDING`), sau đó **không bao giờ được làm mới** vì `autovacuum_enabled = false` (migration `DBA-212` quên bật lại) — auto-analyze cũng nằm trong autovacuum. Với `ORDER BY created_at LIMIT 50` và tin 40% dòng khớp, plan rẻ nhất *trên giấy* là đi theo `shipment_created_at_idx` từ đầu và lọc: kỳ vọng đọc ~125 dòng. Thực tế 500 đơn `PENDING` còn lại là đơn **mới nhất** → phải đi qua ~999k dòng (đọc 223.797 buffer) mới đủ 50.

> Điều kiện "tệ nhất" là **tương quan**: các dòng khớp nằm ở **cuối** thứ tự index. Planner giả định các dòng khớp phân bố đều — ngay cả với thống kê đúng, kiểu truy vấn `WHERE <hiếm> ORDER BY <khác> LIMIT n` vẫn có rủi ro này.

## 3. Causal chain

```text
17/11  DBA-212: ALTER TABLE shipment SET (autovacuum_enabled = false), quên bật lại
05/12  ANALYZE thủ công lúc tồn đọng: status = {DELIVERED 0,60; PENDING 0,40}
06/12  batch đêm: 399.500 đơn PENDING → DELIVERED; còn 500 đơn mới nhất PENDING
       └─► không auto-analyze (đã tắt); VACUUM theo runbook không cập nhật pg_stats
07/12  planner: rows≈397.833 PENDING → Limit + Index Scan created_at + Filter (cost 9)
       └─► thực tế: Rows Removed by Filter 998.822, 223.797 buffer, ~310ms (lab) / ~11s (prod)
             └─► 20 người auto-refresh mỗi 5s → CPU 92%, IOPS ×30
```

## 4. Bằng chứng định lượng (lab, 1 triệu dòng)

| Trạng thái | Plan | Mean (50 lần) | Buffers |
| :--- | :--- | ---: | ---: |
| Thống kê cũ | Index Scan `created_at_idx` + Filter | **310 ms** | 223.797 |
| Sau `ANALYZE` | Index Scan `status_idx` → top-N sort | **0,37 ms** | 36 |
| Partial index (thống kê vẫn cũ) | Index Scan `shipment_pending_created_idx` | **0,24 ms** | 6 |

## 5. Fix

**Hotfix (vài giây):**
```sql
ANALYZE shipment;            -- plan đổi ngay ở lần chạy kế tiếp
```

**Proper fix — bảng:**
```sql
ALTER TABLE shipment RESET (autovacuum_enabled);
-- bảng lớn, thay đổi theo đợt: hạ ngưỡng auto-analyze theo bảng
ALTER TABLE shipment SET (autovacuum_analyze_scale_factor = 0.02, autovacuum_analyze_threshold = 10000);
```
và thêm `ANALYZE shipment` vào **cuối batch** `backlog-clearance` (batch thay đổi phân bố dữ liệu thì batch chịu trách nhiệm làm mới thống kê) — runbook đổi `VACUUM` thành `VACUUM (ANALYZE)`.

**Proper fix — câu truy vấn (bền vững cả khi thống kê lệch):**
```sql
CREATE INDEX CONCURRENTLY shipment_pending_created_idx ON shipment(created_at) WHERE status = 'PENDING';
```
Partial index chỉ chứa đơn chờ, đã sắp theo `created_at` → `LIMIT 50` đọc đúng 50 mục, không phụ thuộc ước lượng. Kích thước nhỏ (chỉ vài trăm/nghìn mục). Thay thế: index composite `(status, created_at)`.

**Không nên:** `SET enable_indexscan = off` hay hint ép plan toàn cục; `pg_hint_plan` chỉ khi không còn cách nào khác.

## 6. Prevention

- **Alert thống kê cũ:** `n_mod_since_analyze / n_live_tup > 0,2` hoặc `last_autoanalyze` quá N ngày cho bảng quan trọng; alert bảng có `autovacuum_enabled=false` trong `pg_class.reloptions`.
- **Quy trình migration:** mọi thay đổi `reloptions` phải có bước hoàn tác trong cùng ticket; checklist "đã bật lại autovacuum?".
- **Batch thay đổi hàng loạt** kết thúc bằng `ANALYZE` trên bảng đã sửa.
- **Theo dõi plan:** `auto_explain` (`log_min_duration = 1s`, `log_analyze = on`) để có plan thực tế trong log; `pg_stat_statements` alert khi `mean_exec_time` của một `queryid` tăng ×10.
- **Thiết kế index cho truy vấn "hiếm + ORDER BY + LIMIT"** bằng partial/composite index ngay từ đầu.

## 7. Bài học hệ thống

- Planner chỉ tốt bằng thống kê nó có. "Không deploy gì mà chậm" thường là **dữ liệu đổi** — phân bố, kích thước, tương quan.
- `VACUUM` ≠ `ANALYZE`: một dọn tuple chết, một cập nhật thống kê.
- Một tối ưu tạm thời (tắt autovacuum cho migration) để lại "nợ" âm thầm 3 tuần mới nổ.
- Thiết kế truy vấn/index sao cho plan tốt **không phụ thuộc** vào ước lượng chính xác là phòng thủ tốt nhất.
- Lý thuyết: [DB-06](../../../01-software-engineering/database/06-explain-analyze-planner/README.md) (đọc EXPLAIN), [DB-07](../../../01-software-engineering/database/07-statistics-bad-plans/README.md) (statistics), [DB-09](../../../01-software-engineering/database/09-vacuum-bloat/README.md) (vacuum/autovacuum), [DB-04](../../../01-software-engineering/database/04-index-types/README.md) (partial index).

</details>
