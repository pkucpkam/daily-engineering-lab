# CICD-09 · Bài tập — Automated rollback

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Metric nào tự động được?
CPU 85%; 5xx 4%; số dòng log WARN gấp ba; đơn hàng/phút giảm 40% so với stable; heap 70%; 404 tăng.

### E2. Quay lại hay sửa tiếp?
(a) v2 chậm gấp đôi. (b) v2 đã `DROP COLUMN` mà v1 đọc. (c) v2 vá lỗ hổng đang bị khai thác, nhưng làm lỗi trang báo cáo. (d) Lỗi hiển thị nằm sau flag. (e) v2 sai một dấu trừ, sửa mất một phút.

### E3. Tính độ trễ
Chu kỳ 30 giây, `initialDelay` 3 phút, cần 3 lần xấu, cửa sổ `rate` 2 phút. Bản hỏng 100% ngay từ đầu bị phát hiện sớm nhất lúc nào?

### E4. Kết quả rỗng
Kể ba nguyên nhân truy vấn trả về rỗng, và với mỗi nguyên nhân, "đạt" gây hậu quả gì?

## 🟡 L2 — Apply
### E5. Mô phỏng ngưỡng
Làm [lab/](./lab/README.md).
- [ ] Chọn một cấu hình cho service của bạn, bảo vệ bằng số.

### E6. Test bộ phán quyết
Viết test cho `CanaryJudge`: đủ/thiếu mẫu, nguyên nhân chung, vừa đúng ngưỡng, xấu ngắt quãng.
- [ ] ≥ 6 ca; tìm ra một giới hạn của thiết kế.

### E7. Runbook rollback
Viết và *thực hiện* runbook cho một service (môi trường thử), bấm giờ.
- [ ] Người khác làm theo được dưới 5 phút.

## 🔴 L3 — Deep
### E8. Rollback thành công, sự cố vẫn tiếp
```text
20:00 deploy v14 · 20:03 lỗi 12% · 20:05 tự rollback v13 OK · 20:06 lỗi 9%, không giảm nữa
20:15 pipeline kế tiếp deploy v15 (chứa v14) · 20:18 lỗi 13% → rollback
v14: thêm trạng thái 'SPLIT' cho đơn hàng, đổi định dạng JSON trong cache "order:{id}" (TTL 24h)
```
1. Hai lý do lỗi còn 9% sau rollback? 2. Kiểm chứng từng cái trong 5 phút. 3. Hành động ngay. 4. Vì sao có 20:15 và chặn thế nào? 5. v14 nên được tách thành những lần deploy nào?
- [ ] Có lệnh hoặc truy vấn cho câu 2 và 3.

## 🏆 Challenge
Thay so sánh ngưỡng bằng kiểm định thống kê hai tỉ lệ; so tỉ lệ báo nhầm với cách ngưỡng trong mô phỏng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
