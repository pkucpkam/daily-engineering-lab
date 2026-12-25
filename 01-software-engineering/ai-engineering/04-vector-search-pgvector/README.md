---
id: AI-04
title: "Vector search với pgvector"
domain: 01-software-engineering/ai-engineering
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AI-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-04 · Vector search với pgvector

> **TL;DR** — pgvector thêm kiểu `vector` và tìm "gần nhất" vào PostgreSQL. Không có chỉ mục thì quét hết: **chính xác 100%**, và đủ nhanh tới vài chục nghìn dòng.
> - Chỉ mục ANN đổi *một phần độ chính xác* lấy tốc độ. **HNSW**: nhanh, recall cao, xây lâu, tốn RAM. **IVFFlat**: nhẹ, phải có dữ liệu trước khi xây.
> - Núm chỉnh lúc tìm: `hnsw.ef_search`. Cao = đúng hơn, chậm hơn.
> - `WHERE` + chỉ mục vector: bộ lọc áp dụng **sau** → có thể trả về ít hơn `LIMIT`, thậm chí 0 dòng.
> - Đo recall bằng cách so với quét toàn bộ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-03](../03-chunking-strategies/README.md) |

**Phạm vi bắt buộc**
- exact vs ANN
- HNSW vs IVFFlat
- tham số ef/lists
- filter kết hợp
- kích thước index

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- HNSW đánh đổi gì giữa recall và tốc độ? → §3.3
- Lọc theo metadata trước hay sau vector search? → §3.5

**Ý tưởng lab / demo**
- pgvector + HNSW trên vài nghìn chunk, đo recall@k và latency

