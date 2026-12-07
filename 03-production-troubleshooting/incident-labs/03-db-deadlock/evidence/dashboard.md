# Dashboard & bối cảnh — fulfillment-service (04/12)

> Số liệu mô phỏng, tỉ lệ khớp lab tái hiện (`lab/`).

| Chỉ số | 13:30 | 14:00–14:06 (đợt flash sale 4 SKU + job nhập kho chạy) |
| :--- | ---: | ---: |
| `POST /api/orders/{id}/cancel` rate | 3/s | 40/s |
| `cancel` lỗi 500 | 0 | 2,5 % (`ERROR: deadlock detected`) |
| `cancel` p99 | 25 ms | 5.000 ms |
| Thông lượng ghi `order_line` + `inventory` | ~300 tx/s | ~40 tx/s |
| `pg_stat_database.deadlocks` (tăng thêm) | 0 | +61 |
| `pg_locks` chờ (`granted = false`) | 0–1 | 6–9 |
| DB CPU | 25 % | 6 % |

**Job `restock-job`:** chạy mỗi 2 phút lúc bình thường; từ 14:00 đội kho chuyển sang **liên tục** (2 worker) để kịp nhập hàng cho flash sale. Mỗi lần: cộng tồn kho một SKU, rồi chuyển mọi dòng đơn đang chờ của SKU đó sang `READY_TO_SHIP`.

**Thay đổi gần đây:** `v4.1` (28/11) — API hủy đơn bắt đầu trả hàng giữ chỗ về kho ngay trong cùng transaction (trước đây làm bằng batch đêm).

**Đội dev đã thử lúc 14:20 (staging):** bọc `cancel` bằng retry 3 lần khi gặp 40P01 → "lỗi 500 giảm nhưng hệ thống còn chậm hơn".
