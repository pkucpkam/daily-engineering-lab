# BASE-06 · Lab — Tám câu hỏi cho một cửa hàng

> **Mục tiêu:** viết tám truy vấn trên PostgreSQL thật; máy so kết quả giúp bạn.
> **Thời lượng:** 3 giờ, chia 3–4 buổi · **Cấp:** L1–L2
> ✅ Đã chạy ngày 29/12/2026: lời giải 9/9 xanh; bản `start` 8 đỏ (đúng như mong đợi). JDK 26 với `--release 21`, PostgreSQL 17.5, Windows 11, 15–45 giây tùy tải của máy.

## 0. Chuẩn bị
JDK 21 trở lên, Maven 3.9+ ([BASE-05](../../05-maven-and-first-tests/README.md)). **Không cần Docker hay cài PostgreSQL**: Maven tải về và test tự bật.

## 1. Đọc dữ liệu
Mở `schema.sql`. Vẽ bốn bảng ra giấy, nối mũi tên. Trả lời bằng mắt: ai chưa mua gì? Đơn nào bị hủy?

## 2. Viết
Mỗi file `queries/start/N.sql` ghi câu hỏi và các cột cần trả. Viết câu của bạn, rồi:
```bash
mvn test -Dqueries=start
```
Câu nào sai, thông báo cho thấy dòng mong đợi và dòng bạn ra, các cột ngăn bằng `|`.

## 3. Bẫy không báo lỗi
Đọc test `commonMistakesGiveWrongAnswersWithoutErrors`. Bốn câu đều chạy được, đều **sai**. Che phần chú thích và tự giải thích từng câu.

## 4. So lời giải
`queries/solutions/`. `mvn test` không tham số sẽ chạy lời giải.

## 5. Dọn dẹp
```bash
mvn clean
```
