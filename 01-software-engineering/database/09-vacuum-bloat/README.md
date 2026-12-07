---
id: DB-09
title: "VACUUM, autovacuum & bloat"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-08]
related_lessons: []
related_existing: []
last_updated: 2026-11-28
---

# DB-09 · VACUUM, autovacuum & bloat

> **TL;DR** — Do MVCC in-heap của PostgreSQL giữ lại cả bản cũ lẫn bản mới trên trang chính, các lệnh `UPDATE`/`DELETE` liên tục đẻ ra **dead tuples**. **`VACUUM` thường chỉ biến dead tuples thành không gian trống nội bộ (`FSM` / Free Space Map) để tái sử dụng, KHÔNG tự trả dung lượng file về OS** (trong lab: `heapBytes` giữ nguyên `12,181,504` B sau plain `VACUUM` dù `deadTupleCount` về `0`!). Nguy hiểm hơn, một transaction mở quên commit ghim `OldestXmin` sẽ **vô hiệu hóa hoàn toàn `VACUUM`**, khiến bảng phình gấp 10× và tiến dần tới **thảm họa XID Wraparound** dừng ghi toàn cluster.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-08](../08-mvcc/README.md) |

**Phạm vi bắt buộc**
- dead tuples
- autovacuum thresholds
- bloat
- transaction ID wraparound
- long-running transaction chặn vacuum

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Transaction mở quên commit 3 ngày gây ra gì?
- Vì sao bảng 1GB dữ liệu lại chiếm 10GB?

**Ý tưởng lab / demo**
- Tạo bloat bằng update hàng loạt + transaction treo, đo kích thước và khắc phục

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

Ba triệu chứng kinh điển đánh sập production PostgreSQL mà không cần tăng lượng user:
1. Bảng chứa chỉ **`1 GB` dữ liệu thật (`live_tup`)** nhưng chiếm tới **`10–15 GB`** trên ổ đĩa (`heap` + `index` bloat); `Seq Scan` và backup đột nhiên chậm gấp 10×, `shared_buffers` toàn chứa trang rỗng.
2. Thứ Sáu có một developer (hoặc job BI) mở `BEGIN; SELECT ...` rồi đóng laptop đi nghỉ cuối tuần. Ba ngày sau ổ đĩa 100%, latency cả hệ thống tăng vọt vì **một transaction `idle in transaction` chặn `VACUUM` dọn rác của toàn bộ database**.
3. Một cluster chạy bền bỉ 2 năm bỗng dừng đột ngột với lỗi chí mạng: **`ERROR: database is not accepting commands to avoid wraparound data loss`** — toàn bộ hệ thống ngừng ghi!

Hiểu cơ chế **dead tuples, `autovacuum` thresholds, FSM, bloat và XID wraparound** là kỹ năng sinh tồn để vận hành PostgreSQL ở quy mô lớn.

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung bảng PostgreSQL giống **một dãy phòng trọ không có phép nới lùi tường ngoài**:
- Mỗi khi khách cũ đổi hợp đồng (`UPDATE`) hoặc trả phòng (`DELETE`), phòng cũ thành **"phòng bỏ không có rác" (`dead tuple`)**. Nếu có khách chờ xem sổ hộ khẩu cũ (**`OldestXmin`** từ một transaction dài ngày chưa đóng), ban quản lý (`VACUUM`) **bắt buộc phải giữ nguyên căn phòng đầy rác đó**.
- Khi không còn ai giữ sổ cũ nữa, **`VACUUM` (thường)** vào quét rác, ghi vào sổ trống nội khu (**Free Space Map — FSM**) rằng *"phòng này sẵn sàng đón khách mới"*, **NHƯNG dãy nhà vẫn dài nguyên như cũ (không đập bớt tường ngoài trả đất về OS!)** — ngoại trừ trường hợp vài phòng trống trơn nằm ngay ở cuối dãy.
- Muốn thu hẹp tòa nhà từ 10 dãy về đúng 1 dãy (`10 GB` → `1 GB`), bạn phải gọi đội xây dựng đập đi xây sang tòa nhà mới (**`VACUUM FULL`** — phải khóa cửa cấm toàn bộ người ra vào lúc chuyển nhà, hoặc dùng **`pg_repack`** để vừa chuyển vừa phục vụ!).

