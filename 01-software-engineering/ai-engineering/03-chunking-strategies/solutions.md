# AI-03 · Đáp án — Chunking

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Tham chiếu treo: "như trên". (b) Bảng mất tiêu đề. (c) Rác. (d) 94% bị cắt mất. (e) Tốt.
</details>

### E2
<details><summary>Xem đáp án</summary>

Bước 350: `⌈(12.000 − 400)/350⌉ + 1 = 35`. Kho: 175.000 chunk × 1.536 B ≈ 269 MB. Chồng 200: bước 200 → 59 chunk/tài liệu, 295.000 chunk ≈ 453 MB, và nhiều kết quả trùng.
</details>

### E3
<details><summary>Xem đáp án</summary>

Theo điều/khoản, kèm tên chương. Theo hàm/lớp, kèm tên lớp và chữ ký. Theo lượt nói hoặc semantic. Không chunk: DB + bộ lọc giá, embedding cho mô tả. Mỗi cặp hỏi–đáp một chunk.
</details>

### E4
<details><summary>Xem đáp án</summary>

Cách 2: mỗi chunk lặp `| Node | Đa số | Chịu mất |`. Cách 3: "Cụm Raft 4 node cần đa số 3 và chỉ chịu mất 1 node, không hơn cụm 3 node." Câu cuối còn trả lời luôn câu hỏi thường gặp.
</details>

### E5
<details><summary>Xem đáp án</summary>

Câu hỏi do bạn viết *mà không nhìn tài liệu* thường làm điểm giảm: đó là con số thật hơn. Thứ hạng giữa các cách có thể đổi; nếu đổi khi thêm 20 câu thì kết luận cũ chưa đáng tin.
</details>

### E6
<details><summary>Xem đáp án</summary>

Máy trạng thái theo dòng: `inFence` đảo khi dòng bắt đầu bằng khối code; dòng bắt đầu bằng `|` liền nhau là một khối; heading trong khối code (`# comment` của bash!) không phải heading. Trường hợp cuối là lỗi hay gặp nhất, và lab hiện tại cũng mắc.
</details>

### E7
<details><summary>Xem đáp án</summary>

Thường đáp án nằm trong phần trả về nhiều hơn vì lấy trọn mục. Phải khử trùng: 5 chunk nhỏ có thể cùng một mục cha.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 19: cắt mất ngữ cảnh, và/hoặc khác từ (tìm). 14: metadata, thiếu hiệu lực. 6: cắt/trích xuất bảng. 3: metadata quyền + không lọc khi tìm.
2. **3 câu lộ quyền trước**: tắt nguồn tài liệu cấp quản lý khỏi chỉ mục ngay hôm nay. Rồi phiên bản (14 câu, sửa rẻ: lọc `effective`). Rồi cắt theo heading + bảng. Rồi hybrid search cho 19 câu.
3. Quyền, phiên bản, hybrid.
4. `doc_id, version, effective_from, effective_to, allowed_roles, heading_path, content_hash`. Tài liệu mới có hiệu lực → bản cũ đóng `effective_to` trong cùng transaction. ACL lấy từ hệ quản lý tài liệu, đồng bộ khi *thu hồi* quyền.
5. Gắn nhãn 100 câu theo nhóm; mỗi thay đổi chạy lại đủ 100 và báo cáo theo nhóm; giữ riêng 30 câu không xem khi chỉnh.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Vector tập trung cần đoạn hẹp; hiểu cần ngữ cảnh rộng.
2. Nhỏ: nguyên; lớn: lặp tiêu đề; tra cứu: câu hóa; tính toán: DB.
3. Câu vắt ranh giới; trùng lặp và thêm dung lượng.
4. Chỉ đo đúng file, không đo LLM có trả lời được với ngân sách token không.
5. ACL/vai trò, và nguồn.
</details>
