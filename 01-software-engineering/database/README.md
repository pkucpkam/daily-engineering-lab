# Database Internals (PostgreSQL)

PostgreSQL internals: storage, index, planner, MVCC, isolation, locking, connection pool.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** đọc `EXPLAIN ANALYZE` và sửa query chậm, chọn isolation level có lý do, và biết vì sao DB bỗng chậm lúc 3 giờ chiều.

### Bản đồ
```mermaid
flowchart LR
    P["Page, tuple"] --> I["Index B-tree"] --> E["Planner, EXPLAIN"]
    P --> M["MVCC: nhiều phiên bản một dòng"] --> V["VACUUM, bloat"]
    M --> S["Isolation level"] --> L["Khóa"]
    P --> W["WAL: bền vững"]
    L --> C["Connection pool, timeout"]
```
Hai ý chi phối mọi thứ trong PostgreSQL: **mọi thứ là page 8 KB**, và **UPDATE không sửa tại chỗ mà tạo phiên bản mới**.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hệ quả thực tế |
| :-- | :-- | :-- |
| Page | đơn vị đọc ghi, 8 KB | đọc 1 dòng cũng tốn cả page |
| MVCC | người đọc thấy ảnh chụp, không chặn người ghi | dòng chết tích lại, cần VACUUM |
| Selectivity | điều kiện lọc còn bao nhiêu phần trăm | index trên cột ít giá trị thường vô ích |
| Statistics | ước lượng để planner chọn cách chạy | thống kê cũ → plan tệ đột ngột |
| Write skew | hai transaction cùng đọc, ghi hai chỗ khác nhau, luật vỡ | cần SERIALIZABLE hoặc khóa tường minh |

### Thứ tự học
1. **Query nhanh:** [DB-03](./03-btree-index-internals/README.md) → [DB-05](./05-composite-covering-index/README.md) → [DB-06](./06-explain-analyze-planner/README.md) → [DB-07](./07-statistics-bad-plans/README.md), làm [INC-01](../../03-production-troubleshooting/incident-labs/01-n-plus-1-latency-spike/README.md), [INC-06](../../03-production-troubleshooting/incident-labs/06-slow-query-stale-stats/README.md).
2. **Dữ liệu đúng:** [DB-08](./08-mvcc/README.md) → [DB-10](./10-isolation-levels-anomalies/README.md) → [DB-11](./11-write-skew-serializable/README.md) → [DB-12](./12-row-locks-skip-locked/README.md), làm [INC-03](../../03-production-troubleshooting/incident-labs/03-db-deadlock/README.md), [INC-04](../../03-production-troubleshooting/incident-labs/04-lost-update-race/README.md).
3. **Vận hành:** [DB-14](./14-connection-pool-sizing/README.md) → [DB-15](./15-timeout-chain/README.md) → [INC-02](../../03-production-troubleshooting/incident-labs/02-db-pool-exhaustion/README.md) → [DB-16](./16-backup-pitr/README.md) → [INC-19](../../03-production-troubleshooting/incident-labs/19-backup-cannot-restore/README.md), cùng [DB-01](./01-storage-page-heap-toast/README.md), [DB-02](./02-wal-durability/README.md), [DB-09](./09-vacuum-bloat/README.md), [DB-04](./04-index-types/README.md). Khi cần: [DB-13](./13-advisory-locks-contention/README.md).
4. **Khi bảng lớn lên (khi cần):** [DB-17](./17-table-partitioning-archiving/README.md), làm [INC-22](../../03-production-troubleshooting/incident-labs/22-wal-disk-full/README.md).

### Tự thí nghiệm
- Mở hai cửa sổ `psql`, chạy hai transaction xen kẽ. Đây là cách học isolation nhanh nhất.
- `SELECT ctid, xmin, xmax, * FROM t` trước và sau một UPDATE.
- Tạo bảng 1 triệu dòng, so `EXPLAIN (ANALYZE, BUFFERS)` khi có và không có index.