**Chỗ ẩn dụ không còn đúng:**
1. **Không chỉ dọn rác — `VACUUM` còn phải "đóng băng tuổi tác" (`FREEZE`):** XID của PostgreSQL là số 32-bit quay vòng. `VACUUM` có thêm nhiệm vụ định kỳ chuyển các dòng sống lâu năm thành trạng thái **Frozen (`all-frozen`)** để chúng không bị biến thành dữ liệu tương lai khi bộ đếm XID quay vòng!
2. **Thước đo phình to còn nằm ở B-tree Index:** Khi các non-HOT updates ([DB-01](../01-storage-page-heap-toast/README.md)) liên tục chèn con trỏ mới, index cũng bị phình nhiều lần và **plain `VACUUM` ít khi thu hẹp được kích thước B-tree index**, cần **`REINDEX INDEX CONCURRENTLY`**.

```mermaid
flowchart TB
    Tx["UPDATE / DELETE liên tục"] --> Dead["Sinh Dead Tuples trong Heap & Index"]
    Dead --> CheckTx{"Còn transaction cũ (idle in tx / REPEATABLE READ / repl slot) ghim OldestXmin?"}
    CheckTx -- "CÒN (3 ngày quên commit!)" --> Stuck["VACUUM BỊ CHẶN: không thể dọn Dead Tuples!"]
    Stuck --> Disaster1["Heap/Index phình 10x (Bloat) + relallvisible=0"]
    Stuck --> Disaster2["relfrozenxid KHÔNG tiến lên -> cận ngưỡng XID Wraparound dừng ghi!"]

    CheckTx -- "ĐÃ ĐÓNG (OldestXmin tiến)" --> Vac["VACUUM (autovacuum) chạy"]
    Vac --> FSM["Dọn Dead Tuples vào Free Space Map (FSM) + bật VM all-visible + FREEZE XID cũ"]
    FSM --> Size{"File trên OS có co lại ngay không?"}
    Size -- "Plain VACUUM" --> SameSize["KHÔNG co (giữ nguyên 12 MB / 10 GB) nhưng tái sử dụng chỗ trống cho INSERT mới"]
    Size -- "VACUUM FULL / pg_repack" --> Shrink["CO VỀ 1x (trả đĩa OS); VACUUM FULL giữ AccessExclusiveLock!"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Dead tuples, `autovacuum` thresholds & chi phí điều tiết (Cost-based Delay)

Worker `autovacuum` không chạy liên tục vì còn nhường I/O cho OLTP; nó thức dậy mỗi **`autovacuum_naptime`** (`1 phút`) và kiểm tra từng bảng theo 2 ngưỡng:

1. **Ngưỡng dọn rác (`VACUUM` thông thường do UPDATE/DELETE):**
   $$\text{Triggered when } \text{dead\_tuples} > \text{threshold} + \text{scale\_factor} \times \text{reltuples}$$
   - Giá trị mặc định: **`autovacuum_vacuum_threshold = 50`**, **`autovacuum_vacuum_scale_factor = 0.2` (`20%`)**.
   - **Cạm bẫy bảng lớn:** Với bảng `45,000,000` dòng (như `AutovacuumThresholdCalculator.java` tính ra), mặc định phải chờ **`9,000,050` dead tuples** mới kích hoạt autovacuum! Trong thời gian chờ đợi hàng triệu dead tuple tích tụ, toàn bộ bảng và index phình to rất nặng và Visibility Map mất sạch bit `all-visible`.
2. **Ngưỡng dọn cho bảng chỉ Insert (`INSERT`-only từ PG 13+):**
   - `autovacuum_vacuum_insert_threshold` (`1000`) + `autovacuum_vacuum_insert_scale_factor` (`0.2` = `20%`) — giúp `VACUUM` chạy trên bảng append-only để kịp cập nhật Visibility Map cho Index-Only Scan ([DB-03](../03-btree-index-internals/README.md)) và `FREEZE` XID.
3. **Cơ chế tiết lưu I/O (`autovacuum_vacuum_cost_limit` & `cost_delay`):** Để autovacuum không bóp nghẹt đĩa của ứng dụng, sau khi chạm đủ quota cost (`vacuum_cost_limit`, mặc định `200`, chia đều cho tối đa `autovacuum_max_workers = 3`), nó tự ngủ **`autovacuum_vacuum_cost_delay`** (`2ms` từ PG 12+, `20ms` ở các bản cũ hơn). Trên bảng ghi cực nặng SSD NVMe, quota `200` quá thấp khiến `autovacuum` chạy cả ngày không đuổi kịp tốc độ xả rác!

---

### 3.2 Vì sao bảng 1 GB dữ liệu lại chiếm 10 GB? (Câu hỏi sâu #2)

Qua lab [`VacuumLabRunner.java`](./lab/src/main/java/com/lab/db/VacuumLabRunner.java), bảng `5,000` rows ban đầu chỉ tốn **`1,114,112 bytes (~1.06 MB)`** heap và **`188,416 bytes`** index. Chỉ sau 10 lượt `UPDATE` toàn bảng:
- **`heapBytes` nhảy vọt lên `12,181,504 bytes` (`~10.9×` lớn hơn!)** và `indexBytes` nhảy lên `1,163,264 bytes` (`~6.2×`).

Tại sao bảng 1 GB lại phình lên 10 GB và **kẹt cứng ở đó**?
1. **Cập nhật non-HOT tạo hàng triệu phiên bản cũ:** Khi không còn chỗ trên page cũ (hoặc có index trên cột bị sửa), mỗi lần `UPDATE` sinh thêm 1 bản ghi mới → `10` lần update = `1` bản sống + `9`–`10` bản chết nằm trong heap!
2. **`autovacuum` không chạy kịp hoặc bị chặn bởi transaction cũ:** Trong `[3b]` của lab, ta gọi thẳng `VACUUM bloat_orders` nhưng vì còn 1 transaction `REPEATABLE READ` đang mở nên **`deadTupleCount` vẫn giữ nguyên `50,000`** (`0` rác được dọn!).
3. **Ngay cả khi `VACUUM` thường chạy xong, nó KHÔNG co file trên OS:** Nhìn bước `[4]` của lab sau khi đóng transaction treo và chạy `VACUUM bloat_orders`: **`deadTupleCount` rớt về `0`** và **`freeSpaceBytes` tăng từ `39 KB` lên `11,034,412 B` (~10.5 MB)** trong FSM — **NHƯNG `heapBytes` vẫn y nguyên `12,181,504 bytes` (`10.9×`)!**
   - Plain `VACUUM` chỉ có thể cắt bớt (`truncate`) vài page cuối cùng của file *nếu ở đuôi file có nhiều page trống hoàn toàn không còn bất kỳ live tuple nào*. Chỉ cần **1 live tuple duy nhất nằm ở page cuối cùng**, toàn bộ 10 GB file vẫn giữ nguyên kích thước vật lý trên ổ đĩa cho đến khi bạn chạy **`VACUUM FULL`** (hoặc `pg_repack`).

---

### 3.3 Transaction ID (XID) Wraparound & Transaction mở 3 ngày gây ra gì? (Câu hỏi sâu #1)

Mỗi write transaction trong PostgreSQL nhận một **XID 32-bit không dấu** (khoảng ~4.29 tỷ giá trị). Vì phép so sánh cũ-mới dùng **modular arithmetic (`2^31 ≈ 2.14 tỷ`)**: một XID quá `2^31` giao dịch so với hiện tại sẽ **bị hiểu nhầm là sinh ra ở "Tương Lai"**, khiến **toàn bộ dữ liệu cũ biến mất khỏi tầm nhìn (data loss)**!

Để ngăn thảm họa đó, PostgreSQL gắn cờ **`relfrozenxid`** trên mỗi bảng (XID chưa được freeze lâu đời nhất) và thực thi `FREEZE`:
- **`vacuum_freeze_min_age` (`50 triệu`):** XID cũ hơn 50M sẽ được đóng băng (đánh dấu `HEAP_XMIN_FROZEN` = visible với mọi thế hệ tương lai, không cần giữ số XID gốc).
- **`autovacuum_freeze_max_age` (`200 triệu`):** Khi `age(relfrozenxid) > 200M`, PostgreSQL bật **emergency anti-wraparound autovacuum** (chạy cưỡng bức kể cả khi `autovacuum = off`!).
- **Ngưỡng dừng khẩn cấp (~`2 tỷ` / `~2^31 - 3 triệu`):** Nếu `VACUUM` vẫn không freeze được để giảm `age`, PostgreSQL **cắt hoàn toàn mọi lệnh ghi (`INSERT`/`UPDATE`/`DELETE`)** trên toàn cluster để bảo toàn dữ liệu, buộc admin phải vào single-user mode hoặc xử lý `VACUUM FREEZE` khẩn cấp!

**Vậy một transaction mở quên commit 3 ngày (dù chỉ là `idle in transaction` hay `REPEATABLE READ` chỉ đọc!) gây ra 4 hậu quả dây chuyền:**
1. **Ghim chặt `OldestXmin` toàn cục:** Không cho bất kỳ `VACUUM`/`autovacuum` nào thu hồi các dead tuple sinh ra *sau* khi transaction đó bắt đầu (trong lab `[3b]`: `50,000` dead tuples không dọn nổi 1 dòng!). Bảng phình **10×** rất nhanh.
2. **Làm hỏng `Index-Only Scan`:** `VACUUM` không thể bật `all-visible` trong Visibility Map ([DB-03](../03-btree-index-internals/README.md)), `Heap Fetches` tăng vọt kéo IOPS lên trần.
3. **Ngăn `VACUUM` tiến `relfrozenxid` và giữ transaction wraparound horizon lại:** Nếu lưu lượng ghi cao (ví dụ hàng nghìn write/s suốt 3 ngày ≈ hàng trăm triệu XID), `age(relfrozenxid)` nhảy vọt kích hoạt anti-wraparound vacuum liên tục (không thu hồi được gì vẫn cứ chạy tốn CPU/IO!) và tiến tới **wraparound shutdown**.
4. **Nếu transaction đó lại nắm giữ `AccessShareLock` hoặc `RowExclusiveLock`:** Chặn luôn cả DDL migration ([DB-08](../08-mvcc/README.md)) và gây contention trên hàng nó từng chạm.

---

## 4. Code minh họa

### 4.1 Đo Bloat thực tế qua `pgstattuple` và chứng minh `OldestXmin` chặn `VACUUM`

Trích từ [`VacuumLabRunner.java`](./lab/src/main/java/com/lab/db/VacuumLabRunner.java) và [`VacuumBloatLab.java`](./lab/src/main/java/com/lab/db/VacuumBloatLab.java):

```java
// Trích VacuumLabRunner.java — staleTx (REPEATABLE READ) ghim snapshot TRƯỚC khi worker update 10 vòng
staleTx.setAutoCommit(false);
staleTx.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
try (Statement st = staleTx.createStatement()) {
    st.executeQuery("SELECT COUNT(*) FROM bloat_orders").close();
}

