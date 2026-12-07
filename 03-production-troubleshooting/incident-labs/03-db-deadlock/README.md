---
id: INC-03
title: "Deadlock trong database"
kind: incident
status: draft
related_lessons: [DB-12, DB-13, CONC-09]
---

# INC-03 · Deadlock trong database

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1204` · **Severity:** P2
- **Service:** `fulfillment-service` (`v4.1`) + job `restock-job`
- **Báo cáo từ:** Sentry (`PSQLException: ERROR: deadlock detected`, 61 sự kiện trong 6 phút) + CSKH ("khách bấm hủy đơn trong flash sale bị lỗi hoặc quay vòng rất lâu").
- **Triệu chứng:**
  - 14:00–14:06, trong flash sale 4 SKU: `cancel` p99 từ `25ms` lên `5s`, 2,5% lỗi 500.
  - Thông lượng ghi giảm từ ~300 xuống ~40 tx/s dù DB CPU chỉ 6%.
  - Đội dev đã thử retry 3 lần trên staging: ít lỗi 500 hơn nhưng **chậm hơn**.

---

### 📊 Tín hiệu có sẵn
- Log PostgreSQL (`log_lock_waits = on`): [evidence/postgresql.log](./evidence/postgresql.log)
- Dashboard, bối cảnh job, changelog: [evidence/dashboard.md](./evidence/dashboard.md)

---

### 🧪 Tái hiện

Từ `lab/` (offline: EmbeddedPostgres, `deadlock_timeout = 1s`):

```powershell
mvn -o -B verify                 # 2 test
.\scripts\trigger.ps1            # Linux/macOS: ./scripts/trigger.sh
```

8 thread API hủy đơn ngẫu nhiên + 2 thread job nhập kho, 4 SKU × 5 dòng đơn, 10 giây.

---

### 🎯 Nhiệm vụ
1. Từ `postgresql.log`, vẽ **wait-for graph** của một deadlock: process nào giữ khóa gì, chờ khóa gì, trên bảng nào.
2. Tìm root cause trong code (`lab/src/main/java/.../FulfillmentApp.java`) và giải thích vì sao chỉ xảy ra lúc flash sale.
3. Giải thích vì sao thêm retry làm hệ thống **chậm hơn** (gợi ý: `deadlock_timeout`).
4. Đề xuất **hotfix** + **proper fix** + **prevention**. Kiểm chứng bằng `--mode=fixed`.
5. Tự viết bug-case theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `30` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).
