# AWS-08 · Bài tập — ClickOps có chủ đích

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Thứ tự
Sắp thứ tự dựng và xóa: ALB, IGW, RDS, SG, subnet, ASG, target group, VPC, launch template.

### E2. Ước tính
Tính tiền một tháng và 3 giờ cho danh sách *của bạn*, dùng giá vùng Singapore.

### E3. Chẩn đoán
(a) 503 từ ALB; (b) app log `Connection timed out` tới DB; (c) `Unable to load credentials`; (d) Console không thấy máy vừa tạo.

### E4. Runbook tồi
"Tạo RDS như bình thường, nhớ mở cổng, mật khẩu như staging." Viết lại.

## 🟡 L2 — Apply
### E5. Dựng và ghi
Làm [lab/](./lab/README.md).
- [ ] Runbook đủ năm dòng mỗi bước, bảng tài nguyên có ID và giá.

### E6. Dựng lại
Xóa hết, dựng lần hai *chỉ* theo runbook.
- [ ] Danh sách chỗ phải đoán; so thời gian.

### E7. Nỗi đau
Viết 5 điểm đau, mỗi cái gắn với một tính năng của Terraform hoặc CI/CD.
- [ ] Ít nhất một điểm mà Terraform *không* giải quyết.

## 🔴 L3 — Deep
### E8. Hai môi trường "giống nhau"
```text
staging và prod dựng tay cách nhau 5 tháng theo cùng một trang wiki
prod: 502 lẻ tẻ, thỉnh thoảng mất kết nối DB sau 5 phút rảnh; staging không bị
Wiki có 14 bước, 6 bước ghi "như thường lệ"
```
1. Lập danh sách các thuộc tính phải so (ít nhất 10). 2. Cách so bằng máy, không bằng mắt. 3. Hai giả thuyết cho hai triệu chứng. 4. Làm sao để chuyện này không thể xảy ra lần nữa?
- [ ] Có lệnh cụ thể cho câu 2.

## 🏆 Challenge
Viết script teardown theo tag, có chế độ chỉ liệt kê và bắt xác nhận trước khi xóa.

---
➡️ Đáp án: [solutions.md](./solutions.md)
