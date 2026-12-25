# AI-02 · Đáp án — Embeddings

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

cos(a,b) = 24/25 = 0,96; cos(a,c) = 0; cos(a,d) = 250/(5×50) = 1. Dot: 24, 0, 250. Theo dot, d "gần" nhất *nhờ dài*; ở đây d cùng hướng nên đúng, nhưng một vector dài lệch hướng (vd (40,0,0) → dot 120) cũng thắng b (24) dù cosine chỉ 0,6.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Có. (b) Không: keyword. (c) Kém: hai câu rất gần nhau. (d) Có, với model đa ngôn ngữ. (e) Không: lọc SQL theo giá.
</details>

### E3
<details><summary>Xem đáp án</summary>

`3M × 768 × 4 = 9,2 GB`; 4,6 GB; 2,3 GB. `3.000.000 / 320 ≈ 9.375 s ≈ 2,6 giờ`. Thực tế ONNX Runtime đã tự dùng nhiều luồng nên không nhân thẳng theo lõi; phải đo.
</details>

### E4
<details><summary>Xem đáp án</summary>

Thiếu tiền tố `query:`/`passage:`; 20.000 ký tự bị cắt còn ~512 token đầu; không chắc đã normalize nên dot vô nghĩa; ngưỡng 0,8 với e5 gần như luôn đúng (điểm nền cao); một vector cho cả tài liệu dài làm loãng nghĩa.
</details>

### E5
<details><summary>Xem đáp án</summary>

Thường thấy: cặp đồng nghĩa đứng đầu; cặp Việt–Anh cùng nghĩa cũng cao; cặp phủ định *cao bất ngờ*; cặp không liên quan vẫn trên 0,7 với e5.
</details>

### E6
<details><summary>Xem đáp án</summary>

Không lấy trung bình của cặp ngẫu nhiên làm ngưỡng ngay. Tạo thêm 20 câu hỏi *không có* đáp án trong kho; so điểm hạng 1 của chúng với điểm hạng 1 của câu có đáp án; chọn ngưỡng theo tỉ lệ sai chấp nhận được. Nếu hai phân bố chồng nhiều: đừng dùng ngưỡng cosine, dùng reranker.
</details>

### E7
<details><summary>Xem đáp án</summary>

Khóa `(path, chunk_index)`, cột `text_hash`, `model`. Tính những dòng thiếu hoặc khác hash; ghi theo lô trong transaction; xóa chunk có index vượt số mới. Hash phải gồm cả tiền tố và cách chunk, nếu không đổi cách chunk mà không tính lại.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (i) Cắt 256/700 token: mất hơn nửa nội dung. (ii) Thiếu chỉ dẫn truy vấn. (iii) Model yếu tiếng Việt. Mã lỗi vốn yếu với vector, có thể ở phần bị cắt.
2. Đếm tỉ lệ đoạn > 256 token (phút, không cần tính lại). Thêm chỉ dẫn vào *câu hỏi* rồi đo (không phải tính lại kho). Chunk lại 200 token cho *các tài liệu của 50 câu hỏi* + vài trăm tài liệu nhiễu. So riêng nhóm câu Việt/Anh.
3. Điểm MTEB là trung bình nhiều nhiệm vụ, chủ yếu tiếng Anh, đoạn ngắn; đo với chỉ dẫn đúng.
4. Đánh giá offline trên 50 câu là *điều kiện merge*; chạy song song hai cột, so kết quả; báo cáo theo nhóm ngôn ngữ; ngân sách độ trễ.
5. Cột cũ còn thì đổi cờ đọc: đó là lý do không xóa cột cũ ngay. Tài liệu mới trong hai tuần phải được tính bù cho cột cũ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Máy gán cho mỗi đoạn văn một vị trí; đoạn nói cùng chuyện đứng gần nhau; tìm kiếm là xem ai đứng gần câu hỏi.
2. Nhanh hơn, dùng được chỉ mục dot, tránh thiên vị vector dài.
3. Mức nền khác nhau theo model và dữ liệu.
4. Tính lại tất cả, chạy song song, đo, rồi chuyển.
5. Loại model chỉ tiếng Anh; danh sách ngắn; xét ràng buộc; đo trên câu hỏi của mình.
</details>
