# IAC-02 · Bài tập — State, backend & locking

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Trong state
Kể bốn loại thông tin trong state và Terraform dùng mỗi loại để làm gì.

### E2. Ghép lệnh
Đổi tên resource; nhận nuôi máy tạo tay; thôi quản lý nhưng giữ máy; chỉ xem ai sửa tay; chuyển state lên S3 → dùng gì?

### E3. Kết quả
(a) Xóa file state, `plan`. (b) `state rm` rồi `apply`, code còn nguyên. (c) Xóa khối khỏi code rồi `apply`. (d) Xóa máy trên Console rồi `plan`.

### E4. Khóa hay serial
Tình huống nào do khóa bắt, tình huống nào do serial bắt: hai CI chạy cùng giây; apply file plan của hôm qua; state trên S3 bị thay bằng state của dự án khác.

## 🟡 L2 — Apply
### E5. Tranh khóa
Làm [lab phần B](./lab/README.md).
- [ ] Có thông báo lỗi khóa, chỉ ra `Who` và `ID`.

### E6. Khôi phục
Làm lab phần C.
- [ ] Sau khôi phục, `plan` báo "No changes".

### E7. Policy cho bucket state
Viết IAM policy: CI prod đọc/ghi `prod/*`; developer chỉ đọc `dev/*`.
- [ ] Tính cả object `.tflock`; giải thích vì sao developer không có quyền đọc `prod/*`.

## 🔴 L3 — Deep
### E8. "Plan muốn tạo lại 214 tài nguyên"
```text
09:02 CI #881 apply prod/app … runner bị kill (hết RAM)
09:10 dev: "Error acquiring the state lock ... Who: runner@ci-7"
09:11 dev: terraform force-unlock  → OK
09:12 dev: terraform apply → "Plan: 214 to add" → may mà chưa gõ yes
S3: terraform.tfstate version mới nhất 09:04, 182 byte. Version trước đó 08:30, 1,2 MB
```
1. Chuyện gì đã xảy ra với state? 2. Các bước khôi phục, theo thứ tự. 3. Tài nguyên CI #881 đã tạo trong 09:02–09:04 giờ ra sao? 4. Bước nào của dev nguy hiểm nhất, vì sao lần này may?
- [ ] Có lệnh S3 cụ thể và cách kiểm tra sau khi khôi phục.

<details><summary>Hint</summary>State khôi phục có serial thấp hơn. CloudTrail biết ai tạo gì lúc 09:02.</details>

## 🏆 Challenge
Viết job hằng ngày chạy `plan -refresh-only -detailed-exitcode` cho mọi thư mục môi trường và chỉ báo khi có drift.

---
➡️ Đáp án: [solutions.md](./solutions.md)
