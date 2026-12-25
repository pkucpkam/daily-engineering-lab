# INC-13 · Lab

> **Thời lượng:** 35 phút · **Cấp:** L2/L3 · Cần JDK 21; Docker cho phần 2.
> ✅ Phần 1 đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.
> ⚠️ Phần 2 (Docker) **chưa chạy kiểm chứng.**

## 1. Không cần container
```bash
java -Xmx256m -XX:NativeMemoryTracking=summary ReportService.java
java -Xmx256m -XX:NativeMemoryTracking=summary fixed/ReportService.java   # sau khi điều tra
jcmd <pid> VM.native_memory baseline       # rồi summary.diff sau một lúc
```

## 2. OOMKilled thật
```bash
javac -d out ReportService.java
docker run --name inc13 --memory=300m --memory-swap=300m -v "$PWD/out:/app" -w /app \
  eclipse-temurin:21 java -Xmx256m ReportService
docker inspect -f '{{.State.OOMKilled}} {{.State.ExitCode}}' inc13
docker rm inc13
```
Kỳ vọng: `true 137`, log cụt trước khi tới khách thứ 100. Thêm `-XX:MaxDirectMemorySize=100m` và chạy lại: lần này phải là `OutOfMemoryError` có stack trace.

Git Bash trên Windows: đặt `MSYS_NO_PATHCONV=1` trước lệnh `docker run`.

## 3. Thử nghiệm
- Đổi số khách thành 150: chuyện gì xảy ra, và vì sao thông báo lỗi nhắc tới con số 268435456?
- Với cùng một khách gọi 100 lần, số thread là bao nhiêu? Đối chiếu với ticket.