VacuumBloatLab.performBulkUpdates(worker, 10);
// heapBytes=12,181,504 (gấp 10.9x baseline 1,114,112!), deadTupleCount=50,000!

VacuumBloatLab.runPlainVacuum(worker);
// -> deadTupleCount VẪN = 50,000 (bị staleTx ghim OldestXmin chặn hoàn toàn!)

staleTx.commit(); // Giải phóng OldestXmin
VacuumBloatLab.runPlainVacuum(worker);
// -> deadTupleCount=0, freeSpaceBytes=11,034,412 (FSM!), NHƯNG heapBytes VẪN = 12,181,504!

VacuumBloatLab.runVacuumFull(worker);
VacuumBloatLab.runVacuumFreeze(worker);
// -> heapBytes co về đúng 1,114,112 và relFrozenXidAge=0!
```

**Sai vs Đúng khi xử lý bảng 100 GB bị bloat lên 500 GB trên Production:**

```sql
-- ❌ SAI: Chạy thẳng VACUUM FULL trên bảng orders có traffic -> giữ AccessExclusiveLock nhiều giờ = DOWNTIME toàn app!
VACUUM FULL orders;

-- ✅ ĐÚNG (lựa chọn 1): Điều chỉnh autovacuum giữ bloat không tái phát + dùng pg_repack (cơ chế shadow table + trigger online)
ALTER TABLE orders SET (
    autovacuum_vacuum_scale_factor = 0.01,
    autovacuum_vacuum_threshold = 1000,
    autovacuum_vacuum_cost_limit = 2000
);
-- Và xử lý index bloat zero-downtime bằng công cụ built-in:
REINDEX INDEX CONCURRENTLY idx_orders_created_at;
```

### 4.2 Legacy corner (Java 7 / JBoss / JDBC)

- **Cấu hình JBoss Datasource / Connection Pool thiếu timeout hoặc quên `rollback()`:** Trên nhiều hệ thống Java 7 + JBoss AS 7.1.1, lập trình viên mở `conn.setAutoCommit(false)`, chạy `SELECT ...`, gặp exception hay luồng xử lý rẽ nhánh trả connection về pool (hoặc ngắt kết nối chậm) **mà transaction không được đóng lại** → trên `pg_stat_activity` xuất hiện các session **`idle in transaction`** kéo dài hàng giờ / nhiều ngày! Đây là thủ phạm số 1 tạo ra bloat bất ngờ trên hệ thống legacy chạy JDBC thuần.
- **Cách chặn triệt để từ PostgreSQL:** Đặt tham số **`idle_in_transaction_session_timeout = '60s'`** (có từ PG 9.6+) trực tiếp ở role của app hoặc `postgresql.conf` — PG tự động kill mọi session Java quên `commit()`/`rollback()` quá 60 giây!

---

## 5. Quan sát & đo đạc

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\AutovacuumThresholdCalculator.java
```

