---
id: CTR-12
title: "NetworkPolicy"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [CTR-11]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-12 · NetworkPolicy

> **TL;DR** — Mặc định, mọi pod gọi được mọi pod, xuyên cả namespace.
> - Một pod chuyển sang "chỉ cho phép thứ được liệt kê" ngay khi có **một** policy chọn nó, theo *từng chiều*.
> - Policy chỉ cộng dồn; không có luật cấm. Kết nối cần được phép ở *cả hai đầu*: egress của bên gọi và ingress của bên nhận.
> - Default deny egress mà quên DNS thì mọi thứ hỏng cùng lúc.
> - CNI không hỗ trợ thì policy được nhận và **bị lờ đi trong im lặng**. Luôn thử xem nó có chặn thật không.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-11](../11-services-ingress-cni/README.md) |

**Phạm vi bắt buộc**
- default deny
- ingress/egress rules
- CNI hỗ trợ
- zero-trust trong cluster

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Không có NetworkPolicy thì pod nào gọi được pod nào? → §3.1
- Cách debug NetworkPolicy chặn nhầm? → §3.6

**Ý tưởng lab / demo**
- Default deny + mở dần cho 3 service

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
| 1 (45') | §1–§3.4 | E1, E2, E3 | đọc một policy và nói đúng ai vào được |
| 2 (30') | §3.5–§6 | E4, E5 | vẽ được bản đồ kết nối trước khi viết luật |
| 3 (75') | §7–§10 | [lab/](./lab/README.md), E6–E8 | ma trận 3 service, đúng từng ô |

**Hướng tiếp cận:** vẽ *ma trận ai gọi ai* trước. Mỗi ô "có" là một cặp luật. Ô "không" không cần viết gì, vì default deny lo.

## 1. Vấn đề: tại sao phải biết cái này?

Pod blog dính lỗ hổng. Từ đó kẻ tấn công `curl` thẳng vào `payments.finance:8080`, PostgreSQL, Redis không mật khẩu, và API metadata của cloud. Tường lửa ngoài biên không thấy gì: tất cả là lưu lượng *trong* cluster.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tòa nhà văn phòng. Mặc định mọi cửa mở. Gắn khóa lên một phòng (policy chọn pod) thì chỉ ai có tên trong danh sách mới vào. Có hai danh sách riêng: ai được *vào* phòng, và người trong phòng được *đi đâu*.

```mermaid
flowchart LR
    I["ingress controller"] -->|"8080 ✅"| W["web"]
    W -->|"8080 ✅"| A["api"]
    A -->|"5432 ✅"| D[("db")]
    W -.->|"✗"| D
    B["blog (ns khác)"] -.->|"✗"| A
    W & A -->|"53 ✅"| N["CoreDNS"]
```
**Chỗ ẩn dụ không còn đúng:** khóa cửa thì ai cũng thấy. Policy viết sai nhãn chọn 0 pod: không khóa cửa nào và không báo gì.

## 3. Cơ chế bên trong

### 3.1 Không có NetworkPolicy thì pod nào gọi được pod nào?
**Tất cả.** Mọi pod tới mọi pod, mọi namespace, mọi cổng; ra internet cũng vậy (nếu mạng cho). Namespace là ranh giới *tên và quyền API*, không phải ranh giới mạng.

Khi có policy, xét từng pod và từng chiều:
- Không policy nào chọn pod này cho chiều đó → mở hết.
- Có ít nhất một → chỉ hợp của những gì các policy cho phép.

### 3.2 Đọc một policy
```yaml
spec:
  podSelector: { matchLabels: { app: api } }     # áp LÊN ai
  policyTypes: [Ingress]
  ingress:
    - from:
        - podSelector: { matchLabels: { app: web } }
      ports: [{ port: 8080 }]
```
Bẫy nổi tiếng, chỉ khác một dấu gạch:
```yaml
from:                                    # HOẶC: pod web trong ns này, hoặc MỌI pod của ns shop
  - podSelector: { matchLabels: { app: web } }
  - namespaceSelector: { matchLabels: { kubernetes.io/metadata.name: shop } }
```
```yaml
from:                                    # VÀ: pod web trong ns shop
  - podSelector: { matchLabels: { app: web } }
    namespaceSelector: { matchLabels: { kubernetes.io/metadata.name: shop } }
```

| Viết | Nghĩa |
| :--- | :--- |
| `podSelector: {}` | mọi pod trong namespace |
| `ingress: []` hoặc bỏ trống | không cho ai |
| `ingress: [{}]` | cho tất cả |

### 3.3 Có trạng thái, hai đầu
Trả lời của một kết nối đã được phép thì tự động qua. Nhưng *mở* kết nối cần cả hai: egress của `web` cho tới `api`, và ingress của `api` cho từ `web`.

`port` là cổng của **pod**, không phải cổng của Service: luật được xét sau khi địa chỉ Service đã đổi thành địa chỉ pod.

### 3.4 Ai thực thi?
CNI: Calico, Cilium có. Flannel thuần: không. EKS: VPC CNI hỗ trợ nhưng phải *bật*. kind: các bản mới có hỗ trợ sẵn (kindnet), bản cũ không. Vì thế bước đầu tiên của mọi dự án là một phép thử: áp default deny rồi xem có bị chặn không.

NetworkPolicy chuẩn chỉ hiểu IP, cổng, nhãn (L3/L4). Theo tên miền (`api.partner.com`) hoặc theo đường dẫn HTTP cần policy riêng của Cilium/Calico, hoặc service mesh.

### 3.5 Quy trình đưa vào hệ đang chạy
1. **Quan sát:** ai đang gọi ai (Hubble của Cilium, flow log của Calico, hoặc tối thiểu là đọc cấu hình).
2. Viết luật *cho phép* trước, cho từng cặp.
3. Áp default deny **ingress**, một namespace một lần, môi trường dev trước.
4. Chạy đủ một chu kỳ nghiệp vụ (job đêm, job cuối tháng!).
5. Rồi mới **egress**: khó hơn, giá trị cao vì chặn rò dữ liệu và chặn metadata.

### 3.6 Cách debug NetworkPolicy chặn nhầm?
1. **Triệu chứng:** *timeout*, không phải refused (đa số CNI bỏ gói). Refused thì tìm chỗ khác.
2. **DNS trước:** lỗi `no such host`/chờ lâu khi có default deny egress → quên cổng 53. Thử bằng IP pod: IP được, tên không → DNS.
3. **Policy nào chọn bên nhận, bên gọi?** Xem cả hai:
```bash
kubectl get netpol -n shop
kubectl describe netpol -n shop            # diễn giải thành câu, dễ đọc hơn YAML
kubectl get pod -n shop --show-labels
kubectl get ns --show-labels
```
4. **Đối chiếu nhãn thật** với selector. Đa số lỗi nằm ở đây.
5. **Cổng:** cổng pod hay cổng Service?
6. **Thu hẹp:** tạo pod tạm *mang đúng nhãn* của bên gọi rồi `nc -zv -w2 <ip> 8080`. Bỏ nhãn → đổi kết quả thì đúng là policy.
7. CNI cho biết thẳng: `hubble observe --verdict DROPPED`, hoặc log của Calico.

Xóa hết policy "xem có phải nó không" trên production là mở toang cửa; dùng một policy *cho phép* tạm, hẹp, có hạn.

## 4. Code minh họa

### 4.1 Sai
```yaml
spec: { podSelector: {}, policyTypes: [Ingress, Egress] }     # áp ngay vào prod: DNS chết, mọi service chết theo
```

### 4.2 Đúng: nền cho mỗi namespace
```yaml
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata: { name: default-deny, namespace: shop }
spec: { podSelector: {}, policyTypes: [Ingress, Egress] }
---
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata: { name: allow-dns, namespace: shop }
spec:
  podSelector: {}
  policyTypes: [Egress]
  egress:
    - to:
        - namespaceSelector: { matchLabels: { kubernetes.io/metadata.name: kube-system } }
          podSelector: { matchLabels: { k8s-app: kube-dns } }
      ports: [{ port: 53, protocol: UDP }, { port: 53, protocol: TCP }]
---
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata: { name: api, namespace: shop }
spec:
  podSelector: { matchLabels: { app: api } }
  policyTypes: [Ingress, Egress]
  ingress:
    - from: [{ podSelector: { matchLabels: { app: web } } }]
      ports: [{ port: 8080 }]
    - from: [{ namespaceSelector: { matchLabels: { kubernetes.io/metadata.name: monitoring } } }]
      ports: [{ port: 8081 }]                      # cổng metric riêng
  egress:
    - to: [{ podSelector: { matchLabels: { app: db } } }]
      ports: [{ port: 5432 }]
```
Chặn metadata của cloud khi phải mở ra internet:
```yaml
egress:
  - to: [{ ipBlock: { cidr: 0.0.0.0/0, except: [169.254.169.254/32, 10.0.0.0/8] } }]
    ports: [{ port: 443 }]
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Một policy cho mỗi app, chung thư mục với app | chủ service tự quản, review cùng PR | xóa app là xóa luật |
| Nền deny + DNS do đội nền tảng đặt | đội mới không quên | áp cho mọi namespace (Kyverno sinh ra) |
| Cổng metric riêng | giám sát không chạm API nghiệp vụ | luật tách được |

### 4.3 Legacy corner
VM: cùng tư duy bằng security group tham chiếu nhau ([AWS-02](../../aws-cloud/02-vpc-networking/README.md)). Monolith trong cluster gọi DB ở ngoài: `ipBlock` với IP của DB; IP đổi (RDS failover) thì hỏng, nên dùng dải subnet của DB.

## 5. Quan sát & đo đạc
Coi policy như code có test: một Job chạy sau mỗi lần deploy, thử ma trận kết nối, đỏ khi khác mong đợi ở *cả hai phía* (mở nhầm và chặn nhầm). Metric: số gói bị bỏ theo policy; đột biến là có deploy sai hoặc có người đang dò.

## 6. Trade-offs & khi nào KHÔNG dùng
Công duy trì ma trận tăng theo số cặp. Cluster một đội, một app: default deny ingress ở mức namespace là 80% giá trị với 5% công. Zero-trust đầy đủ còn cần *danh tính* (mTLS của mesh): nhãn pod thì ai tạo được pod cũng dán được, nên policy chỉ mạnh bằng RBAC của bạn ([CTR-14](../14-config-secrets-rbac/README.md)).

## 7. Cạm bẫy production
1. **CNI không thực thi** mà tưởng đã an toàn.
2. **Quên DNS**, hoặc chỉ mở UDP.
3. **`-` thừa** biến VÀ thành HOẶC.
4. **NodeLocal DNSCache:** DNS đi tới IP của node, luật `kube-dns` không khớp.
5. **Ingress controller, Prometheus, webhook** ở namespace khác bị chặn.
6. **Pod `hostNetwork`** thường nằm ngoài tầm của policy.

## 8. Liên hệ thực tế công việc
- Từ một container web bất kỳ ở chỗ bạn, thử kết nối tới cổng DB của một hệ *không liên quan*. Được không?

## 9. Self-check — Explain-back
1. Khi nào một pod chuyển từ mở hết sang chỉ-cho-phép?
2. Khác nhau giữa hai cách viết `from` ở §3.2?
3. Kết nối A→B cần mấy luật khi cả hai namespace default deny?
4. Triệu chứng của policy chặn là gì, phân biệt với sai cổng?
5. Vì sao egress có giá trị dù khó?

## 10. Cheatsheet 1 trang
- Mặc định mở; một policy chọn là đóng theo chiều đó.
- Chỉ cộng; hai đầu; cổng pod.
- Nền: default-deny + allow-dns (UDP+TCP).
- `describe netpol`, `--show-labels`, timeout ≠ refused.
- Thử xem CNI có chặn thật.

## 11. Tài liệu tham khảo
- Kubernetes: [Network Policies](https://kubernetes.io/docs/concepts/services-networking/network-policies/).
- [Network policy recipes](https://github.com/ahmetb/kubernetes-network-policy-recipes) · [Cilium policy editor](https://editor.networkpolicy.io/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-13](../13-storage-pv-pvc/README.md)
