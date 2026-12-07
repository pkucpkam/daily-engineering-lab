# Dashboard & bối cảnh — dispatch-service (07/12)

> Số liệu mô phỏng, tỉ lệ khớp lab (lab: 1 triệu dòng; prod: ~40 triệu dòng).

| Chỉ số | 06/12 (bình thường) | 07/12 từ 07:30 |
| :--- | ---: | ---: |
| `GET /api/dispatch/pending` p50 | 4 ms | 310 ms (lab) · ~11 s (prod) |
| Request/s vào endpoint (20 điều phối viên, auto-refresh 5s) | 4 | 4 → 2 (người dùng bỏ cuộc) |
| DB CPU | 15 % | 92 % |
| DB read IOPS | 300 | 9.000 |
| `pg_stat_statements` mean_exec_time câu dashboard | ~0,4 ms | 312 ms (lab) |

**Không có deploy** nào trong 5 ngày. Không đổi cấu hình app.

**Lịch sử dữ liệu:**
- 17/11: đội DBA chạy migration thêm cột cho `shipment`, đặt `ALTER TABLE shipment SET (autovacuum_enabled = false)` để migration không bị autovacuum chen ngang (ticket `DBA-212`, trạng thái "Done").
- 01–05/12: đợt sale lớn → tồn đọng: ~40 % đơn ở trạng thái `PENDING`. Ai đó chạy `ANALYZE shipment` thủ công ngày 05/12 khi điều tra một việc khác.
- Đêm 06/12 → 07/12: batch `backlog-clearance` xử lý toàn bộ tồn đọng; sáng 07/12 chỉ còn các đơn mới nhất (vài trăm ở lab, ~20 nghìn ở prod) là `PENDING`.
- `VACUUM` thủ công chạy sau batch (theo runbook) — "không cải thiện".
