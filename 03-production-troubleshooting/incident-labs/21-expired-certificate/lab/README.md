# INC-21 · Lab

> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11). Cần JDK 21 trở lên, không cần Docker hay `openssl`: chứng chỉ được tạo bằng `keytool` của JDK.

```bash
java -Dstdout.encoding=UTF-8 PaymentGateway.java          # tái hiện, khoảng 25 giây
java -Dstdout.encoding=UTF-8 fixed/PaymentGateway.java    # chỉ chạy sau khi tự sửa xong
```

Lab nén 90 ngày lại còn 20 giây: chứng chỉ đầu tiên được cấp với ngày bắt đầu lùi về quá khứ, nên khi server khởi động nó chỉ còn khoảng 20 giây.

**Tự làm:** sửa `startServer()` để dòng `T2` ra `HTTP 200` mà không khởi động lại server. Nếu bạn thử thay `SSLContext` và vẫn lỗi, đó là điều nên gặp: hãy tìm xem ai được hỏi ở *mỗi lần* bắt tay.

**Dọn dẹp:** xóa thư mục `work/` (chứa khóa và chứng chỉ tạm, đã có trong `.gitignore`).
