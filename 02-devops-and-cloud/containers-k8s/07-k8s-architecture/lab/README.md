# CTR-07 · Lab — Nhìn cluster làm việc, rồi tắt từng phần

> **Mục tiêu:** quan sát chuỗi sự kiện khi apply; kiểm chứng ma trận hỏng.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 0. Dựng
Cần Docker và [kind](https://kind.sigs.k8s.io/). `kind.yaml`:
```yaml
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
  - role: control-plane
  - role: worker
  - role: worker
```
```bash
kind create cluster --name lab --config kind.yaml
kubectl config current-context      # phải là kind-lab; kiểm trước MỌI lệnh xóa trong lab này
```

## Phần A — Dõi theo một lần apply
Terminal 1: `kubectl get events -w`. Terminal 2: `kubectl get deploy,rs,pod -w -o wide` (nếu `-w` không nhận nhiều loại, mở ba terminal).
```bash
kubectl create deployment web --image=nginx:1.27 --replicas=3 --dry-run=client -o yaml > web.yaml
kubectl apply -f web.yaml
```
Điền giờ của từng bước:

| Bước | Bằng chứng | Giờ |
| :--- | :--- | :--- |
| ReplicaSet tạo | event `ScalingReplicaSet` | |
| Pod tạo | `SuccessfulCreate` | |
| Gán node | `Scheduled` | |
| Kéo image | `Pulling` / `Pulled` | |
| Chạy | `Started` | |
| Ready | | |

Làm lại với image không tồn tại, và với `requests.cpu: 100`. Chuỗi dừng ở bước nào?

## Phần B — Tắt từng thành phần
Control plane trong kind là *static pod*: file trong `/etc/kubernetes/manifests`. Dời file đi là tắt.
```bash
NODE=lab-control-plane
off() { docker exec $NODE mv /etc/kubernetes/manifests/$1.yaml /root/; }
on()  { docker exec $NODE mv /root/$1.yaml /etc/kubernetes/manifests/; }
```
Với mỗi dòng, **ghi dự đoán trước**, `off`, chờ 20 giây, thử, rồi `on`:

| Tắt | Thử | Dự đoán | Thực tế |
| :--- | :--- | :--- | :--- |
| kube-scheduler | `kubectl scale deploy web --replicas=5` | | |
| kube-controller-manager | `kubectl delete pod <một pod>` | | |
| kube-apiserver | `kubectl get pod`; và nginx còn trả lời không? | | |
| etcd | như trên | | |

Gọi nginx khi không có API server: `docker exec lab-worker curl -s -o /dev/null -w '%{http_code}\n' http://<IP pod ghi lại từ trước>`.

Giết container khi API server tắt: `docker exec lab-worker crictl ps`, rồi `crictl stop <id>`. Có ai khởi động lại không?

## Phần C — Node chết
`docker stop lab-worker2`. Bấm giờ tới khi `NotReady`, tới khi pod mới xuất hiện ở node khác. ______ / ______

## Kỳ vọng
nginx trả 200 suốt phần B. Phần C: khoảng 40 giây và hơn 5 phút.

## 🧹 Teardown
`kind delete cluster --name lab`

## Khi gặp lỗi
- Sau khi bật lại API server, `kubectl` báo từ chối kết nối: chờ 30–60 giây.
- Container không tự lên lại sau `crictl stop`: chờ chu kỳ đồng bộ của kubelet, có thể có backoff.
