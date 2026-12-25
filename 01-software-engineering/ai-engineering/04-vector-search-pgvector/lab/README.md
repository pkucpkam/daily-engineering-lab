# AI-04 · Lab — Đường cong recall–latency

> **Mục tiêu:** đo HNSW so với exact, tái hiện bẫy bộ lọc.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker, khoảng 2 GB RAM.

## 1. Dựng
```bash
docker run --rm -d --name pgv -p 127.0.0.1:5433:5432 -e POSTGRES_PASSWORD=lab --shm-size=1g pgvector/pgvector:pg16
docker exec -it pgv psql -U postgres
```

## 2. Dữ liệu có cụm
Vector thật không rải đều. Tạo 200 tâm, mỗi điểm = tâm + nhiễu:
```sql
CREATE EXTENSION vector;
CREATE TABLE center AS SELECT c, (SELECT array_agg(random() - 0.5) FROM generate_series(1, 128) WHERE c = c) AS v FROM generate_series(1, 200) c;
CREATE TABLE chunk(id int primary key, tenant int, embedding vector(128));
INSERT INTO chunk
SELECT i, i % 100, (SELECT array_agg(x + 0.35 * (random() - 0.5) ORDER BY o) FROM unnest(ct.v) WITH ORDINALITY u(x, o) WHERE i = i)::vector
FROM generate_series(1, 100000) i JOIN center ct ON ct.c = 1 + i % 200;
CREATE TABLE query AS SELECT row_number() OVER () AS q, embedding FROM (SELECT embedding FROM chunk ORDER BY random() LIMIT 50) s;
```
(`WHERE c = c` / `i = i` buộc PostgreSQL tính lại `random()` cho từng dòng.)

## 3. Đáp án đúng, rồi chỉ mục
```sql
CREATE TABLE truth AS SELECT q.q, t.id FROM query q CROSS JOIN LATERAL (SELECT id FROM chunk ORDER BY embedding <=> q.embedding LIMIT 10) t;
SET maintenance_work_mem = '1GB';
\timing on
CREATE INDEX chunk_hnsw ON chunk USING hnsw (embedding vector_cosine_ops);
ANALYZE chunk;
SELECT pg_size_pretty(pg_relation_size('chunk_hnsw')), pg_size_pretty(pg_table_size('chunk'));
```

## 4. Đo
```sql
SET hnsw.ef_search = 40;       -- lần lượt 10, 20, 40, 100, 300
SELECT count(*) / 500.0 AS recall_at_10
FROM query q CROSS JOIN LATERAL (SELECT id FROM chunk ORDER BY embedding <=> q.embedding LIMIT 10) a
JOIN truth t ON t.q = q.q AND t.id = a.id;
```
Kiểm tra bằng `EXPLAIN` rằng có `Index Scan using chunk_hnsw`.

| `ef_search` | Dự đoán recall | recall@10 | ms cho 50 truy vấn |
| ---: | ---: | ---: | ---: |
| 10 | | | |
| 20 | | | |
| 40 | | | |
| 100 | | | |
| 300 | | | |
| exact | 1,00 | 1,00 | |

## 5. Bẫy bộ lọc
```sql
SET hnsw.ef_search = 40;
SELECT count(*) FROM (SELECT id FROM chunk WHERE tenant = 7 ORDER BY embedding <=> (SELECT embedding FROM query WHERE q = 1) LIMIT 10) s;
```
Dự đoán số dòng. Rồi `SET hnsw.iterative_scan = strict_order;` và `CREATE INDEX ON chunk(tenant);`, so ba lần. Planner có thể tự chọn đường khác: luôn xem `EXPLAIN`.

## 6. Dọn dẹp
`docker stop pgv`

## Khi gặp lỗi
- `hnsw graph no longer fits into maintenance_work_mem`: chỉ là thông báo, xây sẽ chậm hơn.
- `could not resize shared memory segment`: tăng `--shm-size`.
- `unrecognized configuration parameter "hnsw.iterative_scan"`: pgvector < 0.8, hoặc chưa có truy vấn vector nào nạp thư viện trong phiên này.
