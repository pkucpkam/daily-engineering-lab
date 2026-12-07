---
id: DB-02
title: "WAL, checkpoint & durability"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-01]
related_lessons: [DB-01, DB-08, DB-09]
related_existing: []
last_updated: 2026-11-28
---

# DB-02 · WAL, checkpoint & durability

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-01](../01-storage-page-heap-toast/README.md) |

**Phạm vi bắt buộc**
- write-ahead logging
- fsync
- checkpoint
- synchronous_commit
- crash recovery
- WAL cho replication

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- COMMIT trả về thì dữ liệu đã nằm trên đĩa chưa?
- synchronous_commit=off đánh đổi gì?

**Ý tưởng lab / demo**
- Đo TPS với synchronous_commit on/off bằng pgbench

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

Trong một hệ thống ngân hàng hay thương mại điện tử, chữ **D — Durability** trong ACID là ranh giới giữa *"tiền không bao giờ biến mất"* và *"sự cố mất trắng cả bảng dữ liệu lúc cúp điện"*! Nhưng hiểu lầm kiến trúc ghi đĩa của PostgreSQL tạo ra 3 thảm họa phổ biến:

1. **Tắt `fsync = off` hoặc chạy benchmark trên container Docker / `EmbeddedPostgres` mặc định rồi tin PostgreSQL chịu được hàng chục ngàn TPS ghi mỗi giây:** Khi tắt `fsync` (lưu ý `EmbeddedPostgres` mặc định đặt `fsync=off` để test nhanh!), chỉ một lần sập điện đột ngột có thể **làm hỏng cấu trúc trang dữ liệu (`torn page`) khiến toàn bộ DB không khởi động lại được!**
2. **Đặt `checkpoint_timeout` quá nhỏ (`1 phút`) hoặc `max_wal_size` quá bé:** Dẫn đến **Bão Checkpoint + `full_page_writes`** — sau mỗi Checkpoint, lần đầu đụng lại bất kỳ trang 8KB nào cũng buộc PostgreSQL chép **nguyên cả 8,192 bytes ảnh trang** vào WAL làm IOPS đĩa và băng thông WAL tăng đột biến gấp 5–10x!
3. **Không phân biệt được `synchronous_commit = off` với `fsync = off`:** Không biết cách dùng `SET LOCAL synchronous_commit = 'off'` an toàn riêng cho các transaction clickstream/log không quá nhạy cảm để tăng TPS mà vẫn giữ 100% an toàn cấu trúc toàn cụm DB!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung PostgreSQL giống như một **cửa hàng bận rộn dùng cuốn Sổ Nháp Tuần Tự (`WAL`) trước khi xếp hàng hóa lên kệ (`Data Files`)**:

- Nếu mỗi giao dịch `UPDATE`/`INSERT` đều nhảy lung tung tìm đúng trang `8KB` trên hàng chục file bảng & index để ghi thẳng ra đĩa (*Random Write I/O*), ổ cứng sẽ chết nghẽn ở vài trăm TPS!
- Thay vào đó, PostgreSQL áp dụng quy tắc vàng **WAL (*Write-Ahead Logging*)**:
  1. Sửa bảng trong **RAM (`shared_buffers`)** — trang RAM đó được đánh dấu *Dirty Page*, **CHƯA** vội ghi ra file bảng `.dat` trên đĩa!
  2. Ghi nối tiếp một dòng mô tả thay đổi (*WAL Record*, có số thứ tự **`LSN — Log Sequence Number`** như `0/179C788`) vào bộ đệm **`wal_buffers`**, rồi khi `COMMIT`, **`fsync` tuần tự 1 mạch vào file WAL (`pg_wal/`)**! Vì ghi nối tiếp (*Sequential Write I/O*) nhanh gấp hàng chục lần Random I/O!
  3. Định kỳ, tiến trình nền **`Checkpointer`** mới bình tĩnh đẩy toàn bộ các *Dirty Pages* trong `shared_buffers` xuống file bảng thật sự và đánh dấu một cột mốc **Redo Point (`CHECKPOINT`)**!