**Output thực đo ghi nhận từ `VacuumLabRunner` (PostgreSQL 14.15, 5,000 rows ban đầu):**

```text
[1] Baseline (5,000 live rows):
  heapBytes=1,114,112 | indexBytes=188,416 | liveTupleCount=5,000 | deadTupleCount=0 | freeSpaceBytes=10,304 | relFrozenXidAge=3

[3a] Bloated with stale REPEATABLE READ tx still open (10 non-HOT update rounds):
  heapBytes=12,181,504 | indexBytes=1,163,264 | liveTupleCount=5,000 | deadTupleCount=50,000 | freeSpaceBytes=39,868 | relFrozenXidAge=13

[3b] After plain VACUUM while stale tx OPEN (cannot reclaim!):
  heapBytes=12,181,504 | indexBytes=1,163,264 | liveTupleCount=5,000 | deadTupleCount=50,000 | freeSpaceBytes=39,868 | relFrozenXidAge=13

[4] After closing stale tx + plain VACUUM (FSM freeSpace jumps, heapBytes unchanged!):
  heapBytes=12,181,504 | indexBytes=1,163,264 | liveTupleCount=5,000 | deadTupleCount=0 | freeSpaceBytes=11,034,412 | relFrozenXidAge=13

[5] After VACUUM FULL + FREEZE (disk reclaimed + XID age reset):
  heapBytes=1,114,112 | indexBytes=188,416 | liveTupleCount=5,000 | deadTupleCount=0 | freeSpaceBytes=10,304 | relFrozenXidAge=0
```

