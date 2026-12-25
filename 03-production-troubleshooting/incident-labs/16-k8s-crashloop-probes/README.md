---
id: INC-16
title: "Catalog-service chết lặp sau khi dữ liệu lớn lên"
kind: incident
status: draft
related_lessons: [CTR-08]
---

# INC-16 · Catalog-service chết lặp sau khi dữ liệu lớn lên

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1216` · **Mức:** P1 · **Service:** `catalog-service`, 3 bản
- **Triệu chứng:**
  - 09:10: node pool được thay để vá hệ điều hành. Pod `catalog-service` lên node mới và *không pod nào* lên được nữa. STATUS `CrashLoopBackOff`.
  - Không có lần deploy nào trong 6 tuần. Image và YAML không đổi.
  - Log của app không có exception.
- **Đã thử:** tăng `limits.memory` gấp đôi; `rollout restart`; build lại image. Không đổi gì.
- **Ghi chú:** ở máy dev, app chạy bình thường. Ba tháng trước bảng sản phẩm có 900.000 dòng; tuần trước đối tác mới nạp thêm hàng.

### 📊 Tín hiệu có sẵn
- Log ứng dụng, 5 lần chạy: [evidence/app.log](./evidence/app.log)
- Sự kiện từ kubelet: [evidence/events.txt](./evidence/events.txt)
- Trích Deployment: [evidence/deployment.yaml](./evidence/deployment.yaml)

`app.log` và `events.txt` là output thật của lab, một chương trình **mô phỏng** kubelet, không phải cluster thật. Đồng hồ `t` tính theo giây mô phỏng.

### 🧪 Tái hiện
```bash
cd lab
java -Dstdout.encoding=UTF-8 ProbeLab.java
```
Chạy khoảng 15 giây. Bản trên Kubernetes thật: [lab/README.md](./lab/README.md).

### 🎯 Nhiệm vụ
1. Ghép hai file bằng cột `t`. Mỗi lần chạy, app đi được tới đâu trước khi chết?
2. Ai kết thúc tiến trình? Exit code nói gì?
3. Vì sao 6 tuần yên ổn, và vì sao lại là hôm nay?
4. Viết lệnh giảm thiểu trong 2 phút, và bản sửa lâu dài.
5. Vì sao *cả ba* pod cùng chết? Điều gì đáng lẽ giữ lại được bản cũ?

### ⏱️ Timebox: 25 phút. Hết giờ mới mở [hints.md](./hints.md).
