---
id: INC-19
title: "Khôi phục xong chỉ còn 39 đơn hàng"
kind: incident
status: draft
related_lessons: [DB-16]
---

# INC-19 · Khôi phục xong chỉ còn 39 đơn hàng

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1214` · **Mức:** P1 · **Service:** `shop-db`
- **Triệu chứng:**
  - 14:50 ngày 14/12, một script dọn dữ liệu xóa nhầm bảng `orders` trên production.
  - 15:20 đội vận hành khôi phục bản backup đêm qua. Không lệnh nào báo lỗi. Bảng chỉ có **39** dòng, đáng lẽ 2.000.
  - Log backup 14 đêm gần nhất toàn `OK`. Cảnh báo chưa từng kêu.
- **Đã thử:** khôi phục các bản 08/12 tới 13/12. Bản nào cũng 39 dòng.

### 📊 Tín hiệu có sẵn
- Log backup: [evidence/backup.log](./evidence/backup.log)
- Thư mục backup và lần khôi phục: [evidence/restore-attempt.txt](./evidence/restore-attempt.txt)
- Luật cảnh báo, nhật ký thay đổi: [evidence/monitoring.txt](./evidence/monitoring.txt)

### 🧪 Tái hiện
```bash
cd lab
bash simulate.sh        # Git Bash, WSL hoặc Linux; không cần PostgreSQL
```
Script backup thật: [lab/backup.sh](./lab/backup.sh).

### 🎯 Nhiệm vụ
1. Backup bắt đầu hỏng từ đêm nào? Tìm bằng chứng, không đoán.
2. Script *có* kiểm tra lỗi. Vì sao kiểm tra đó vô dụng?
3. Vì sao không còn bản nào tốt, dù backup chỉ hỏng 10 đêm?
4. `gzip -t` thành công, `psql` trả về 0. Hai thứ đó chứng minh được gì, không chứng minh được gì?
5. Dữ liệu còn có thể tìm lại từ đâu? Liệt kê theo thứ tự nên thử.
6. Sửa script, và viết một cảnh báo sẽ bắt được lỗi này trong vòng 24 giờ.

### ⏱️ Timebox: 40 phút. Hết giờ mới mở [hints.md](./hints.md).
