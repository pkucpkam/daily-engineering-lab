---
id: INC-10
title: "Trang chủ lỗi theo chu kỳ"
kind: incident
status: draft
related_lessons: [ARCH-06, ARCH-07]
---

# INC-10 · Trang chủ lỗi theo chu kỳ

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1210` · **Mức:** P1 · **Service:** `storefront-api`
- **Cảnh báo:** `HikariPool: Connection is not available`, tỉ lệ lỗi 5xx > 10%
- **Triệu chứng:**
  - Trang chủ lỗi vài giây rồi tự hết, rồi lại lỗi. Khách tải lại thì thường được.
  - Tải ổn định 1.000 req/s, không có đợt bùng phát nào.
  - Hit-rate cache trung bình trên dashboard: **rất cao**. Đội cache nói "không phải lỗi bên em".
  - DBA thấy từng đợt cùng một query chạy song song, giữa các đợt DB gần như nghỉ.
- **Đã thử:** tăng pool DB từ 10 lên 20. Đỡ một chút, không hết.

### 📊 Tín hiệu có sẵn
- Số liệu từng giây: [evidence/metrics.log](./evidence/metrics.log) (output thật của lab)

### 🧪 Tái hiện
```bash
cd lab
java HotKey.java        # khoảng 15 giây
```

### 🎯 Nhiệm vụ
1. Đo chu kỳ của sự cố từ `metrics.log`. Nó khớp với tham số nào trong hệ thống?
2. Giải thích vì sao hit-rate *trung bình* cao mà vẫn sập. Nên vẽ biểu đồ nào thay thế?
3. Lập ≥ 3 giả thuyết, tìm nguyên nhân, tính số query thừa mỗi đợt.
4. Vì sao tăng pool không chữa được? Tăng lên 200 thì sao?
5. Đề xuất hotfix (không deploy code), bản sửa, phòng ngừa.

### ⏱️ Timebox: 30 phút. Hết giờ mới mở [hints.md](./hints.md).
