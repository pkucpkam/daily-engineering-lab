# Dashboard & bối cảnh — quote-service (02/12)

> Số liệu mô phỏng, tỉ lệ khớp lab tái hiện (`lab/`).

**Timeline (pod `quote-5f7d-k9w2c`):**

| Thời điểm | Sự kiện |
| :--- | :--- |
| 08:00–10:58 | `/api/quotes` p50 ~55ms, p99 ~190ms; ~3 request đồng thời |
| 10:59 | Chiến dịch email marketing gửi đi; lưu lượng tăng ×4 trong 1 phút |
| 11:00:20 | `/api/quotes` p99 → 2s (= timeout của API gateway); **100% timeout** |
| 11:00–11:30 | Pod CPU **0,3%**; heap bình thường; không có GC dài; downstream (base-price, promotion, shipping) **đều khỏe**, p99 50ms, gần như **không nhận request** từ pod này |
| 11:31 | Restart pod → hồi phục ngay, sau vài phút kẹt lại khi lưu lượng còn cao |
| 11:45 | Lưu lượng giảm, restart lần 2 → ổn định |

**Executor metrics (Micrometer `executor.*`, executor `quote-worker`, `corePoolSize = maxPoolSize = 8`):**

| Chỉ số | 10:50 | 11:05 |
| :--- | ---: | ---: |
| `executor.active` | 1–4 | **8** (không đổi suốt 25 phút) |
| `executor.queued` | 0 | 1.900 → tăng dần |
| `executor.completed` (rate) | 55/s | **0/s** |

**Sự cố phụ cùng lúc:** module `loyalty` (tính hạng thành viên bằng `parallelStream()`) chậm từ ~60ms lên ~320ms mỗi khi job `audit-export` chạy (job này gọi `CompletableFuture.runAsync(() -> auditClient.send(...))` cho từng bản ghi, mỗi lời gọi ~2s).

**Thay đổi gần đây:** `v6.0` (25/11) — "song song hóa 3 lời gọi downstream bằng CompletableFuture để giảm latency từ ~150ms xuống ~50ms". Pool `quote-worker` vốn đã dùng cho controller (`@Async("quoteExecutor")`).
