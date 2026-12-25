# CTR-11 · Lab — Hai service, một cửa, HTTPS

> **Mục tiêu:** định tuyến theo đường dẫn có TLS; tập tìm lỗi từng chặng.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Cluster mở cổng
```yaml
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
  - role: control-plane
    extraPortMappings:
      - { containerPort: 30080, hostPort: 8080 }
      - { containerPort: 30443, hostPort: 8443 }
  - role: worker
```
Controller Traefik, qua NodePort:
```bash
helm repo add traefik https://traefik.github.io/charts
helm install traefik traefik/traefik -n traefik --create-namespace \
  --set service.type=NodePort --set ports.web.nodePort=30080 --set ports.websecure.nodePort=30443
kubectl get ingressclass          # phải thấy "traefik"
```
Muốn đúng chữ "Nginx" trong đề: dùng NGINX Ingress Controller của F5, đổi `ingressClassName: nginx`. Đừng dùng `kubernetes/ingress-nginx` cho hệ mới ([README §3.7](../README.md)).

## 2. Hai app
```bash
kubectl create ns shop
for s in orders billing; do
  kubectl -n shop create deployment $s --image=hashicorp/http-echo:1.0 --replicas=2 -- /http-echo -listen=:8080 -text=$s
  kubectl -n shop expose deployment $s --port=80 --target-port=8080
done
```
Service tạo bằng lệnh có cổng không tên; trong Ingress dùng `port: { number: 80 }`.

## 3. TLS tự ký
`*.localtest.me` trỏ về 127.0.0.1.
```bash
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -keyout tls.key -out tls.crt \
  -subj "/CN=shop.localtest.me" -addext "subjectAltName=DNS:shop.localtest.me"
kubectl -n shop create secret tls shop-tls --cert=tls.crt --key=tls.key
kubectl -n shop apply -f ingress.yaml                     # README §4.2
curl --cacert tls.crt https://shop.localtest.me:8443/orders
curl --cacert tls.crt https://shop.localtest.me:8443/billing
```
Trên Git Bash, `-subj "/CN=…"` có thể bị đổi thành đường dẫn: đặt `MSYS_NO_PATHCONV=1` trước lệnh. Production: cert-manager cấp và gia hạn tự động.

## 4. Phá và tìm
Với mỗi lỗi, **đoán mã HTTP trước**, rồi tìm nguyên nhân chỉ bằng lệnh ở [README §5](../README.md):

| Phá | Đoán | Thật | Lệnh nào lộ ra |
| :--- | :---: | :---: | :--- |
| `targetPort: 9999` | | | |
| selector sai một chữ | | | |
| `ingressClassName: nope` | | | |
| scale `orders` về 0 | | | |
| host sai trong luật | | | |

## 5. Kết nối dính (E6)
Một pod client dùng `HttpClient` của Java với HTTP/1.1 keep-alive gửi 1.000 request tuần tự tới Service; app trả về hostname. Đếm theo hostname.

## Kỳ vọng
Selector sai và scale 0 cho *cùng* mã lỗi: muốn phân biệt phải nhìn pod.

## 🧹 Teardown
`kind delete cluster`; xóa `tls.key`.

## Khi gặp lỗi
- Không nối được 8443: `extraPortMappings` chỉ có tác dụng lúc *tạo* cluster.
- `localtest.me` không phân giải: router chặn DNS trả 127.0.0.1; dùng `curl --resolve shop.localtest.me:8443:127.0.0.1`.
