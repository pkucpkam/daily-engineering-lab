# DB-07 · Lab — Statistics, Extended Stats & Bad Plans

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* `estRows` lệch tới **`25,000×`** (`1` vs `25,000`) trước khi chạy `ANALYZE`, cách `CREATE STATISTICS (dependencies, mcv)` kéo độ chính xác về **`~99.5%`** (`25,112` vs `25,000`), và quan sát bộ đếm `custom_plans` / `generic_plans` trong `pg_prepared_statements`.
> **Thời lượng:** ~35 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn cho `psql`)* | 24+ | `docker compose version` |

> Lab chạy hoàn toàn tự động và offline qua `EmbeddedPostgres` (`PostgreSQL 14.15`). Tùy chọn chạy với Docker Compose trên port `5438` cùng `scripts/skew-stats-demo.sql`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                                    # PostgreSQL 16 (port 5438)
├── pom.xml                                               # Java 21 + embedded-postgres 2.1.0 + pgjdbc + JUnit 5
├── scripts/
│   └── skew-stats-demo.sql                               # Script tái hiện skew & CREATE STATISTICS trên psql
├── solutions/
│   └── StatsAndPreparedPlanInspector.java                # Mô phỏng toán học independence vs extended MCV
└── src/
    ├── main/java/com/lab/db/
    │   ├── StatisticsBadPlansLab.java                    # Load dữ liệu skew, soi pg_stats, pg_prepared_statements
    │   └── StatisticsLabRunner.java                      # Runner in từng bước trước/sau ANALYZE & CREATE STATISTICS
    └── test/java/com/lab/db/
        └── StatisticsLabTest.java                        # Assert estRows hội tụ 1 -> ~12.5k -> ~25k + custom/generic plans
```

## 2. Chạy

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\StatsAndPreparedPlanInspector.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Quan sát Stale Stats (`100` rows vs `50,100` rows thực tế)
- **Làm gì:** [`StatisticsBadPlansLab`](./src/main/java/com/lab/db/StatisticsBadPlansLab.java) tạo bảng `skewed_events` với 100 dòng `'SG'/'SIN'`, chạy `ANALYZE`, sau đó chèn thêm `50,000` dòng lệch dữ liệu (`'VN'/'HCMC'` = 25k, `tenant_id=1` = 45k) mà **không chạy `ANALYZE`**.
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: Trước `ANALYZE`, Planner đoán câu `WHERE country = 'VN' AND city = 'HCMC'` có bao nhiêu dòng và chọn loại Scan gì?
- **Quan sát:** Dòng `[1a] BEFORE ANALYZE` (`estRows` vs `actualRows`).

### Bước 2 — Chạy `ANALYZE` đơn cột vs `CREATE STATISTICS`
- **Làm gì:** Chạy `ANALYZE` trước (`[1b]`), soi `pg_stats`, sau đó tạo `CREATE STATISTICS st_country_city (dependencies, mcv) ON country, city FROM skewed_events` + `ANALYZE` (`[1c]`).
- **Dự đoán trước khi chạy:** Tại sao sau `[1b]` `ANALYZE` vẫn đoán thấp hơn thực tế khoảng một nửa?
- **Quan sát:** So sánh `estRows` ở `[1b]` vs `[1c]`.

### Bước 3 — Theo dõi `pg_prepared_statements` với `prepareThreshold = 1`
- **Làm gì:** Dùng `PGStatement.setPrepareThreshold(1)` thực thi 7 lần qua `PreparedStatement`, rồi kiểm tra `pg_prepared_statements` (`genericPlans`, `customPlans`) và chạy test case cho `whale tenant_id = 1`.
- **Quan sát:** Giá trị `customPlans` vs `genericPlans` và sự tự bảo vệ của `plan_cache_mode = 'auto'` trong PG 14.15.

## 4. Kết quả của bạn

| Mốc thí nghiệm | `estRows` | `actualRows` | Plan Node gốc |
| :--- | ---: | ---: | :--- |
| `[1a]` Trước `ANALYZE` | | | |
| `[1b]` Sau `ANALYZE` đơn cột | | | |
| `[1c]` Sau `CREATE STATISTICS` + `ANALYZE` | | | |
| `[2a]` `pg_prepared_statements` (`auto`) | — | — | `customPlans=...`, `genericPlans=...` |

> **Số tham khảo thực đo của người soạn** *(Windows + JDK 21.0.10 + EmbeddedPostgres PostgreSQL 14.15, `mvn -o -B verify exec:java`)*:
> - `StatisticsLabTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`7.831 s`)
> - `[1a]` Trước `ANALYZE`: **`estRows=1` vs `actualRows=25000`** → `Index Scan using idx_skew_city`
> - `[pg_stats]`: `city[n_distinct=4, mcv=HCMC,TYO,SEL,SIN]`, `country[n_distinct=4, mcv=VN,JP,KR,SG]`, `tenant_id[n_distinct=101, mcv=1,6,22,84]`
> - `[1b]` Sau `ANALYZE` đơn cột: **`estRows=12467` vs `actualRows=25000`** → `Bitmap Heap Scan`
> - `[1c]` Sau `CREATE STATISTICS (dependencies, mcv)`: **`estRows=25112` vs `actualRows=25000`** → `Bitmap Heap Scan`
> - `[2a]` `pg_prepared_statements` (sau 7 lượt): `[PreparedPlanStats[name=S_1, genericPlans=0, customPlans=7]]`
> - `[2b]` & `[2c]` Whale `tenant_id=1` (`45,000` rows): `Seq Scan`, `estRows=45010`, `actual=45000`, `Buffers: shared hit=822` (`6.554 ms` / `6.836 ms`)

## 5. Giải thích kết quả

- Giải thích chi tiết cho phép nhân độc lập $0.5 \times 0.5$, cách hoạt động của `CREATE STATISTICS`, và thuật toán 5 Custom Plan của PostgreSQL nằm tại [README §3](../README.md#3-cơ-chế-bên-trong-trọng-tâm-của-bài).

## 6. Biến thể để tự khám phá

1. Giải bài **E6** trong [exercises.md](../exercises.md): thêm cột thứ 3 (`currency`) để thấy độ lệch tăng từ `2×` lên `4×`–`100×`.
2. Giải bài **E7**: đảo ngược thứ tự gọi `EXECUTE tenant_lookup(1)` 5 lần đầu (whale tenant) rồi gọi `tenant_lookup(50)` ở lần thứ 6–7 để thấy PG tự động bật `genericPlans >= 1`!

## 7. Dọn dẹp

```powershell
mvn clean
```

```bash
# Nếu dùng Docker Compose:
docker compose down -v
```
