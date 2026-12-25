---
id: AI-05
title: "Hybrid search: BM25 + vector"
domain: 01-software-engineering/ai-engineering
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [AI-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-05 · Hybrid search: BM25 + vector

> **TL;DR** — Vector tìm theo *nghĩa*, BM25 tìm theo *chữ*. Người dùng gõ cả hai kiểu, nên chạy cả hai rồi gộp.
> - Vector kém với mã số, tên riêng, cờ cấu hình: `ORA-01555`, `max.poll.interval.ms`. BM25 kém với đồng nghĩa.
> - Không cộng điểm hai bên: thang đo khác nhau. **RRF** cộng theo *thứ hạng*: `1/(60 + hạng)`.
> - PostgreSQL làm được cả hai trong một câu SQL. Full-text của nó **không phải BM25**, thường vẫn đủ tốt.
> - Hybrid không phải lúc nào cũng thắng; nó *ít khi tệ*. Phải đo.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-04](../04-vector-search-pgvector/README.md) |

**Phạm vi bắt buộc**
- BM25 và full-text PG
- khi nào keyword thắng vector
- reciprocal rank fusion
- mã/ID/thuật ngữ

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao vector search tệ với mã số, tên riêng? → §3.2
- RRF hoạt động thế nào? → §3.4