### Kiểm tra cả chủ đề
<details><summary>Query 5 ms ở dev, 2 giây ở production. Năm giả thuyết?</summary>

(1) Dữ liệu khác cỡ nên plan khác. (2) Statistics cũ. (3) Bloat. (4) Đang chờ khóa, không phải chạy chậm. (5) Cache lạnh, hoặc plan chung của prepared statement. Kiểm bằng `EXPLAIN (ANALYZE, BUFFERS)`, `pg_stat_activity.wait_event`, `pg_stat_user_tables`.
</details>
<details><summary>Vì sao một transaction chỉ đọc, mở 6 tiếng, làm cả hệ chậm dần?</summary>

VACUUM không được dọn phiên bản mà ảnh chụp cũ đó còn có thể thấy. Bảng nào cập nhật nhiều sẽ phình ra. Đặt `idle_in_transaction_session_timeout`.
</details>

**Bẫy khi học:** thêm index cho mọi cột trong `WHERE`. Mỗi index làm mọi lần ghi chậm hơn; hãy đo trước và sau.
**Đọc thêm:** [Use The Index, Luke](https://use-the-index-luke.com/), [The Internals of PostgreSQL](https://www.interdb.jp/pg/).
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| DB-01 | [Storage: page, heap tuple, TOAST](01-storage-page-heap-toast/README.md) | Năm 1 · Q2 | ✍️ |
| DB-02 | [WAL, checkpoint & durability](02-wal-durability/README.md) | Năm 1 · Q2 | ✍️ |
| DB-03 | [B-tree index internals](03-btree-index-internals/README.md) | Năm 1 · Q2 | ✍️ |
| DB-04 | [Hash, GIN, GiST, BRIN, partial & expression index](04-index-types/README.md) | Năm 1 · Q2 | ✍️ |
| DB-05 | [Composite & covering index](05-composite-covering-index/README.md) | Năm 1 · Q2 | ✍️ |
| DB-06 | [EXPLAIN ANALYZE & Query planner](06-explain-analyze-planner/README.md) | Năm 1 · Q2 | ✍️ |
| DB-07 | [Statistics & bad plans](07-statistics-bad-plans/README.md) | Năm 1 · Q2 | ✍️ |
| DB-08 | [MVCC: xmin, xmax, snapshot](08-mvcc/README.md) | Năm 1 · Q2 | ✍️ |
| DB-09 | [VACUUM, autovacuum & bloat](09-vacuum-bloat/README.md) | Năm 1 · Q2 | ✍️ |
| DB-10 | [Isolation levels & anomalies](10-isolation-levels-anomalies/README.md) | Năm 1 · Q2 | ✍️ |
| DB-11 | [Write skew & SERIALIZABLE (SSI)](11-write-skew-serializable/README.md) | Năm 1 · Q2 | ✍️ |
| DB-12 | [Row locks, FOR UPDATE, SKIP LOCKED](12-row-locks-skip-locked/README.md) | Năm 1 · Q2 | ✍️ |
| DB-13 | [Advisory locks & lock contention](13-advisory-locks-contention/README.md) | Năm 1 · Q2 | ✍️ |
| DB-14 | [Connection pool: HikariCP sizing & exhaustion](14-connection-pool-sizing/README.md) | Năm 1 · Q2 | ✍️ |
| DB-15 | [Timeout chain: client → app → pool → DB](15-timeout-chain/README.md) | Năm 1 · Q2 | ✍️ |
| DB-16 | [Backup, PITR và khôi phục sau thảm họa](16-backup-pitr/README.md) | Năm 1 · Q2 | ✍️ |
| DB-17 | [Partition bảng lớn và lưu trữ dữ liệu cũ](17-table-partitioning-archiving/README.md) | Năm 1 · Q2 | ✍️ |

**Tài liệu gốc của chủ đề:** PostgreSQL Docs · Database Internals (Petrov) · Use The Index, Luke (use-the-index-luke.com) · The Internals of PostgreSQL (interdb.jp)

<!-- CURRICULUM:END -->
