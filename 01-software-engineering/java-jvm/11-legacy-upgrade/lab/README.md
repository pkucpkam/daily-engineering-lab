# JVM-11 · Lab — Một file class, nhiều JDK

> **Mục tiêu:** biên dịch một lần, chạy nguyên bytecode đó trên nhiều JDK, và tìm những khác biệt không ném lỗi.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026 trên Windows 11 với JDK 7u80, 8u241, 18.0.2 và 26.0.1. Chưa chạy trên JDK 17 và 21: hãy tự điền cột đó.

## 0. Yêu cầu môi trường
Ít nhất hai JDK cách xa nhau, ví dụ 8 và 21. Không cần Maven, không cần mạng.

## 1. Dự đoán
Đọc [LegacyProbe.java](./LegacyProbe.java). Với mỗi dòng `print`, **ghi dự đoán**: giống nhau, khác nhau, hay lỗi?

## 2. Chạy
Biên dịch bằng JDK **cũ nhất** bạn có, rồi chạy cùng thư mục class đó bằng từng JDK:
```powershell
mkdir out
& "C:\path\to\jdk8\bin\javac" -encoding UTF-8 -d out LegacyProbe.java
& "C:\path\to\jdk8\bin\java"  -cp out LegacyProbe > jdk8.txt
& "C:\path\to\jdk21\bin\java" -cp out LegacyProbe > jdk21.txt
Compare-Object (Get-Content jdk8.txt) (Get-Content jdk21.txt)
```
Ký tự ngoài ASCII được in dạng `\u202f` để bạn thấy được khoảng trắng lạ.

## 3. Kết quả tham khảo (Windows 11)

| | 7u80 và 8u241 | 18.0.2 | 26.0.1 |
| :--- | :--- | :--- | :--- |
| default charset | windows-1252 | UTF-8 | UTF-8 |
| số byte của "Đơn hàng" | 8 | 11 | 11 |
| date en_US | `1/31/27 2:00 PM` | `1/31/27, 2:00 PM` | `1/31/27, 2:00\u202fPM` |
| date vi_VN | `31/01/2027` | `31/01/2027` | `31/1/27` |
| money vi_VN | `1.234.567 \u0111` | `1.234.567\u00a0\u20ab` | `1.234.567\u00a0\u20ab` |
| JAXB, `BASE64Encoder` | present | MISSING | MISSING |
| `Thread.stop()` | works | works | REMOVED |
| reflect `String.value` | allowed | InaccessibleObjectException | InaccessibleObjectException |

8 byte cho 8 ký tự nghĩa là `Đ` và `ơ` đã mất thật: `windows-1252` không có hai chữ đó nên ghi thành `?`.

## 4. Thử thêm
- Chạy JDK mới với `-Dfile.encoding=COMPAT`. Dòng nào quay lại như cũ?
- Chạy JDK mới với `--add-opens java.base/java.lang=ALL-UNNAMED`. Dòng nào đổi? Vì sao đây chỉ là giải pháp tạm?
- `jdeps --jdk-internals out`: công cụ có thấy `sun.misc.BASE64Encoder` không? Vì sao? (Nhìn cách code gọi nó.)

## 5. Dọn dẹp
Xóa thư mục `out` và các file `jdk*.txt`.