**Tài liệu gốc gợi ý**
- AI Engineering (Chip Huyen)
- Anthropic docs (docs.claude.com)
- pgvector README
- MTEB leaderboard
- Model Context Protocol spec

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | viết được bảng, truy vấn, và đọc `EXPLAIN` của nó |
| 2 (75') | §3.3–§4 | E3, E4 | giải thích được `ef_search` cho người chưa biết |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | có đường cong recall–latency đo trên máy mình |

**Hướng tiếp cận:** bắt đầu *không có chỉ mục*. Đó là đáp án đúng để so mọi thứ khác. Chỉ thêm HNSW khi quét toàn bộ quá chậm, và đo xem mất gì.

## 1. Vấn đề: tại sao phải biết cái này?

Bạn có 300.000 chunk. Đội định dựng thêm một vector database riêng: thêm một hệ thống sao lưu, phân quyền, giám sát, và một bài toán [dual write](../../distributed-systems/11-outbox-pattern/README.md) với PostgreSQL đang chứa tài liệu. Trong khi `CREATE EXTENSION vector` cho phép chunk, metadata, quyền và vector nằm chung một transaction.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ HNSW:** tìm nhà trong thành phố lạ: xem bản đồ quốc gia, tới gần; bản đồ tỉnh, tới gần hơn; rồi hỏi hàng xóm. Đi rất nhanh, đôi khi dừng ở căn *gần đúng*.
**Ẩn dụ IVFFlat:** chia thành phố thành khu; chỉ tìm trong vài khu gần nhất. Nhà nằm sát ranh giới khu khác thì bị bỏ sót.

```mermaid
flowchart TB
    subgraph H["HNSW"]
      L2["Tầng 2: ít điểm, bước dài"] --> L1["Tầng 1"] --> L0["Tầng 0: mọi điểm, mỗi điểm nối m hàng xóm"]
    end
    subgraph I["IVFFlat"]
      C["lists cụm (k-means)"] --> P["quét probes cụm gần nhất"]
    end
```
**Chỗ ẩn dụ không còn đúng:** trong thành phố 2 chiều, "gần" là trực quan. Ở 384 chiều, nhiều điểm cách đều nhau, và "gần nhất" với "gần thứ mười" có thể chỉ hơn kém 0,005.

## 3. Cơ chế bên trong

### 3.1 Kiểu dữ liệu và toán tử
| Toán tử | Nghĩa | Lớp toán tử cho chỉ mục |
| :--- | :--- | :--- |
| `<=>` | khoảng cách cosine (= 1 − cosine) | `vector_cosine_ops` |
| `<#>` | dot product, **đổi dấu** | `vector_ip_ops` |
| `<->` | Euclid (L2) | `vector_l2_ops` |

Toán tử trong truy vấn phải *khớp* lớp của chỉ mục, nếu không thì lặng lẽ quét toàn bộ. Chỉ mục chỉ dùng được với dạng `ORDER BY embedding <=> :q LIMIT k` (tăng dần, không bọc trong biểu thức).

Kích thước: `vector(384)` = 4 × 384 + 8 = 1.544 byte. `halfvec` giảm một nửa. Chỉ mục HNSW hỗ trợ `vector` tới 2.000 chiều, `halfvec` tới 4.000.

### 3.2 Exact hay ANN?
Quét toàn bộ 50.000 × 384 chiều là khoảng 77 MB phải đọc và nhân: hàng chục ms khi đã nằm trong RAM. Có bộ lọc chọn lọc tốt (`tenant_id` còn 2.000 dòng) thì exact luôn là lựa chọn đúng: B-tree trên `tenant_id`, sắp phần còn lại.

### 3.3 HNSW đánh đổi gì giữa recall và tốc độ?
Tìm kiếm giữ một danh sách `ef_search` ứng viên tốt nhất và đi theo hàng xóm cho tới khi không cải thiện nữa. Danh sách dài → ít bị kẹt ở chỗ "gần đúng" → recall cao hơn → thăm nhiều nút hơn → chậm hơn.

| Tham số | Mặc định | Tăng thì |
| :--- | ---: | :--- |
| `hnsw.ef_search` (lúc tìm) | 40 | recall ↑, chậm hơn. Phải ≥ `LIMIT` |
| `m` (số hàng xóm) | 16 | recall ↑, chỉ mục to, xây lâu |
| `ef_construction` | 64 | chất lượng đồ thị ↑, xây lâu |

Chỉnh `ef_search` trước: không phải xây lại, đặt được cho từng truy vấn bằng `SET LOCAL`. Lợi ích giảm dần: từ 0,95 lên 0,99 thường đắt hơn từ 0,80 lên 0,95.

Xây: cần `maintenance_work_mem` đủ chứa đồ thị (nếu không sẽ chậm đi nhiều; PostgreSQL có in thông báo), chạy song song với `max_parallel_maintenance_workers`. Nạp dữ liệu *trước*, tạo chỉ mục *sau*.

### 3.4 HNSW hay IVFFlat?
| | HNSW | IVFFlat |
| :--- | :--- | :--- |
| Tốc độ/recall | tốt hơn | kém hơn |
| Xây | chậm, tốn RAM | nhanh |
| Bảng rỗng | được | **không**: tâm cụm tính từ dữ liệu lúc xây |
| Dữ liệu trôi dạt | chịu được | recall tụt, phải xây lại |
| Tham số | `m`, `ef_*` | `lists` (≈ dòng/1.000), `probes` (≈ √lists) |

Mặc định chọn HNSW. IVFFlat khi RAM/thời gian xây là giới hạn.

### 3.5 Lọc theo metadata trước hay sau vector search?
Với chỉ mục ANN, PostgreSQL lấy ~`ef_search` ứng viên **rồi mới** áp `WHERE`. Bộ lọc giữ 5% dòng: 40 ứng viên còn khoảng 2. Bạn xin 10, nhận 2, và *không có lỗi*.

| Bộ lọc giữ lại | Cách |
| :--- | :--- |
| Rất ít (< vài nghìn dòng) | **lọc trước**: B-tree rồi sắp exact |
| Vài giá trị cố định (ngôn ngữ) | partial index: `… WHERE lang = 'vi'` |
| Nhiều tenant | partition theo tenant |
| Vừa phải | pgvector ≥ 0.8: `SET hnsw.iterative_scan = strict_order` — tự lấy thêm tới khi đủ |

Bộ lọc **quyền truy cập** phải nằm trong SQL. Lọc trong code sau khi lấy top-10 vừa thiếu kết quả, vừa đưa dữ liệu cấm vào bộ nhớ app.

## 4. Code minh họa

### 4.1 Schema
```sql
CREATE EXTENSION vector;
CREATE TABLE chunk (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id bigint NOT NULL REFERENCES document ON DELETE CASCADE,
    heading_path text NOT NULL, content text NOT NULL, content_hash text NOT NULL,
    model text NOT NULL, embedding vector(384) NOT NULL
);
CREATE INDEX ON chunk (document_id);
CREATE INDEX CONCURRENTLY chunk_embedding ON chunk USING hnsw (embedding vector_cosine_ops);
```

### 4.2 Truy vấn từ Java
```java
List<Hit> search(float[] query, long userId, int limit) {
    return transaction.execute(status -> {
        jdbc.execute("SET LOCAL hnsw.ef_search = 100");
        return jdbc.query("""
            SELECT c.id, c.content, c.embedding <=> ?::vector AS distance
            FROM chunk c JOIN document_access a ON a.document_id = c.document_id AND a.user_id = ?
            ORDER BY c.embedding <=> ?::vector LIMIT ?""",
            HIT, Arrays.toString(query), userId, Arrays.toString(query), limit);
    });
}
```
`Arrays.toString` cho ra `[0.1, 0.2]`, đúng cú pháp của pgvector; thư viện `com.pgvector:pgvector` dùng kiểu nhị phân, nhanh hơn.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Vector cùng DB với tài liệu | xóa tài liệu là hết trong kết quả ngay | một transaction, `ON DELETE CASCADE` |
| Join quyền trong SQL | không lộ tài liệu | kết hợp iterative scan để đủ kết quả |
| `SET LOCAL` | màn quan trọng cần recall cao hơn | không dính sang request khác qua pool |

### 4.3 Legacy corner
PostgreSQL đang dùng bản cũ hoặc RDS: kiểm tra phiên bản extension có sẵn (`pg_available_extensions`). Hệ Oracle: bản 23ai có kiểu `VECTOR`; bản cũ hơn thì dựng PostgreSQL riêng cho tìm kiếm, đồng bộ qua outbox.

## 5. Quan sát & đo đạc
**Recall@k của chỉ mục** = |kết quả ANN ∩ kết quả exact| / k:
```sql
BEGIN; SET LOCAL enable_indexscan = off;  -- exact: đáp án đúng
SELECT id FROM chunk ORDER BY embedding <=> :q LIMIT 10; COMMIT;
```
Đo trên ≥ 100 truy vấn, vẽ recall theo p95 với `ef_search` = 20, 40, 80, 160, 320. Đừng nhầm với recall của *hệ tìm kiếm* ([AI-06](../06-reranking-retrieval-eval/README.md)): ANN hoàn hảo vẫn trả về đoạn sai nếu embedding kém.

`EXPLAIN (ANALYZE, BUFFERS)`: thấy `Index Scan using chunk_embedding`, và `Rows Removed by Filter`. Chỉ mục phải nằm trong RAM: lần đầu đọc từ đĩa chậm hơn nhiều lần.

## 6. Trade-offs & khi nào KHÔNG dùng
pgvector hợp tới vài triệu vector trên một máy đủ RAM. Cân nhắc hệ chuyên dụng (Qdrant, Milvus, OpenSearch) khi: hàng trăm triệu vector, cập nhật liên tục rất nhiều, cần lượng tử hóa mạnh hoặc chia nhiều máy. Dưới vài nghìn chunk: `float[][]` trong bộ nhớ và một vòng lặp là đủ.

## 7. Cạm bẫy production
1. **Toán tử không khớp chỉ mục** → quét toàn bộ, chậm dần theo dữ liệu.
2. **`LIMIT` > `ef_search`** → trả ít hơn yêu cầu.
3. **Bộ lọc nuốt hết kết quả** (§3.5).
4. **Cập nhật/xóa nhiều** → dead tuple trong HNSW; vacuum chậm; `REINDEX CONCURRENTLY` định kỳ.
5. **`CREATE INDEX` thường ở production** → khóa ghi; dùng `CONCURRENTLY`.

## 8. Liên hệ thực tế công việc
- Dữ liệu tìm kiếm của bạn có bao nhiêu dòng *sau khi lọc theo quyền/tenant*? Dưới 20.000 thì bạn không cần ANN.

## 9. Self-check — Explain-back
1. Khi nào không cần chỉ mục vector?
2. `ef_search` làm gì?
3. Vì sao IVFFlat không nên tạo trên bảng rỗng?
4. Xin 10 kết quả nhận 2: vì sao, sửa thế nào?
5. Recall của chỉ mục khác recall của hệ tìm kiếm ở đâu?

## 10. Cheatsheet 1 trang
- Exact trước, HNSW sau, IVFFlat khi thiếu RAM.
- `<=>` ↔ `vector_cosine_ops`; `ORDER BY … LIMIT` trần.
- Chỉnh `ef_search` trước `m`.
- Lọc mạnh → B-tree/partial/partition/iterative scan.
- Đo recall so với exact.

## 11. Tài liệu tham khảo
- [pgvector README](https://github.com/pgvector/pgvector).
- Malkov & Yashunin — [HNSW](https://arxiv.org/abs/1603.09320).
- [ANN Benchmarks](https://ann-benchmarks.com/).
- [DB-04 · Các loại index](../../database/README.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
