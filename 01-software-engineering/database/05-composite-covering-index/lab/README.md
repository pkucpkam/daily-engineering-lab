# DB-05 · Lab — Composite & covering index

> **Mục tiêu:** Dùng **`EXPLAIN (ANALYZE, BUFFERS)`** trên **PostgreSQL 14.15 thật** để đo hành trình tối ưu query `WHERE + ORDER BY + LIMIT` từ **`1,143` hits (`Seq Scan + Sort`)** xuống còn **`4` blocks (`Index Only Scan`, `Heap Fetches: 0`)** bằng `(merchant_id, status, created_at DESC) INCLUDE (id, total_cents)`, chứng minh **Leftmost Prefix Trap**, và đo trực tiếp **Write Amplification (`5.3x` chậm hơn, `4.1x` nhiều WAL hơn)** khi chèn 50,000 dòng với 1 vs 6 indexes.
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
│   └── covering-index.sql                   # Kịch bản tối ưu pagination với INCLUDE + VACUUM ANALYZE
├── src/
│   ├── main/java/com/lab/db/
│   │   ├── CompositeCoveringLab.java        # Baseline vs Composite vs Leftmost Trap vs INCLUDE + Write Cost
│   │   └── CompositeCoveringLabRunner.java  # Runner boot PG thật & in báo cáo EXPLAIN + WAL amplification
│   └── test/java/com/lab/db/
│       └── CompositeCoveringLabTest.java    # JUnit 5 kiểm chứng Index Only Scan, Leftmost Seq Scan & WAL x2+
└── solutions/
    └── CompositeIndexBuilderGuide.java      # Lời giải E8: Sinh lệnh CREATE INDEX CONCURRENTLY chuẩn thứ tự
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\CompositeIndexBuilderGuide.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`CompositeCoveringLabTest`)
- Đảm bảo **2/2 test pass** trên PostgreSQL 14.15 thật:
  - Baseline dính `Seq Scan` + `Sort`; truy vấn chỉ lọc cột sau `WHERE status = 'FAILED'` rơi về `Seq Scan`; Covering Index với `INCLUDE (id, total_cents)` đạt **`Index Only Scan`** với **`Heap Fetches: 0`** và **không còn node `Sort`**.
  - `6` indexes sinh ra lượng WAL bytes nhiều hơn gấp đôi+ so với `1` index khi chèn `15,000+` dòng.

### Bước 2 — Theo dõi chuyển đổi EXPLAIN (`[1]`) trên `80,000` dòng
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H · PostgreSQL 14.15 · JDK 21.0.10**):
  1. `Baseline`: `Seq Scan` + `Sort (top-N heapsort 28kB)` | **`1,143` hits** | `10.653 ms`
  2. `Composite (merchant_id, status, created_at DESC)`: `Index Scan` (bỏ Sort!) | `20 hits + 3 read` | `0.113 ms`
  3. `Leftmost Trap (WHERE status='FAILED')`: **`Seq Scan`** (bỏ qua `idx_mo_comp`) | **`1,143` hits** | `11.186 ms`
  4. `Covering ... INCLUDE (id, total_cents)`: **`Index Only Scan`** (`Heap Fetches: 0`) | **`1 hit + 3 read` (`4` blocks!)** | `0.395 ms`

### Bước 3 — Đo Write Amplification (`50,000` INSERTs) (`[2]`)
- `0 secondary indexes (PK only -> 1 total)`: **`210 ms`** | WAL = **`6,684,672` bytes (`6.38 MB`)**
- `6 indexes (PK + 5 B-tree indexes)`: **`1,119 ms`** | WAL = **`27,557,888` bytes (`26.28 MB`)**

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích chính xác quy tắc **Equality $\to$ Sort / Range $\to$ `INCLUDE`**.
- [ ] Chứng minh được vì sao `WHERE b = ?` không seek được trên index `(a, b)`.
- [ ] Nhớ 2 quy tắc vàng khi thêm index trên prod: kiểm tra write cost & luôn chạy **`CREATE INDEX CONCURRENTLY`**.
