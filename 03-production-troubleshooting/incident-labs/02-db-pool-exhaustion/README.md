---
id: INC-02
title: "Cạn connection pool"
kind: incident
status: draft
related_lessons: [DB-14, DB-15, CONC-10]
---

# INC-02 · Cạn connection pool

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1205` · **Severity:** P1
- **Service:** `checkout-service` (`v5.2.0`), 6 pod
- **Báo cáo từ:** Alertmanager `HighErrorRate` (5xx > 20%) lúc 20:39; CSKH: "khách không đặt được hàng, app báo lỗi cả ở màn hình xem đơn cũ".
- **Triệu chứng:**
  - Từ 20:38, khoảng 2/3 request `POST /api/checkout` **và** `GET /api/orders/{id}` trả `503`.
  - Log đầy `Connection is not available, request timed out after 1003ms (total=10, active=10, idle=0, waiting=188)`.
  - DBA: "DB rảnh, CPU 4%, không có lock, không có query chậm".
  - 20:41 readiness probe fail, 3/6 pod bị rút khỏi Service → 3 pod còn lại càng quá tải.
  - Một bạn on-call đề xuất tăng `maximumPoolSize` lên 50.

---

### 📊 Tín hiệu có sẵn
- Dashboard, `pg_stat_activity`, changelog: [evidence/dashboard.md](./evidence/dashboard.md)
- Log ứng dụng: [evidence/app.log](./evidence/app.log)
- Thread dump một pod lúc 20:41: [evidence/thread-dump.txt](./evidence/thread-dump.txt)

---

### 🧪 Tái hiện

Từ `lab/` (offline: EmbeddedPostgres + HikariCP + HTTP server giả lập cổng thanh toán):

```powershell
mvn -o -B verify                 # 3 test
.\scripts\trigger.ps1            # Linux/macOS: ./scripts/trigger.sh
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --gatewayMs=600"
```

Tải mở: 60 checkout/s + 200 GET/s vào 200 worker thread, pool 10, `connectionTimeout=1000ms`, 8 giây.

---

### 🎯 Nhiệm vụ
1. Viết **≥ 3 giả thuyết**, kiểm chứng bằng dashboard, `pg_stat_activity`, thread dump.
2. Tìm root cause. Giải thích vì sao `GET /api/orders/{id}` — không gọi cổng thanh toán — cũng chết.
3. Dùng Little's Law trả lời: tăng pool lên 50 có cứu được không? Hệ quả với DB (6 pod)?
4. Đề xuất **hotfix** (trong 15 phút) + **proper fix** + **prevention**. Kiểm chứng bằng `--mode=fixed`.
5. Tự viết bug-case theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `35` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).
