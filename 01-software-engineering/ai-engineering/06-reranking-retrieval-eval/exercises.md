# AI-06 · Bài tập — Reranking & đánh giá

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính tay
Ba câu hỏi, hạng của kết quả đúng: 1, 4, không có trong top 10. recall@1, recall@5, MRR?

### E2. nDCG
Mức liên quan theo thứ tự trả về: 1, 3, 0, 2. Kho có đúng ba tài liệu liên quan với mức 3, 2, 1. Tính nDCG@4. Đổi chỗ hai kết quả đầu thì sao?

### E3. Trần
Vòng tìm: recall@10 = 0,70, recall@50 = 0,88, recall@200 = 0,93. Reranker chọn 5 từ 10 / 50 / 200. Trần recall@5? Nếu mỗi cặp 8 ms và ngân sách 500 ms (tuần tự), chọn gì?

### E4. Nhiễu
40 câu. Hệ A đúng 30, B đúng 32. Đổi trạng thái: 5 câu A đúng B sai, 7 câu ngược lại. Kết luận?

## 🟡 L2 — Apply
### E5. Bộ vàng 30 câu
Làm [lab/](./lab/README.md) phần 1–2.
- [ ] 30 câu đủ 4 loại; ít nhất 5 câu do người khác viết; 4 câu không có đáp án.

### E6. Reranker
Lab phần 3, với reranker bằng luật hoặc cross-encoder ONNX.
- [ ] Bảng trước/sau: MRR, độ trễ, danh sách câu đổi trạng thái.

### E7. Hiệu chuẩn người chấm
Tự chấm 30 câu trả lời đúng/sai; cho LLM chấm cùng bộ; tính tỉ lệ đồng ý và Cohen's kappa.
- [ ] Đọc mọi câu bất đồng, sửa tiêu chí, chấm lại.

## 🔴 L3 — Deep
### E8. Số đẹp, người dùng giận
```text
Bộ đánh giá: 200 câu do LLM sinh từ tài liệu. recall@5 = 0,97. LLM chấm câu trả lời 9,1/10
Người dùng: 41% 👎. Lấy mẫu 50 câu thật: 22 sai
  11 câu: tài liệu có, không tìm thấy (câu hỏi dùng từ lóng, viết tắt, không dấu)
   6 câu: kho không có thông tin, bot vẫn trả lời tự tin
   5 câu: tài liệu lỗi thời
LLM chấm và LLM trả lời là cùng một model; tiêu chí: "câu trả lời có hữu ích, đầy đủ không?"
```
1. Vì sao hai con số đẹp mà vô nghĩa? 2. Thiết kế lại bộ đánh giá (nguồn, loại, số lượng, tập khóa). 3. Tiêu chí chấm mới, viết ra nguyên văn. 4. Sửa từng nhóm lỗi, xếp ưu tiên. 5. Làm sao để số offline *dự báo* được 👎?
- [ ] Có kiểm tra tương quan giữa offline và production.

## 🏆 Challenge
Tính khoảng tin cậy bootstrap cho hiệu MRR của hai hệ trên bộ của bạn; cần bao nhiêu câu để phát hiện chênh lệch 0,05?

---
➡️ Đáp án: [solutions.md](./solutions.md)
