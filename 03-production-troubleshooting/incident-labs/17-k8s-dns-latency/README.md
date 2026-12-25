---
id: INC-17
title: "Một phần trăm lời gọi đối tác mất đúng 5 giây"
kind: incident
status: draft
related_lessons: [CTR-11]
---

# INC-17 · Một phần trăm lời gọi đối tác mất đúng 5 giây

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1217` · **Mức:** P2 · **Service:** `payment-service`, vừa chuyển từ VM lên Kubernetes
- **Triệu chứng:**
  - Lời gọi `https://api.partner-pay.com` có p50 bình thường, nhưng p99 nhảy từ 300 ms lên hơn **5 giây**. Trên VM cũ không có.
  - Biểu đồ phân bố có một cụm tách rời ở quanh 5,0–5,2 giây. Gần như không có gì ở 1–4 giây.
  - Đối tác khẳng định thời gian xử lý phía họ luôn dưới 200 ms, và gửi log chứng minh.
  - Pod gọi service *nội bộ* thì không sao.
- **Đã thử:** tăng pool HTTP; tăng CPU cho pod; mở ticket cho đội mạng.

### 📊 Tín hiệu có sẵn
- Thống kê phân giải tên: [evidence/lookup-stats.txt](./evidence/lookup-stats.txt)
- Các câu hỏi DNS server nhận được: [evidence/dns-queries.txt](./evidence/dns-queries.txt)
- `/etc/resolv.conf` trong pod: [evidence/resolv.conf](./evidence/resolv.conf)

Hai file đầu là output thật của lab (DNS server giả trên UDP loopback). `resolv.conf` là mẫu đúng định dạng Kubernetes.

### 🧪 Tái hiện
```bash
cd lab
java DnsLab.java
```
Khoảng 25 giây. Bản trong cluster: [lab/README.md](./lab/README.md).

### 🎯 Nhiệm vụ
1. Một lần phân giải `api.partner-pay.com` sinh ra bao nhiêu câu hỏi? Bao nhiêu trong đó vô ích?
2. Dựa vào `resolv.conf`, viết ra thứ tự các tên được hỏi và giải thích vì sao.
3. Con số 5 giây từ đâu ra?
4. Vì sao gọi `billing` nội bộ không bị?
5. Đề xuất ba cách sửa ở ba tầng khác nhau; cách nào làm trong 5 phút?

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
