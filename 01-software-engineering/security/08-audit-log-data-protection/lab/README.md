# SEC-08 · Lab — Sửa sổ mà không bị phát hiện

> **Mục tiêu:** đóng vai người muốn giấu một dòng nhật ký, xem chuỗi HMAC bắt được cách nào và bỏ sót cách nào. Sau đó "xóa" một khách khỏi cả backup cũ.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026: 8/8 test xanh (JDK 26 với `--release 21`, Windows 11, khoảng 10 giây).

## 0. Yêu cầu môi trường
JDK 21 trở lên, Maven 3.9+. Không cần Docker hay DB.

## 1. Cấu trúc
```text
lab/src/
├── main/java/lab/security/audit/
│   ├── AuditLog.java        # chuỗi HMAC chỉ ghi thêm
│   └── CustomerVault.java   # mỗi khách một khóa, bọc bằng khóa chủ
└── test/java/lab/security/audit/
    ├── AuditLogTest.java
    └── CustomerVaultTest.java
```
Khóa trong test là hằng số để kết quả lặp lại được. Trong hệ thật, khóa nằm trong KMS hoặc secret manager.

## 2. Các bước thí nghiệm

### Bước 1 — Dự đoán
Có 5 dòng nhật ký. **Ghi dự đoán** `firstBroken` trả về vị trí nào khi: sửa người thực hiện ở dòng 3; xóa dòng 3; viết lại cả chuỗi bằng khóa khác; xóa dòng cuối.

### Bước 2 — Chạy
```bash
mvn -B clean verify
```

### Bước 3 — Tấn công
- Thay HMAC bằng `MessageDigest` SHA-256 không khóa. Viết đoạn code sửa dòng 3 rồi tính lại dòng 3–5. Chuỗi có báo hỏng không?
- Bỏ phần ghi độ dài trường trong `mac(…)`. Làm E5.

### Bước 4 — Xóa một người
Đọc `forgettingTheKeyMakesOldBackupsUnreadable`. Câu hỏi: nếu `wrappedKeys` cũng nằm trong bản backup đó thì sao?

## 3. Kết quả tham khảo

| Hành động | Chuỗi báo hỏng tại |
| :--- | :--- |
| Sửa dòng 3 | 3 |
| Xóa dòng 3 | 3 |
| Viết lại bằng khóa khác | 1 |
| Xóa dòng cuối | **không báo** |

## 4. Dọn dẹp
```bash
mvn clean
```
