# LEAD-06 · Lab — Con số nào làm đổi kết luận?

> **Mục tiêu:** so tự làm với mua trong ba năm, rồi tìm giả định quyết định.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11). Mọi con số đầu vào là **giả định**, đơn vị triệu đồng.

## 1. Đoán
Đọc `BUILD` và `BUY` trong code. Bên nào rẻ hơn sau 3 năm? Làm chậm gấp đôi có đổi kết luận không?

## 2. Chạy
```bash
java -Dstdout.encoding=UTF-8 BuildVsBuy.java
```
```text
tháng công 40, đúng ước lượng                tự làm  1140, mua  1804, hòa vốn: tháng 9
tháng công 40, làm chậm gấp đôi              tự làm  1380, mua  1804, hòa vốn: tháng 19
tháng công 60, đúng ước lượng                tự làm  1620, mua  1896, hòa vốn: tháng 19
tháng công 80, đúng ước lượng                tự làm  2100, mua  1988, hòa vốn: tháng 51
```

## 3. Đổi từng giả định
Mỗi lần chỉ đổi **một** số, ghi kết luận có đảo không:
1. Công nuôi hệ tự làm: 0,5 → 0,3 → 0,8 người.
2. Phí mua: 45 → 30 → 60.
3. Công làm ra: 6 → 12.

Giả định nào nhạy nhất? Đó là thứ đáng đo cho kỹ trước khi quyết.

## 4. Thay bằng bài toán của bạn
Giữ kết quả trong công ty nếu có dùng số thật.
