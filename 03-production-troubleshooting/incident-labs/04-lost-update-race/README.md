---
id: INC-04
title: "Lost update do race condition"
kind: incident
status: draft
related_lessons: [DB-10, DB-12, CD-01]
---

# INC-04 · Lost update do race condition

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1206` · **Severity:** P1 (ảnh hưởng tài chính & uy tín)
- **Service:** `inventory-service` (`v2.3`) — flash sale `IPHONE-17-256`, 10:00 ngày 06/12
- **Báo cáo từ:** Đội kho lúc 10:20: "50 máy trong kho nhưng hệ thống xác nhận 100 đơn; tồn kho trên hệ thống lại báo còn 47".
- **Triệu chứng:**
  - 100 khách nhận email đặt hàng thành công; 50 khách sẽ không có hàng.
  - Không có lỗi, không có exception, mọi request `201`, latency bình thường.
  - Test tích hợp của `buy()` đều PASS.

---

### 📊 Tín hiệu có sẵn
- Báo cáo đối soát, truy vấn `stock_seen`, đoạn code `buy()`: [evidence/reconciliation.md](./evidence/reconciliation.md)

---

### 🧪 Tái hiện

Từ `lab/` (offline, EmbeddedPostgres PG 14.15, isolation mặc định `READ COMMITTED`):

```powershell
mvn -o -B verify                 # 2 test
.\scripts\trigger.ps1            # 100 thread mua cùng lúc (CountDownLatch), tồn kho 50
```

---

### 🎯 Nhiệm vụ
1. Giải thích con số **47**: vì sao tồn kho chỉ giảm 3 dù có 100 đơn? Bảng `stock_seen` nói gì?
2. Vẽ timeline của 2 transaction gây ra lỗi (đọc/ghi theo thời gian).
3. Vì sao test tích hợp PASS và log không có lỗi?
4. So sánh ít nhất 3 cách sửa (đúng đắn, thông lượng, trải nghiệm người dùng) — chạy `--mode=atomic`, `--mode=for_update`, `--mode=optimistic`. Chọn một cho flash sale và giải thích.
5. Đề xuất cách xử lý 50 đơn đã bán vượt, và prevention.
6. Tự viết bug-case theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `25` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).
