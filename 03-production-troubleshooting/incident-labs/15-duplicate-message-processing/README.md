---
id: INC-15
title: "Khách bị trừ tiền hai lần sau một lần deploy"
kind: incident
status: draft
related_lessons: [DIST-10]
---

# INC-15 · Khách bị trừ tiền hai lần sau một lần deploy

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1215` · **Mức:** P1 · **Service:** `wallet-consumer`
- **Triệu chứng:**
  - 4 khách gọi tổng đài: một đơn, trừ tiền hai lần. Một khách nói **ba lần**.
  - Đội kiểm tra: code *có* gửi `Idempotency-Key` cho cổng thanh toán. Cổng xác nhận tính năng đó hoạt động đúng.
  - Hai lần trừ của cùng một đơn đến từ hai pod khác nhau.
- **Đã thử:** đội vận hành đề nghị "commit offset sau từng bản ghi cho chắc". Đội phát triển chưa đồng ý.

### 📊 Tín hiệu có sẵn
- Log hai pod: [evidence/consumer.log](./evidence/consumer.log)
- File giao dịch từ cổng thanh toán: [evidence/charges.txt](./evidence/charges.txt)

### 🧪 Tái hiện
```bash
cd lab
java -Dstdout.encoding=UTF-8 WalletConsumer.java
```

### 🎯 Nhiệm vụ
1. Liệt kê mọi đơn bị trừ thừa và tổng tiền phải hoàn. Đơn nào bị ba lần?
2. Có **hai** đường dẫn tới trùng. Tìm cả hai, chỉ ra dòng log chứng minh.
3. Có idempotency key mà vì sao cổng vẫn trừ nhiều lần?
4. Commit sau từng bản ghi có sửa được không? Khử trùng theo `(partition, offset)` thì sao?
5. Viết kế hoạch: chặn ngay, hoàn tiền, sửa, và phát hiện lần sau trong vòng một ngày.

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
