# DB-04 · Lab — Hash, GIN, GiST, BRIN, partial & expression index

> **Mục tiêu:** Đo thực tế độ chênh **`275.0x` kích thước** giữa **`B-tree` (`6.45 MB`)** và **`BRIN` (`24.0 KB`)** trên bảng `300,000` dòng log tuần tự, chứng kiến **`GIN pg_trgm`** xử lý `LIKE '%postgresql arch%'` trong `0.073 ms`, **`GIN tsvector`** xử lý Full-Text Search, **`Expression Index (lower(email))`**, và **`Partial Index`** chỉ nặng `16 KB`.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| PostgreSQL | Chạy tự động qua **EmbeddedPostgres (`14.15`)** (kèm `docker-compose.yml` + script SQL) | Tự động khi chạy `mvn verify` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                  # Maven độc lập (Java 21 + EmbeddedPostgres + PG JDBC + JUnit 5)
├── docker-compose.yml                       # Tùy chọn chạy PostgreSQL 16 riêng để thực hành psql
├── scripts/
│   └── index-types.sql                      # Script tạo BRIN, Partial, Expression, GIN pg_trgm trên psql
├── src/
│   ├── main/java/com/lab/db/
│   │   ├── IndexTypesLab.java               # So sánh B-tree vs BRIN 300k + pg_trgm + FTS + Partial + Expression
│   │   └── IndexTypesLabRunner.java         # Runner boot PG thật & in kết quả đo size + EXPLAIN ANALYZE
│   └── test/java/com/lab/db/
│       └── IndexTypesLabTest.java           # JUnit 5 kiểm chứng BRIN < 1/20 B-tree & đủ 4 plan index chuẩn
└── solutions/
    └── IndexSelectorMatrix.java             # Lời giải E8: Ma trận chọn Index theo từng mẫu truy vấn
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\IndexSelectorMatrix.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`IndexTypesLabTest`)
- Đảm bảo **2/2 test pass** trên PostgreSQL 14.15 thật:
  - BRIN nhỏ hơn `1/20` kích thước B-tree và kích hoạt `Bitmap Index Scan on idx_logs_created_brin`.
  - Cả 4 truy vấn (`pg_trgm`, `tsvector`, `lower(email)`, `Partial WHERE`) đều được Planner chọn đúng tên index thiết kế.

### Bước 2 — Đo `B-tree` vs `BRIN` trên `300,000` dòng (`[1]`)
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H · PostgreSQL 14.15 · JDK 21.0.10**):
  - `B-tree index size`: **`6,758,400` bytes (`6.45 MB`)** | `range exec = 0.129 ms`
  - `BRIN   index size`: **`24,576` bytes (`24.0 KB` — nhỏ hơn `275.0x`!)** | `range exec = 0.458 ms`
  - Chú ý trong plan BRIN: `Heap Blocks: lossy=32`, `Rows Removed by Index Recheck: 3124`.

### Bước 3 — Đo 4 Index Chuyên Biệt (`[2]`)
- `GIN pg_trgm (LIKE '%postgresql arch%')`: `6,045,696 B` | `0.073 ms` (`Bitmap Index Scan on idx_users_bio_trgm_gin`)
- `GIN Full-Text Search (tsvector @@ to_tsquery)`: `3,948,544 B` | `0.032 ms` (`Bitmap Index Scan on idx_users_bio_fts_gin`)
- `Expression Index lower(email)`: `1,228,800 B` | `0.057 ms` (`Index Scan using idx_users_email_lower`)
- `Partial Index (WHERE status='PENDING_REVIEW')`: **`16,384 B`** (vs Full Hash `1,662,976 B`) | `0.105 ms` (`Index Only Scan`)

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích chính xác `Heap Blocks: lossy` trong `BRIN` và khi nào BRIN mất tác dụng.
- [ ] Phân biệt được công dụng giữa `pg_trgm` (`LIKE '%abc%'`) và `tsvector` (`@@` Full-Text).
- [ ] Biết cách tận dụng `Partial Index` và `Expression Index` để co nhỏ index hàng trăm lần.
