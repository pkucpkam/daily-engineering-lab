---
id: INC-06
title: "Query chậm đột ngột do statistics cũ / plan đổi"
kind: incident
status: draft
related_lessons: [DB-06, DB-07, DB-09]
---

# INC-06 · Query chậm đột ngột do statistics cũ / plan đổi

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1207` · **Severity:** P2
- **Service:** `dispatch-service`, màn hình "Đơn chờ điều phối"
- **Báo cáo từ:** Điều phối viên ca sáng 07:40: "màn hình đơn chờ quay mãi"; Alertmanager `PostgresCPUHigh` (92%) 07:45.
- **Triệu chứng:**
  - Câu truy vấn dashboard từ ~0,4ms lên ~310ms (lab) / ~11s (prod). Không có deploy, không đổi cấu hình.
  - DB CPU và IOPS tăng vọt; chỉ một câu truy vấn chiếm gần hết thời gian.
  - Runbook đã chạy `VACUUM shipment` sau batch đêm — "không cải thiện".

---

### 📊 Tín hiệu có sẵn
- Dashboard & lịch sử dữ liệu: [evidence/dashboard.md](./evidence/dashboard.md)
- `EXPLAIN (ANALYZE, BUFFERS)` của câu dashboard: [evidence/explain.txt](./evidence/explain.txt)
- `pg_stat_statements`, `pg_stats`, `pg_stat_user_tables`, `reloptions`: [evidence/pg-diagnostics.txt](./evidence/pg-diagnostics.txt)

---

### 🧪 Tái hiện

Từ `lab/` (offline; EmbeddedPostgres PG 14.15 + `pg_stat_statements`; dựng 1 triệu dòng ~10 giây):

```powershell
mvn -o -B verify                 # 2 test
.\scripts\trigger.ps1            # chạy câu dashboard 50 lần + EXPLAIN + chẩn đoán
```

---

### 🎯 Nhiệm vụ
1. Đọc `explain.txt`: planner **ước lượng** bao nhiêu dòng, **thực tế** lọc bỏ bao nhiêu? Vì sao nó chọn index này?
2. Đối chiếu `pg_stats` với thực tế. Thống kê được chụp lúc nào và vì sao không được cập nhật?
3. Vì sao `VACUUM` không cứu được?
4. Đề xuất **hotfix** (trong 5 phút), **proper fix** (cả cho câu truy vấn này lẫn cho bảng), **prevention**. So sánh `--mode=analyze` và `--mode=partial-index`.
5. Tự viết bug-case theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `30` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).
