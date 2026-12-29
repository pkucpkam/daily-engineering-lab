---
id: INC-24
title: "Báo cáo doanh thu lệch với kế toán"
kind: incident
status: draft
related_lessons: [DIST-07, ARCH-14, CTR-04]
---

# INC-24 · Báo cáo doanh thu lệch với kế toán

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay code trong `lab/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2027-1104` · **Mức:** P2 · **Service:** `revenue-report`
- **Triệu chứng:**
  - Kế toán: "Doanh thu 01/11 trên báo cáo là 8.100.000, sổ của chúng tôi là 2.400.000. Ngày 02/11 thì ngược lại."
  - Báo cáo có một dòng ngày **31/10** với 700.000, trong khi cửa hàng khai trương ngày 01/11.
  - **Tổng ba ngày khớp từng đồng** với sổ kế toán.
- **Đã biết:** code báo cáo không đổi từ sáu tháng nay. Cửa hàng thử nghiệm tháng 10 dùng cùng báo cáo và khớp.
- **Đã thử:** chạy lại báo cáo ba lần, ra cùng kết quả. Lập trình viên chạy trên máy mình: **đúng**.

### 📊 Tín hiệu có sẵn
- Hai bảng số và vài giao dịch: [evidence/numbers.txt](./evidence/numbers.txt)
- Lịch thay đổi: [evidence/changes.txt](./evidence/changes.txt)

### 🧪 Tái hiện
```bash
cd lab
java RevenueReport.java
```
Máy bạn ra số nào: của kế toán hay của báo cáo? Tìm cách làm cho cùng chương trình ra số *còn lại* mà không sửa code.

### 🎯 Nhiệm vụ
1. Tổng khớp mà từng ngày lệch. Điều đó loại trừ những giả thuyết nào?
2. Với bốn giao dịch trong `numbers.txt`, giao dịch nào bị tính sang ngày khác? Quy luật là gì?
3. Vì sao "máy tôi chạy đúng"? Vì sao bùng lên đúng đợt này?
4. Tính bằng tay phần lệch của ngày 01/11 rồi so với báo cáo.
5. Sửa code. Rồi sửa luôn câu SQL tương ứng: `WHERE paid_at::date = '2027-11-01'`.
6. Viết test để lỗi này bị bắt trên **mọi** máy, kể cả máy đặt giờ Việt Nam.

### ⏱️ Timebox: 30 phút. Hết giờ mới mở [hints.md](./hints.md).