**Câu SQL giám sát production thiết yếu (chạy trên PG ≥ 9.6):**

```sql
-- 1. Tìm các bảng tích tụ dead tuple hoặc tuổi XID cao nhất:
SELECT relname, n_live_tup, n_dead_tup,
       round(n_dead_tup::numeric / GREATEST(n_live_tup, 1) * 100, 1) AS dead_pct,
       last_autovacuum, autovacuum_count
FROM pg_stat_user_tables ORDER BY n_dead_tup DESC LIMIT 10;

-- 2. Giám sát XID wraparound (cảnh báo khi > 50% của 2 tỷ = 1 tỷ):
SELECT datname, age(datfrozenxid) AS xid_age FROM pg_database ORDER BY xid_age DESC;

-- 3. Tìm 3 thủ phạm ghim OldestXmin (tx mở lâu / replication slot bỏ quên / 2PC prepared xact):
SELECT pid, state, now() - xact_start AS age, backend_xmin FROM pg_stat_activity WHERE backend_xmin IS NOT NULL;
SELECT slot_name, active, xmin, catalog_xmin FROM pg_replication_slots;
SELECT gid, prepared, owner FROM pg_prepared_xacts;
```

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Biện pháp | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **Plain `VACUUM` / `autovacuum`** | Non-blocking (không chặn đọc/ghi), cập nhật FSM & VM (`all-visible`), đẩy `relfrozenxid`. | **Không giảm kích thước file OS** nếu đuôi bảng còn live tuple; không nén lại index bloat nhiều. | Vận hành liên tục hằng ngày, giữ bảng ổn định ở trạng thái tái sử dụng chỗ trống (~10–20% headroom). |
| **`VACUUM FULL`** | Thu gọn cả heap lẫn index về kích thước nhỏ nhất (`1×`), trả sạch dung lượng cho OS. | **Giữ `AccessExclusiveLock` (chặn 100% SELECT/INSERT/UPDATE/DELETE)** và tốn thêm dung lượng đĩa tạm gấp đôi bảng trong lúc rewrite! | Bảo trì offline có downtime window hoặc trên bảng cực nhỏ / test lab. **Cấm chạy bừa trên bảng nóng prod.** |
| **`pg_repack` + `REINDEX CONCURRENTLY`** | Thu hồi tới 90% disk bloat giống `VACUUM FULL` nhưng **gần như zero-downtime** (chỉ xin lock ngắn lúc swap metadata). | Tốn I/O cao lúc copy bảng + nhân đôi dung lượng đĩa tạm thời trong quá trình chạy. | Bảng production lớn (hàng chục GB–TB) đã lỡ bị phình bloat nghiêm trọng cần cắt giảm dung lượng online. |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Replication Slot bị bỏ rơi (`active = false`) ghim XID và nhồi đầy WAL/bloat toàn cluster** — *Triệu chứng:* Debezium/CDC worker hoặc read replica bị tắt đi 1 tuần mà quên drop replication slot; `VACUUM` chạy không có bất kỳ kết nối `pg_stat_activity` nào treo mà bảng vẫn bloat + thư mục `pg_wal/` đầy 100% disk! *Nguyên nhân:* Logical/Physical Replication Slot (với `hot_standby_feedback`) lưu `xmin`/`catalog_xmin` và vị trí WAL cần giữ, ghim cứng cả `VACUUM` lẫn dọn WAL. *Cách tránh:* Đặt `max_slot_wal_keep_size` (PG 13+) và cảnh báo ngay trên Grafana khi `pg_replication_slots.active = false`.
2. **Để `autovacuum_vacuum_scale_factor = 0.2` cho bảng hàng chục–trăm triệu dòng** — *Triệu chứng:* Bảng nhỏ chạy êm, bảng `orders` 100M dòng tích lũy tới 15–20 triệu dead tuple mỗi lần mới được vacuum một lần → I/O spike dữ dội mỗi lần autovacuum nổ ra và bloat phình lớn. *Nguyên nhân:* 20% của 100M là 20 triệu dòng! *Cách tránh:* Chỉnh per-table `scale_factor` xuống `0.01` hoặc `0.005` (hoặc đặt `autovacuum_vacuum_scale_factor = 0` và dùng `autovacuum_vacuum_threshold = 50000` cố định).
3. **Chạy `ALTER TABLE ... SET (autovacuum_enabled = false)` để "tăng tốc bulk import" rồi quên bật lại** — *Triệu chứng:* Tốc độ import xong rất nhanh, 2 tháng sau bảng tăng kích thước vô hạn và bất ngờ dính emergency anti-wraparound shutdown! *Nguyên nhân:* Tắt `autovacuum` không tắt rủi ro XID wraparound — nó chỉ khiến `VACUUM` bị dồn ứ thành cú nổ chậm về sau. *Cách tránh:* Không bao giờ tắt vĩnh viễn `autovacuum`; nếu cần đẩy nhanh `VACUUM` sau import thì tăng **`autovacuum_vacuum_cost_limit`** và chạy tay `VACUUM ANALYZE` ngay sau đó.

