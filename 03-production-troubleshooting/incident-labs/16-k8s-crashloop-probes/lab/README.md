# INC-16 · Lab

> **Thời lượng:** 30 phút · **Cấp:** L2 · Chỉ cần JDK 21; bản lỗi ~15 giây, bản sửa ~30 giây.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.
> Kubelet được mô phỏng trong cùng JVM; một giây trong lab là 20 ms thật. Phần Kubernetes **chưa chạy kiểm chứng**.

```bash
java -Dstdout.encoding=UTF-8 ProbeLab.java
java -Dstdout.encoding=UTF-8 fixed/ProbeLab.java      # sau khi điều tra
```

## Thử nghiệm
1. `CATALOG_ROWS = 900_000`: app lên được không? Tìm số dòng lớn nhất còn lên được, so với phép tính.
2. Giữ 3 triệu dòng, chỉ đổi `failureThreshold`. Cần bao nhiêu? Cái giá khi app *thật sự* treo?
3. Sửa `App.start()`: mở cổng trước, nạp dữ liệu sau; `/healthz` trả 200 ngay. Liveness cũ còn giết không? Thứ gì phải ngăn traffic tới app chưa nạp xong?

## Trên Kubernetes
```yaml
apiVersion: v1
kind: Pod
metadata: { name: slow }
spec:
  containers:
    - name: app
      image: nginx:1.27
      command: ["sh", "-c", "sleep 60; exec nginx -g 'daemon off;'"]
      livenessProbe: { httpGet: { path: /, port: 80 }, initialDelaySeconds: 30, periodSeconds: 5, failureThreshold: 3 }
```
`kubectl get pod slow -w`, `kubectl describe pod slow`, `kubectl logs slow --previous`. Exit code là 143 hay 137? (`sh` làm PID 1 không chuyển SIGTERM cho `sleep`, nên có thể phải chờ hết grace period rồi bị SIGKILL.)
