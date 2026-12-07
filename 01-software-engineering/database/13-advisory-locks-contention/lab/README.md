# DB-13 · Lab — Advisory locks & lock contention

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) session advisory lock sống sót qua `ROLLBACK`, xact lock thì không, và reentrant có đếm; (2) singleton job trên 8 "node" chỉ 1 node chạy; (3) session lock rò theo connection về pool; (4) advisory lock có giới hạn (`53200`) — khác row lock; (5) **một transaction idle + một `ALTER TABLE` chặn 50 query**, truy vết ra đúng gốc bằng CTE đệ quy; và `lock_timeout` cứu được.
> **Thời lượng:** ~40 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn, cho psql)* | 24+ | `docker compose version` |

> Phần tự động chạy **offline** qua `EmbeddedPostgres` (PostgreSQL 14.15). Thực hành tay dùng `docker-compose.yml` (PostgreSQL 16, port `5444`, đã bật `log_lock_waits`).

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                          # PG 16, port 5444, log_lock_waits=on
├── pom.xml
├── scripts/
│   ├── 01-schema.sql
│   ├── blocking-tree.sql                       # ⭐ truy vấn trực sự cố — giữ trong bộ công cụ của bạn
│   └── ddl-pileup-demo.sql                     # tái hiện tay bằng 3+ cửa sổ psql
├── src/main/java/lab/database/advisory/
│   ├── AdvisoryLocksLab.java                   # 5 thí nghiệm + BLOCKING_TREE_SQL
│   └── AdvisoryLocksLabRunner.java
├── src/test/java/lab/database/advisory/
│   └── AdvisoryLocksLabTest.java               # 6 test
└── solutions/lab/database/advisory/solutions/  # lời giải E6 (blocking tree + auto-terminate), E7 (mutex theo khóa)
    ├── BlockingTreeSolutionTest.java
    └── PerKeyMutexSolutionTest.java
```

## 2. Chạy

```powershell
mvn -B verify            # 9 test: lab + lời giải
mvn -B -q exec:java      # in kết quả
```

## 3. Các bước thí nghiệm

### Bước 1 — Phạm vi của advisory lock (`[1]`)
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: lấy `pg_advisory_lock(1)` trong transaction rồi `ROLLBACK` — phiên khác `pg_try_advisory_lock(1)` được không? Lock 2 lần, unlock 1 lần — còn giữ không? `pg_locks` có mấy dòng?

### Bước 2 — Singleton job (`[2]`)
- **Làm gì:** 8 thread ("node") cùng lúc gọi `pg_try_advisory_xact_lock(42)`; ai lấy được thì "chạy báo cáo" 300ms.
- **Dự đoán:** bao nhiêu node chạy? Các node còn lại chờ hay bỏ qua?

### Bước 3 — Rò khóa qua pool (`[3]`)
- **Làm gì:** request A lấy session lock rồi ném exception (không unlock). Connection khác thử lấy; chính connection đó thử lấy; sau `DISCARD ALL` thử lại.
- **Dự đoán:** 3 giá trị true/false.

### Bước 4 — Giới hạn (`[4]`)
- **Làm gì:** một transaction lấy tối đa 50.000 advisory xact lock khác nhau.
- **Dự đoán:** lấy được bao nhiêu? Lỗi gì? (So với DB-12: khóa 10.000 dòng không tốn gì trong `pg_locks`.)

### Bước 5 — DDL pile-up (`[5a]`, `[5b]`)
- **Làm gì:** T0 `BEGIN; SELECT count(*) FROM accounts;` rồi đứng yên. Một phiên chạy `ALTER TABLE accounts ADD COLUMN note TEXT`. 50 phiên chạy `SELECT sum(balance) FROM accounts`. Chạy `BLOCKING_TREE_SQL`. Lặp lại với `lock_timeout = 200ms` cho ALTER.
- **Dự đoán:** bao nhiêu reader bị chặn ở mỗi trường hợp? Gốc của cây là ai — ALTER hay T0? `blocked_total` bằng bao nhiêu?

## 4. Kết quả của bạn

| Thí nghiệm | Kết quả | Khớp dự đoán? |
| :--- | :--- | :---: |
| `[1]` session sau rollback / xact sau commit / reentrant / pg_locks | | |
| `[2]` số node chạy | | |
| `[3]` other / same / after DISCARD | | |
| `[4]` số khóa lấy được / SQLSTATE | | |
| `[5a]` readersBlocked / gốc / blocked_total | | |
| `[5b]` readersBlocked / trạng thái ALTER | | |

> **Số tham khảo của người soạn** — `Intel i5-11400H / 16 GB / Windows 11`, JDK 21.0.10, EmbeddedPostgres **PostgreSQL 14.15**, 2026-12-07:
> - `Tests run: 9, Failures: 0, Errors: 0` (6 lab + 3 lời giải)
> - `[1]` `sessionHeldAfterRollback=true, xactHeldAfterCommit=false, heldAfterOneUnlockOfTwo=true, advisoryRowsInPgLocks=1`
> - `[2]` `ran=1`
> - `[3]` `otherConnectionCanLock=false, sameConnectionCanLock=true, otherCanLockAfterDiscardAll=true`
> - `[4]` `maxLocksPerTx=64, maxConnections=300, acquiredBeforeError=34112, sqlState=53200`
> - `[5a]` `readersBlocked=50, readerAvgWaitMs=1225, ddl=OK` · cây: `root=T0(idle tx), blocked_total=51, max_depth=2, root_state=idle in transaction, root_query=SELECT count(*) FROM accounts`
> - `[5b]` `readersBlocked=0, readerAvgWaitMs=2, ddl=55P03`

## 5. Giải thích kết quả

- `[1]`–`[3]` → README §3.5. Session lock gắn với *phiên*, không với transaction; connection trong pool là một phiên sống lâu.
- `[4]` → README §3.5 điểm 4. Danh nghĩa `64 × 300 = 19.200` slot; thực tế được nhiều hơn do bảng băm được cấp dư — nhưng vẫn hữu hạn và dùng chung cả cluster.
- `[5a]` → README §3.3. `blocked_total = 51` = 1 ALTER (hard block bởi T0) + 50 reader (soft block bởi ALTER). `max_depth = 2`. `root_query` là câu vô hại cuối cùng của T0 — gốc không "đang chạy" gì.
- `[5b]` ALTER bỏ cuộc sau 200ms → hàng đợi trống → reader chạy ngay (`2ms`). Migration thất bại có thể retry; API sập thì không lấy lại được.

## 6. Biến thể để tự khám phá

- Trong `[5a]`, đổi T0 từ `SELECT` sang `SELECT ... FOR UPDATE` một dòng: cây có thay đổi không? (Khóa bảng của T0 giờ là `ROW SHARE`.)
- Đổi `ALTER TABLE ... ADD COLUMN` thành `CREATE INDEX` (không CONCURRENTLY): reader có bị chặn không? Còn writer (`UPDATE`)? Rồi thử `CREATE INDEX CONCURRENTLY`.
- Với Docker: bật `log_lock_waits` (đã bật sẵn), tái hiện pile-up bằng `scripts/ddl-pileup-demo.sql`, rồi `docker logs db-13-postgres` — tìm dòng `Wait queue:`.
- Thử `pg_cancel_backend(<pid của T0>)` khi T0 đang `idle in transaction` — có giải phóng được không? Rồi `pg_terminate_backend`.

## 7. Dọn dẹp

```powershell
docker compose down -v
mvn -q clean
```