---

## 8. Liên hệ thực tế công việc

Việc cụ thể có thể làm ngay tuần này trên hệ thống PostgreSQL của công ty:
- Chạy query soi bloat/dead tuple và **`age(datfrozenxid)`** trên `pg_database` + `pg_stat_user_tables`.
- Kiểm tra xem server đã cài **`idle_in_transaction_session_timeout`** khác `0` chưa (`SHOW idle_in_transaction_session_timeout;`). Nếu đang là `0`, hãy đề xuất đội DBA/DevOps bật tối thiểu `'60s'`–`'5min'` cho role ứng dụng Java (đặc biệt các hệ thống JDBC/Hibernate cũ dễ rò rỉ transaction!) để khóa vĩnh viễn kịch bản "1 session quên commit kéo sập cả database".

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Không có đáp án ở đây; đáp án nằm trong [solutions.md](./solutions.md).)

1. Tại sao sau khi đã dọn sạch `50,000` dead tuples về `0`, plain **`VACUUM` vẫn giữ nguyên `heapBytes = 12.18 MB`** trên ổ đĩa chứ không thu gọn về `1.11 MB`? Nó đưa chỗ trống đó đi đâu?
2. Kể tên **3 nguồn có thể ghim `OldestXmin`** chặn không cho `VACUUM` thu hồi dead tuples (một nguồn nằm trong `pg_stat_activity`, một nguồn nằm ngoài transaction đang chạy trên primary).
3. Một **transaction mở quên commit 3 ngày** trên production gây ra những hệ lụy gì (nêu đủ chuỗi tác động đến bloat, Visibility Map và XID wraparound)?
4. Giải thích công thức kích hoạt **`autovacuum`** và tại sao mặc định `scale_factor = 0.2` lại hỏng trên bảng 50 triệu dòng.
5. So sánh **`VACUUM`**, **`VACUUM FULL`**, và **`pg_repack` / `REINDEX CONCURRENTLY`** về lock nắm giữ và khả năng hoàn trả dung lượng về hệ điều hành.

