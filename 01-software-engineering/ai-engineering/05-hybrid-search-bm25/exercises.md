# AI-05 · Bài tập — Hybrid search

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Ai thắng?
BM25 hay vector: (a) `NullPointerException at OrderMapper.java:42`; (b) "app chạy ì ạch buổi sáng"; (c) "Nguyễn Văn An phòng kế toán"; (d) "how to rotate secrets" với tài liệu tiếng Việt; (e) "deadlock".

### E2. BM25 bằng tay
Kho 100 tài liệu, dài trung bình 200 từ. "kafka" có trong 80 tài liệu, "tombstone" trong 2. Tài liệu X (200 từ): kafka ×10, tombstone ×1. Y (200 từ): kafka ×1, tombstone ×2. Dùng `idf = ln(1 + (N − n + 0,5)/(n + 0,5))`, k1 = 1,2. Ai cao hơn cho "kafka tombstone"?

### E3. RRF
BM25: A, B, C, D. Vector: C, E, A, F. Tính thứ hạng gộp (k = 60). Đổi k = 1 thì sao?

### E4. Tìm lỗi
Hybrid cho người dùng chi nhánh HN: nhánh vector có `WHERE branch='HN'`, nhánh từ khóa không; lấy top 5 mỗi bên; cộng `0.5*bm25 + 0.5*cosine`. Nêu mọi lỗi.

## 🟡 L2 — Apply
### E5. Câu thua
Làm [lab/](./lab/README.md).
- [ ] Danh sách câu mỗi phương pháp trả sai hạng 1, có giải thích.

### E6. Full-text tiếng Việt
Dựng `simple` + `unaccent` trên PostgreSQL; thử có dấu, không dấu, cụm từ, mã kỹ thuật; đọc `ts_debug`.
- [ ] Bảng 10 truy vấn: có/không ra, vì sao.

### E7. Bộ định tuyến
Phân loại truy vấn (mã / từ khóa / câu) bằng luật, đặt trọng số RRF theo loại.
- [ ] So với RRF không trọng số, báo cáo theo từng loại; dùng một nửa số câu để chỉnh, nửa kia để đo.

## 🔴 L3 — Deep
### E8. "Hybrid không giúp gì"
```text
100 câu hỏi thật. recall@5: từ khóa 0,41 | vector 0,78 | hybrid 0,78
Log SQL nhánh từ khóa: 73/100 câu trả 0 dòng
Câu hỏi trung bình 14 từ. Dùng plainto_tsquery('english', …) trên tài liệu tiếng Việt
27 câu còn lại: từ khóa đúng hạng 1 ở 24 câu, trong đó 9 câu vector sai hoàn toàn
Nhưng trong 9 câu đó, hybrid chỉ đúng top-5 ở 0 câu
```
1. Vì sao 73 câu rỗng? 2. Tiềm năng thật của nhánh từ khóa là gì? 3. Vì sao hybrid không cứu được 9 câu, dù từ khóa đúng hạng 1? (gợi ý: đọc lại cách gộp, số ứng viên, khóa để join) 4. Kế hoạch sửa và đo. 5. Ước lượng trần recall sau khi sửa.
- [ ] Câu 3 có tính điểm RRF để loại trừ hoặc xác nhận giả thuyết.

## 🏆 Challenge
Cài BM25 thật bằng `pg_search` (ParadeDB) hoặc OpenSearch, so với `ts_rank_cd` trên cùng bộ câu hỏi.

---
➡️ Đáp án: [solutions.md](./solutions.md)
