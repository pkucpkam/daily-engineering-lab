---
id: INC-08
title: "OOM Metaspace sau nhiều lần redeploy"
kind: incident
status: draft
related_lessons: [JVM-10]
---

# INC-08 · OOM Metaspace sau nhiều lần redeploy

> Đọc đề bài bên dưới như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md` hay `solution.md` trước khi tự điều tra xong.**

### 📟 Ticket / Alert
- **Incident ID:** `#INC-2026-1108` · **Severity:** P1 (High)
- **Service:** `billing-app.war` trên JBoss / Servlet Container dùng chung
- **Báo cáo từ:** Release Engineer + System Alert (`JvmMetaspaceExhausted`)
- **Triệu chứng:**
  - Nhóm phát triển thực hiện hot-redeploy `billing-app.war` nhiều lần liên tiếp lên cùng một JVM server đang chạy mà không restart tiến trình.
  - Biểu đồ **Java Heap** vẫn rất khỏe (chỉ dùng `< 20%`), nhưng lượng native memory của JVM tăng dần sau mỗi lần deploy cho tới khi server sập hẳn với `OutOfMemoryError`.
  - Khi chạy trong lab tái hiện giới hạn `-XX:MaxMetaspaceSize=20m`, quá trình sập xảy ra lặp đi lặp lại ổn định quanh mốc `~850` lần deploy.

---

### 📊 Tín hiệu có sẵn
- Log `-Xlog:gc+metaspace*=info` cho tới khi sập: [evidence/metaspace-oom.log](./evidence/metaspace-oom.log)
- Snapshot `jcmd <pid> VM.metaspace` & `GC.class_histogram` lấy ở giữa quá trình redeploy: [evidence/vm-metaspace.txt](./evidence/vm-metaspace.txt)

---

### 🧪 Tái hiện

Từ thư mục `lab/` (Windows PowerShell hoặc Linux/macOS):

```powershell
# Chạy unit test kiểm chứng môi trường trước nếu cần:
mvn -o -B test

# Cách 1 (khuyến nghị): Chạy script tái hiện với -XX:MaxMetaspaceSize=20m
.\scripts\trigger.ps1      # trên Linux/macOS: ./scripts/trigger.sh
```

Hoặc tự chạy tiến trình nền để gắn `jcmd` soi `VM.metaspace` trước lúc sập:
```powershell
mvn -o -q compile
$p = Start-Process java -ArgumentList "-XX:MaxMetaspaceSize=32m","-cp","target\classes","lab.incident.metaspace.AppServerSimulatorApp","--mode=buggy","--redeploys=300","--delayMs=10" -PassThru -NoNewWindow
Start-Sleep -Milliseconds 1800
jcmd $p.Id VM.metaspace
jcmd $p.Id GC.class_histogram | Select-Object -First 25
```

---

### 🎯 Nhiệm vụ
1. Phân tích [evidence/metaspace-oom.log](./evidence/metaspace-oom.log) và [evidence/vm-metaspace.txt](./evidence/vm-metaspace.txt), tự chạy tái hiện để lập **$\ge 3$ giả thuyết** + cách kiểm chứng từng giả thuyết.
2. Đọc code giả lập app server trong `lab/` (hoặc lấy heap dump `.hprof` lúc sống bằng `jcmd GC.heap_dump` để tìm *Path to GC Roots* từ `ClassLoader`), xác định **đúng cơ chế giữ sống khiến tài nguyên sau mỗi lần redeploy không được giải phóng**.
3. Đề xuất **hotfix** + **proper fix** + **prevention** cho môi trường JBoss / App Server (kể cả lưu ý với Java 7 PermGen).
4. Đối chiếu với [solution.md](./solution.md) và kiểm chứng bằng chế độ `--mode=fixed` / `lab/fixed/`.
5. Tự viết bug-case của riêng bạn theo [bug-template](../../bug-cases/templates/bug-template.md) vào `../../bug-cases/content/`.

---

### ⏱️ Timebox: `35` phút. Hết giờ hoặc đã có kết luận rõ mới mở [hints.md](./hints.md).

