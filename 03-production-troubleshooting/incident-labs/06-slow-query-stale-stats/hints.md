# INC-06 · Gợi ý điều tra (Hints)

> Mở từng tầng một.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

So `rows=397533` (ước lượng của node Index Scan) với thực tế: chỉ có 50 dòng trả về sau khi `Rows Removed by Filter: 998822`. Một ước lượng sai ~800 lần. Với `LIMIT 50`, nếu planner tin 40% dòng là `PENDING`, đi theo index `created_at` và lọc thì "chỉ cần đọc ~125 dòng là đủ 50" — rất rẻ trên giấy.
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

`pg_stats.most_common_freqs` cho `status` vs `SELECT status, count(*)`. Rồi `pg_stat_user_tables.n_mod_since_analyze` và `last_autoanalyze`, cùng `reloptions`. Ai chịu trách nhiệm cập nhật `pg_stats` — `VACUUM` hay `ANALYZE`?
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

Thống kê chụp ngày 05/12 khi 40% đơn là `PENDING`. Autovacuum (và auto-analyze) bị tắt trên bảng từ migration 17/11. Batch đêm đổi ~400k dòng sang `DELIVERED`; còn lại các đơn **mới nhất** `PENDING`. Planner vẫn tin 40% → chọn quét `shipment_created_at_idx` từ cũ nhất + lọc, phải lội qua ~999k dòng (đã giao) mới gặp 50 đơn chờ. `VACUUM` thường không cập nhật thống kê cột — chỉ `ANALYZE` (hoặc `VACUUM ANALYZE`) làm.
</details>
