# DB-14 · Lab — Connection pool: HikariCP sizing & exhaustion

> **Mục tiêu:** sau lab này bạn *đo được* (1) chi phí mở connection mới vs mượn từ pool; (2) đường thông lượng & latency theo pool size cho workload CPU-bound và wait-bound — tìm "đầu gối"; (3) pool exhaustion nhìn từ app (timeout, pending) và từ DB (chỉ N phiên đang ngủ); (4) rò connection và log leak detection của HikariCP.
> **Thời lượng:** ~45 phút (bài đo chạy ~3 phút) · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn, cho PgBouncer)* | 24+ | `docker compose version` |

> Phần tự động chạy **offline** qua `EmbeddedPostgres` (PostgreSQL 14.15, `max_connections = 300`) + **HikariCP 5.1.0**. PG và client chạy **trên cùng một máy** → số đo phản ánh xu hướng, không phải năng lực của một DB server thật.
>
> ⚠️ `docker-compose.yml` (PostgreSQL + PgBouncer) **chưa chạy kiểm chứng** trong môi trường soạn — dùng cho phần tự khám phá.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                      # PG 16 (port 5445, max_connections=50) + PgBouncer (port 6432) — tùy chọn
├── pom.xml                                 # + HikariCP 5.1.0, slf4j 1.7 (để thấy log leak detection)
├── scripts/pool-observe.sql                # nhìn pool từ phía DB
├── src/main/java/lab/database/pool/
│   ├── PoolLab.java                        # connectionCost, sizing, exhaustion, leak
│   └── PoolLabRunner.java                  # CPU_SQL / WAIT_SQL + toàn bộ bài đo
├── src/test/java/lab/database/pool/
│   └── PoolLabTest.java                    # 5 test
└── solutions/lab/database/pool/solutions/  # lời giải E7 (DAO không rò), E8 (bulkhead)
    ├── LeakFreeDaoSolutionTest.java
    └── BulkheadPoolSolutionTest.java
```

## 2. Chạy

```powershell
mvn -B verify                 # 7 test (~2 phút)
mvn -B -q -DskipTests verify exec:java    # chỉ chạy bài đo (~3 phút)
```

## 3. Các bước thí nghiệm

### Bước 0 — Hiệu chỉnh
Runner in `CPU cores (logical)` và `CPU_SQL single-thread latency`. Ghi lại hai số này — mọi kết quả sau phụ thuộc vào chúng.

### Bước 1 — Chi phí connection (`[1]`)
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: mở mới một connection mất bao nhiêu ms? Mượn từ pool bao nhiêu µs? 30 lần mở mới tạo bao nhiêu process?

### Bước 2 — Sizing (`[2]`)
- **Làm gì:** 200 thread client, 3.000 request; pool `2, 4, 6, 12, 24, 48, 100, 200` cho `CPU_SQL`; pool `6, 24, 100, 200` cho `WAIT_SQL` (`pg_sleep(0.02)`).
- **Dự đoán:** vẽ trước đường req/s và p50 theo pool cho từng workload. Pool nào cho req/s cao nhất với CPU? Với WAIT?
- **Quan sát thêm:** `maxPoolWait` và `timeouts` — vì sao pool nhỏ có request chờ gần 30s dù p50 chỉ vài chục ms?

### Bước 3 — Exhaustion (`[3]`)
- **Làm gì:** pool `5`, `connectionTimeout=500ms`, 40 request đồng thời mỗi request `pg_sleep(1)`. Đo song song từ `HikariPoolMXBean` và `pg_stat_activity`.
- **Dự đoán:** bao nhiêu request thành công? DB thấy bao nhiêu phiên? Phiên đó đang làm gì?

### Bước 4 — Leak (`[4]`)
- **Làm gì:** DAO `leakyDao` quên `close()` ở nhánh return sớm; pool `3`, `leakDetectionThreshold=2000ms`.
- **Quan sát:** dòng `WARN ... Connection leak detection triggered ... stack trace follows` — stack trace trỏ tới dòng nào?

## 4. Kết quả của bạn

| Workload | Pool | req/s | p50 | p99 | maxPoolWait | timeouts |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| CPU | 2 | | | | | |
| CPU | 12 | | | | | |
| CPU | 200 | | | | | |
| WAIT | 6 | | | | | |
| WAIT | 200 | | | | | |

> **Số tham khảo của người soạn** — `Intel i5-11400H (6 core / 12 thread) / 16 GB / Windows 11`, JDK 21.0.10, EmbeddedPostgres **PostgreSQL 14.15**, HikariCP 5.1.0, 2026-12-07. `CPU_SQL` một mình: `30,0ms`.
> - `Tests run: 7, Failures: 0, Errors: 0` (5 lab + 2 lời giải)
> - `[1]` mở mới `26,3ms` · mượn pool `3,4µs` · `30` process khác nhau
> - `[2]` CPU (req/s · p50 · p99): pool 2 `47 · 51ms · 30.101ms (382 timeout)` · 4 `86 · 51 · 30.002 (190 timeout)` · 6 `106 · 58 · 28.104` · **12 `136 · 86 · 21.892`** · 24 `136 · 175 · 21.798` · 48 `131 · 335 · 22.700` · 100 `132 · 770 · 22.506` · 200 `130 · 1.491 · 3.145`
> - `[2]` WAIT (req/s · p99): pool 6 `192 · 15.357ms` · 24 `768 · 3.872ms` · 100 `3.188 · 921ms` · 200 `6.356 · 36ms`
> - `[3]` `ok=5, timedOut=35, peakThreadsAwaiting=38, peakActive=5, dbActiveSessions=5, dbWaitEvent=PgSleep`
> - `[4]` `leaked=3, nextBorrowTimedOut=true, elapsedMs=713, activeAfter=3` + 3 dòng `WARN ProxyLeakTask`
> - Lời giải E8: pool chung `10` → `ok=266, timeouts=234`; pool báo cáo `3` + OLTP `7` → `ok=500, timeouts=0, p99=607ms`

## 5. Giải thích kết quả

- `[1]` → README §3.1.
- `[2]` CPU → README §3.2: trần ở pool ≈ 12 logical core; sau đó CPU chia đều cho nhiều query hơn → p50 tăng tuyến tính, req/s đứng yên. Latency trung bình ≈ `200 / req/s` (Little's Law cho hệ đóng 200 client) bất kể pool. `maxPoolWait` rất lớn khi pool nhỏ cho thấy hàng chờ của HikariCP không công bằng tuyệt đối.
- `[2]` WAIT → backend không dùng CPU khi ngủ → thêm connection = thêm việc làm song song → tuyến tính.
- `[3]` → README §3.5: app thấy "cháy", DB thấy 5 phiên ngủ. Nguyên nhân nằm ở *thời gian giữ*, không ở số connection.
- `[4]` → README §3.6.

## 6. Biến thể để tự khám phá

- Đổi `CPU_SQL` thành query đọc một bảng lớn hơn `shared_buffers` (I/O-bound thật) — đầu gối dịch về đâu?
- Giảm client từ 200 xuống 20: pool 200 còn ý nghĩa gì không?
- Đặt `connectionTimeout = 1000` cho bài sizing: tỉ lệ timeout theo pool size?
- Với Docker: chạy `PoolLab.sizing` qua PgBouncer (port 6432, `transaction` mode, `default_pool_size = 10`) với Hikari pool `100` — thông lượng và p50 so với Hikari pool `10` nối thẳng PG? Nhớ thêm `prepareThreshold=0` vào JDBC URL nếu PgBouncer < 1.21.

## 7. Dọn dẹp

```powershell
docker compose down -v
mvn -q clean
```
