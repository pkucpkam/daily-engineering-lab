# DB-11 · Lab — Write skew & SERIALIZABLE (SSI)

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) write skew lọt qua `REPEATABLE READ`, (2) `SERIALIZABLE` abort một bên với `40001` *ở lúc COMMIT*, (3) SIRead lock đổi từ cấp **relation** sang **page + tuple** khi có index — và hệ quả false positive, (4) chi phí thật của `SERIALIZABLE` + retry so với `FOR UPDATE` khi dữ liệu nóng và nguội.
> **Thời lượng:** ~40 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn, cho psql)* | 24+ | `docker compose version` |

> Phần tự động chạy **offline** qua `EmbeddedPostgres` (PostgreSQL 14.15, tải binary từ Maven lần đầu) — chạy được trên Windows/Linux/macOS, không cần Docker. Phần thực hành tay bằng 2 cửa sổ `psql` dùng `docker-compose.yml` (PostgreSQL 16, port `5442`).

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                       # PostgreSQL 16, port 5442 (tùy chọn)
├── pom.xml                                  # Java 21, embedded-postgres, pgjdbc, JUnit 5, AssertJ
├── scripts/
│   ├── 01-schema.sql                        # schema on_call 2000 ca × 2 bác sĩ
│   └── write-skew-demo.sql                  # kịch bản 2 cửa sổ psql (4 phần)
├── src/main/java/lab/database/ssi/
│   ├── WriteSkewLab.java                    # các kịch bản + vòng retry + workload
│   └── WriteSkewLabRunner.java              # chạy toàn bộ, in kết quả
├── src/test/java/lab/database/ssi/
│   └── WriteSkewLabTest.java                # 6 test khẳng định hành vi
└── solutions/lab/database/ssi/solutions/    # lời giải E6, E7, E9 (được compile + test khi mvn verify)
    ├── MaterializedConflictSolutionTest.java
    ├── LegacyRetryTemplate.java
    ├── BudgetIncidentSolutionTest.java
    └── LegacyRetryTemplateTest.java
