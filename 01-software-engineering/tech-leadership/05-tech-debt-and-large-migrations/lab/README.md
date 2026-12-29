# LEAD-05 · Lab — Bản sao kê nợ kỹ thuật

> **Mục tiêu:** để lịch sử git chỉ ra chỗ đáng dọn, thay vì để cảm giác chọn.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026 trên chính repo này (JDK 26, git, Windows 11).

## 1. Đoán
Viết ra ba file bạn nghĩ sẽ đứng đầu trong repo bạn làm.

## 2. Chạy
Từ thư mục `lab/`:
```bash
java -Dstdout.encoding=UTF-8 Hotspots.java <đường-dẫn-repo> .java
java -Dstdout.encoding=UTF-8 Hotspots.java ../../../.. .md "6 months ago"
```
Chương trình chỉ đọc `git log` và đếm dòng. Không ghi, không gửi gì đi.

Kết quả trên repo này, ngày chạy:
```text
số lần sửa x số dòng = điểm   file
   9 x   747 =    6723   CURRICULUM.md
   4 x   518 =    2072   ROADMAP.md
```

## 3. Đọc kết quả
- Loại file sinh tự động, cấu hình, bản dịch.
- Dòng cuối cho biết 10% file chiếm bao nhiêu phần trăm số lần sửa. Dưới 20% nghĩa là không có điểm nóng rõ rệt.
- Đọc 5 commit gần nhất của file đứng đầu. Chúng sửa *cùng một lý do*, hay năm lý do khác nhau? Năm lý do nghĩa là file đang ôm nhiều trách nhiệm.

## 4. Giới hạn
Đổi tên file làm mất lịch sử cũ. Số dòng không phân biệt code dài mà phẳng với code ngắn mà rối. Đội squash commit hay commit vụn cho số khác nhau, nên chỉ so *trong cùng một repo*.
