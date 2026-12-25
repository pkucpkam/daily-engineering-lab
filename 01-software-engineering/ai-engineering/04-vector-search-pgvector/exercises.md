# AI-04 · Bài tập — pgvector

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Có dùng chỉ mục không?
Chỉ mục `hnsw (embedding vector_cosine_ops)`:
(a) `ORDER BY embedding <=> :q LIMIT 10`; (b) `ORDER BY embedding <-> :q LIMIT 10`; (c) `ORDER BY 1 - (embedding <=> :q) DESC LIMIT 10`; (d) `WHERE embedding <=> :q < 0.3`; (e) như (a) không có `LIMIT`.

### E2. Dung lượng
800.000 dòng, 1.024 chiều: `vector` và `halfvec` bao nhiêu GB? Chỉ mục HNSW chứa cả vector và danh sách hàng xóm: vì sao kỳ vọng nó *lớn hơn* phần vector?

### E3. Lọc
`ef_search=40`, `LIMIT 10`, bộ lọc giữ ngẫu nhiên 10% / 1%. Kỳ vọng mấy dòng? Với tenant có đúng 900 dòng, truy vấn nên chạy kiểu gì?

### E4. Chọn
(a) 6.000 chunk; (b) 2 triệu chunk, RAM 64 GB; (c) nạp lại toàn bộ mỗi đêm, máy 8 GB RAM; (d) 5.000 tenant, mỗi tenant 1.000 dòng.

## 🟡 L2 — Apply
### E5. Đường cong recall–latency
Làm [lab/](./lab/README.md).
- [ ] Bảng 5 giá trị `ef_search`; chọn một giá trị và bảo vệ nó.

### E6. Bẫy bộ lọc
Tái hiện nhận ít hơn `LIMIT`; sửa bằng partial index và iterative scan.
- [ ] So độ trễ và số dòng của ba cách.

### E7. Đổi model không dừng
Viết migration từ `vector(384)` sang `vector(1024)` cho bảng đang phục vụ.
- [ ] Có bước đo chất lượng trước khi chuyển và bước quay lại.

## 🔴 L3 — Deep
### E8. Chậm dần và sai dần
```text
Tháng 1: 200k chunk, p95 18 ms, recall@10 (so exact) 0,97
Tháng 6: 1,9 triệu chunk, p95 420 ms, recall 0,81. Máy 16 GB RAM, shared_buffers 4 GB
Chỉ mục 7,8 GB. Mỗi đêm xóa và nạp lại ~30% chunk (đổi content_hash do định dạng ngày trong footer)
IVFFlat lists=200 tạo tháng 1, probes mặc định (1)
```
1. Phân tích từng con số: vì sao chậm, vì sao recall giảm. 2. Vì sao nạp lại 30% mỗi đêm là lãng phí, sửa ở đâu? 3. Kế hoạch theo thứ tự công sức. 4. HNSW có giải quyết không, cần RAM bao nhiêu? 5. Chỉ số nào theo dõi hằng tuần?
- [ ] Có tính số dòng mỗi cụm IVFFlat ở tháng 1 và tháng 6.

## 🏆 Challenge
So `vector`, `halfvec`, và binary quantization + sắp lại bằng vector đầy đủ: dung lượng, p95, recall.

---
➡️ Đáp án: [solutions.md](./solutions.md)