```mermaid
flowchart LR
    TX["SQL COMMIT"] --> SB["1. Sửa trang 8KB trong RAM<br/>(Dirty Page ở shared_buffers)"]
    TX --> WB["2. Ghi WAL Record (LSN)<br/>vào wal_buffers"]
    WB -->|"COMMIT (nếu synchronous_commit=on)"| WALF["3. fsync() xuống pg_wal/<br/>(Sequential I/O cực nhanh -> COMMIT trả OK!)"]
    SB -.->|"Chậm hơn, định kỳ ở nền<br/>Checkpointer / bgwriter"| DATA["4. Flush Dirty Pages xuống Heap/Index Data Files"]
    WALF -.->|"Stream WAL bytes<br/>(wal_level=replica)"| REP["5. Standby Replica<br/>& Point-in-Time Recovery (PITR)"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Trả lời câu hỏi sâu #1: `COMMIT` trả về thì dữ liệu đã nằm trên đĩa chưa?

Câu trả lời chuẩn xác theo kiến trúc PostgreSQL là **"MỘT NỬA CÓ, MỘT NỬA CHƯA!"**:
- **Bản ghi dữ liệu thực (trang Heap 8KB & B-Tree Index files):** **THƯỜNG CHƯA NẰM TRÊN ĐĨA!** Chúng vẫn đang là *Dirty Pages* nằm trong RAM (`shared_buffers`) chờ Checkpointer hoặc `bgwriter` đẩy xuống từ từ.
- **Nhật ký WAL (`pg_wal/`) với cấu hình mặc định (`synchronous_commit = on`, `fsync = on`):** **ĐÃ ĐƯỢC `fsync` AN TOÀN XUỐNG ĐĨA TRƯỚC KHI LỆNH `COMMIT` TRẢ OK CHO CLIENT!**
- *(Trường hợp ngoại lệ: nếu `synchronous_commit = off`, thậm chí chính WAL record cũng vẫn nằm tạm trong `wal_buffers`/OS cache lúc `COMMIT` trả về!)*

### 3.2 `Checkpoint`, `full_page_writes` & Crash Recovery

1. **Crash Recovery hoạt động ra sao khi mất điện đột ngột?**
   - Khi PostgreSQL khởi động lại sau crash, nó tìm vị trí **Redo LSN của lần Checkpoint hoàn chỉnh cuối cùng** (nằm trong `pg_control`).
   - Đọc tuần tự toàn bộ WAL records từ Redo LSN đó tới cuối file `pg_wal/` và **tái thực thi (Redo)** tất cả các giao dịch đã COMMIT lên các trang dữ liệu, trả toàn bộ DB về trạng thái nhất quán hoàn toàn!
2. **Tại sao bắt buộc phải bật `full_page_writes = on` (`8KB` FPI)?**
   - Hệ điều hành/ổ đĩa thường ghi theo block `4 KB` (trong khi 1 page PostgreSQL dài `8 KB`). Nếu điện cúp đúng giữa lúc Checkpointer mới ghi được **nửa đầu 4KB** của trang ra đĩa (*Torn Page*), chỉ dùng WAL delta sẽ không phục hồi được!
   - Vì vậy với `full_page_writes = on`, **lần đầu tiên một trang 8KB bị sửa SAU MỖI CHECKPOINT**, PostgreSQL ghi **nguyên ảnh đầy đủ 8,192 bytes của trang đó (*Full-Page Image — FPI*)** vào WAL (câu trả lời vì sao Checkpoints chạy quá dày làm dung lượng `pg_wal` phình khổng lồ!).

### 3.3 Trả lời câu hỏi sâu #2: `synchronous_commit = off` đánh đổi gì? (vs `fsync = off`)

PostgreSQL cung cấp **5 mức `synchronous_commit`** (`off`, `local`, `remote_write`, `on`, `remote_apply`). Hiểu nhầm giữ `synchronous_commit = off` và `fsync = off` là lỗi chết người:

| Tham số | Khi `COMMIT` đợi cái gì? | Rủi ro khi sập điện OS / mất node | Rủi ro hỏng cấu trúc DB (*Corruption*)? |
| :--- | :--- | :--- | :---: |
| **`fsync = on` + `sync_commit = on` (mặc định)** | Đợi WAL record được `fsync()` xuống đĩa | **0 giao dịch đã COMMIT bị mất** trên single node | **KHÔNG** |
| **`fsync = on` + `sync_commit = remote_apply`** | Đợi Standby Replica nhận + áp dụng xong WAL | Chịu được chết luôn 1 node vật lý (Synchronous Replication) | **KHÔNG** |
| **`fsync = on` + `synchronous_commit = off`** | **KHÔNG đợi WAL `fsync`!** Background `walwriter` tự flush mỗi `wal_writer_delay` (`200ms`) | **Có thể mất tối đa `~3 * wal_writer_delay` (`~0.6s`)** các giao dịch vừa COMMIT ngay trước khi sập điện! | **KHÔNG!** (Toàn vẹn cấu trúc 100%, vì WAL vẫn viết đủ trước khi Data pages kịp flush!) |
| **`fsync = off` (CẤM TRÊN PROD!)** | Không bao giờ gọi OS `fsync()` | Mất dữ liệu không đoán được | **CÓ — NGUY CƠ HỎNG CẢ DATABASE (CORRUPTION) KHÔNG KHỞI ĐỘNG LẠI ĐƯỢC!** |

**Cách dùng thực chiến cực hay (`Session/Transaction Level`):**
Bạn **KHÔNG** phải tắt `synchronous_commit` cho cả hệ thống! Giữ mặc định `on` toàn cục (cho giao dịch tiền, đơn hàng), và chỉ tắt theo từng transaction log/analytics bằng:
`SET LOCAL synchronous_commit = 'off';`!

### 3.4 WAL cho Replication (`wal_level = replica` / `logical`)

WAL không chỉ dùng để hồi phục sự cố trên 1 máy:
- **Streaming Physical Replication (`wal_level = replica`):** Standby Replica mở kết nối TCP nhận liên tục luồng bytes WAL (qua *WAL Sender* $\to$ *WAL Receiver*) và phát lại đúng từng thay đổi byte ở trang đĩa, tạo ra bản sao Read Replica đồng bộ gần thời gian thực.
- **Logical Replication & Debezium CDC (`wal_level = logical`):** Ghi thêm thông tin logical tuple vào WAL để đẩy thay đổi từng bảng sang Kafka (*Change Data Capture*) hoặc nâng cấp major version gần như 0 downtime.

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/db/WalDurabilityLab.java](./lab/src/main/java/com/lab/db/WalDurabilityLab.java) và [WalSessionDurabilityHelper.java](./lab/solutions/WalSessionDurabilityHelper.java):

```sql
-- Kiểm tra cấu hình Durability hiện tại trên PostgreSQL:
SHOW wal_level;
SHOW fsync;
SHOW synchronous_commit;
SHOW full_page_writes;

