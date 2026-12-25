---
id: CTR-11
title: "Service, Ingress & CNI"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-10]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-11 · Service, Ingress & CNI

> **TL;DR** — Pod có IP thay đổi liên tục. **Service** cho một tên và địa chỉ đứng yên; **Ingress/Gateway** đưa HTTP từ ngoài vào; **CNI** làm cho mọi pod nói chuyện được với nhau.
> - ClusterIP không phải một máy: nó là *luật* trong kernel của mỗi node, đổi đích sang một pod Ready.
> - kube-proxy cân bằng theo **kết nối**, không theo request: gRPC và HTTP/2 dồn hết vào một pod.
> - **Headless** (`clusterIP: None`): DNS trả thẳng IP các pod, để client tự chọn.
> - Controller cộng đồng *ingress-nginx* đã được cho nghỉ từ tháng 3/2026: hệ mới nên xem Gateway API hoặc một controller còn được bảo trì.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-10](../10-requests-limits-qos/README.md) |

**Phạm vi bắt buộc**
- ClusterIP/NodePort/LoadBalancer
- kube-proxy iptables/IPVS
- DNS nội bộ
- Ingress controller (Nginx)
- CNI (Calico, Cilium)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Request từ ngoài vào pod đi qua những bước nào? → §3.5
- Headless service dùng làm gì? → §3.4

**Ý tưởng lab / demo**
- Ingress Nginx + TLS cho 2 service