**Ý tưởng lab / demo**
- Hybrid search với RRF, so với từng phương pháp riêng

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

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | tính tay được BM25 cho một câu hai từ |
| 2 (60') | §3.4–§4 | E3, E4 | gộp được hai bảng xếp hạng bằng RRF trên giấy |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | chỉ ra được câu hỏi mà mỗi phương pháp thua |

**Hướng tiếp cận:** sưu tầm *câu thua*. Với mỗi phương pháp, tìm 5 câu hỏi nó trả sai và nói được vì sao. Hai danh sách ít trùng nhau: đó chính là lý do hybrid tồn tại.

## 1. Vấn đề: tại sao phải biết cái này?

Đội chuyển hẳn từ Elasticsearch sang vector search. Demo đẹp. Tuần đầu, kỹ sư trực gõ `ORA-01555`: nhận về năm bài về lỗi Oracle *khác*. Với embedding, mọi mã lỗi Oracle đều "gần giống nhau". Với người trực đêm, chúng hoàn toàn khác nhau.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** hai thủ thư. Một người hiểu ý bạn nhưng không nhớ mã sách. Người kia nhớ từng chữ trên gáy sách nhưng không hiểu ý. Hỏi cả hai, ưu tiên cuốn mà *cả hai* cùng chỉ.

```mermaid
flowchart LR
    Q[Câu hỏi] --> B["BM25: top 50"]
    Q --> V["Vector: top 50"]
    B --> F["RRF: cộng 1/(60+hạng)"]
    V --> F
    F --> R["(tùy chọn) reranker"] --> K["top 5"]
```
**Chỗ ẩn dụ không còn đúng:** hai thủ thư tranh luận được. RRF thì không biết ai *tự tin* hơn; nó chỉ thấy thứ tự.

## 3. Cơ chế bên trong

### 3.1 BM25
Với mỗi từ `t` của câu hỏi, cộng:

`idf(t) × tf × (k1 + 1) / (tf + k1 × (1 − b + b × dài/dài_trung_bình))`

- **idf:** từ hiếm quan trọng hơn. "Kafka" trong kho toàn Kafka gần như vô giá trị; "tombstone" thì rất đáng giá.
- **tf bão hòa** (`k1` ≈ 1,2): xuất hiện 20 lần không gấp 10 lần xuất hiện 2 lần.
- **Phạt độ dài** (`b` ≈ 0,75): tài liệu dài dễ chứa từ hơn.

### 3.2 Vì sao vector search tệ với mã số, tên riêng?
1. Tokenizer cắt `ORA-01555` thành mảnh (`OR`, `A`, `-`, `015`, `55`); nghĩa của từng mảnh gần như trống.
2. Model học từ *ngữ cảnh*: mọi mã lỗi xuất hiện trong ngữ cảnh giống nhau → vector giống nhau.
3. Pooling lấy trung bình cả đoạn: một mã trong 300 token bị hòa tan.
4. Từ mới (tên dự án, sản phẩm nội bộ) chưa từng có trong dữ liệu huấn luyện.

Ngược lại BM25 mù trước: đồng nghĩa, diễn đạt khác, câu hỏi Việt cho tài liệu Anh.

### 3.3 Full-text của PostgreSQL và tiếng Việt
`ts_rank` không dùng idf nên *không phải BM25*; muốn BM25 thật: ParadeDB `pg_search`, hoặc OpenSearch.

Tiếng Việt: không có từ điển sẵn. Dùng cấu hình `simple` (không stemming, tiếng Việt cũng không cần) + `unaccent` để gõ không dấu vẫn ra. Từ ghép tách rời: "mật khẩu" thành `mật` và `khẩu`; dùng `phraseto_tsquery` hoặc `<->` cho cụm quan trọng. Mã kỹ thuật như `max.poll.interval.ms`: parser có thể coi là tên host và giữ nguyên thành một token: kiểm tra bằng `ts_debug`.

`pg_trgm` (cụm 3 ký tự) giúp lỗi chính tả và chuỗi con.

### 3.4 RRF hoạt động thế nào?
Điểm BM25 có thể là 23,7; cosine là 0,83. Cộng thẳng thì BM25 át hết. Chuẩn hóa min–max thì phụ thuộc điểm ngoại lệ của từng câu hỏi.

**Reciprocal Rank Fusion** bỏ điểm, chỉ giữ hạng: `điểm(d) = Σ 1 / (k + hạng_i(d))`, `k` = 60.

| Tài liệu | Hạng BM25 | Hạng vector | RRF |
| :--- | ---: | ---: | ---: |
| A | 1 | 8 | 1/61 + 1/68 = 0,0311 |
| B | 3 | 2 | 1/63 + 1/62 = **0,0320** |
| C | – | 1 | 1/61 = 0,0164 |

B thắng nhờ được cả hai công nhận, dù không đứng đầu bên nào. `k` lớn làm chênh lệch giữa hạng 1 và hạng 5 nhỏ đi: sự đồng thuận quan trọng hơn vị trí đầu.

Điểm yếu: câu tra mã chính xác, BM25 đúng hạng 1 mà vector trả rác: tài liệu được *cả hai* xếp trung bình có thể vượt lên. Chữa: trọng số (`w_i/(k + hạng)`), hoặc nhận ra câu hỏi là mã rồi đi đường riêng.

### 3.5 Các tinh chỉnh khác
- **Nhận diện truy vấn:** regex `[A-Z]{2,}-\d+` hoặc chuỗi trong ngoặc kép → bắt buộc khớp từ.
- Lấy 50–100 ứng viên mỗi bên rồi gộp; lấy 5 mỗi bên thì gộp không còn gì để cứu.
- Bộ lọc (quyền, phiên bản) phải áp cho **cả hai** nhánh.
- Sparse embedding (SPLADE, phần sparse của BGE-M3): học trọng số từ, đứng giữa hai thế giới.

## 4. Code minh họa

### 4.1 Hybrid trong một câu SQL
```sql
ALTER TABLE chunk ADD COLUMN search tsvector
  GENERATED ALWAYS AS (to_tsvector('simple', immutable_unaccent(heading_path || ' ' || content))) STORED;
CREATE INDEX chunk_search ON chunk USING gin (search);

WITH keyword AS (
  SELECT id, row_number() OVER (ORDER BY ts_rank_cd(search, q) DESC) AS rank
  FROM chunk, websearch_to_tsquery('simple', immutable_unaccent(:question)) q
  WHERE search @@ q ORDER BY ts_rank_cd(search, q) DESC LIMIT 50
), semantic AS (
  SELECT id, row_number() OVER (ORDER BY distance) AS rank
  FROM (SELECT id, embedding <=> :vector AS distance FROM chunk ORDER BY distance LIMIT 50) s
)
SELECT id, coalesce(1.0 / (60 + k.rank), 0) + coalesce(1.0 / (60 + s.rank), 0) AS score
FROM keyword k FULL JOIN semantic s USING (id)
ORDER BY score DESC LIMIT 10;
```
`unaccent` không phải hàm `IMMUTABLE`, nên cột sinh tự động cần hàm bọc:
`CREATE FUNCTION immutable_unaccent(text) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT public.unaccent('public.unaccent', $1) $$;`

`websearch_to_tsquery` nối các từ bằng **AND**: câu hỏi dài tự nhiên sẽ không khớp gì. Với câu hỏi dạng câu, đổi sang OR giữa các từ rồi để xếp hạng lo.

### 4.2 RRF trong Java
```java
static Map<Long, Double> fuse(List<List<Long>> rankings, int k) {
    Map<Long, Double> scores = new HashMap<>();
    for (List<Long> ranking : rankings)
        for (int i = 0; i < ranking.size(); i++) scores.merge(ranking.get(i), 1.0 / (k + i + 1), Double::sum);
    return scores;
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Một DB, một câu SQL | tài liệu vừa sửa là tìm thấy ngay | không đồng bộ hai kho |
| RRF, không cộng điểm | kết quả ổn định khi đổi model | không phụ thuộc thang điểm |
| 50 ứng viên mỗi nhánh | không bỏ lỡ tài liệu một bên xếp thấp | rẻ: chỉ là id và hạng |

### 4.3 Legacy corner
Đang có Elasticsearch/Solr: giữ nguyên, thêm nhánh vector (Elasticsearch 8 có kNN và RRF; một số tính năng tùy giấy phép). Hệ chỉ có `LIKE '%từ%'`: bước đầu là full-text + `unaccent`. Nhiều đội dừng ở đây và hài lòng.

## 5. Quan sát & đo đạc
Số thật từ [lab](./lab/README.md) (chunk theo heading, 20 câu, "mờ" thay cho vector): BM25 R@1 0,85; mờ 0,90; RRF 0,90. Với chunk cố định 1.000 ký tự: 0,90 / 0,90 / **0,95**. RRF bằng hoặc hơn bên tốt nhất ở đa số cấu hình, nhưng với chunk 200 ký tự (0,70 / 0,90 / **0,85**) và cả tài liệu (0,95 / 0,55 / **0,85**), nó *thua* bên tốt nhất: gộp với một nhánh yếu kéo điểm xuống. Bộ 20 câu quá nhỏ để kết luận xa hơn.

Ở production: log câu không có kết quả, câu người dùng gõ lại ngay, vị trí được bấm.

## 6. Trade-offs & khi nào KHÔNG dùng
Hai chỉ mục, hai lần tìm, thêm chỗ để sai. Chỉ cần từ khóa: tra mã, log. Chỉ cần vector: gợi ý "bài tương tự". Bắt đầu bằng BM25/full-text làm *mốc*; vector phải chứng minh nó hơn mốc này.

## 7. Cạm bẫy production
1. **Bộ lọc quyền chỉ ở một nhánh** → lộ qua nhánh kia.
2. **AND trong full-text với câu hỏi dài** → nhánh từ khóa luôn rỗng, "hybrid" thật ra chỉ là vector.
3. **Chuẩn hóa hai bên khác nhau** (bỏ dấu lúc lưu, không bỏ lúc hỏi).
4. **Gộp ở mức chunk** nhưng hai nhánh dùng hai cách chunk.
5. **Chỉnh `k` tới khi điểm đẹp** trên 20 câu.

## 8. Liên hệ thực tế công việc
- Lấy 50 truy vấn thật, gắn nhãn: mã/tên riêng, từ khóa, câu tự nhiên. Tỉ lệ này quyết định hybrid có đáng không.

## 9. Self-check — Explain-back
1. Hai loại câu hỏi mà mỗi phương pháp thua.
2. Vì sao không cộng thẳng điểm?
3. Tính RRF: hạng 2 và 5 so với hạng 1 và 40.
4. Khi nào RRF thua một nhánh đơn lẻ?
5. Vì sao `websearch_to_tsquery` có thể trả rỗng?

## 10. Cheatsheet 1 trang
- Mốc = từ khóa. Thêm vector. Gộp RRF k = 60.
- 50 + 50 → 10. Lọc ở cả hai nhánh.
- Tiếng Việt: `simple` + `unaccent` + kiểm tra cụm từ.
- Mã → đường riêng hoặc trọng số.
- Đo từng nhánh riêng rồi mới đo gộp.

## 11. Tài liệu tham khảo
- Cormack et al. — [Reciprocal Rank Fusion](https://plg.uwaterloo.ca/~gvcormac/cormacksigir09-rrf.pdf).
- Robertson & Zaragoza — *The Probabilistic Relevance Framework: BM25 and Beyond*.
- [PostgreSQL — Text Search](https://www.postgresql.org/docs/current/textsearch.html), [unaccent](https://www.postgresql.org/docs/current/unaccent.html).
- [pgvector — Hybrid search](https://github.com/pgvector/pgvector#hybrid-search).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
