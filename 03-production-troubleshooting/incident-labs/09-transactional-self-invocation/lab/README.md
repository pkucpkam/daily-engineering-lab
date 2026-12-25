# INC-09 · Lab

> **Thời lượng:** 25 phút · **Cấp:** L1/L2 · Cần JDK 21.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.

```bash
java OrderImport.java            # bản có lỗi
java fixed/OrderImport.java      # bản đã sửa — chỉ mở sau khi điều tra
```
Windows hiện sai dấu tiếng Việt: thêm `-Dstdout.encoding=UTF-8` và chạy `chcp 65001`.

**Trước khi chạy bản sửa, dự đoán:** `orders` cuối cùng gồm những đơn nào? Có mấy dòng `TX BEGIN` ở phần job?

**Tự thử thêm:** đặt `@Transactional` lên `importFile()` của bản lỗi thay vì tách bean. F-2 còn nằm trong `orders` không? Vì sao? (Chú ý khối `catch`.)

Lab dùng `java.lang.reflect.Proxy` để mô phỏng đúng cơ chế Spring; database là một `List` có sao lưu để rollback.
