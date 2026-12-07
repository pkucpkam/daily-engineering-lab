---
id: INC-01
title: "N+1 query gây latency spike"
kind: incident
status: draft
related_lessons: [DB-06, DB-14, PERF-01]
---

# INC-01 · N+1 query gây latency spike

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1203` · **Severity:** P2
- **Service:** `order-query-service` (`v3.8.0`, deploy tối 02/12 22:00)
- **Báo cáo từ:** Alertmanager `ApiLatencyP99High` (`/api/orders` p99 > 100ms trong 10 phút) + đội CSKH ("màn hình danh sách đơn hàng load chậm thấy rõ").
- **Triệu chứng:**
  - p50 của `GET /api/orders?size=50` tăng từ `~11ms` lên `~61ms` ngay sau deploy; p99 giờ cao điểm `~140ms`.
  - Lưu lượng gần như không đổi. CPU app và CPU DB chỉ tăng nhẹ. **Slow query log của DB không có dòng nào.**
  - Load test trên staging trước khi release đã **PASS** (p50 `9ms`).
  - Hikari `connections_pending` thỉnh thoảng nhảy lên vài chục ở giờ cao điểm.

---

### 📊 Tín hiệu có sẵn
- Dashboard + changelog v3.8.0: [evidence/dashboard.md](./evidence/dashboard.md)
- Log DEBUG `org.hibernate.SQL` bật tạm 30 giây trên **một** pod, trích một request: [evidence/app-sql.log](./evidence/app-sql.log)

---

### 🧪 Tái hiện

Từ thư mục `lab/` (offline, không cần Docker — dùng EmbeddedPostgres + Hibernate 6.6):

```powershell
mvn -o -B verify                  # 3 test kiểm chứng
.\scripts\trigger.ps1             # Linux/macOS: ./scripts/trigger.sh
```

Script chạy endpoint ở hai điều kiện mạng: `--rttMs=0` (như staging: app và DB cùng máy) và `--rttMs=1` (như prod: khác AZ), rồi in log SQL của một request. Tự chạy từng chế độ:

```powershell
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --rttMs=1"
```

---

### 🎯 Nhiệm vụ
1. Viết **≥ 3 giả thuyết** và cách kiểm chứng từng cái bằng dữ liệu trong `evidence/` hoặc lab.
2. Tìm root cause với bằng chứng định lượng: mỗi request phát bao nhiêu câu SQL? Vì sao slow query log không bắt được? Vì sao staging không thấy?
3. Giải thích vì sao Hikari `connections_pending` tăng dù DB không chậm.
4. Đề xuất **hotfix** + **proper fix** + **prevention** (test, alert, guardrail). Kiểm chứng bằng `--mode=fixed`.
5. Tự viết bug-case theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `30` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).
