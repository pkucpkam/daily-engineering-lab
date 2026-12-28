# Containers & Kubernetes (K8s)

Khu vực thực hành về Containerization và Container Orchestration quy mô lớn.

---

## 🎯 Nội dung trọng tâm

1. **Docker & Container Mechanics**:
   * Bản chất của Container: Linux namespaces, cgroups, UnionFS/Overlay2.
   * Multi-stage Dockerfile optimization (giảm kích thước image, bảo mật non-root user).
   * Docker networking: Bridge, Host, Overlay networks.

2. **Kubernetes Core Concepts**:
   * Master/Control Plane vs Worker Nodes (API Server, etcd, Scheduler, Kubelet).
   * Pod lifecycle, probes (`livenessProbe`, `readinessProbe`, `startupProbe`).
   * Deployments, ReplicaSets, StatefulSets, DaemonSets.
   * Services (ClusterIP, NodePort, LoadBalancer) và Ingress Controllers.
   * ConfigMaps, Secrets, RBAC, ServiceAccounts.

3. **Packaging & GitOps**:
   * Quản lý cấu hình bằng Helm Charts.
   * HPA (Horizontal Pod Autoscaler) dựa trên CPU/Memory và Custom Metrics.

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** đóng gói service nhỏ và an toàn, chạy trên Kubernetes không rớt request khi deploy, và tự gỡ được Pod không chịu lên.

### Bản đồ
```mermaid
flowchart LR
    N["namespace, cgroup"] --> I["Image"] --> D["Docker, Compose"]
    D --> P["Pod"] --> W["Deployment"] --> S["Service"] --> G["Ingress"]
    E["etcd: trạng thái MONG MUỐN"] --> C["Controller: so sánh, sửa"] --> W
    P --> R["Probe, requests, limits"]
```
Kubernetes chỉ có một ý lớn: bạn khai báo **trạng thái mong muốn**, các vòng lặp liên tục kéo thực tế về phía đó. Mọi thứ khác là chi tiết của ý này.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Container | process bình thường, bị che mắt và giới hạn | không phải máy ảo |
| Liveness | hỏng thì **khởi động lại** | đừng kiểm tra DB ở đây: DB chết sẽ kéo mọi Pod restart |
| Readiness | chưa sẵn sàng thì **ngừng gửi request** | |
| Request, limit | phần giữ chỗ; phần tối đa | vượt CPU thì bị bóp, vượt RAM thì bị giết |
| Service | tên và IP ổn định trước các Pod hay đổi | |

### Thứ tự học
1. **Container:** [CTR-01](./01-namespaces-cgroups/README.md) → [CTR-02](./02-overlayfs-image-layers/README.md) → [CTR-03](./03-dockerfile-best-practices/README.md) → [CTR-04](./04-jvm-in-containers/README.md) → [CTR-06](./06-docker-compose-dev/README.md) → [CTR-05](./05-docker-networking/README.md), làm [INC-13](../../03-production-troubleshooting/incident-labs/13-container-oomkilled/README.md).
2. **Kubernetes lõi:** [CTR-07](./07-k8s-architecture/README.md) → [CTR-08](./08-pod-lifecycle-probes/README.md) → [CTR-09](./09-workloads/README.md) → [CTR-10](./10-requests-limits-qos/README.md) → [CTR-11](./11-services-ingress-cni/README.md) → [CTR-14](./14-config-secrets-rbac/README.md) → [CTR-18](./18-debugging-k8s/README.md), làm [INC-16](../../03-production-troubleshooting/incident-labs/16-k8s-crashloop-probes/README.md), [INC-17](../../03-production-troubleshooting/incident-labs/17-k8s-dns-latency/README.md), [INC-18](../../03-production-troubleshooting/incident-labs/18-cpu-throttling-latency/README.md).
3. **Vận hành:** [CTR-15](./15-helm/README.md) → [CTR-16](./16-kustomize/README.md) → [CTR-17](./17-hpa-autoscaling/README.md) → [CTR-12](./12-networkpolicy/README.md) → [CTR-13](./13-storage-pv-pvc/README.md) → [CTR-19](./19-operators-crd/README.md).

