# DB-15 · Lab — Timeout chain: client → app → pool → DB

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) mỗi loại timeout dừng cái gì và để lại gì trên DB — đặc biệt `socketTimeout` để lại query "ma"; (2) chuỗi timeout sai làm DB chạy 60 giây cho không ai và chiếm pool 12 giây; (3) chuỗi timeout đúng làm mọi client nhận lỗi trước deadline, DB hồi phục dưới 1 giây, traffic khỏe không bị ảnh hưởng.
> **Thời lượng:** ~40 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Chạy **offline** qua `EmbeddedPostgres` (PostgreSQL 14.15) + HikariCP 5.1.0 + pgjdbc 42.7.4. Không cần Docker.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml
├── scripts/ghost-queries.sql                   # tìm query ma / idle in transaction, cấu hình theo role
├── src/main/java/lab/database/timeout/
│   ├── TimeoutLab.java                         # timeoutKinds, chain(ChainConfig)
│   └── TimeoutLabRunner.java                   # cấu hình WRONG / RIGHT / RIGHT_HEALTHY
├── src/test/java/lab/database/timeout/
│   └── TimeoutLabTest.java                     # 3 test
└── solutions/lab/database/timeout/solutions/
    ├── DeadlinePropagationSolutionTest.java    # E7: SET LOCAL statement_timeout = deadline còn lại
    └── IdleInTransactionGuardSolutionTest.java # E8: ALTER ROLE ... idle_in_transaction_session_timeout
```

## 2. Chạy

```powershell
mvn -B verify                              # 7 test (~1,5 phút)
mvn -B -q -DskipTests verify exec:java     # chỉ chạy bài đo (~40 giây)
```

## 3. Các bước thí nghiệm

### Bước 1 — Sáu loại timeout (`[1]`)
- **Làm gì:** mỗi loại timeout được kích hoạt bằng một query `pg_sleep` dài hơn ngưỡng (hoặc chờ khóa, hoặc mở transaction rồi ngủ, hoặc kết nối tới một socket "lỗ đen" nhận TCP nhưng không bao giờ trả lời). Sau lỗi, đếm `ghostsOnDb` = số query của lab vẫn `active` trong `pg_stat_activity`.
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: loại nào trả `57014`? Loại nào làm connection chết? Loại nào để lại query ma?

### Bước 2 — Chuỗi timeout (`[2]`)
- **Làm gì:** 20 request đến cùng lúc; mỗi request một thread app; pool 5; client chờ 1s rồi bỏ đi (app không hề biết — như HTTP client ngắt kết nối). Query chậm bất thường 3s.
  - `WRONG`: pool `connectionTimeout=30s`, không `statement_timeout`.
  - `RIGHT`: pool `250ms`, `statement_timeout=700ms` (đặt qua tham số `options` của pgjdbc).
  - `RIGHT_HEALTHY`: cấu hình đúng, query bình thường 20ms.
- **Dự đoán:** với `WRONG`, sau khi mọi client đã bỏ đi, DB còn chạy bao nhiêu query? Pool trống lại sau bao lâu?
- **Đo:** `clientOk`, `gaveUp` (client tự timeout), `ghosts@deadline+300ms`, `completedForNobody`, `wastedDb`, `drain` (thời điểm request cuối cùng trên server kết thúc), `poolTimeouts`, `stmtCancels`.

## 4. Kết quả của bạn

| Thí nghiệm | Kết quả |
| :--- | :--- |
| statement_timeout 300ms | sqlstate = … sau … ms, ghosts = … |
| socketTimeout 1s | sqlstate = … ghosts = … |
| WRONG | gaveUp … ghosts … wastedDb … drain … |
| RIGHT | gaveUp … ghosts … drain … |

> **Số tham khảo của người soạn** — `Intel i5-11400H (6 core / 12 thread) / 16 GB / Windows 11`, JDK 21.0.10, EmbeddedPostgres **PostgreSQL 14.15**, pgjdbc 42.7.4, HikariCP 5.1.0, 2026-12-07.
> - `Tests run: 7, Failures: 0, Errors: 0` (3 lab + 4 lời giải)
> - `[1]` `statement_timeout=300ms` → `57014` sau `303ms`, ghosts `0` · `lock_timeout=300ms` → `55P03` sau `308ms` · `idle_in_tx_timeout=300ms` → `08006 An I/O error occurred while sending to the backend` ở câu kế tiếp · `setQueryTimeout=1s` → `57014 canceling statement due to user request` sau `1030ms`, ghosts `0` · **`socketTimeout=1s` → `08006` sau `1214ms`, ghosts `1`** · `loginTimeout=1s` → `08001 Connection attempt timed out.` sau `1009ms`
> - `[2]` `WRONG`: `clientOk=0 gaveUp=20 ghosts=5 completedForNobody=20 wastedDb=60,1s drain=12.036ms`
> - `[2]` `RIGHT`: `clientOk=0 gaveUp=0 ghosts=0 wastedDb=0s drain=717ms poolTimeouts=15 stmtCancels=5`
> - `[2]` `RIGHT_HEALTHY`: `clientOk=20 drain=126ms`
> - Lời giải E7: request budget 1s, bước trước 600ms, query 2s bị hủy → toàn request `968ms`, ghosts `0`
> - Lời giải E8: người chờ khóa được chạy sau `509ms` (idle_in_tx timeout `500ms` theo role)

## 5. Giải thích kết quả

- `[1]` → README §3.1: chỉ các cơ chế **hủy phía server** (`statement_timeout`, `lock_timeout`, CancelRequest của `setQueryTimeout`) dừng được công việc trên DB. `socketTimeout` chỉ làm client thôi đọc.
- `[2] WRONG` → README §3.2: 5 connection chạy 4 đợt × 3s = 12s cho 20 request mà client đã bỏ đi từ giây thứ 1.
- `[2] RIGHT` → README §3.5: 5 query bị hủy ở 700ms, 15 request còn lại bị pool từ chối ở 250ms — đều trước deadline 1s của client.

> 💡 Lần chạy đầu, `RIGHT_HEALTHY` có vài `poolTimeouts` vì pool vừa tạo chưa mở đủ connection (Hikari mở thêm connection dần dần, bất đồng bộ). `chain()` giờ chờ pool đầy trước khi đo — lưu ý tương tự khi load test thật ngay sau khi deploy.

## 6. Biến thể để tự khám phá

- Đặt `socketTimeout` < `statement_timeout` trong `TimeoutLab.pool` (thêm `addDataSourceProperty("socketTimeout", "1")` và `statement_timeout=3000`) — vẫn còn query ma không?
- Cho client retry 2 lần sau khi timeout ở cấu hình `WRONG` — `wastedDb` tăng bao nhiêu?
- Trên Linux (Docker, PG 14+): `ALTER SYSTEM SET client_connection_check_interval = '500ms'` rồi lặp lại thí nghiệm `socketTimeout` — query ma có tự dừng không? *(chưa kiểm chứng trong môi trường soạn: Windows không hỗ trợ tham số này)*
- Đổi query chậm thành chờ khóa (một transaction khác giữ row lock) và đặt `lock_timeout` thay vì `statement_timeout`.

## 7. Dọn dẹp

```powershell
mvn -q clean
```
