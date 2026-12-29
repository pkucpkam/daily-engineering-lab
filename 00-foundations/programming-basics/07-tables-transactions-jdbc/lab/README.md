# BASE-07 · Lab — 30 đồng biến mất

> **Mục tiêu:** làm mất tiền bằng cách bỏ transaction, rồi đọc cả bảng bằng một ô nhập tên.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026: 5/5 test xanh (JDK 26 với `--release 21`, PostgreSQL 17.5, Windows 11, 20–60 giây tùy tải của máy).

## 0. Chuẩn bị
JDK 21 trở lên, Maven 3.9+. Không cần Docker.

## 1. Đoán
Mở `WalletRepositoryTest`. An có 100, Bình có 0. Che phần `assertThat`, viết số dư bạn nghĩ cho từng test.

## 2. Chạy
```bash
mvn verify
```
So hai test `failureInTheMiddleLeavesNothingBehind` và `withoutTransactionTheMoneyDisappears`. Code gọi khác nhau đúng mấy dòng?

| Cách chuyển, câu thứ hai hỏng | An | Bình |
| :--- | ---: | ---: |
| Có transaction | 100 | 0 |
| Không có | **70** | 0 |

## 3. Tấn công
Trong `gluingTextIntoSqlLetsTheUserWriteSql`, thử các chuỗi khác. Tìm một chuỗi làm câu lệnh *báo lỗi cú pháp*: với kẻ tấn công, đó là dấu hiệu gì?

## 4. Phá
- Bỏ dòng kiểm `executeUpdate() != 1`. Test nào đỏ? Tiền đi đâu?
- Bỏ `CHECK (balance >= 0)` khỏi bảng. Test nào đỏ?

## 5. Dọn dẹp
```bash
mvn clean
```
