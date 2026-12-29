# BASE-02 · Lab — Tài khoản tự bảo vệ mình

> **Mục tiêu:** viết class mà không ai bên ngoài làm sai được, và cắm thêm cách tính phí mà không sửa code cũ.
> **Thời lượng:** 2 giờ · **Cấp:** L1–L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11): `start/` 0/10, `solutions/` 10/10.

## 1. Đọc trước
Đọc `main` trong `start/Bank.java`. Nó là bản mô tả yêu cầu: mỗi `check` là một điều phải đúng.

## 2. Viết
```bash
java start/Bank.java
```
Thứ tự gợi ý: `deposit` → `withdraw` → `history` → `FlatFee`, `PercentFee` → `transfer`. Tiếng Việt hiện sai thì thêm `-Dstdout.encoding=UTF-8` sau chữ `java`.

## 3. Phá
- Trong `withdraw`, chuyển dòng trừ tiền lên *trước* phần kiểm tra. Dòng nào thành `SAI`?
- Trong `transfer`, đổi thứ tự: nạp trước, rút sau. Mọi dòng vẫn `OK`. Tìm tình huống mà thứ tự này tạo ra tiền từ hư không.

## 4. So lời giải
`solutions/Bank.java`.
