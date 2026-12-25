# AI-02 · Bài tập — Embeddings

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính tay
a = (3, 4, 0), b = (4, 3, 0), c = (0, 0, 5), d = (30, 40, 0). Tính cosine a–b, a–c, a–d, và dot product. Theo dot product, cái nào "gần" a nhất? Vì sao đó là vấn đề?

### E2. Embedding giúp không?
(a) "ô tô" tìm "xe hơi"; (b) mã đơn `ORD-88213`; (c) "không bảo hành" khác "có bảo hành"; (d) câu hỏi tiếng Việt, tài liệu tiếng Anh; (e) "sản phẩm dưới 500 nghìn".

### E3. Dung lượng
3 triệu đoạn × 768 chiều: float32, half, int8? 40 đoạn/giây trên một lõi, có 8 lõi (giả sử tỉ lệ thuận): tính lần đầu bao lâu?

### E4. Tìm lỗi
```java
float[] q = embed(question);                        // e5-small
float[] d = embed(document.substring(0, 20_000));   // e5-small, tối đa 512 token
if (dot(q, d) > 0.8) return document;
```

## 🟡 L2 — Apply
### E5. Chạy trong Java
Làm [lab/](./lab/README.md).
- [ ] Ma trận cosine 10 câu; ba nhận xét, một điều bất ngờ.

### E6. Mức nền
Tính cosine của 500 cặp đoạn ngẫu nhiên từ repo. Vẽ phân bố (histogram chữ).
- [ ] Đề xuất ngưỡng "không tìm thấy" và cách kiểm chứng nó.

### E7. Tính theo lô, chịu lỗi
Viết job tính embedding cho thư mục Markdown: bỏ qua đoạn có hash không đổi, theo lô 32, chạy lại được sau khi bị ngắt.
- [ ] Lần chạy thứ hai không tính gì; sửa một file thì chỉ tính lại phần của nó.

## 🔴 L3 — Deep
### E8. Tìm kiếm tệ đi sau nâng cấp
```text
Tuần 1: e5-small, recall@5 = 0,86 (50 câu hỏi)
Tuần 2: "nâng" lên model khác 1.024 chiều, đứng cao hơn trên MTEB. Cột vector(1024) mới, tính lại 100%
Tuần 3: recall@5 = 0,61. Câu tiếng Anh vẫn tốt; tiếng Việt và mã lỗi tệ. p95 tìm kiếm 40 → 190 ms
Ghi chú code: bỏ tiền tố "query:" vì "model mới không phải e5"; model card (không ai đọc) yêu cầu câu chỉ dẫn cho truy vấn
Độ dài tối đa model mới: 256 token; đoạn trung bình 700 token
```
1. Các nguyên nhân có thể, xếp theo khả năng. 2. Thí nghiệm tách từng nguyên nhân, rẻ trước. 3. Vì sao MTEB cao hơn mà ở đây tệ hơn? 4. Quy trình đổi model để không bao giờ phát hiện muộn hai tuần. 5. Quay lại thế nào?
- [ ] Mỗi thí nghiệm chỉ đổi một biến.

## 🏆 Challenge
Lượng tử hóa model sang int8 bằng ONNX Runtime; so tốc độ, kích thước, recall.

---
➡️ Đáp án: [solutions.md](./solutions.md)
