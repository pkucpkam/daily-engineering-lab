# BASE-01 · Lab — Năm hàm đầu tiên

> **Mục tiêu:** viết năm hàm nhỏ; chương trình tự chấm.
> **Thời lượng:** 2–3 giờ, chia hai buổi · **Cấp:** L1–L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11): `start/` ra 3/11 (ba hàm trả giá trị mặc định tình cờ đúng), `solutions/` ra 11/11.

## 0. Chuẩn bị
JDK 21 trở lên. Không cần gì khác. Trên Windows, nếu tiếng Việt hiện sai thì thêm `-Dstdout.encoding=UTF-8` ngay sau chữ `java`.

## 1. Đoán trước
Mở `Surprises.java`, che kết quả, viết ra giấy năm dòng bạn nghĩ nó sẽ in. Rồi:
```bash
java Surprises.java
```
Dòng nào sai thì đọc lại §3.3 hoặc §3.4.

## 2. Viết
```bash
java start/FirstSteps.java
```
Sửa từng chỗ `TODO` trong `start/FirstSteps.java`, chạy lại sau **mỗi** hàm. Dòng `SAI` cho biết bạn ra gì và đúng là gì.

## 3. Phá
Khi đã 11/11, đổi `i * i <= n` thành `i * i < n` trong `isPrime`. Số nào bị sai? Vì sao đúng là số đó?

## 4. So lời giải
`solutions/FirstSteps.java`, chỉ mở khi đã xong hoặc đã kẹt quá 45 phút.
