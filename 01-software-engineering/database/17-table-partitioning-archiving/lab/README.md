# DB-17 · Lab — Chia bảng: được gì, mất gì

> **Mục tiêu:** thấy tận mắt pruning xảy ra hay không, `DELETE` không trả ổ đĩa, unique đổi nghĩa, và partition mặc định chặn đường.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026: 6/6 test xanh (JDK 26 với `--release 21`, PostgreSQL 17.5, Windows 11, khoảng 20 giây).

## 0. Yêu cầu môi trường
JDK 21 trở lên, Maven 3.9+. **Không cần Docker**: PostgreSQL thật được tải về qua Maven.

## 1. Cấu trúc
```text
lab/src/
├── main/java/lab/database/partitioning/PartitionMaintainer.java   # tạo trước, gỡ partition quá hạn
└── test/java/lab/database/partitioning/PartitioningTest.java      # 6 thí nghiệm
```

## 2. Các bước thí nghiệm

### Bước 1 — Dự đoán
Đọc `createTable()`: 6 tháng, mỗi tháng 20.000 dòng. **Ghi dự đoán:**
- Số partition bị đọc với: khoảng `created_at` của một tháng; `order_id = 42`; `date_trunc('month', created_at) = …`.
- Sau khi `DELETE` một tháng rồi `VACUUM`, bảng nhỏ đi bao nhiêu phần trăm?

### Bước 2 — Chạy
```bash
mvn -B clean verify
```
Tìm dòng `PARTITIONS READ` và `REMOVE 1 MONTH`.

### Bước 3 — Đọc hai lỗi
Mở `uniqueKeyMustContainPartitionKey` và `defaultPartitionBlocksCreatingTheRealOne`. Đọc *thông điệp lỗi* của PostgreSQL trước khi đọc giải thích trong bài.

### Bước 4 — Phá
- Bỏ `+07` trong `PartitionMaintainer.ensureMonths`, đổi `SET timezone` trong test thành `'UTC'`. Dòng lúc 03:00 ngày 1 giờ Việt Nam vào tháng nào?
- Bỏ `CONCURRENTLY`. Test nào đổi kết quả, và bạn mất gì mà test không cho thấy?

## 3. Kết quả tham khảo

| Phép đo | Kết quả |
| :--- | :--- |
| Partition bị đọc: khoảng thời gian / `order_id` / `date_trunc` | 1 / 6 / 6 |
| `DELETE` 1 tháng | 7 ms, 21.216 → 21.248 kB |
| `DETACH CONCURRENTLY` + `DROP` | 52 ms |

`DELETE` nhanh hơn ở đây vì bảng rất nhỏ. Tăng số dòng lên 10 lần và so lại: con số nào tăng theo?

## 4. Dọn dẹp
```bash
mvn clean
```
