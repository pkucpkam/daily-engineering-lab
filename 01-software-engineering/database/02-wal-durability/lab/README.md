# DB-02 · Lab — WAL, checkpoint & durability

> **Mục tiêu:** Đo trực tiếp sự tăng **`pg_current_wal_lsn()`** (bằng `pg_wal_lsn_diff`) sau `2,000 INSERT` và `CHECKPOINT`, kiểm chứng cấu hình `fsync` / `synchronous_commit` / `full_page_writes` trên **PostgreSQL 14.15 thật**, và so sánh TPS ghi nhỏ khi **`synchronous_commit = on`** vs **`off`**.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| PostgreSQL | Chạy tự động qua **EmbeddedPostgres (`14.15`)** (kèm `docker-compose.yml` + `pgbench` script) | Tự động khi chạy `mvn verify` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                  # Maven độc lập (Java 21 + EmbeddedPostgres + PG JDBC + JUnit 5)
├── docker-compose.yml                       # Tùy chọn chạy PostgreSQL 16 riêng để thực hành pgbench
├── scripts/
│   └── wal-pgbench.sql                      # Lệnh pgbench on/off và kiểm tra tham số WAL
├── src/
│   ├── main/java/com/lab/db/
│   │   ├── WalDurabilityLab.java            # Đo LSN growth, CHECKPOINT record & TPS sync_commit on/off
│   │   └── WalLabRunner.java                # Runner bật tường minh fsync=on để đo durability thực tế
│   └── test/java/com/lab/db/
│       └── WalLabTest.java                  # JUnit 5 kiểm chứng LSN monotonic & synchronous_commit off > on
└── solutions/
    └── WalSessionDurabilityHelper.java      # Lời giải E8: Chọn SET LOCAL synchronous_commit theo workload
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\WalSessionDurabilityHelper.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`WalLabTest`)
- Đảm bảo **2/2 test pass** với cấu hình `fsync = on` được bật tường minh trên `EmbeddedPostgres`:
  - `walLsnAdvancesMonotonicallyAcrossInsertsAndCheckpoint`: xác nhận `fsync=on`, `synchronous_commit=on`, `2,000` inserts sinh > 100 KB WAL và `CHECKPOINT` tiến LSN thêm.
  - `synchronousCommitOffIsSignificantlyFasterThanOn`: xác nhận tắt `synchronous_commit` đạt TPS cao hơn `on`.

### Bước 2 — Quan sát LSN, CHECKPOINT & Benchmark TPS (`[1]`, `[2]`, `[3]`)
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H · NVMe SSD · PostgreSQL 14.15 · JDK 21.0.10**):
  - `[1]` `walLevel=replica, fsync=on, synchronousCommit=on, walWriterDelay=200ms, fullPageWrites=on, maxWalSize=1GB`
  - `[2]` `Before 2,000 inserts: 0/17207A0 -> After: 0/179C788 (507,880 WAL bytes) -> After CHECKPOINT: 0/179C838 (508,056 bytes)`
  - `[3]` `4 threads x 120 auto-commit tx = 480 COMMITs`:
    - `synchronous_commit = on`: **`157 ms` (`3,057.3 TPS`)**
    - `synchronous_commit = off`: **`126 ms` (`3,809.5 TPS`)**
    *(Lưu ý: Trên Windows NVMe write-back cache + 4 thread Group Commit chênh lệch ~25%; trên đĩa cloud/EBS không cache hoặc chạy `pgbench` đơn luồng sự cách biệt còn lớn hơn nhiều — xem [scripts/wal-pgbench.sql](./scripts/wal-pgbench.sql).)*

### Bước 3 — Chạy Session Durability Solution (`solutions/`)
- Chạy `java .\solutions\WalSessionDurabilityHelper.java` kiểm chứng dùng **`SET LOCAL synchronous_commit`** thay vì thay đổi cấp session pool.

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích chính xác `COMMIT` trả về thì phần nào đã xuống đĩa, phần nào còn ở `shared_buffers`.
- [ ] Giải thích được tại sao tắt `synchronous_commit` an toàn cấu trúc hơn hẳn tắt `fsync`.
- [ ] Hiểu rõ lý do dùng `SET LOCAL` bên trong transaction với HikariCP connection pool.
