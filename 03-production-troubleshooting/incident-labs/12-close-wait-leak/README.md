---
id: INC-12
title: "Too many open files sau vài ngày chạy"
kind: incident
status: draft
related_lessons: [ARCH-08]
---

# INC-12 · Too many open files sau vài ngày chạy

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1212` · **Mức:** P2, thành P1 mỗi 3–4 ngày · **Service:** `partner-sync`
- **Triệu chứng:**
  - Cứ 3–4 ngày app ngừng hoạt động với `java.net.SocketException: Too many open files`. Restart là khỏi.
  - Heap thấp và ổn định, CPU thấp, không có OutOfMemoryError.
  - Đối tác thỉnh thoảng trả 503; đội đã xử lý bằng cách bắt exception và thử lại ở vòng sau.
- **Đã thử:** tăng `ulimit -n` từ 1.024 lên 65.535. Từ "mỗi 2 giờ" thành "mỗi 3–4 ngày".

### 📊 Tín hiệu có sẵn
- Log ứng dụng: [evidence/app.log](./evidence/app.log)
- Trạng thái kết nối sau 2.500 lần gọi: [evidence/netstat.txt](./evidence/netstat.txt)

Cả hai là output thật của lab.

### 🧪 Tái hiện
```bash
cd lab
java PartnerPolling.java                       # giữ tiến trình 60 giây sau khi xong
# terminal khác — Windows: netstat -ano | findstr 18080      Linux: ss -tanp | grep 18080
```

### 🎯 Nhiệm vụ
1. Đếm từng trạng thái TCP trong `netstat.txt`. Trạng thái nào là bình thường, trạng thái nào là bệnh?
2. Trạng thái bệnh đó nói rằng *phía nào* chưa làm việc của mình?
3. Tìm mối liên hệ giữa con số đó và một con số trong `app.log`.
4. Tìm nguyên nhân trong code. Vì sao heap không tố cáo gì?
5. Vì sao tăng `ulimit` chỉ làm bệnh chậm lại? Đề xuất sửa và cách phát hiện sớm.

### ⏱️ Timebox: 30 phút. Hết giờ mới mở [hints.md](./hints.md).
