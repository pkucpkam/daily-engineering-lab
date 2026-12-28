# CQ-09 · Bài tập — Design doc và ADR

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Doc, ADR hay PR?
(a) Đổi thư viện JSON trong một service. (b) Tách module thanh toán, 3 đội liên quan. (c) Sửa lỗi phân trang. (d) Chọn UUID hay số tăng dần làm khóa chính cho mọi bảng mới. (e) Chưa biết pgvector có đủ nhanh không.

### E2. Viết lại mục tiêu
"Tăng trải nghiệm người dùng"; "hệ thống chịu tải tốt"; "giảm lỗi khi deploy". Với mỗi câu ghi số hiện tại (tự giả định), ngưỡng, và cách đo.

### E3. Không phải mục tiêu
Cho hệ gửi thông báo đơn hàng, viết 4 dòng "không phải mục tiêu" mà một người đọc hợp lý có thể tưởng là có.

### E4. Tìm chỗ yếu
"Phương án B: dùng cron. Loại vì không hiện đại." Sai ở đâu? Viết lại cho người ủng hộ cron phải gật đầu.

## 🟡 L2 — Apply

### E5. Review một design doc
Làm [lab/](./lab/README.md).
- [ ] Ít nhất 8 góp ý, có nhãn chặn/câu hỏi/gợi ý, xếp theo mức quan trọng.

### E6. ADR cho Project 1
Viết ADR thật cho một quyết định của Project 1 (ví dụ chiến lược trừ tồn kho, task 1.4), đặt trong `04-projects/01-distributed-backend-system/adr/`.
- [ ] Có số đo, ít nhất hai phương án, nhược điểm và điều kiện xem lại.
- [ ] Đưa một người khác đọc; họ nói lại được *vì sao* mà không hỏi thêm.

### E7. Thay thế ADR
Ba tháng sau, tải gấp 20 lần và quyết định ở E6 không còn đúng. Viết ADR thay thế và sửa đúng *một* dòng trong ADR cũ.
- [ ] ADR mới nói rõ giả định nào của ADR cũ đã đổi.

## 🔴 L3 — Deep

### E8. Hai kỹ sư không thống nhất
```text
Bài toán: tìm kiếm sản phẩm, 400.000 sản phẩm, 30 req/s, cần gõ không dấu và gõ sai nhẹ.
An: "Elasticsearch, chuẩn ngành, sau này còn làm gợi ý."
Bình: "PostgreSQL có full-text và pg_trgm, đừng thêm hệ nữa. Đội có 4 người."
Đã tranh luận 3 tuần trên chat. Hạn ra mắt còn 6 tuần.
```
1. Hai bên đồng ý điều gì? Khác nhau ở *giả định* nào? 2. Thiết kế phép thử không quá 2 ngày để giải quyết, kèm ngưỡng quyết định đặt **trước** khi đo. 3. Viết design doc rút gọn (tối đa 2 trang). 4. Viết phần ghi nhận ý kiến không được chọn sao cho người đó thấy mình được hiểu đúng.
- [ ] Ngưỡng có số, và cả hai bên đều có thể thua.

## 🏆 Challenge
**Gắn với:** Project 3 — task 2.5. Viết design doc đầy đủ cho phần self-service theo [template](../../../docs/templates/design-doc-template.md).

---
➡️ Đáp án: [solutions.md](./solutions.md)