```

## 2. Chạy

```powershell
# PowerShell hoặc Git Bash — tại thư mục lab/
mvn -B verify            # 14 test: lab + lời giải
mvn -B -q exec:java      # in toàn bộ kết quả thí nghiệm
```

Thực hành tay (tùy chọn):

```powershell
docker compose up -d
docker exec -it db-11-postgres psql -U lab -d ssi_lab    # mở 2–3 cửa sổ như vậy
# làm theo scripts/write-skew-demo.sql
```

## 3. Các bước thí nghiệm

### Bước 1 — Write skew dưới `REPEATABLE READ` (`[1]`)
- **Làm gì:** T1 (alice) và T2 (bob) cùng đếm số người trực ca 1 → cùng thấy `2` → mỗi người tắt `on_duty` của mình → cùng commit.
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: T2 có nhận `40001` không? Ca 1 còn mấy người?
- **Quan sát:** `onDutyLeft`, `tx1State`, `tx2State`.

### Bước 2 — Cùng kịch bản dưới `SERIALIZABLE` (`[2]`)
- **Dự đoán:** bên nào bị abort? Lỗi nổ ở câu `UPDATE` hay ở `COMMIT`? Thông điệp lỗi khác gì so với `40001` của DB-10?
- **Quan sát:** dòng `error:` — đọc kỹ `Reason code`.

### Bước 3 — Hai cách sửa (`[3]`, `[4]`)
- `[3]` `READ COMMITTED` + `SELECT ... ORDER BY id FOR UPDATE` toàn bộ dòng của ca — T2 phải chờ T1.
- `[4]` `SERIALIZABLE` + vòng retry, 2 thread chạy thật song song (có `CyclicBarrier` + `sleep 50ms` để mở rộng cửa sổ chồng lấn).
- **Dự đoán:** ở `[4]`, có bao nhiêu lần retry? Sau retry, thread thua nhìn thấy gì?

### Bước 4 — SIRead lock & false positive (`[5a]`, `[5b]`)
- **Làm gì:** bảng 2.000 ca. T1 làm việc với ca `1`, T2 với ca `2000` — không liên quan về nghiệp vụ. Chạy 2 lần: không index / có index trên `shift_id`.
- **Dự đoán:** không index thì T2 có bị `40001` không? SIRead lock ở mỗi trường hợp là loại gì (relation/page/tuple)?
- **Quan sát:** dòng `Plan`, `SIRead locks`, kết quả 2 ca.

### Bước 5 — Chi phí (`[6]`)
- **Làm gì:** 8 thread × 1.000 thao tác ngẫu nhiên (xin nghỉ / quay lại trực), 3 chế độ, 2 mức contention (4 ca nóng / 200 ca). Sau mỗi lần "xin nghỉ" thành công, một connection riêng kiểm tra lại: nếu ca còn `0` người → `violations++`.
- **Dự đoán:** xếp hạng thông lượng 3 chế độ ở 4 ca nóng. Ở 200 ca, khoảng cách còn lớn không?

## 4. Kết quả của bạn

| Scenario | onDutyLeft | tx1 | tx2 | Ghi chú |
| :--- | ---: | :--- | :--- | :--- |
| `[1]` RR, cùng ca | | | | |
| `[2]` SERIALIZABLE, cùng ca | | | | |
| `[3]` RC + FOR UPDATE | | | | |
| `[4]` SERIALIZABLE + retry | | | | retries = |
| `[5a]` không index, 2 ca khác | | | | SIRead = |
| `[5b]` có index, 2 ca khác | | | | SIRead = |

| Workload | Ca | ops/s | retries | violations |
| :--- | ---: | ---: | ---: | ---: |
| REPEATABLE_READ_UNSAFE | 4 | | | |
| SERIALIZABLE_RETRY | 4 | | | |
| READ_COMMITTED_FOR_UPDATE | 4 | | | |
| REPEATABLE_READ_UNSAFE | 200 | | | |
| SERIALIZABLE_RETRY | 200 | | | |
| READ_COMMITTED_FOR_UPDATE | 200 | | | |

> **Số tham khảo của người soạn** — máy `Intel i5-11400H / 16 GB / Windows 11`, JDK 21.0.10, EmbeddedPostgres **PostgreSQL 14.15**, `mvn -o -B verify exec:java` ngày 2026-12-07:
> - `Tests run: 14, Failures: 0, Errors: 0` (6 test lab + 8 test lời giải)
> - `[1]` `onDutyLeft=0, OK, OK` · `[2]` `onDutyLeft=1, OK, 40001` (`Canceled on identification as a pivot, during commit attempt`)
> - `[3]` `onDutyLeft=1, OK, REFUSED(seen=1)` · `[4]` `onDutyLeft=1, wentOff=1, refused=1, retries=1`
> - `[5a]` Seq Scan → `{relation:on_call=1}` → `tx2State=40001` · `[5b]` Index Scan → `{page:on_call_shift_idx=1, tuple:on_call=2}` → `OK, OK`
> - `[6]` 4 ca: RR `4622 op/s, retries=1425, violations=701` · SERIALIZABLE `2009 op/s, retries=3249, violations=0` · FOR UPDATE `5952 op/s, retries=0, violations=0`
> - `[6]` 200 ca: RR `6483 op/s, violations=37` · SERIALIZABLE `6385 op/s, retries=237, violations=0` · FOR UPDATE `7005 op/s, violations=0`
>
> Số workload dao động ±20% giữa các lần chạy; `violations` của RR luôn > 0, của hai chế độ còn lại luôn = 0.

## 5. Giải thích kết quả

- `[1]` Snapshot Isolation chỉ kiểm tra ghi–ghi trên cùng dòng; alice và bob sửa hai dòng khác nhau → không có gì để phát hiện. → README §3.2.
- `[2]` SSI ghi SIRead lock khi T1/T2 đếm; khi mỗi bên ghi dòng bên kia đã đọc → hai cạnh rw ngược chiều → T2 là pivot → abort ở commit. → README §3.3, §3.4.
- `[3]` `FOR UPDATE` biến write skew thành xung đột trên cùng dòng → T2 chờ; dưới `READ COMMITTED`, câu kế tiếp/khi được nhả, T2 thấy phiên bản mới của alice → từ chối.
- `[5a]/[5b]` Độ mịn của SIRead lock phụ thuộc kế hoạch thực thi — Seq Scan khóa cả bảng. → README §3.5.
- `[6]` Khi nóng, chi phí của SERIALIZABLE gần như toàn bộ là retry (mỗi op trung bình ~0,4 lần chạy lại + backoff). Khi nguội, chênh lệch chỉ ~9%. Lưu ý cách sửa `FOR UPDATE` chỉ đúng vì ta **biết** chính xác tập dòng cần khóa. → README §3.6, §6.

## 5b. Benchmark chuyển tiền (dùng cho [CD-01](../../../concept-decisions/isolation-level-choice.md))

```powershell
mvn -B -q -DskipTests verify exec:java "-Dexec.mainClass=lab.database.ssi.TransferBenchmark"
```

`TransferBenchmark` chạy 5 chiến lược × (10 tài khoản "nóng", 10.000 tài khoản "nguội"), 8 thread, 4 giây mỗi cấu hình; bất biến: tổng tiền không đổi, không tài khoản âm. `TransferBenchmarkTest` kiểm chứng bất biến (chạy trong `mvn verify`).

> **Số tham khảo của người soạn** (cùng máy, PG 14.15, 2026-12-07) — tx/s · retry · lệch tổng tiền:
> | Chiến lược | 10 tài khoản | 10.000 tài khoản |
> | :--- | :--- | :--- |
> | RC đọc → tính ở app → ghi | 8.727 · 0 · **+1.369** ❌ | 13.263 · 0 · **−272** ❌ |
> | RC `UPDATE ... SET balance = balance - ? WHERE balance >= ?` | **11.667** · 0 · 0 | **17.683** · 0 · 0 |
> | RC `SELECT ... ORDER BY id FOR UPDATE` | 6.282 · 0 · 0 | 13.408 · 0 · 0 |
> | REPEATABLE READ + retry | 3.340 · 24.637 · 0 | 13.477 · 127 · 0 |
> | SERIALIZABLE + retry | 913 · 22.055 · 0 | 13.302 · 712 · 0 |

## 6. Biến thể để tự khám phá

- Bỏ `ORDER BY id` trong `countWithRowLocks` rồi chạy lại `[6]` — đếm deadlock (`40P01`) và quan sát thời gian chạy tăng vọt (mỗi deadlock tốn `deadlock_timeout = 1s`). Lần chạy đầu của người soạn: `143 op/s`, `82` deadlock.
- Đổi `sleepBackoff` thành không ngủ (retry ngay): tỉ lệ retry ở 4 ca nóng thay đổi thế nào?
- Lock promotion: các tham số `max_pred_locks_per_*` không đổi được bằng `SET` trong session (cần cấu hình server). Với Docker, thêm `command: ["postgres", "-c", "max_pred_locks_per_transaction=8"]` vào service trong compose, tạo index, rồi trong 1 transaction `SERIALIZABLE` đọc lần lượt 50 ca khác nhau — xem `pg_locks` chuyển từ `tuple`/`page` sang `relation`.
- Chạy workload với `Mode.SERIALIZABLE_RETRY` trên bảng **không index** (sửa `setup(ds, shifts, false)`) — so tỉ lệ retry với bản có index.

## 7. Dọn dẹp

```powershell
docker compose down -v      # nếu đã dùng Docker
mvn -q clean
```
