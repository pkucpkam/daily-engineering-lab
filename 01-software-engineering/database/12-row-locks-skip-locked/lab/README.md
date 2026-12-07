# DB-12 · Lab — Row locks, FOR UPDATE, SKIP LOCKED

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) ma trận xung đột 4 mức row lock, đo bằng `NOWAIT`; (2) `UPDATE` thường không chặn FK check, `UPDATE` đổi PK thì có; (3) khóa 10.000 dòng mà `pg_locks` chỉ có 4 dòng — vì khóa nằm ở `xmax`; (4) hàng đợi khóa `transactionid` → `tuple`; (5) `FOR UPDATE` trên JOIN khóa cả hai bảng; (6) job queue `SKIP LOCKED` scale tuyến tính theo số worker còn `FOR UPDATE` thường thì không.
> **Thời lượng:** ~45 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn, cho psql)* | 24+ | `docker compose version` |

> Phần tự động chạy **offline** qua `EmbeddedPostgres` (PostgreSQL 14.15). Thực hành tay dùng `docker-compose.yml` (PostgreSQL 16, port `5443`) + `scripts/row-locks-demo.sql`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                         # PostgreSQL 16, port 5443 (tùy chọn)
├── pom.xml
├── scripts/
│   ├── 01-schema.sql                          # customers, orders (FK), jobs (+ partial index)
│   └── row-locks-demo.sql                     # 6 phần thực hành 2–3 cửa sổ psql
├── src/main/java/lab/database/rowlocks/
│   ├── RowLocksLab.java                       # 7 thí nghiệm
│   └── RowLocksLabRunner.java
├── src/test/java/lab/database/rowlocks/
│   └── RowLocksLabTest.java                   # 8 test khẳng định hành vi
└── solutions/lab/database/rowlocks/solutions/ # lời giải E6/E9 (lease queue), E7 (lock ordering)
    ├── LeaseQueueSolutionTest.java
    └── LockOrderingSolutionTest.java
```

## 2. Chạy

```powershell
mvn -B verify            # 12 test: lab + lời giải
mvn -B -q exec:java      # in toàn bộ kết quả (~45 giây, phần lớn là bài đo queue)
```

## 3. Các bước thí nghiệm

### Bước 1 — Ma trận xung đột (`[1]`)
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: tự điền ma trận 4×4 (ok / XX) trước khi xem output. Ô nào bạn chắc nhất? Ô nào đoán?

### Bước 2 — FK check và mức khóa của UPDATE (`[2]`)
- **Làm gì:** T1 `UPDATE customers SET name=...` (không commit) → T2 `INSERT INTO orders(customer_id=2)`. Lặp lại với T1 `UPDATE customers SET id=200`.
- **Dự đoán:** INSERT của T2 có bị chặn trong mỗi trường hợp không? Vì sao?

### Bước 3 — Row lock nằm ở đâu (`[3]`)
- **Làm gì:** `SELECT id FROM jobs FOR UPDATE` trên 10.000 dòng; từ phiên khác đếm `pg_locks` của phiên đó và đọc cột `xmax`.
- **Dự đoán:** `pg_locks` có khoảng bao nhiêu dòng cho phiên đó? `xmax` của các dòng là gì?

### Bước 4 — Hàng đợi khóa (`[4]`)
- **Làm gì:** T1 khóa `orders#10`; T2 rồi T3 `UPDATE` cùng dòng. Đọc `wait_event` và `pg_blocking_pids` của T2, T3.
- **Dự đoán:** T3 bị ai chặn — T1 hay T2?

### Bước 5 — NOWAIT / lock_timeout / SKIP LOCKED (`[5]`)
- **Dự đoán:** thời gian và kết quả của từng chính sách.

### Bước 6 — FOR UPDATE + JOIN (`[6]`)
- **Dự đoán:** sau `orders JOIN customers ... FOR UPDATE`, phiên khác có khóa được `customers#1` không? Với `FOR UPDATE OF o` thì sao? `LEFT JOIN ... FOR UPDATE` có chạy không?

### Bước 7 — Job queue (`[7]`)
- **Làm gì:** 600 job, mỗi job "xử lý" `Thread.sleep(5)` trong khi giữ row lock. Chạy `FOR_UPDATE` và `SKIP_LOCKED` với 1/2/4/8 worker. Kiểm tra `duplicates` (job xử lý > 1 lần) và `leftover` (job bị bỏ sót).
- **Dự đoán:** vẽ trước 2 đường jobs/s theo số worker.

## 4. Kết quả của bạn

