# INC-08 · Lab — OOM Metaspace sau nhiều lần redeploy

> **Mục tiêu:** tái hiện ổn định `java.lang.OutOfMemoryError: Metaspace` khi hot-redeploy nhiều lần trên App Server (`-XX:MaxMetaspaceSize=20m`), quan sát sự khác biệt qua `-Xlog:gc+metaspace*` và `jcmd VM.metaspace`, rồi kiểm chứng bản sửa unload sạch hàng chục nghìn class.
> **Thời lượng:** ~35 phút · **Cấp:** L2/L3

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven project độc lập, Java 21
├── src/
│   ├── main/java/lab/incident/metaspace/
│   │   ├── warapp/WarBillingBundle.java           # Gói 11 class đại diện cho 1 lần deploy WAR
│   │   ├── ChildFirstWarClassLoader.java          # ClassLoader tách biệt cho mỗi bản WAR
│   │   ├── WarContainerSimulator.java             # App server pool 4 http-worker + metrics
│   │   └── AppServerSimulatorApp.java             # Runner mô phỏng redeploy
│   └── test/java/lab/incident/metaspace/
│       └── MetaspaceLeakIncidentTest.java         # JUnit 5 chứng minh OOM ở buggy & unload ở fixed
├── fixed/
│   └── CleanContextFilterFixed.java               # Mẫu sửa try/finally remove() trên ThreadLocal
└── scripts/
    ├── trigger.ps1                                # Tái hiện OOM Metaspace trên Windows PowerShell
    └── trigger.sh                                 # Tái hiện OOM Metaspace trên Linux/macOS
```

## 2. Chạy

### Bước 1 — Tái hiện sự cố (`buggy` mode)
- **Dự đoán trước khi chạy:** Với `-XX:MaxMetaspaceSize=20m` (mỗi deploy nạp `11` classes), liệu `unloadedClasses` có tăng theo sau khi `ChildFirstWarClassLoader.close()` không? Khoảng lần deploy thứ mấy thì JVM sập?
```powershell
.\scripts\trigger.ps1
```
*(Trên Linux/macOS: `chmod +x scripts/trigger.sh && ./scripts/trigger.sh`)*

### Bước 2 — Chụp `jcmd VM.metaspace` & `GC.class_histogram` khi đang chạy (tùy chọn)
```powershell
mvn -o -q compile
$p = Start-Process java -ArgumentList "-XX:MaxMetaspaceSize=32m","-cp","target\classes","lab.incident.metaspace.AppServerSimulatorApp","--mode=buggy","--redeploys=300","--delayMs=10" -PassThru -NoNewWindow
Start-Sleep -Milliseconds 1800
jcmd $p.Id VM.metaspace
jcmd $p.Id GC.class_histogram | Select-Object -First 25
```

### Bước 3 — Kiểm chứng bản sửa (`fixed` mode & JUnit)
```powershell
mvn -o -B verify
java "-XX:MaxMetaspaceSize=20m" -cp target\classes lab.incident.metaspace.AppServerSimulatorApp --mode=fixed --redeploys=1500 --delayMs=0
java fixed\CleanContextFilterFixed.java
```

## 3. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **2/2 tests pass**, 0 failures, 0 errors (`5.370 s`).
> - `buggy` mode (`-XX:MaxMetaspaceSize=20m`):
>   - `deploy= 100 | metaspaceUsed= 3.60 MB | totalLoaded= 2299 | unloaded=   96`
>   - `deploy= 800 | metaspaceUsed=16.85 MB | totalLoaded=10003 | unloaded=   96`
>   - Sập ngay sau đó tại `~850` redeploys với **`java.lang.OutOfMemoryError: Metaspace`**.
> - `fixed` mode (`-XX:MaxMetaspaceSize=20m`, `1.500` redeploys):
>   - `deploy=1500 | metaspaceUsed= 1.92 MB | totalLoaded=17694 | unloaded=16586` (ổn định phẳng ở `~1.92 MB`, không lỗi!).
> - `CleanContextFilterFixed.java`: `Worker ThreadLocal after request cleanup: null`.

## 4. Dọn dẹp
```powershell
mvn -o -B -q clean
```

