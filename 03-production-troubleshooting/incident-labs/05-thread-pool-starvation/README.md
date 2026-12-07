---
id: INC-05
title: "Thread pool starvation"
kind: incident
status: draft
related_lessons: [CONC-04, CONC-05, CONC-10]
---

# INC-05 · Thread pool starvation

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1202` · **Severity:** P1
- **Service:** `quote-service` (`v6.0`)
- **Báo cáo từ:** API gateway `UpstreamTimeoutRate > 50%` lúc 11:00; đội marketing: "trang sản phẩm không hiện giá sau khi gửi email chiến dịch".
- **Triệu chứng:**
  - `/api/quotes` 100% timeout (2s) từ 11:00:20. CPU pod 0,3%, không GC, không lỗi trong log.
  - Ba service downstream đều khỏe — và gần như **không nhận được request** nào từ `quote-service`.
  - Restart thì hết, vài phút sau kẹt lại khi lưu lượng còn cao.
  - Song song: module `loyalty` chậm ×5 mỗi khi job `audit-export` chạy.

---

### 📊 Tín hiệu có sẵn
- Timeline, executor metrics, bối cảnh: [evidence/dashboard.md](./evidence/dashboard.md)
- Thread dump lúc kẹt: [evidence/thread-dump.txt](./evidence/thread-dump.txt)

---

### 🧪 Tái hiện

Từ `lab/` (Java thuần, không cần DB):

```powershell
mvn -o -B verify                 # 4 test
.\scripts\trigger.ps1            # tăng dần 1 → 16 request đồng thời; [2] đo commonPool
```

---

### 🎯 Nhiệm vụ
1. Giải thích vì sao CPU 0,3% và downstream rảnh mà 100% request timeout. `executor.completed = 0/s` nói gì?
2. Từ thread dump: 8 thread đang chờ cái gì? Cái đó đang ở đâu?
3. Tìm ngưỡng: với pool 8 và fan-out 3, bao nhiêu request đồng thời thì kẹt *hoàn toàn*? Vì sao dưới ngưỡng chỉ chậm?
4. Giải thích sự cố phụ của `loyalty` (`parallelStream` chậm ×5).
5. Đề xuất **hotfix** + **proper fix** + **prevention**. Kiểm chứng bằng `--mode=fixed`.
6. Tự viết bug-case theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `30` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).