-- Theo dõi tốc độ sinh WAL (bytes) giữa 2 thời điểm:
SELECT pg_wal_lsn_diff('0/179C788'::pg_lsn, '0/17207A0'::pg_lsn); -- 507,880 bytes!

-- Bật giao dịch hiệu năng cao riêng cho bảng Audit/Clickstream mà không ảnh hưởng Payment:
BEGIN;
SET LOCAL synchronous_commit = 'off';
INSERT INTO clickstream_events (...) VALUES (...);
COMMIT;
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1 / JDBC)

1. **Dùng JDBC batch & Transaction gộp trên Java 7:** Một lỗi rất phổ biến khi chuyển batch job trên JBoss AS 7.1.1 là để `connection.setAutoCommit(true)` mặc định bên trong vòng lặp `for (int i = 0; i < 10_000; i++) ps.executeUpdate();`! Mỗi vòng `for` trở thành **1 `COMMIT` riêng lẻ = 1 lần `fsync()` đĩa** (`10,000` lần fsync tốn hàng chục giây trên đĩa thật!). Chỉ cần bọc **`conn.setAutoCommit(false); ... ps.addBatch(); ps.executeBatch(); conn.commit();`**, bạn giảm từ `10,000` lần chờ WAL `fsync` xuống **còn `1` lần duy nhất**!
2. **Nếu vẫn đang chạy Oracle / SQL Server trong legacy app:** Tương đương của WAL trong Oracle là **Redo Log** (`LGWR` flush xuống `redo*.log` khi `COMMIT`, trong khi `DBWn` ghi Dirty Blocks từ Buffer Cache sau) và **Archive Log**. Bản chất cơ chế *Write-Ahead Logging* giống hệt nhau!

---

## 5. Quan sát & đo đạc

Chạy lab trực tiếp trên **PostgreSQL 14.15 thật (EmbeddedPostgres 2.1.0, bật tường minh `fsync=on`, `synchronous_commit=on`, `full_page_writes=on`)** trên **Windows 11 Home · Intel Core i5-11400H · JDK 21.0.10**:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo trực tiếp:
1. **Unit Tests (`WalLabTest`):** **2/2 tests pass** (`13.41 s`).
2. **Tham số Durability xác nhận (`[1]`):**
   `walLevel=replica, fsync=on, synchronousCommit=on, walWriterDelay=200ms, fullPageWrites=on, maxWalSize=1GB`.
   *(Phát hiện thực nghiệm quý giá khi chạy test đầu tiên: `EmbeddedPostgres` mặc định đặt `fsync=off` để tăng tốc test unit — phải bật `.setServerConfig("fsync", "on")` mới đo được chi phí `fsync` thật!)*
