# OBS-12 · Bài tập — Capacity planning

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Từ người dùng tới rps
300.000 người dùng/ngày, 25 request/người, 70% dồn vào 4 giờ, đỉnh trong giờ cao điểm gấp 2 trung bình của 4 giờ đó. Đỉnh rps?

### E2. Little
(a) 800 rps, 150 ms: bao nhiêu request đang xử lý? (b) Tomcat 200 thread, 400 ms: trần rps? (c) 800 rps, giữ kết nối 20 ms: bao nhiêu kết nối bận?

### E3. Số pod
Đỉnh 2.400 rps, một pod 260 rps tại SLO, mục tiêu 60%, 3 AZ. Số pod? Kiểm mất một AZ.

### E4. Chờ
Tính hệ số ρ/(1−ρ) ở 60%, 75%, 90%. Từ 60 lên 90 chờ tăng mấy lần?

## 🟡 L2 — Apply
### E5. Kế hoạch cho Project 1
Làm [lab/](./lab/README.md).
- [ ] Bảng có đủ cột, và một câu "gãy đầu tiên ở …".

### E6. Ngoại suy
Đo thông lượng ở 1, 2, 4 pod. Đoán 8, rồi đo 8.
- [ ] Sai số và lý do.

### E7. Kế hoạch giảm tải
Viết thứ tự tắt tính năng khi vượt 120% sức.
- [ ] Mỗi mục: ai mất gì, cách bật lại, ai quyết định.

## 🔴 L3 — Deep
### E8. Test đạt, ngày thật sập
```text
Load test staging: 6.000 rps, p99 180 ms ✅  (k6: 600 VU, /products/42, DB 3 GB, cache hit 99,8%)
Ngày sale: 3.800 rps, p99 14 s, lỗi 22%
Production: DB 480 GB, cache hit 71% sau deploy 11:50, checkout 9% traffic (test: 0%), app mobile tự thử lại 3 lần
```
1. Liệt kê ≥ 5 khác biệt và mỗi cái làm kết quả đẹp giả thế nào. 2. Tính số truy vấn DB/giây từ cache miss ở hai môi trường. 3. Tải *thật* từ người dùng là bao nhiêu nếu 22% lỗi được thử lại? 4. Viết lại kịch bản test.
- [ ] Có phép tính cho câu 2.

## 🏆 Challenge
Khớp mô hình USL với số đo ở E6 (bình phương tối thiểu, tự viết), dự đoán điểm mà thêm pod làm giảm thông lượng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