---

## 10. Cheatsheet 1 trang

- **Công thức Autovacuum:** `dead_tuples > threshold (50) + scale_factor (0.2) * reltuples` (sửa bảng lớn: giảm `scale_factor` xuống `0.01`).
- **Plain `VACUUM` vs `VACUUM FULL`:**
  - `VACUUM`: Non-blocking, dọn dead tuple vào **FSM** (tái sử dụng nội bộ), cập nhật **Visibility Map**, freeze XID, **KHÔNG co file OS** (trừ page trống ở tận đuôi file).
  - `VACUUM FULL`: Co file về OS + rebuild index, **KHÓA `AccessExclusiveLock`** toàn bộ bảng → tránh dùng trên bảng nóng prod (thay bằng `pg_repack` + `REINDEX CONCURRENTLY`).
- **XID Wraparound:** Bộ đếm XID 32-bit (~2.14 tỷ nửa vòng). `autovacuum_freeze_max_age = 200M`; gần 2 tỷ sẽ **dừng mọi write** cluster.
- **Bảo vệ chống transaction treo:** Bật `idle_in_transaction_session_timeout = '60s'` + theo dõi `pg_replication_slots` + `pg_prepared_xacts`.

---

## 11. Tài liệu tham khảo

- [PostgreSQL Documentation — Routine Vacuuming & Preventing XID Wraparound Failures](https://www.postgresql.org/docs/current/routine-vacuuming.html) — đặc tả chi tiết FSM, VM, autovacuum formulas và XID wraparound.
- [PostgreSQL Documentation — `VACUUM` & `VACUUM FULL`](https://www.postgresql.org/docs/current/sql-vacuum.html) — hành vi lock, `FREEZE`, `ANALYZE`, và OS file truncation.
- [PostgreSQL Documentation — `pgstattuple` Extension](https://www.postgresql.org/docs/current/pgstattuple.html) — cách đo `dead_tuple_count`, `dead_tuple_len`, `free_space`.
- [The Internals of PostgreSQL — Chapter 6: Vacuum Processing (interdb.jp)](https://www.interdb.jp/pg/pgsql06.html) — từng bước thực thi bên trong `VACUUM`, `FSM`, `VM`, và `Freeze`.
- Alex Petrov, *Database Internals* (O'Reilly) — Space Reclamation, Compaction & MVCC Garbage Collection.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