**Tài liệu gốc gợi ý**
- Docker docs
- Kubernetes docs
- Kubernetes in Action
- Kubernetes the Hard Way
- Learnk8s blog

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.4 | E1, E2, E3 | giải thích được ClusterIP mà không nói "nó là load balancer" |
| 2 (60') | §3.5–§6 | E4, E5 | vẽ đường đi của một request từ trình duyệt tới pod, đủ mọi chặng |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | hai service sau một địa chỉ, HTTPS, và một đường dẫn hỏng bạn tự tìm ra |

**Hướng tiếp cận:** khi hỏng, đi *từ trong ra ngoài*: pod trả lời không → Service có endpoint không → DNS → ingress → LB. Mỗi chặng một lệnh.

## 1. Vấn đề: tại sao phải biết cái này?

"502 Bad Gateway". Pod chạy, log sạch. Sau hai giờ: `targetPort` của Service là 80, app nghe 8080. Hoặc: thêm 5 pod gRPC mà tải vẫn dồn vào một pod, vì client giữ đúng một kết nối.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** Service là số tổng đài: số không đổi, người nghe máy thay ca liên tục. Ingress là lễ tân ở cửa chính: hỏi bạn cần phòng nào rồi chỉ đường. CNI là hệ thống hành lang nối mọi phòng.

```mermaid
flowchart LR
    B["Trình duyệt"] -->|DNS công khai| LB["Load balancer cloud"]
    LB --> IC["pod ingress controller<br/>TLS kết thúc, chọn theo host/path"]
    IC -->|"gọi thẳng IP pod<br/>từ EndpointSlice"| P1["orders pod A"]
    IC --> P2["orders pod B"]
    P1 -->|"http://billing<br/>ClusterIP → luật kernel"| Q1["billing pod"]
    D["CoreDNS"] -.->|"billing → 10.96.0.7"| P1
```
**Chỗ ẩn dụ không còn đúng:** tổng đài có người trực. ClusterIP không có tiến trình nào nghe: `ping` nó thường không trả lời, và "Service chết" là câu vô nghĩa. Chỉ có *không có endpoint* hoặc *luật chưa cập nhật*.

## 3. Cơ chế bên trong

### 3.1 Mô hình mạng và CNI
Quy ước: mỗi pod một IP; pod gọi pod bất kỳ *không qua NAT*. K8s không tự làm việc này, plugin **CNI** làm:
- **Overlay** (VXLAN, Flannel, Calico mặc định ở nhiều nơi): gói pod-tới-pod trong gói node-tới-node. Chạy được mọi mạng, tốn ~50 byte mỗi gói.
- **Định tuyến** (Calico BGP; AWS VPC CNI cấp IP thật của VPC): nhanh hơn, nhưng IP VPC có hạn: subnet nhỏ là hết IP khi mở rộng.
- **Cilium:** dùng eBPF, có thể thay luôn kube-proxy, cho quan sát sâu.

CNI cũng quyết định NetworkPolicy có tác dụng hay không ([CTR-12](../12-networkpolicy/README.md)).

### 3.2 Service và kube-proxy
Service có `selector`. Controller tìm pod khớp *và Ready*, ghi vào **EndpointSlice**. kube-proxy trên mỗi node đọc EndpointSlice và cài luật: "gói tới 10.96.0.7:80 → đổi đích thành một trong các IP pod" (DNAT). conntrack nhớ lựa chọn cho hết kết nối.

- **iptables:** chọn ngẫu nhiên; hàng nghìn Service thì cập nhật luật chậm. **IPVS:** bảng băm, nhiều thuật toán. **nftables:** bản thay thế mới hơn cho iptables.
- Vì chọn *lúc mở kết nối*: HTTP/1.1 với pool, gRPC, HTTP/2, kết nối DB đều "dính". Thêm pod mới không nhận tải cho tới khi có kết nối mới. Cách giải: cân bằng phía client với headless Service; proxy L7; giới hạn tuổi kết nối.

### 3.3 Các loại Service
| Loại | Vào được từ | Dùng khi |
| :--- | :--- | :--- |
| `ClusterIP` | trong cluster | mặc định, 90% trường hợp |
| `NodePort` | `<IP node>:30000–32767` | lab, hoặc LB ngoài tự dựng |
| `LoadBalancer` | IP công khai do cloud cấp | TCP/UDP, hoặc *một* cái cho ingress. Mỗi Service một LB là mỗi cái một hóa đơn |
| `ExternalName` | chỉ là CNAME | đặt tên nội bộ cho hệ bên ngoài |

`port` là cổng của Service; `targetPort` là cổng của container. Dùng *tên* cổng để đổi số mà không phải sửa hai nơi.

`externalTrafficPolicy: Local` giữ IP thật của client, đổi lại node không có pod sẽ không nhận traffic.

### 3.4 Headless service dùng làm gì?
`clusterIP: None`. DNS không trả một VIP mà trả **danh sách IP các pod Ready**; với StatefulSet còn có tên cho từng pod: `pg-0.pg.shop.svc.cluster.local`.

Dùng khi client cần biết *từng* pod:
1. Hệ có danh tính: Kafka, etcd, PostgreSQL primary/replica ([CTR-09](../09-workloads/README.md)).
2. Client tự cân bằng: gRPC với `dns:///` và `round_robin`.
3. Prometheus tìm mọi pod để lấy metric.

Cái giá: client phải *hỏi lại DNS*. Java giữ kết quả DNS (mặc định 30 giây khi thành công; mãi mãi nếu có SecurityManager ở bản cũ). Client chỉ phân giải một lần lúc khởi động sẽ giữ IP pod đã chết.

### 3.5 Request từ ngoài vào pod đi qua những bước nào?
1. DNS công khai → IP của load balancer.
2. LB cloud → một node (NodePort) hoặc thẳng IP pod ingress (chế độ IP target).
3. Pod ingress: bắt tay TLS, chọn chứng chỉ theo SNI, đọc `Host` và đường dẫn, khớp luật.
4. Ingress chọn pod đích: đa số controller **đọc EndpointSlice và gọi thẳng IP pod**, bỏ qua ClusterIP. Vì thế nó cân bằng được theo *request*.
5. CNI đưa gói tới node và pod đích.
6. App nhận; IP nguồn là của ingress; IP thật của khách ở `X-Forwarded-For` (chỉ tin khi do proxy của mình ghi).
7. App gọi `http://billing`: CoreDNS phân giải → ClusterIP → DNAT → pod billing.

Mã lỗi nói chỗ hỏng: **404** từ ingress: không luật nào khớp. **503**: Service không có endpoint. **502**: nối tới pod thất bại (sai cổng, pod vừa tắt). **504**: pod nhận nhưng quá lâu.

### 3.6 DNS nội bộ
`billing` → `billing.shop.svc.cluster.local`. Trong cùng namespace gọi tên ngắn; khác namespace: `billing.shop`. Mặc định `ndots:5` làm mỗi tên *bên ngoài* sinh thêm nhiều truy vấn thừa: [INC-17](../../../03-production-troubleshooting/incident-labs/17-k8s-dns-latency/README.md).

### 3.7 Ingress, controller, và Gateway API
`Ingress` chỉ là *bản khai*; phải có **controller** đọc nó, nếu không thì chẳng có gì xảy ra và cũng không báo lỗi.

Ingress chỉ mô tả host/path/TLS; mọi thứ khác (timeout, canary, rewrite) nằm trong annotation riêng của từng controller. **Gateway API** thay thế: tách `Gateway` (đội nền tảng: cổng, chứng chỉ) khỏi `HTTPRoute` (đội app: luật), có sẵn chia trọng số, sửa header.

Dự án *ingress-nginx* của cộng đồng Kubernetes đã ngừng bảo trì từ tháng 3/2026: vẫn chạy, nhưng không còn bản vá bảo mật. Nó khác với *NGINX Ingress Controller* của hãng F5/NGINX, vẫn được phát triển. Bài này dùng cú pháp Ingress chuẩn nên học xong áp dụng cho controller nào cũng được.

## 4. Code minh họa

### 4.1 Sai
```yaml
kind: Service
spec:
  type: LoadBalancer            # service nội bộ mà mở ra internet, và mỗi cái một LB trả tiền
  selector: { app: order }      # nhãn pod là "orders": 0 endpoint, không ai báo lỗi
  ports: [{ port: 80 }]         # targetPort mặc định = 80; app nghe 8080
```

### 4.2 Đúng
```yaml
apiVersion: v1
kind: Service
metadata: { name: orders, namespace: shop }
spec:
  selector: { app.kubernetes.io/name: orders }
  ports: [{ name: http, port: 80, targetPort: http }]     # "http" là tên cổng trong container
---
apiVersion: networking.k8s.io/v1
kind: Ingress
metadata: { name: shop, namespace: shop }
spec:
  ingressClassName: traefik
  tls: [{ hosts: [shop.localtest.me], secretName: shop-tls }]
  rules:
    - host: shop.localtest.me
      http:
        paths:
          - path: /orders
            pathType: Prefix
            backend: { service: { name: orders, port: { name: http } } }
          - path: /billing
            pathType: Prefix
            backend: { service: { name: billing, port: { name: http } } }
```
Cùng luật bằng Gateway API:
```yaml
apiVersion: gateway.networking.k8s.io/v1
kind: HTTPRoute
metadata: { name: orders, namespace: shop }
spec:
  parentRefs: [{ name: public, namespace: gateway }]
  hostnames: [shop.localtest.me]
  rules:
    - matches: [{ path: { type: PathPrefix, value: /orders } }]
      timeouts: { request: 10s }
      backendRefs:
        - { name: orders, port: 80, weight: 95 }
        - { name: orders-canary, port: 80, weight: 5 }     # canary, không cần annotation
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Một LB, nhiều service sau nó | một hóa đơn, một chỗ quản chứng chỉ | định tuyến L7 theo host/path |
| Cổng có tên | đổi cổng app không làm hỏng traffic | Service tham chiếu tên |
| `pathType: Prefix` rõ ràng | `/orders` không ăn nhầm `/orders-admin` | khớp theo đoạn đường dẫn |

### 4.3 Cân bằng gRPC từ Java
```java
ManagedChannel channel = ManagedChannelBuilder
        .forTarget("dns:///pricing-headless.shop.svc.cluster.local.:9090")   // headless; dấu chấm cuối = tên đầy đủ
        .defaultLoadBalancingPolicy("round_robin")
        .usePlaintext()
        .build();
```
Phía server thêm `maxConnectionAge(5, MINUTES)`: client nối lại, hỏi DNS lại, thấy pod mới.

### 4.4 Legacy corner
VM: HAProxy/Nginx + danh sách IP viết tay là Service viết tay. Chuyển dần: Service *không selector* + EndpointSlice trỏ tới IP của VM cũ, app trong cluster gọi `http://legacy-billing` từ ngày đầu; hôm billing vào cluster chỉ cần đổi selector.

## 5. Quan sát & đo đạc
```bash
kubectl get endpointslice -l kubernetes.io/service-name=orders        # rỗng = selector sai hoặc không pod nào Ready
kubectl run t --rm -it --image=nicolaka/netshoot --restart=Never -- bash
  curl -sv http://<IP pod>:8080/healthz      # 1. app sống?
  curl -sv http://orders.shop/healthz        # 2. Service + DNS?
  dig +short orders.shop.svc.cluster.local   # 3. chỉ DNS
kubectl logs -n traefik deploy/traefik --tail=50
```
Metric: phân bố request theo pod (lệch là dấu hiệu dính kết nối), 5xx tại ingress so với tại app.

## 6. Trade-offs & khi nào KHÔNG dùng
- Service mesh (Istio, Linkerd): mTLS, thử lại, cân bằng theo request, đổi lấy thêm một hệ phải vận hành. Cần gRPC cân bằng thôi thì headless + `round_robin` rẻ hơn.
- Một app, một cluster nhỏ: `LoadBalancer` thẳng vào app là đủ.

## 7. Cạm bẫy production
1. **Selector không khớp:** không có lỗi nào, chỉ có 503.
2. **App nghe `127.0.0.1`** trong container → mọi kết nối từ ngoài bị từ chối.
3. **Rơi request khi rollout:** [CTR-08 §3.6](../08-pod-lifecycle-probes/README.md).
4. **gRPC dồn một pod.**
5. **Bảng conntrack đầy** → kết nối mới rơi ngẫu nhiên: `nf_conntrack: table full` trong log kernel.
6. **Giới hạn mặc định của proxy:** body 1 MB, timeout 60 giây.
7. **Hết IP trong subnet** với AWS VPC CNI.

## 8. Liên hệ thực tế công việc
- Vẽ đường đi của một request thật ở hệ của bạn. Mỗi chặng: timeout bao nhiêu, log ở đâu?

## 9. Self-check — Explain-back
1. ClusterIP "nằm" ở đâu?
2. Vì sao thêm pod gRPC không giảm tải pod cũ?
3. Bảy chặng từ trình duyệt tới pod?
4. 502, 503, 504 từ ingress nói gì?
5. Headless khác ClusterIP ở câu trả lời DNS thế nào, ai cần?

## 10. Cheatsheet 1 trang
- Trong ra ngoài: pod → endpoint → DNS → ingress → LB.
- 0 endpoint: sai nhãn hoặc không Ready.
- `port` của Service, `targetPort` của container, đặt tên.
- Kết nối dài → headless + cân bằng phía client, hoặc L7.
- Ingress cần controller còn được bảo trì; hệ mới xem Gateway API.

## 11. Tài liệu tham khảo
- Kubernetes: [Service](https://kubernetes.io/docs/concepts/services-networking/service/) · [Virtual IPs](https://kubernetes.io/docs/reference/networking/virtual-ips/) · [Ingress](https://kubernetes.io/docs/concepts/services-networking/ingress/) · [Debug Services](https://kubernetes.io/docs/tasks/debug/debug-application/debug-service/).
- [Gateway API](https://gateway-api.sigs.k8s.io/) · Kubernetes blog, [Ingress NGINX Retirement](https://kubernetes.io/blog/2025/11/11/ingress-nginx-retirement/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-12](../12-networkpolicy/README.md)
