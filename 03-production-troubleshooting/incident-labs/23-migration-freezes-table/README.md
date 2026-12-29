---
id: INC-23
title: "Trang đơn hàng treo ngay sau khi deploy"
kind: incident
status: draft
related_lessons: [CICD-10, DB-12, DB-15]
---

# INC-23 · Trang đơn hàng treo ngay sau khi deploy

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay code trong `lab/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2027-0921` · **Mức:** P1 · **Service:** `order-api` v8.4
- **Triệu chứng:**
  - 14:02 deploy. 14:03 mọi trang có đơn hàng treo, rồi báo lỗi sau 30 giây. Kể cả trang **chỉ đọc**.
  - CPU của DB giảm từ 45% xuống **4%**. Ổ đĩa rảnh.
  - Trang sản phẩm vẫn chạy trong vài phút đầu, sau đó cũng chết.
- **Đã biết:** v8.4 có một migration thêm cột. Ở staging nó chạy mất **2 ms**.
- **Đã thử:** rollback về v8.3 lúc 14:09. **Không đỡ.** 14:21 tự hết.

### 📊 Tín hiệu có sẵn
- Log deploy và ứng dụng: [evidence/deploy-and-app.log](./evidence/deploy-and-app.log)
- Ảnh chụp các phiên DB lúc 14:06: [evidence/sessions.txt](./evidence/sessions.txt)

### 🧪 Tái hiện
```bash
cd lab
mvn -B test
```
Đọc khối `BLOCKED:` trong kết quả. Chưa mở code.

### 🎯 Nhiệm vụ
1. Từ `sessions.txt`, vẽ sơ đồ *ai đang chờ ai*. Phiên nào đứng đầu chuỗi?
2. Phiên đứng đầu không chạy câu lệnh nào. Vậy nó đang giữ cái gì, vì sao?
3. Một `SELECT` không xung đột với phiên đứng đầu. Vì sao nó vẫn phải chờ?
4. Vì sao rollback ứng dụng không giúp? Vì sao trang sản phẩm chết theo?
5. Lúc 14:06 bạn chạy đúng **một** lệnh. Lệnh nào, và vì sao không phải lệnh khác?
6. Sửa cách chạy migration. Rồi sửa điều khiến phiên đứng đầu tồn tại được.

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
