---
id: INC-09
title: "Đơn nhập từ file bị ghi một nửa"
kind: incident
status: draft
related_lessons: [ARCH-02, ARCH-03]
---

# INC-09 · Đơn nhập từ file bị ghi một nửa

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1209` · **Mức:** P2 · **Service:** `order-service`
- **Người báo:** bộ phận kho, sáng thứ Ba
- **Triệu chứng:**
  - Có đơn trên hệ thống nhưng kho **không** giữ hàng cho đơn đó.
  - Chỉ xảy ra với đơn từ **file nhập ban đêm** của đối tác. Đơn khách đặt trên web gặp cùng tình huống hết hàng thì bị từ chối gọn gàng, không để lại gì.
  - Hai luồng dùng *chung một method* `saveOrder()`, có `@Transactional`.
- **Ảnh hưởng:** 214 đơn "ma" trong 6 đêm. Khách nhận email xác nhận cho đơn không có hàng.
- **Giả thuyết của đội:** "Chắc PostgreSQL rollback lỗi."

### 📊 Tín hiệu có sẵn
- Log SQL + transaction khi chạy lab: [evidence/order-import.log](./evidence/order-import.log) (output thật của lab)

### 🧪 Tái hiện
```bash
cd lab
java OrderImport.java
```
Tái hiện 100%, dưới 2 giây. Không cần Spring hay database.

### 🎯 Nhiệm vụ
1. So hai đoạn log (API và job). Khác nhau ở *dòng nào*, trước khi nhìn code?
2. Lập ≥ 3 giả thuyết và cách loại từng cái. Kiểm tra cả giả thuyết của đội.
3. Tìm nguyên nhân, giải thích vì sao **cùng một method** cư xử khác nhau.
4. Đề xuất: dọn 214 đơn, hotfix, sửa đúng, cách để lỗi này không quay lại ở method khác.
5. Viết bug-case của riêng bạn theo [bug-template](../../bug-cases/templates/bug-template.md).

### ⏱️ Timebox: 25 phút. Hết giờ mới mở [hints.md](./hints.md).
