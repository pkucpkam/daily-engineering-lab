# DB-09 · Lab — VACUUM, Autovacuum & Bloat

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* một bảng `1.06 MB` phình gấp **`10.9×` (`12.18 MB`)** chỉ sau 10 lần `UPDATE`, chứng kiến **một transaction `REPEATABLE READ` bỏ mở chặn đứng hoàn toàn `VACUUM`** (`deadTupleCount` kẹt nguyên ở `50,000`), và kiểm chứng bằng `pgstattuple` rằng plain **`VACUUM` trả chỗ trống vào FSM chứ không giảm `heapBytes` trên OS** (chỉ `VACUUM FULL` mới thu gọn đĩa!).
> **Thời lượng:** ~30 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn cho `psql`)* | 24+ | `docker compose version` |

> Lab chạy hoàn toàn offline và tự động qua `EmbeddedPostgres` (`PostgreSQL 14.15`) + extension `pgstattuple`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                                    # PostgreSQL 16 (port 5440)
├── pom.xml                                               # Java 21 + embedded-postgres 2.1.0 + pgjdbc + JUnit 5
├── scripts/
│   └── bloat-reclaim.sql                                 # Script bloat 10x -> plain VACUUM -> VACUUM FULL cho psql
├── solutions/
│   └── AutovacuumThresholdCalculator.java                # Tính ngưỡng kích hoạt autovacuum & tuổi XID wraparound
└── src/
    ├── main/java/com/lab/db/
    │   ├── VacuumBloatLab.java                           # Đo pg_relation_size, pg_indexes_size, pgstattuple, age(relfrozenxid)
    │   └── VacuumLabRunner.java                          # Runner: stale tx chặn VACUUM -> FSM -> VACUUM FULL + FREEZE
    └── test/java/com/lab/db/
        └── VacuumLabTest.java                            # Assert bloat >5x, deadTuples=0 sau VACUUM, size giữ nguyên rồi co về 1x
```

## 2. Chạy

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\AutovacuumThresholdCalculator.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Tạo bảng bloat `10×` khi vẫn giữ một `REPEATABLE READ` transaction mở (`[1]` → `[3a]`)
- **Làm gì:** Tạo bảng `bloat_orders` (`5,000` rows, `autovacuum_enabled = false`, `idx_bloat_seq` ép non-HOT updates). Mở `staleTx` (`REPEATABLE READ`) đọc 1 câu `SELECT COUNT(*)` rồi giữ mở, sau đó `worker` chạy 10 lần `UPDATE bloat_orders SET seq = seq + 1`.
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: Dung lượng heap & index phình lên bao nhiêu lần, và có bao nhiêu `dead_tuple_count`?

### Bước 2 — Chạy plain `VACUUM` TRƯỚC vs SAU khi đóng `staleTx` (`[3b]` → `[4]`)
- **Làm gì:** Chạy `VACUUM bloat_orders` trong khi `staleTx` vẫn mở (`[3b]`), rồi `staleTx.commit()` và chạy lại `VACUUM bloat_orders` (`[4]`).
- **Dự đoán trước khi chạy:** Ở bước `[4]`, khi `deadTupleCount` rớt về `0`, `heapBytes` có lập tức giảm về `1.1 MB` không?

### Bước 3 — `VACUUM FULL + VACUUM (FREEZE)` (`[5]`)
- **Quan sát:** So sánh `heapBytes`, `indexBytes`, `freeSpaceBytes`, và `relFrozenXidAge` giữa `[4]` và `[5]`.

## 4. Kết quả của bạn

| Giai đoạn | `heapBytes` | `indexBytes` | `deadTupleCount` | `freeSpaceBytes` | `relFrozenXidAge` |
| :--- | ---: | ---: | ---: | ---: | :---: |
| `[1]` Baseline (`5,000` rows) | | | | | |
| `[3a]` Sau 10 vòng UPDATE (`staleTx` mở) | | | | | |
| `[3b]` `VACUUM` khi `staleTx` CÒN MỞ | | | | | |
| `[4]` Đóng `staleTx` + plain `VACUUM` | | | | | |
| `[5]` `VACUUM FULL` + `FREEZE` | | | | | |

> **Số tham khảo thực đo của người soạn** *(Windows + JDK 21.0.10 + EmbeddedPostgres PostgreSQL 14.15, `mvn -o -B verify exec:java`)*:
> - `VacuumLabTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`7.745 s`)
> - `[1]` Baseline: `heapBytes=1,114,112` | `indexBytes=188,416` | `live=5,000` | `dead=0` | `freeSpace=10,304` | `age=3`
> - `[3a]` Bloated (`staleTx` mở): `heapBytes=12,181,504` (`~10.9×`) | `indexBytes=1,163,264` (`~6.2×`) | **`dead=50,000`** | `freeSpace=39,868` | `age=13`
> - `[3b]` Plain `VACUUM` khi `staleTx` CÒN MỞ: **`dead=50,000`** (`0` rác được thu hồi!) | `heapBytes=12,181,504`
> - `[4]` Sau `staleTx.commit()` + plain `VACUUM`: **`dead=0`** | **`freeSpace=11,034,412`** (trả vào FSM!) | **NHƯNG `heapBytes=12,181,504` vẫn KHÔNG co lại!**
> - `[5]` Sau `VACUUM FULL` + `FREEZE`: **`heapBytes=1,114,112`** | **`indexBytes=188,416`** | `freeSpace=10,304` | **`age=0`**

## 5. Giải thích kết quả

- Giải thích cơ chế `OldestXmin`, Free Space Map (`FSM`), lý do plain `VACUUM` không cắt file OS, và rủi ro XID wraparound tại [README §3](../README.md#3-cơ-chế-bên-trong-trọng-tâm-của-bài).

## 6. Biến thể để tự khám phá

1. Giải bài **E6** trong [exercises.md](../exercises.md): xóa 90% đầu bảng vs 90% cuối bảng để thấy trường hợp *tail page truncation* của plain `VACUUM`.
2. Giải bài **E8**: bỏ `idx_bloat_seq` + bật `fillfactor = 65` để quan sát HOT update triệt tiêu phình `indexBytes`.

## 7. Dọn dẹp

```powershell
mvn clean
```

```bash
# Nếu dùng Docker Compose:
docker compose down -v
```
