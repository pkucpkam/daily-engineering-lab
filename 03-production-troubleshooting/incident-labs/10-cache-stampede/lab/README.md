# INC-10 · Lab

> **Thời lượng:** 30 phút · **Cấp:** L2 · Cần JDK 21.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.

```bash
java HotKey.java
java fixed/HotKey.java           # chỉ mở sau khi điều tra
```
| Tham số (đầu file) | Giá trị |
| :--- | :--- |
| Tải | 1.000 req/s trong 11 giây (brief gốc là 5.000 req/s bằng k6; giảm để chạy được trên laptop) |
| TTL · query · pool · acquire timeout | 3 s · 400 ms · 20 · 1 s |

**Dự đoán rồi thử:** đổi pool thành 5 và thành 200; đổi `QUERY_MS` thành 50. Cái nào làm đợt lỗi *biến mất*, và vì sao đó chưa phải là cách sửa?

DB được mô phỏng bằng `Semaphore` + `sleep`, nên lab **không** thể hiện việc DB chậm đi khi nhiều query chạy cùng lúc; thực tế xấu hơn.
