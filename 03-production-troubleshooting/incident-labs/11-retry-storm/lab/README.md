# INC-11 · Lab

> **Thời lượng:** 35 phút · **Cấp:** L2/L3 · Cần JDK 21.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.

```bash
java Checkout.java
java fixed/Checkout.java         # chỉ mở sau khi điều tra
```
Ba service là ba method; "mạng" là một `Future` có timeout. Điểm giống thật quan trọng nhất: client bỏ đi thì server **không biết** và vẫn làm tiếp.

**Dự đoán rồi thử, mỗi lần một thay đổi trên bản lỗi:**
1. Bỏ retry ở `pricing`. Hệ số khuếch đại còn bao nhiêu? Hồi phục mất bao lâu?
2. Giữ retry, chỉ thêm giới hạn hàng đợi ở `tax`.
3. Thêm một tầng nữa cũng retry 3 lần. Tính trước hệ số.

Thay đổi đơn lẻ nào đáng giá nhất?
