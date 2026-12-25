---
id: INC-13
title: "Pod bị giết trong khi heap gần như trống"
kind: incident
status: draft
related_lessons: [CTR-04]
---

# INC-13 · Pod bị giết trong khi heap gần như trống

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1213` · **Mức:** P1 · **Service:** `report-service`
- **Cấu hình:** `limits.memory: 512Mi`, `-Xmx256m`
- **Triệu chứng:**
  - Pod khởi động lại vài lần mỗi ngày: `Reason: OOMKilled`, `Exit Code: 137`. Log ứng dụng cụt giữa chừng, không có exception.
  - Dashboard heap: luôn dưới 5 MB sau GC, trần 256 MB.
  - Ngày có nhiều khách hàng *khác nhau* xuất báo cáo thì chết nhanh hơn. Một khách xuất 100 lần thì không sao.
- **Đã thử:** tăng `-Xmx` lên 384m. Pod chết **sớm hơn**.

### 📊 Tín hiệu có sẵn
- Log ứng dụng: [evidence/app.log](./evidence/app.log)
- Native Memory Tracking sau 100 khách: [evidence/nmt-summary.txt](./evidence/nmt-summary.txt)
- Trích thread dump: [evidence/threads.txt](./evidence/threads.txt)

Cả ba lấy từ lab chạy trực tiếp trên JVM (không có container). Phần `OOMKilled` trong ticket là tình huống mô tả, không phải output của lab.

### 🧪 Tái hiện
```bash
cd lab
java -Xmx256m -XX:NativeMemoryTracking=summary ReportService.java
# terminal khác, dùng pid in ở dòng đầu:
jcmd <pid> VM.native_memory summary
jcmd <pid> Thread.print
```
Muốn thấy `OOMKilled` thật: phần Docker trong [lab/README.md](./lab/README.md).

### 🎯 Nhiệm vụ
1. Cộng ngân sách từ `nmt-summary.txt`. Heap chiếm bao nhiêu phần trăm? Hai vùng nào bất thường?
2. Hai vùng đó tăng theo *cái gì*? Dùng `app.log` để chứng minh.
3. Vì sao tăng `-Xmx` làm pod chết sớm hơn?
4. Tìm nguyên nhân trong code, đề xuất hotfix và bản sửa.
5. Đặt cờ JVM nào để lần sau có *exception với stack trace* thay vì bị giết im lặng?

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