3. **Đo LSN & WAL bytes sinh ra qua `INSERT` + `CHECKPOINT` (`[2]`):**
   - Trước 2,000 inserts: `0/17207A0`
   - Sau 2,000 inserts: `0/179C788` (**sinh ra `507,880` bytes WAL**)
   - Sau `CHECKPOINT`: `0/179C838` (**tổng `508,056` bytes**, tăng thêm `176` bytes bản ghi checkpoint vào WAL!)
4. **Đo TPS với `synchronous_commit = on` vs `off` (`4 threads x 120 auto-commit = 480 COMMITs`, `fsync=on` trên SSD NVMe Windows):**
   - `synchronous_commit = on`: `157 ms` (**`3,057.3 TPS`**)
   - `synchronous_commit = off`: `126 ms` (**`3,809.5 TPS`**)
   *(Ghi chú kỹ thuật chính xác: trên ổ NVMe SSD laptop Windows có DRAM write-back cache + 4 thread hưởng tối ưu Group Commit của PostgreSQL, chênh lệch `on` vs `off` là `~25%`; trên ổ đĩa cloud EBS/HDD hoặc kết nối 1 thread tuần tự không gộp Group Commit, tắt `synchronous_commit` thường tăng TPS gấp `5x–30x`! Hãy tự kiểm chứng thêm với `pgbench` trên Docker Linux trong [scripts/wal-pgbench.sql](./lab/scripts/wal-pgbench.sql).)*

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cấu hình WAL / Commit | Điểm mạnh | Đánh đổi / Rủi ro | Khi nào **NÊN / KHÔNG** dùng |
| :--- | :--- | :--- | :--- |
| **`synchronous_commit = on` (mặc định)** | Không mất 1 giao dịch nào khi sập app hoặc cúp điện bất ngờ | Đợi tối thiểu 1 vòng `fsync` đĩa ở mỗi `COMMIT` | **MẶC ĐỊNH cho mọi giao dịch tiền, đơn hàng, tồn kho** |
| **`SET LOCAL synchronous_commit = 'off'`** | Tăng TPS ghi nhỏ, giảm độ trễ commit; **không hỏng cấu trúc DB** | Có thể mất tối đa `~0.6s` giao dịch cuối khi sập OS | Chỉ dùng cho **log tracking, view count, session heartbeat** có thể chịu mất vài trăm ms gần nhất; **CẤM** dùng cho thanh toán! |
| **`wal_level = logical`** | Mở khóa Debezium CDC / Kafka / Zero-downtime upgrade | Ghi nhiều dữ liệu hơn vào WAL (tăng chi phí đĩa/băng thông); nếu quên slot CDC làm tràn sạch đĩa `pg_wal`! | Chỉ bật khi thật sự dùng CDC / Logical Replication |
| **Tắt `fsync = off` hoặc `full_page_writes = off`** | Đạt TPS giả tạo cao nhất | **Mất/hỏng cấu trúc toàn bộ cơ sở dữ liệu** khi cúp điện | **KHÔNG BAO GIỜ dùng trên production** (chỉ chấp nhận trên DB test vứt đi sau vài phút) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Bỏ quên Inactive Replication Slot làm `pg_wal/` phình đầy 100% ổ đĩa và đánh sập Primary DB** — *Triệu chứng:* Đĩa server DB đột ngột đầy nghẹt sau vài ngày tắt con Replica hoặc connector Debezium! *Nguyên nhân:* PostgreSQL bị cấm xóa các file WAL cũ chưa được Replication Slot xác nhận đã tiêu thụ! *Cách tránh:* Cấu hình **`max_slot_wal_keep_size`** (PG 13+) và đặt monitor alert kích thước `pg_wal` / `pg_replication_slots.active = false`!
2. **Vòng lặp `for` gọi `INSERT` với `autoCommit = true` khiến mỗi dòng chịu 1 lượt `fsync` WAL** — *Triệu chứng:* Import 50,000 dòng mất 10 phút dù DB CPU `5%`! *Cách tránh:* Gộp nhiều dòng vào 1 transaction (`autoCommit = false` + `executeBatch()` / multi-row `INSERT` / `COPY`), kích hoạt **Group Commit** gom hàng trăm dòng chung 1 lệnh `fsync()`.
3. **Đặt `checkpoint_timeout` quá ngắn hoặc `max_wal_size` quá nhỏ** — *Triệu chứng:* Cứ đều đặn mỗi 2–3 phút, DB bị spike I/O write và latency API tăng vọt gấp 10x rồi dịu xuống! *Nguyên nhân:* Checkpoint chạy quá thường xuyên liên tục xóa sạch trạng thái trang cũ và kích hoạt **`full_page_writes`** đẩy hàng trăm MB ảnh 8KB vào WAL ngay sau đó! *Cách tránh:* Tăng `max_wal_size` (ví dụ `4 GB–16 GB`), đặt `checkpoint_timeout = 15min–30min`, và giữ `checkpoint_completion_target = 0.9` để dàn đều tốc độ flush.

