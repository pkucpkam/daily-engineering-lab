# DB-06 · Lab — EXPLAIN ANALYZE & Query Planner

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* 3 thuật toán join (**Nested Loop**, **Hash Join**, **Merge Join**) và tự đo đạc sự khác biệt hàng trăm lần về `Buffers` và `Execution Time` khi sửa **5 query chậm điển hình** (`lower(col)`, `Sort + LIMIT`, deep `OFFSET`, CTE/estimate sai, và `work_mem` temp spill).
> **Thời lượng:** ~40 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn cho `psql`)* | 24+ | `docker compose version` |

> Lab chạy hoàn toàn tự động và offline trên Windows / Linux / macOS thông qua `EmbeddedPostgres` (`PostgreSQL 14.15`). Tùy chọn chạy trực tiếp với `psql` bằng `docker-compose.yml` (port `5437`) và `scripts/five-slow-queries.sql`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                                    # PostgreSQL 16 (port 5437) cho chế độ psql
├── pom.xml                                               # Java 21 + embedded-postgres 2.1.0 + pgjdbc + JUnit 5
├── scripts/
│   └── five-slow-queries.sql                             # Script SQL độc lập dùng cho psql / Docker
├── solutions/
│   └── SlowQueryFixes.java                               # Helper quy tắc chọn Nested Loop vs Hash vs Merge Join
└── src/
    ├── main/java/com/lab/db/
    │   ├── PlannerLab.java                               # Dựng 20k customers + 80k orders, đo EXPLAIN (ANALYZE, BUFFERS)
    │   └── PlannerLabRunner.java                         # Runner in chi tiết 3 Join + 5 cặp Query Before/After
    └── test/java/com/lab/db/
        └── PlannerLabTest.java                           # Assert chuyển đổi plan, giảm >10x buffers & xóa temp spill
```

## 2. Chạy

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\SlowQueryFixes.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Quan sát 3 Join Algorithms (`Join 1`, `Join 2`, `Join 3`)
- **Làm gì:** [`PlannerLabRunner.java`](./src/main/java/com/lab/db/PlannerLabRunner.java) chạy 3 kiểu join trên `planner_customers` (`20,000` rows) và `planner_orders` (`80,000` rows).
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: Tại sao `[Join 1]` (`o.id <= 15`) không chọn `Hash Join`? Tại sao `[Join 3]` (`ORDER BY c.id LIMIT 500`) dừng ở `500` dòng mà không quét hết `80,000` orders?
- **Quan sát:** Số `Buffers: shared hit`, `loops=15`, `Batches: 1`, và node `Limit -> Merge Join`.

### Bước 2 — Chẩn đoán & sửa 5 slow queries (`[Q1]` → `[Q5]`)
- **Làm gì:** So sánh output `BEFORE` vs `AFTER` cho từng query:
  - `[Q1]` `WHERE lower(email) = ...` vs Expression Index
  - `[Q2]` `WHERE status = 'PAID' ORDER BY created_at DESC LIMIT 20` vs Composite Index
  - `[Q3]` `OFFSET 60000 LIMIT 20` vs Keyset Seek
  - `[Q4]` `WITH picked AS MATERIALIZED (... length(tier) ...)` vs join sargable
  - `[Q5]` `work_mem = '64kB'` vs `'16MB'`
- **Dự đoán trước khi chạy:** Giữa `Q1`..`Q5`, case nào gây ra **`temp read/written`** và làm latency nhảy hơn 20 lần?
- **Quan sát:** So sánh cặp `buffers=...` và `execMs=...` ở từng cặp `BEFORE` / `AFTER`.

## 4. Kết quả của bạn

| Scenario | Plan Node (`BEFORE` → `AFTER`) | `Buffers` (`BEFORE` → `AFTER`) | `Execution Time` |
| :--- | :--- | :---: | ---: |
| `[Join 1 / 2 / 3]` | | | |
| `[Q1]` Expression Index | | | |
| `[Q2]` Composite Sort elimination | | | |
| `[Q3]` `OFFSET` vs Keyset | | | |
| `[Q4]` CTE / Row misestimate | | | |
| `[Q5]` `work_mem` spill | | | |

> **Số tham khảo thực đo của người soạn** *(Windows + JDK 21.0.10 + EmbeddedPostgres PostgreSQL 14.15, `mvn -o -B verify exec:java`)*:
> - `PlannerLabTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`9.810 s`)
> - Joins: `Nested Loop` (`buffers=48`, `0.04 ms`), `Hash Join` (`buffers=1706`, `31.509 ms`), `Merge Join` (`buffers=505`, `0.297 ms`)
> - `[Q1]` `lower(email)`: `Seq Scan` (`167` bufs, `8.393 ms`) → `Index Scan` (`3` bufs, `0.052 ms`)
> - `[Q2]` `status + ORDER BY DESC LIMIT 20`: `Seq Scan + Sort` (`1539` bufs, `8.046 ms`) → `Index Scan` (`11` bufs, `0.06 ms`)
> - `[Q3]` `OFFSET 60000`: `Index Only Scan 60020 rows` (`1387` bufs, `11.579 ms`) → Keyset (`5` bufs, `0.039 ms`)
> - `[Q4]` CTE `MATERIALIZED` (`est=200` vs `act=5000`): `1782` bufs (`temp read=186 written=186`, `45.514 ms`) → Sargable join: `1596` bufs (`temp=0`, `15.521 ms`)
> - `[Q5]` `work_mem='64kB'`: `Batches: 32, temp read=496 written=496` (`2202` bufs, `531.965 ms`) → `'16MB'`: `Batches: 1, Memory: 1500kB` (`1706` bufs, `22.084 ms`)

## 5. Giải thích kết quả

- Toàn bộ cơ chế node pipeline, sai số ước lượng `rows`, `Grace Hash Join` temp spill và chiến lược chọn join được giải thích chi tiết trong [README §3](../README.md#3-cơ-chế-bên-trong-trọng-tâm-của-bài).

## 6. Biến thể để tự khám phá

1. Giải bài **E6** trong [exercises.md](../exercises.md): thêm query join có `tier = 'VIP'` + `ORDER BY total_cents DESC LIMIT 25` và thử nghiệm index trên cả 2 bảng.
2. Giải bài **E7**: đo ngưỡng `Batches` chuyển từ `4 -> 2 -> 1` tại các mốc `work_mem` (`512kB`, `1MB`, `2MB`, `4MB`).

## 7. Dọn dẹp

```powershell
mvn clean
```

```bash
# Nếu dùng Docker Compose:
docker compose down -v
```
