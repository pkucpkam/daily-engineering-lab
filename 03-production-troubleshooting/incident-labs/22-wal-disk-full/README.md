---
id: INC-22
title: "Ổ đĩa của database đầy dần rồi dừng hẳn"
kind: incident
status: draft
related_lessons: [DB-02, DIST-11, DB-16]
---

# INC-22 · Ổ đĩa của database đầy dần rồi dừng hẳn

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay code trong `lab/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2027-0614` · **Mức:** P1 · **Service:** `shop-db` (PostgreSQL 17)
- **Triệu chứng:**
  - 04:52 thứ Hai: mọi thao tác ghi lỗi, rồi DB tự tắt và không khởi động lại được.
  - Ổ đĩa 500 GB đầy 100%. Dữ liệu nghiệp vụ chỉ khoảng 60 GB và **không tăng bất thường**.
  - Dung lượng tăng đều từ thứ Tư tuần trước.
- **Đã thử:** người trực xóa log cũ được 1,3 GB, DB chạy lại 20 phút rồi đầy tiếp. Người trực đề nghị: "`pg_wal` có 430 GB, xóa bớt file cũ là xong".

### 📊 Tín hiệu có sẵn
- Ổ đĩa và log: [evidence/disk-and-log.txt](./evidence/disk-and-log.txt)
- Truy vấn chạy lúc DB sống lại 20 phút: [evidence/queries.txt](./evidence/queries.txt)
- Lịch thay đổi: [evidence/changes.txt](./evidence/changes.txt)

### 🧪 Tái hiện
```bash
cd lab
mvn -B test
```
Đọc hai dòng `NO LIMIT` và `LIMIT 64MB` trong kết quả. Chưa mở code.

### 🎯 Nhiệm vụ
1. `pg_wal` lớn. Kể mọi lý do khiến PostgreSQL giữ lại WAL, rồi dùng `queries.txt` loại từng cái.
2. Điều gì xảy ra nếu làm theo đề nghị của người trực?
3. Vì sao `max_wal_size = 4GB` không chặn được?
4. Viết các bước đưa DB sống lại, theo thứ tự, không mất giao dịch đã commit.
5. Sau khi DB sống: hệ nào khác bị thiếu dữ liệu, và bù bằng cách nào?
6. Đề xuất một cấu hình và một cảnh báo để việc này không thể làm DB dừng nữa. Cấu hình đó đánh đổi điều gì?

### ⏱️ Timebox: 40 phút. Hết giờ mới mở [hints.md](./hints.md).
