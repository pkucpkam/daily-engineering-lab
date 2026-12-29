---
id: INC-21
title: "Cổng thanh toán từ chối mọi kết nối lúc nửa đêm"
kind: incident
status: draft
related_lessons: [LNX-12, ARCH-15]
---

# INC-21 · Cổng thanh toán từ chối mọi kết nối lúc nửa đêm

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay code trong `lab/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2027-1130` · **Mức:** P1 · **Service:** `payment-gateway`
- **Triệu chứng:**
  - Từ 00:00:07 ngày 30/11, đối tác báo không gọi được API. Tỉ lệ thanh toán thành công giảm dần trong khoảng 20 phút, rồi về gần 0.
  - Service vẫn chạy, CPU thấp, log ứng dụng **không có lỗi nào**. Health check nội bộ (HTTP, cổng 8081) xanh.
  - Dashboard "Chứng chỉ" cũng xanh: còn 60 ngày.
- **Đã thử:** đội vận hành chạy lại job gia hạn. Job báo thành công. Không thay đổi gì.

### 📊 Tín hiệu có sẵn
- Dòng thời gian và log các bên: [evidence/timeline.txt](./evidence/timeline.txt)
- Kiểm tra từ ba góc nhìn: [evidence/checks.txt](./evidence/checks.txt)

### 🧪 Tái hiện
```bash
cd lab
java -Dstdout.encoding=UTF-8 PaymentGateway.java
```
Chạy khoảng 25 giây. Đọc *kết quả in ra* trước, chưa cần đọc code.

### 🎯 Nhiệm vụ
1. Ba lần kiểm tra trong `checks.txt` cho ba kết quả khác nhau. Mỗi lần đang kiểm **cái gì**?
2. Vì sao lỗi xuất hiện dần trong 20 phút chứ không phải ngay lập tức?
3. Vì sao log ứng dụng không có dòng nào?
4. Cầm máu thế nào trong 2 phút? Trước khi làm, lưu lại bằng chứng gì?
5. Sửa code để lần gia hạn sau không cần ai thức. Chạy lại lab để chứng minh.
6. Viết lại cảnh báo chứng chỉ: kiểm ở đâu, bằng cách nào, trước bao nhiêu ngày?

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
