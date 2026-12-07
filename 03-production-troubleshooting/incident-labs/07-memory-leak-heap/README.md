---
id: INC-07
title: "Memory leak trên heap"
kind: incident
status: draft
related_lessons: [JVM-09]
---

# INC-07 · Memory leak trên heap

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1107` · **Severity:** P1 (High)
- **Service:** `order-dispatch-service` (`v2.14.0`, mới deploy 2 giờ trước)
- **Báo cáo từ:** Alertmanager (`JvmHeapUsageCritical > 90%`) + On-call Backend
- **Triệu chứng:**
  - Sau khi phát hành `v2.14.0`, dịch vụ chạy bình thường lúc đầu nhưng **mức sử dụng Heap sau mỗi đợt Full GC tăng đều theo thời gian** (dạng răng cưa dốc lên không hạ).
  - Cứ sau khoảng `600–700` lượt xử lý đơn hàng (khi chạy ở giới hạn `-Xmx64m` trong lab tái hiện), latency tăng vọt do Full GC liên tục và process sập với `Exit Code 1` (`OutOfMemoryError`).
  - Lượng request thành công trước khi crash không thay đổi về payload đầu vào; CPU bình thường ở giai đoạn đầu rồi tăng vọt ngay trước khi sập.

---

### 📊 Tín hiệu có sẵn
- GC Log (`-Xlog:gc:stdout`) khi sự cố bùng phát: [evidence/gc-oom.log](./evidence/gc-oom.log)
- Snapshot `jcmd <pid> GC.class_histogram` lấy giữa quá trình tăng tải: [evidence/class-histogram.txt](./evidence/class-histogram.txt)

---

### 🧪 Tái hiện

Từ thư mục `lab/` (Windows PowerShell hoặc Linux/macOS):

```powershell
# Chạy unit test kiểm chứng môi trường trước nếu cần:
mvn -o -B test

# Cách 1 (khuyến nghị): Chạy script tái hiện với -Xmx64m + tự động xuất .hprof khi sập
.\scripts\trigger.ps1      # trên Linux/macOS: ./scripts/trigger.sh
```

Hoặc tự chạy để gắn `jcmd` chụp Heap Dump **trước khi chết**:
```powershell
mvn -o -q compile
# Chạy với delay 8ms/request để có đủ thời gian chạy jcmd khi usedHeap ~ 35-45 MB
$p = Start-Process java -ArgumentList "-Xmx64m","-cp","target\classes","lab.incident.heapleak.OrderDispatchServiceApp","--mode=buggy","--requests=800","--delayMs=8" -PassThru -NoNewWindow
Start-Sleep -Milliseconds 2500
jcmd $p.Id GC.class_histogram
jcmd $p.Id GC.heap_dump "$env:TEMP\inc07-live.hprof"
```

---

### 🎯 Nhiệm vụ
1. Xem [evidence/gc-oom.log](./evidence/gc-oom.log) và tự chạy tái hiện để viết **$\ge 3$ giả thuyết** + cách kiểm chứng từng giả thuyết.
2. Chụp Heap Dump (`.hprof`) hoặc phân tích `GC.class_histogram` + mã nguồn trong `lab/` (dùng Eclipse MAT `Dominator Tree` / `Path to GC Roots` nếu có) để **tìm chính xác nguyên nhân giữ Heap** kèm bằng chứng. *(Gợi ý: chú ý xem có hơn 1 nguyên nhân đồng thời không!)*
3. Đề xuất **hotfix** + **proper fix** + **prevention** (test tự động, alert, code guardrail).
4. Đối chiếu với [solution.md](./solution.md) và kiểm chứng bằng chế độ `--mode=fixed` / `lab/fixed/`.
5. Tự viết bug-case của riêng bạn theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `35` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).