| Thí nghiệm | Kết quả | Khớp dự đoán? |
| :--- | :--- | :---: |
| `[2]` non-key update / key update | | |
| `[3]` rowsLocked / pg_locks / xmax | | |
| `[4]` T2 chờ / T3 chờ | | |
| `[5]` NOWAIT / lock_timeout / SKIP LOCKED | | |
| `[6]` JOIN / OF / LEFT JOIN | | |

| Mode | 1 worker | 2 | 4 | 8 |
| :--- | ---: | ---: | ---: | ---: |
| FOR_UPDATE (jobs/s) | | | | |
| SKIP_LOCKED (jobs/s) | | | | |

> **Số tham khảo của người soạn** — `Intel i5-11400H / 16 GB / Windows 11`, JDK 21.0.10, EmbeddedPostgres **PostgreSQL 14.15**, `mvn -o -B verify exec:java`, 2026-12-07:
> - `Tests run: 12, Failures: 0, Errors: 0` (8 test lab + 4 test lời giải)
> - Lời giải E9: drain 400 job, 5 worker khỏe: `baseline=1357ms`, thêm 1 worker treo: `1348ms` (lease 0,5s)
> - `[1]` khớp bảng PG Docs (KEY SHARE chỉ xung đột với UPDATE; UPDATE xung đột với tất cả)
> - `[2]` `nonKeyUpdateThenChildInsert=OK, keyUpdateThenChildInsert=55P03`
> - `[3]` `rowsLocked=10000, pgLocksRowsForPid=4, xmaxIsLockerXid=true`
> - `[4]` `T2: Lock/transactionid, blockedBy=[T1]` · `T3: Lock/tuple, blockedBy=[T2]`
> - `[5]` `NOWAIT 55P03 2ms` · `lock_timeout=300ms 55P03 315ms` · `SKIP LOCKED OK(rows=0) 2ms`
> - `[6]` JOIN → `55P03` · `OF o` → `OK` · LEFT JOIN → `0A000: FOR UPDATE cannot be applied to the nullable side of an outer join`
> - `[7]` FOR_UPDATE: `64 / 64 / 64 / 64 jobs/s` · SKIP_LOCKED: `64 / 128 / 256 / 511 jobs/s` · `duplicates=0, leftover=0` ở mọi cấu hình
>
> Vì sao 1 worker chỉ 64 jobs/s với job 5ms? `Thread.sleep(5)` trên Windows ngủ ~15,6ms (độ phân giải timer mặc định). Trên Linux (sleep chính xác hơn) con số 1 worker *ước tính* ~150–190 jobs/s — chưa đo trong môi trường soạn. Tỉ lệ tuyến tính mới là điều cần quan sát.

## 5. Giải thích kết quả

- `[1]`, `[2]` → README §3.1. FK check lấy `FOR KEY SHARE`; UPDATE không đổi khóa lấy `FOR NO KEY UPDATE` → tương thích.
- `[3]` → README §3.2. Khóa ghi vào tuple, `pg_locks` chỉ có khóa cấp bảng + xid.
- `[4]` → README §3.3. Tuple lock là "vé xếp hàng"; người đầu hàng chờ xid của người giữ khóa.
- `[6]` → README §3.5.
- `[7]` → README §3.6. `FOR_UPDATE`: mọi worker cùng chờ dòng đầu; sau khi được nhả, EPQ thấy dòng đã `DONE` → bỏ qua và kéo dòng kế (thường lại đang bị khóa) → nối đuôi. `emptyPolls=0` cho thấy `LockRows` nằm *dưới* `Limit` nên vẫn trả đủ 1 dòng — chỉ là phải chờ lâu.

## 6. Biến thể để tự khám phá

- Đổi `workMs` thành `0` — `FOR_UPDATE` có còn đứng yên không? (Gợi ý: lúc này nút thắt chuyển sang round-trip và commit.)
- Bỏ partial index `jobs_pending_idx` và tăng lên 50.000 job: `EXPLAIN` câu claim, so thông lượng — điều gì xảy ra khi phần lớn bảng đã `DONE`?
- Trong `[3]`, sau khi khóa, chạy `SELECT pg_current_wal_lsn()` trước/sau → tính số byte WAL sinh ra chỉ vì `FOR UPDATE` (`pg_wal_lsn_diff`).
- Với Docker: `CREATE EXTENSION pgrowlocks; SELECT * FROM pgrowlocks('orders');` trong khi một phiên khác đang giữ `FOR SHARE` từ 2 transaction → quan sát cột `multi = true`.

## 7. Dọn dẹp

```powershell
docker compose down -v      # nếu đã dùng Docker
mvn -q clean
```