### Tự thí nghiệm (kind hoặc k3d)
- `kubectl get events --sort-by=.lastTimestamp -w` ở một cửa sổ, `kubectl apply` ở cửa sổ kia. Kể lại ai làm gì.
- Xóa một Pod của Deployment, một Pod trần, rồi cả Deployment. Đoán trước điều gì quay lại.
- Bắn tải liên tục trong lúc `kubectl rollout restart`. Có lỗi nào không? Sửa tới khi bằng 0.

### Kiểm tra cả chủ đề
<details><summary>Deploy làm rớt vài request dù có nhiều replica. Vì sao?</summary>

Hai đầu: Pod mới nhận request trước khi sẵn sàng (thiếu readiness), và Pod cũ tắt trước khi mọi nơi kịp bỏ nó khỏi danh sách. Sửa: readiness đúng, `preStop` ngủ vài giây, ứng dụng tắt êm khi nhận SIGTERM.
</details>
<details><summary>Pod <code>Pending</code>, <code>ImagePullBackOff</code>, <code>CrashLoopBackOff</code>: nhìn đâu trước?</summary>

`Pending`: `kubectl describe pod`, phần Events (thiếu tài nguyên, PVC chưa có, taint). `ImagePullBackOff`: tên image, quyền registry. `CrashLoopBackOff`: `kubectl logs --previous` và exit code (137 thường là OOM hoặc bị SIGKILL).
</details>

**Bẫy khi học:** học Helm trước khi tự viết YAML bằng tay. Viết tay Deployment, Service, Ingress ít nhất ba lần.
**Đọc thêm:** [Kubernetes Concepts](https://kubernetes.io/docs/concepts/), [Kubernetes the Hard Way](https://github.com/kelseyhightower/kubernetes-the-hard-way) sau lượt 2.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| CTR-01 | [Container internals: namespaces & cgroups](01-namespaces-cgroups/README.md) | Năm 1 · Q3 | ✍️ |
| CTR-02 | [Image layers & OverlayFS](02-overlayfs-image-layers/README.md) | Năm 1 · Q3 | ✍️ |
| CTR-03 | [Dockerfile: multi-stage, distroless, jlink, non-root](03-dockerfile-best-practices/README.md) | Năm 1 · Q3 | ✍️ |
| CTR-04 | [JVM trong container](04-jvm-in-containers/README.md) | Năm 1 · Q3 | ✍️ |
| CTR-05 | [Docker networking](05-docker-networking/README.md) | Năm 1 · Q3 | ✍️ |
| CTR-06 | [Docker Compose cho môi trường dev](06-docker-compose-dev/README.md) | Năm 1 · Q3 | ✍️ |
| CTR-07 | [Kiến trúc Kubernetes](07-k8s-architecture/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-08 | [Pod lifecycle & probes](08-pod-lifecycle-probes/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-09 | [Deployment, StatefulSet, DaemonSet, Job](09-workloads/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-10 | [Requests, Limits & QoS](10-requests-limits-qos/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-11 | [Service, Ingress & CNI](11-services-ingress-cni/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-12 | [NetworkPolicy](12-networkpolicy/README.md) | Năm 2 · Q4 | ✍️ |
| CTR-13 | [Storage: PV, PVC, StorageClass](13-storage-pv-pvc/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-14 | [ConfigMap, Secret, RBAC, ServiceAccount](14-config-secrets-rbac/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-15 | [Helm charts](15-helm/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-16 | [Kustomize](16-kustomize/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-17 | [HPA, VPA & Cluster Autoscaler](17-hpa-autoscaling/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-18 | [Debug Kubernetes](18-debugging-k8s/README.md) | Năm 2 · Q3 | ✍️ |
| CTR-19 | [Operators & CRD](19-operators-crd/README.md) | Năm 3 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** Docker docs · Kubernetes docs · Kubernetes in Action · Kubernetes the Hard Way · Learnk8s blog

<!-- CURRICULUM:END -->
