# CTR-09 · Lab — PostgreSQL bằng StatefulSet, app bằng Deployment

> **Mục tiêu:** hai loại workload cạnh nhau; xem khác biệt khi xóa pod và khi rollout hỏng.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. DB
```bash
kubectl create ns shop && kubectl config set-context --current --namespace=shop
kubectl create secret generic pg --from-literal=password=lab-only
kubectl apply -f pg.yaml                       # README §4.2
kubectl rollout status sts/pg
kubectl exec pg-0 -- psql -U postgres -c "create table notes(id serial, body text); insert into notes(body) values ('còn đây')"
```

## 2. App
Một app Spring Boot có `GET /notes` đọc bảng trên; `spring.datasource.url=jdbc:postgresql://pg:5432/postgres`. Deployment 3 bản, probe như [CTR-08 §4.2](../../08-pod-lifecycle-probes/README.md), cùng một Service.

## 3. Xóa pod
Chạy vòng lặp gọi `/notes` mỗi 200 ms trong một pod khác. **Dự đoán** rồi đo:

| Thao tác | Tên pod mới | Dữ liệu | Gián đoạn |
| :--- | :--- | :--- | ---: |
| xóa 1 pod app | | — | |
| xóa `pg-0` | | | |
| `kubectl delete sts pg`, apply lại | | | |
| như trên, cộng `kubectl delete pvc data-pg-0` | | | |

App có tự nối lại không? Nếu trả lỗi lâu hơn DB chết: xem `connectionTimeout` và `maxLifetime` của HikariCP.

## 4. DB bằng Deployment (để thấy sai)
Tạo `pg-bad`: Deployment 1 bản + một PVC. `kubectl rollout restart deploy/pg-bad`. Có lúc nào hai pod cùng tồn tại không? Cả hai cùng node thì PostgreSQL thứ hai nói gì trong log? Rồi đổi `strategy: Recreate`.

## 5. Rollout hỏng
`kubectl set image deploy/app app=nope:1`, rồi viết script ở [README §3.2](../README.md). Vòng lặp gọi `/notes` có lỗi nào không?

## 6. CronJob
Làm E7 với `busybox`, `command: ["sh","-c","date; sleep 90"]`.

## Kỳ vọng
`pg-0` luôn sinh lại với đúng tên và đúng dữ liệu; chỉ mất khi xóa PVC.

## 🧹 Teardown
`kubectl delete ns shop` (xóa cả PVC, và với StorageClass mặc định là cả dữ liệu).

## Khi gặp lỗi
- `pg-0` `CrashLoop` với "directory exists but is not empty": thiếu `PGDATA` trỏ vào thư mục con.
- PVC `Pending`: `kubectl get storageclass`; ở kind là `standard`, chỉ gắn khi có pod dùng.
