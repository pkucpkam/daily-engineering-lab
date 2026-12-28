# DB-16 · Lab — Một bản backup, bốn số phận

> **Mục tiêu:** xóa cả bảng, rồi khôi phục từ cùng một base backup tới bốn điểm dừng khác nhau và thấy bốn kết quả khác nhau.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ Đã chạy ngày 28/12/2026: 5/5 test xanh (JDK 21, PostgreSQL 17.5, Windows 11, khoảng 50 giây). Nhánh lệnh `cp` cho Linux/macOS chưa chạy kiểm chứng.

## 0. Yêu cầu môi trường
JDK 21, Maven 3.9+. **Không cần Docker**: PostgreSQL thật được tải về qua Maven. Cần khoảng 700 MB trống trong `target/` cho mỗi lần chạy.

## 1. Cấu trúc
```text
lab/
├── src/main/java/lab/database/pitr/
│   ├── PgInstance.java      # một tiến trình PostgreSQL trên một thư mục dữ liệu
│   └── BackupTool.java      # pg_basebackup thu nhỏ: start → chép → stop → backup_label
└── src/test/java/lab/database/pitr/PointInTimeRecoveryTest.java
```

## 2. Kịch bản
```text
100 đơn ─ BASE BACKUP ─ +50 đơn ─ đánh dấu "before_disaster" ─ DELETE FROM orders ─ +7 đơn
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán
Đọc `createDisaster()`. **Ghi dự đoán** số đơn cho: dừng ngay khi backup xong; dừng ở điểm đánh dấu; phát lại toàn bộ.

### Bước 2 — Chạy
```bash
mvn -B clean verify
```
Tìm các dòng `RESTORE …`.

### Bước 3 — Đọc log khôi phục
Mở `target/pitr-*/restored-named/log/recovery.log`. Tìm: file WAL nào được lấy từ archive, lúc nào DB đạt trạng thái nhất quán, dừng ở đâu.

Rồi mở `restored-gap/log/recovery.log`. Dòng `FATAL` nói gì?

### Bước 4 — Phá
- Xóa dòng ghi `backup_label` trong `BackupTool.baseBackup` và chạy lại. Chuyện gì xảy ra?
- Bỏ `recovery_target_name` trong test thiếu WAL (đích rỗng). DB có báo lỗi không? Bạn có bao nhiêu đơn? Đây là lý do phải luôn đếm lại sau khi khôi phục.

## 4. Kết quả tham khảo

| Điểm dừng | Số đơn | Thời gian khôi phục |
| :--- | ---: | ---: |
| `immediate` | 100 | 2,1 s |
| `before_disaster` (theo tên) | 150 | 2,7 s |
| theo thời gian, ngay trước `DELETE` | 150 | 2,7 s |
| không đặt đích | 7 | 2,6 s |
| mất file WAL cuối | không khởi động | — |

Thời gian chỉ để tham khảo: DB trong lab gần như rỗng. Với DB thật, tính theo README §3.2.

## 5. Giải thích kết quả
Mọi bản khôi phục xuất phát từ cùng một bản chép; chỉ khác *tua phim tới đâu* (README §3.5). Mất một file WAL thì không có cách nào đi qua chỗ đó, dù các file sau vẫn còn.

## 6. Biến thể để tự khám phá
- E6: đặt đích sau `DELETE`.
- Dùng `recovery_target_action = 'pause'` rồi gọi `pg_wal_replay_resume()`.
- Khôi phục từ bản đã khôi phục (timeline 2).

## 7. Dọn dẹp
```bash
mvn clean
```
Lần chạy bị ngắt giữa chừng có thể để lại tiến trình `postgres`; tắt nó trước nếu `mvn clean` báo file đang được dùng.
