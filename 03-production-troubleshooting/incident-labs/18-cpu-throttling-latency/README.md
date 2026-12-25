---
id: INC-18
title: "p99 gấp 20 lần p50 trong khi CPU mới dùng 42%"
kind: incident
status: draft
related_lessons: [CTR-10]
---

# INC-18 · p99 gấp 20 lần p50 trong khi CPU mới dùng 42%

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1218` · **Mức:** P2 · **Service:** `pricing-service`
- **Cấu hình:** `limits.cpu: 500m`, `JAVA_TOOL_OPTIONS=-XX:+UseParallelGC -XX:ActiveProcessorCount=8`
- **Triệu chứng:**
  - Trên VM 8 core cũ: p50 8 ms, p99 12 ms. Trên Kubernetes: p50 vẫn 8 ms, p99 khoảng **160 ms**.
  - Dashboard CPU: trung bình 0,21 core, tức 42% của limit. Node còn rảnh hơn một nửa.
  - DB nhanh, không có lời gọi mạng nào chậm. Các request chậm đến theo cụm, khoảng 2 giây một cụm.
- **Đã thử:** thêm bản từ 3 lên 6: p99 không đổi. Tăng heap: không đổi.
- **Ghi chú:** `ActiveProcessorCount=8` được thêm "cho giống VM cũ".

### 📊 Tín hiệu có sẵn
- Tóm tắt latency và CPU: [evidence/summary.txt](./evidence/summary.txt)
- Trích Deployment: [evidence/deployment.yaml](./evidence/deployment.yaml)

`summary.txt` là output thật của lab, một chương trình **mô phỏng** CPU quota trong JVM. Số của VM trong ticket là tình huống mô tả.

### 🧪 Tái hiện
```bash
cd lab
java ThrottleLab.java
```
Khoảng 21 giây.

### 🎯 Nhiệm vụ
1. `limits.cpu: 500m` cho bao nhiêu mili giây CPU trong mỗi 100 ms? Của một thread hay của cả tiến trình?
2. 8 thread cùng chạy thì dùng hết phần đó sau bao lâu? Phần còn lại của 100 ms xảy ra chuyện gì?
3. Vì sao "CPU trung bình 42%" không mâu thuẫn với kết luận trên?
4. Vì sao thêm bản không giúp gì?
5. So hai cách: chỉ giảm số thread GC; chỉ tăng limit. Dự đoán p99 của mỗi cách, rồi đo.

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
