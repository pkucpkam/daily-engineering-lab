# AI-03 · Bài tập — Chunking

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chẩn đoán chunk
Đoạn nào hỏng, hỏng gì? (a) "…được áp dụng như trên, trừ trường hợp 2." (b) `| 3 | 2 | 1 |`. (c) "Trang 14 / 88 — Tài liệu nội bộ". (d) cả chương 9.000 token, model tối đa 512. (e) "Hạn đổi hàng: 30 ngày kể từ ngày nhận, giữ nguyên tem."

### E2. Đếm
Tài liệu 12.000 token, chunk 400, chồng 50. Bao nhiêu chunk? Kho 5.000 tài liệu như vậy với 384 chiều: dung lượng vector? Đổi chồng thành 200?

### E3. Chọn cách
Bộ luật; mã nguồn Java; bản ghi cuộc họp; danh mục 40.000 sản phẩm có giá; FAQ 200 câu.

### E4. Bảng
Viết lại bảng "số node / đa số / chịu mất" của [DIST-06 §3.6](../../distributed-systems/06-raft-consensus/README.md) thành chunk theo cách 2 và cách 3.

## 🟡 L2 — Apply
### E5. Đo trên repo
Làm [lab/](./lab/README.md), thêm 20 câu hỏi của bạn.
- [ ] Bảng kết quả với 40 câu; nhận xét khác gì với 20 câu.

### E6. Bộ cắt tôn trọng khối
Viết `MarkdownSections`: không cắt trong ``` và bảng, giữ đường dẫn heading.
- [ ] Test: ghép mọi chunk lại (không chồng) ra đúng tài liệu gốc; mọi chunk có số ``` chẵn.

### E7. Tìm nhỏ, đọc lớn
Thêm vào lab: tìm bằng chunk 300 ký tự, trả về mục cha. Đo thêm "đáp án có nằm trong phần trả về không" bằng một chuỗi khóa cho mỗi câu hỏi.
- [ ] So với chunk 1.000 ở cùng ngân sách 2.000 token.

## 🔴 L3 — Deep
### E8. Chatbot chính sách trả lời sai
```text
4.200 file Word chính sách, cắt cố định 500 token, chồng 0. 100 câu hỏi thật:
 58 đúng | 19 "không tìm thấy" dù có | 14 sai vì lẫn hai phiên bản chính sách (2022/2025)
 6 sai vì bảng phí | 3 trả lời nội dung chỉ dành cho cấp quản lý
```
1. Với mỗi nhóm lỗi: nguyên nhân gốc ở khâu nào (trích xuất, cắt, metadata, tìm, sinh)? 2. Sửa cái gì trước, vì sao? 3. Thay đổi nào *không* phải chunking? 4. Thiết kế metadata và quy trình cập nhật. 5. Đo lại thế nào để biết từng thay đổi có tác dụng?
- [ ] Nhóm 3 câu cuối được xử lý như sự cố bảo mật.

## 🏆 Challenge
Cài semantic chunking (cắt nơi độ giống giữa hai câu liền nhau tụt mạnh) và so với cắt theo heading.

---
➡️ Đáp án: [solutions.md](./solutions.md)
