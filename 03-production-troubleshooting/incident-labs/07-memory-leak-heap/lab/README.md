# INC-07 · Lab — Memory leak trên heap

> **Mục tiêu:** tái hiện ổn định lỗi `OutOfMemoryError: Java heap space` trên `-Xmx64m`, dùng `jcmd` chụp histogram & `.hprof` để xác định đối tượng rò rỉ, và kiểm chứng bản sửa chạy hàng nghìn request không phình heap.
> **Thời lượng:** ~35 phút · **Cấp:** L2/L3

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Eclipse MAT (tùy chọn) | 1.15+ | Mở file `.hprof` để xem Dominator Tree |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven project độc lập, Java 21
├── src/
│   ├── main/java/lab/incident/heapleak/
│   │   ├── OrderEventBus.java                     # Singleton event bus
│   │   ├── OrderDispatchEngine.java               # Engine có 2 chế độ buggy vs fixed
│   │   └── OrderDispatchServiceApp.java           # Runner mô phỏng tải request
│   └── test/java/lab/incident/heapleak/
│       └── HeapLeakIncidentTest.java              # JUnit 5 chứng minh OOM ở buggy & ổn định ở fixed
├── fixed/
│   └── BoundedOrderRegistryFixed.java             # Mẫu sửa độc lập (Java 7+ compatible)
└── scripts/
    ├── trigger.ps1                                # Tái hiện crash -Xmx64m (Windows PowerShell)
    └── trigger.sh                                 # Tái hiện crash -Xmx64m (Linux/macOS)
```

## 2. Chạy

### Bước 1 — Tái hiện sự cố (`buggy` mode)
- **Dự đoán trước khi chạy:** Với `-Xmx64m`, ứng dụng sẽ sập ở khoảng request thứ bao nhiêu? Nhìn GC log xem lượng heap *sau GC* thay đổi ra sao?
```powershell
.\scripts\trigger.ps1
```
*(Nếu dùng Linux/macOS: `chmod +x scripts/trigger.sh && ./scripts/trigger.sh`)*

### Bước 2 — Chụp `jcmd` trước lúc chết (tùy chọn mở rộng)
```powershell
mvn -o -q compile
$p = Start-Process java -ArgumentList "-Xmx64m","-cp","target\classes","lab.incident.heapleak.OrderDispatchServiceApp","--mode=buggy","--requests=800","--delayMs=8" -PassThru -NoNewWindow
Start-Sleep -Milliseconds 2500
jcmd $p.Id GC.class_histogram
jcmd $p.Id GC.heap_dump "$env:TEMP\inc07-live.hprof"
```

### Bước 3 — Kiểm chứng bản sửa (`fixed` mode & JUnit)
```powershell
mvn -o -B verify
java -Xmx64m -cp target\classes lab.incident.heapleak.OrderDispatchServiceApp --mode=fixed --requests=3000 --delayMs=0
java fixed\BoundedOrderRegistryFixed.java
```

## 3. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **2/2 tests pass**, 0 failures, 0 errors (`0.331 s`).
> - `buggy` mode (`-Xmx64m`): live heap sau GC leo đều `21M -> 33M -> 41M -> 51M -> 61M` và văng **`java.lang.OutOfMemoryError: Java heap space`** ngay sau request `~600` (`1.12 s`).
> - `fixed` mode (`-Xmx64m`, `3.000` requests): chạy hoàn tất không lỗi, `usedHeap` luôn dao động sạch trong khoảng `8–39 MB / 64 MB`.
> - `BoundedOrderRegistryFixed.java` (`5.000` requests): `Processed 5000 requests cleanly | cacheSize=64 | activeListeners=0`.

## 4. Dọn dẹp
```powershell
mvn -o -B -q clean
Remove-Item "$env:TEMP\inc07-dumps" -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item "$env:TEMP\inc07-live.hprof" -ErrorAction SilentlyContinue
```

