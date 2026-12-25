# INC-15 · Lab

> **Thời lượng:** 35 phút · **Cấp:** L2 · Chỉ cần JDK 21, chạy dưới 1 giây.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.
> Broker và cổng thanh toán được mô phỏng trong bộ nhớ; "chết" là một exception làm dừng vòng lặp trước khi commit.

```bash
java -Dstdout.encoding=UTF-8 WalletConsumer.java
java -Dstdout.encoding=UTF-8 fixed/WalletConsumer.java      # sau khi điều tra
```

## Thử nghiệm
1. Đổi `COMMIT_EVERY` thành 1. Còn trùng những đơn nào? Vì sao vẫn còn?
2. Chuyển commit lên *trước* `handle`. Đếm giao dịch: thiếu đơn nào?
3. Thay khóa bằng `"p0-" + offset`. Đơn nào còn bị trừ hai lần?
4. Cho cổng "quên" khóa sau 10 giao dịch. Viết lớp chặn thứ hai của riêng bạn.
