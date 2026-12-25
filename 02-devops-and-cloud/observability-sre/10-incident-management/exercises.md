# OBS-10 · Bài tập — Incident & post-mortem

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Mức nào?
(a) đăng nhập lỗi 100%; (b) xuất Excel hỏng, còn CSV; (c) lộ email của 40 khách; (d) trang nội bộ chậm; (e) chưa rõ, 5 phút đầu, 3 khách báo không thanh toán được.

### E2. Ai làm?
Quyết định rollback; chạy lệnh rollback; trả lời giám đốc; ghi "10:14 bắt đầu rollback"; nghi ngờ cache và muốn xóa nó.

### E3. Viết lại không đổ lỗi
"Bình quên chạy migration nên hỏng"; "QA không test kỹ"; "Đáng lẽ An phải thấy cảnh báo".

### E4. Xếp hạng
Sắp theo độ mạnh: thêm mục vào checklist; bỏ quyền; cảnh báo nhanh hơn; CI chặn; gửi email nhắc.

## 🟡 L2 — Apply
### E5. Game day nhỏ
Làm [lab/](./lab/README.md).
- [ ] Có mốc thời gian ghi *trong lúc* xảy ra, không viết lại sau.

### E6. Ba tin nhắn
Viết 3 tin cập nhật (phút 5, 35, kết thúc) cho sự cố ở E8, một bản cho khách, một bản cho sếp.
- [ ] Không có phỏng đoán nguyên nhân, không hứa giờ.

### E7. Chấm post-mortem
Chọn một bài công khai trong danluu/post-mortems; chấm theo §3.5–3.6.
- [ ] Nêu một yếu tố góp phần mà bài viết bỏ sót.

## 🔴 L3 — Deep
### E8. Từ log thô tới post-mortem
```text
09:41 deploy payment 3.2 (đổi timeout đối tác 5s → 50s, "tạm để debug" từ nhánh phụ, 2 người duyệt)
09:58 đối tác chậm 20s. Thread cạn. 60% thanh toán lỗi
10:03 khách gọi tổng đài. 10:09 cảnh báo CPU? không. Cảnh báo tỉ lệ lỗi có for: 15m → 10:13 mới kêu
10:15 ba người cùng vào: A restart pod, B tăng pool, C rollback
10:22 phục hồi. 10:25 lỗi lại (B deploy bản tăng pool từ main, chứa 3.2). 10:34 rollback lần hai, ổn định
```
1. Bốn khoảng thời gian §3.5, khoảng nào đáng đầu tư? 2. Liệt kê ≥ 5 yếu tố góp phần. 3. Viết 4 hành động, đủ cột. 4. Điều gì trong *cách phản ứng* kéo dài sự cố, bao nhiêu phút?
- [ ] Không câu nào có chủ ngữ là tên người làm sai.

## 🏆 Challenge
Tổ chức buổi "đọc post-mortem" 30 phút: cả đội đọc một bài công khai và trả lời "điều này có xảy ra với mình được không?".

---
➡️ Đáp án: [solutions.md](./solutions.md)
