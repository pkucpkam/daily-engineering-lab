---
id: INC-20
title: "Một nửa khách hàng không được cộng lãi"
kind: incident
status: draft
related_lessons: [ARCH-14]
---

# INC-20 · Một nửa khách hàng không được cộng lãi

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2027-0201` · **Mức:** P1 · **Service:** `interest-batch`
- **Triệu chứng:**
  - Sáng 01/02, khoảng một nửa số khách gọi tới nói chưa được cộng lãi tháng 1.
  - Job đêm báo `COMPLETED`, `errors=0`, và chạy **nhanh gấp đôi** tháng trước.
  - Ba đêm sau, không ai sửa gì, mọi hợp đồng đều đã có lãi. Nhưng một số khách nhận lãi **muộn tới ba ngày**.
- **Đã thử:** đội vận hành đề nghị "cứ chạy job bốn lần mỗi đêm".

### 📊 Tín hiệu có sẵn
- Log bốn đêm: [evidence/job.log](./evidence/job.log)
- Truy vấn của đội vận hành: [evidence/queries.txt](./evidence/queries.txt)

### 🧪 Tái hiện
```bash
cd lab
java -Dstdout.encoding=UTF-8 InterestJob.java
```

### 🎯 Nhiệm vụ
1. Những hợp đồng nào bị bỏ sót ở đêm 1? Chúng có quy luật gì?
2. Giải thích quy luật đó bằng cách vẽ tập `PENDING` sau mỗi trang.
3. Dự đoán số hợp đồng được xử lý mỗi đêm **bằng phép tính**, rồi so với log.
4. Vì sao bản cũ (nạp hết vào bộ nhớ) không bị? Vì sao test với 50 hợp đồng không phát hiện?
5. "Chạy bốn lần mỗi đêm" có chấp nhận được không?
6. Sửa code, và viết kiểm tra để lần sau job tự báo lỗi thay vì khách gọi.

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
