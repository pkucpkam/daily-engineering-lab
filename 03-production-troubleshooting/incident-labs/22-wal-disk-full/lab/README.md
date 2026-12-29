# INC-22 · Lab

> ✅ Đã chạy ngày 29/12/2026: 2/2 test xanh (JDK 26 với `--release 21`, PostgreSQL 17.5, Windows 11, khoảng 30 giây). Cần JDK 21 trở lên và Maven 3.9+, không cần Docker. Cần khoảng 1 GB trống.

```bash
mvn -B test
```

| Dòng in ra | Nghĩa |
| :--- | :--- |
| `NO LIMIT  pg_wal: start … after writes … after dropping slot …` | cấu hình như trong ticket, rồi xử lý nguyên nhân |
| `LIMIT 64MB …` | bản đã sửa bằng cấu hình |

Kết quả tham khảo: 16 → 432 → 64 MB; và 64 MB khi có giới hạn. Bảng dữ liệu luôn nhỏ, chỉ WAL là lớn.

Code nằm ở `src/test/java/lab/incident/DiskGrowthTest.java`. **Đọc nó sau khi đã trả lời câu 1.**

**Tự làm:** sau khi xong, viết câu SQL liệt kê mọi slot kèm dung lượng WAL đang giữ và chạy nó trong test, trước khi bỏ slot.
