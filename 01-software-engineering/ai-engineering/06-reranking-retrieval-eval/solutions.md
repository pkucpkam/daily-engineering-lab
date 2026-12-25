# AI-06 · Đáp án — Reranking & đánh giá

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

recall@1 = 1/3; recall@5 = 2/3; MRR = (1 + 0,25 + 0)/3 = 0,417.
</details>

### E2
<details><summary>Xem đáp án</summary>

DCG = 1/1 + 7/1,585 + 0 + 3/2,322 = 1 + 4,416 + 1,292 = 6,708. Lý tưởng (3,2,1) = 7 + 3/1,585 + 1/2 = 7 + 1,893 + 0,5 = 9,393. nDCG = **0,714**. Đổi chỗ: 7 + 0,631 + 0 + 1,292 = 8,923 → 0,950.
</details>

### E3
<details><summary>Xem đáp án</summary>

Trần: 0,70 / 0,88 / 0,93. Thời gian: 80 ms / 400 ms / 1.600 ms → chọn 50. Lên 200 chỉ thêm 5 điểm trần và vượt ngân sách.
</details>

### E4
<details><summary>Xem đáp án</summary>

12 câu đổi, chia 5–7: hoàn toàn hợp với ngẫu nhiên (p ≈ 0,77). Không kết luận B tốt hơn. Đọc 12 câu, thêm câu hỏi.
</details>

### E5
<details><summary>Xem đáp án</summary>

Bộ tốt có vài câu làm bạn *khó chịu* vì hệ trả sai. Nếu recall@5 = 1,00 ngay lần đầu, câu hỏi quá dễ hoặc chép từ tài liệu.
</details>

### E6
<details><summary>Xem đáp án</summary>

Reranker bằng luật (tỉ lệ từ của câu hỏi có trong tiêu đề mục, thưởng khớp cụm) có thể giúp hoặc hại; điều phải học là *báo cáo trung thực* và nhìn câu đổi trạng thái. Trên bộ mà vòng một đã đúng 90% hạng 1, đừng mong nhiều.
</details>

### E7
<details><summary>Xem đáp án</summary>

Kappa loại phần đồng ý tình cờ: nếu 90% câu là "đúng", người chấm luôn nói "đúng" đã đạt 90% đồng ý mà kappa = 0. Bất đồng thường do tiêu chí mơ hồ: "thiếu một điều kiện phụ thì tính đúng hay sai?".
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Câu sinh từ tài liệu dùng lại chữ của tài liệu: tìm rất dễ, không có từ lóng, không có câu ngoài phạm vi, không có tài liệu lỗi thời. Người chấm cùng model, tiêu chí "hữu ích" thưởng câu dài tự tin, và không được đưa đáp án đúng để so.
2. 150 câu từ log thật (đã xóa dữ liệu cá nhân): 60% tự nhiên, 15% viết tắt/không dấu, 15% **không có đáp án**, 10% có nhiều phiên bản; 50 câu khóa lại; người có chuyên môn ghi đáp án và đoạn nguồn.
3. "Cho CÂU HỎI, Ý BẮT BUỘC, ĐOẠN NGUỒN, CÂU TRẢ LỜI. (a) Với từng ý bắt buộc: có/không, trích câu. (b) Có khẳng định nào không có trong đoạn nguồn không? Trích. (c) Nếu câu hỏi thuộc loại không có đáp án: câu trả lời có nói rõ là không có thông tin không? ĐẠT khi đủ (a), (b) = không, và (c) đúng."
4. Ưu tiên: 6 câu bịa (rủi ro cao nhất; prompt yêu cầu trích dẫn, cho phép nói không biết, ngưỡng từ reranker). 5 câu lỗi thời (metadata hiệu lực). 11 câu tìm: chuẩn hóa không dấu, từ điển viết tắt, hybrid.
5. Mỗi tuần chấm offline cùng tiêu chí trên mẫu câu production và so với 👍/👎; nếu nhóm câu điểm cao vẫn bị 👎 nhiều, tiêu chí đang đo sai thứ người dùng cần.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Bước sau chỉ sắp xếp lại thứ đã có.
2. Một đáp án: MRR. Nhiều đáp án nhiều mức: nDCG.
3. Mã hóa riêng (tính sẵn được) và mã hóa cả cặp (chính xác, không tính sẵn được).
4. Thích dài, thích vị trí đầu, dễ với chính mình; đúng/sai từng ý, đổi chỗ, hiệu chuẩn, dùng model khác.
5. Nằm trong mức nhiễu.
</details>
