# BASE-04 · Lab — File có dòng hỏng

> **Mục tiêu:** nhập file mà không mất dòng nào trong im lặng, rồi tìm hai lỗi bằng stack trace và debugger.
> **Thời lượng:** 2 giờ · **Cấp:** L1–L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11): `start/` 0/5, `solutions/` 5/5.

## 1. Viết
```bash
java start/ImportPayments.java
```
File mẫu được tạo trong `main`, gồm 6 dòng: hai dòng tốt, một dòng trống, ba dòng hỏng theo ba kiểu.

## 2. Săn lỗi
```bash
java BrokenAverage.java
```
Kết quả đo được:
```text
An: trung bình 35
Bình: trung bình 0
Exception in thread "main" java.lang.ArithmeticException: / by zero
	at BrokenAverage.average(BrokenAverage.java:16)
```
Lỗi thứ hai có stack trace. Lỗi thứ nhất thì không, và nó đã in hai số sai trước khi chương trình dừng. Mở bằng IDE và tìm bằng breakpoint.

## 3. Phá
- Trong `parse`, bỏ `, e`. Dòng nào thành `SAI`? Người trực mất thông tin gì?
- Chuyển `try/catch` ra ngoài vòng `while`. Có mấy dòng tốt được nhập?

## 4. So lời giải
`solutions/ImportPayments.java`.
