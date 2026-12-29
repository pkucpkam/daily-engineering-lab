# INC-23 · Lab

> ✅ Đã chạy ngày 29/12/2026: 2/2 test xanh (JDK 26 với `--release 21`, PostgreSQL 17.5, Windows 11, khoảng 25 giây). Cần JDK 21 trở lên và Maven 3.9+, không cần Docker.

```bash
mvn -B test
```

Test thứ nhất dựng lại tình huống trong ticket và in khối `BLOCKED:`. Test thứ hai là cách chạy đã sửa.

Code nằm ở `src/test/java/lab/incident/FrozenTableTest.java`. **Đọc nó sau khi đã trả lời câu 1–3.**

**Tự làm:**
- Trong test thứ nhất, thay `forgotten.rollback()` bằng cách hủy câu lệnh ở *giữa* chuỗi từ connection `monitor`. Phiên đọc của khách có chạy tiếp ngay không?
- Thêm `idle_in_transaction_session_timeout = '1s'` cho phiên bị bỏ quên. Cần thay đổi gì khác không?
