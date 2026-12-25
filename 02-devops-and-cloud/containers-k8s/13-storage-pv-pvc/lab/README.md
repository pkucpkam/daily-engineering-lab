# CTR-13 · Lab — Xóa mọi thứ và xem dữ liệu còn không

> **Mục tiêu:** kiểm chứng vòng đời dữ liệu; cứu một PV đã `Released`.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Chuẩn bị
Cluster kind; `kubectl config current-context` phải là cluster lab. Dùng `pg.yaml` ở [CTR-09 §4.2](../../09-workloads/README.md) trong namespace `store`.
```bash
kubectl create ns store && kubectl -n store create secret generic pg --from-literal=password=lab-only
kubectl -n store apply -f pg.yaml && kubectl -n store rollout status sts/pg
sql() { kubectl -n store exec pg-0 -- psql -U postgres -tAc "$1"; }
sql "create table t(x text); insert into t values ('dòng số 1')"
kubectl get pv -o custom-columns=NAME:.metadata.name,POLICY:.spec.persistentVolumeReclaimPolicy,STATUS:.status.phase
```

## 2. Xóa từng mức
**Dự đoán**, làm, rồi `sql "select * from t"`:

| Thao tác | Đoán | Kết quả |
| :--- | :---: | :---: |
| `delete pod pg-0` | | |
| `delete sts pg`, apply lại | | |
| `delete pvc data-pg-0 --wait=false` rồi xem trạng thái | | |
| `delete pod pg-0` ngay sau đó | | |

Dòng cuối: `pg-0` có thể kẹt vì PVC cũ đang bị xóa. Chờ, hoặc xóa pod lần nữa. Bảng `t` còn không?

## 3. Retain
```bash
PV=$(kubectl -n store get pvc data-pg-0 -o jsonpath='{.spec.volumeName}')
kubectl patch pv $PV -p '{"spec":{"persistentVolumeReclaimPolicy":"Retain"}}'
sql "create table if not exists t(x text); insert into t values ('phải cứu được')"
kubectl -n store delete sts pg && kubectl -n store delete pvc data-pg-0
kubectl get pv $PV            # Released
```
Cứu theo [README §4.3](../README.md): gỡ `claimRef`, tạo PVC tên **đúng** `data-pg-0` với `volumeName: $PV` và cùng `storageClassName`, rồi apply lại StatefulSet. Nó sẽ dùng PVC có sẵn trùng tên.

Ghi thời gian từ lúc "ôi thôi" tới lúc đọc được dữ liệu: ______

## 4. RWO trên hai node
Deployment 3 bản dùng chung một PVC RWO, ép trải node bằng `topologySpreadConstraints` với `DoNotSchedule`. Pod nào kẹt, thông báo gì? (Provisioner của kind gắn PV với một node, nên thông báo khác EBS: `node affinity conflict` thay vì `Multi-Attach`.)

## Kỳ vọng
Chỉ xóa PVC (hoặc namespace) mới mất dữ liệu; với `Retain` thì cứu được.

## 🧹 Teardown
`kubectl delete ns store`, rồi `kubectl get pv`: PV `Retain` còn lại, phải xóa tay. Đó chính là "ổ mồ côi" trong hóa đơn cloud.

## Khi gặp lỗi
- PVC mới `Pending`: `storageClassName` khác với PV, hoặc cỡ xin lớn hơn PV.