---

## 8. Liên hệ thực tế công việc

1. Kiểm tra ngay các job đồng bộ / import dữ liệu trong **Java 7 / Spring JDBC / Hibernate** xem có đang chạy `autoCommit = true` từng câu lẻ không — gộp chunk `500–1000` dòng mỗi `COMMIT` giảm áp lực WAL `fsync` tức thì!
2. Kiểm tra trên PostgreSQL server thực tế: xác nhận **`fsync = on`**, **`full_page_writes = on`**, đọc `checkpoint_timeout` + `checkpoint_completion_target` và kiểm tra xem có replication slot mồ côi nào đang giữ `pg_wal` không (`SELECT slot_name, active FROM pg_replication_slots;`).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Khi một transaction chạy `COMMIT` và nhận về `OK` (với cấu hình mặc định), dữ liệu đã nằm xuống file bảng `.dat` trên đĩa chưa? Dữ liệu thực sự nằm ở đâu?
2. Giải thích vai trò của **`Checkpointer`** và lý do tại sao phải bật **`full_page_writes = on`** (khái niệm *Torn Page*) dù đã có WAL?
3. So sánh chi tiết **`synchronous_commit = off`** so với **`fsync = off`**: cái nào làm hỏng cấu trúc DB (*corruption*), cái nào chỉ làm mất dữ liệu gần nhất?
4. Vì sao `checkpoint_timeout` quá nhỏ (`1 phút`) lại gây ra **"Bão ghi đĩa" (WAL bloat + IOPS spike)**?
5. Trình bày vai trò của WAL đối với **Streaming Physical Replication** và **Logical Replication / Debezium CDC**.

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Luồng ghi `COMMIT`** | Sửa `shared_buffers` (Dirty Page trong RAM) + viết WAL record tuần tự $\to$ **`fsync()` `pg_wal/`** xong mới báo `COMMIT OK`! |
| **Checkpoint** | Tiến trình nền đẩy Dirty Pages từ `shared_buffers` ra đĩa và đánh dấu **Redo Point** cho Crash Recovery (chỉnh `checkpoint_completion_target = 0.9`) |
| **`full_page_writes = on`** | Lần sửa đầu tiên mỗi trang 8KB **sau Checkpoint** ghi nguyên cả trang vào WAL để chống **Torn Page `4KB/8KB`** khi cúp điện |
| **`synchronous_commit = off`** | Không đợi WAL `fsync` tại `COMMIT`; tăng TPS, **có thể mất `~0.6s` tx cuối**, nhưng **KHÔNG làm hỏng DB** (khác `fsync = off` = phá DB!) |
| **Replication & Batching** | `wal_level = replica` (Physical) / `logical` (CDC, nhớ set **`max_slot_wal_keep_size`**!); Java JDBC hãy gom chunk thay vì 1 dòng 1 `COMMIT` |

---

## 11. Tài liệu tham khảo

- PostgreSQL Documentation, [*Chapter 29: Reliability and the Write-Ahead Log (WAL)*](https://www.postgresql.org/docs/current/wal.html).
- Hironobu Suzuki, [*The Internals of PostgreSQL — Chapter 9 (Write-Ahead Logging — WAL)*](https://www.interdb.jp/pg/pgsql09.html).
- Alex Petrov, *Database Internals* — Chapter 3 & 5 (*WAL & Durability / Recovery*).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DB-03 · B-tree index internals](../03-btree-index-internals/README.md)
