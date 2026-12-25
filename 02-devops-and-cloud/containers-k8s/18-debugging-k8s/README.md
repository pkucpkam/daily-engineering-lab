---
id: CTR-18
title: "Debug Kubernetes"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-17]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-18 · Debug Kubernetes

> **TL;DR** — Trạng thái của pod nói bạn đang kẹt ở *chặng nào*; `describe` nói *vì sao*; `logs --previous` nói app *đã chết thế nào*.
> - Pending → scheduler. ContainerCreating → volume/CNI/Secret. ImagePull → registry. CrashLoop → app hoặc probe. Running mà không Ready → readiness.
> - Ba lệnh đầu, luôn luôn: `get pod -o wide`, `describe pod`, `logs --previous`.
> - Image không có shell: `kubectl debug` gắn container tạm có đủ công cụ.
> - Event chỉ sống khoảng một giờ. Đẩy chúng ra ngoài.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-17](../17-hpa-autoscaling/README.md) |

**Phạm vi bắt buộc**
- CrashLoopBackOff, Pending, ImagePullBackOff, OOMKilled
- kubectl describe/logs/events
- kubectl debug ephemeral container
- DNS issues

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Pod Pending mãi, các bước điều tra? → §3.3
- Debug container distroless không có shell? → §3.6

**Ý tưởng lab / demo**
- Bộ 6 manifest hỏng có chủ đích, sửa từng cái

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

## 🗓️ Lộ trình học bài này (1 buổi đọc + 1 buổi lab dài)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§5 | E1, E2, E3, E4 | từ cột STATUS nói ngay lệnh kế tiếp |
| 2 (120') | §6–§10 | [lab/](./lab/README.md), E5–E8 | sửa cả 6 manifest, mỗi cái dưới 10 phút, không tra đáp án |

**Hướng tiếp cận:** cấm mình *sửa* trước khi nói được một câu: "nó kẹt ở ___ vì ___, bằng chứng là ___". Thử ngẫu nhiên có thể làm nó chạy mà bạn không học được gì.

## 1. Vấn đề: tại sao phải biết cái này?

Pod `CrashLoopBackOff`. Người này xóa pod, người kia tăng RAM, người nữa build lại image. 40 phút. `kubectl logs --previous` có sẵn một dòng: `Could not resolve placeholder 'DB_URL'`.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** theo dõi gói hàng. Chưa rời kho, đang trên xe, tới nơi mà không ai nhận: mỗi trạng thái chỉ về đúng một người để gọi. Gọi tài xế khi hàng chưa rời kho là phí thời gian.

```mermaid
flowchart TD
    S{"kubectl get pod"} -->|"không có pod"| A["describe deploy / rs<br/>quota, webhook, SA"]
    S -->|Pending| B["describe pod<br/>tài nguyên, taint, affinity, PVC"]
    S -->|"ContainerCreating"| C["describe pod<br/>Secret/ConfigMap thiếu, volume, CNI"]
    S -->|"ErrImagePull"| D["tên, tag, quyền, kiến trúc CPU"]
    S -->|"CrashLoopBackOff"| E["logs --previous<br/>+ exit code"]
    S -->|"Running, 0/1"| F["readiness: describe + gọi thử"]
    S -->|"Running, 1/1, vẫn lỗi"| G["endpoint, DNS, NetworkPolicy"]
```
**Chỗ ẩn dụ không còn đúng:** gói hàng chỉ kẹt một chỗ. Sửa lỗi thứ nhất của pod hay làm lộ lỗi thứ hai ở chặng sau; đó là *tiến bộ*, không phải "vẫn hỏng".

## 3. Cơ chế bên trong

### 3.1 Bảng tra
| STATUS | Nghĩa | Nguyên nhân hay gặp |
| :--- | :--- | :--- |
| `Pending` | chưa có node | thiếu CPU/RAM, taint, PVC |
| `ContainerCreating` lâu | có node, chưa chạy | Secret/ConfigMap không tồn tại (mount), ổ, CNI hết IP |
| `CreateContainerConfigError` | thiếu ConfigMap/Secret dùng làm env | sai tên hoặc sai khóa |
| `ErrImagePull` → `ImagePullBackOff` | không kéo được image | gõ sai, quyền, giới hạn kéo, sai kiến trúc |
| `CrashLoopBackOff` | chạy rồi chết, đang chờ chạy lại | app lỗi, probe giết, OOM |
| `Init:0/1` | init container chưa xong | chờ phụ thuộc |
| `Terminating` mãi | finalizer, node mất, app không chịu tắt | |

### 3.2 Exit code
| Mã | Nghĩa |
| :---: | :--- |
| 0 | thoát bình thường: tiến trình chính *kết thúc*. Server thì là sai lệnh |
| 1 | app ném lỗi: đọc log |
| 126 / 127 | không chạy được / không tìm thấy lệnh |
| 137 | SIGKILL: OOMKilled, hoặc quá hạn tắt, hoặc liveness giết và app không chịu dừng |
| 139 | segfault |
| 143 | SIGTERM: bị yêu cầu dừng (liveness, rollout) |

137 có hai nghĩa: `kubectl get pod X -o jsonpath='{.status.containerStatuses[0].lastState.terminated.reason}'` → `OOMKilled` hay `Error`.

### 3.3 Pod Pending mãi, các bước điều tra?
1. `kubectl describe pod X`, đọc event `FailedScheduling`. Nó *đếm* từng lý do:
```text
0/5 nodes are available: 2 Insufficient cpu, 1 node(s) had untolerated taint {gpu: true}, 2 node(s) didn't match Pod's node affinity/selector.
```
Cộng lại phải đủ 5. Sửa lý do nào có nhiều node nhất, hoặc rẻ nhất.
2. **Insufficient cpu/memory:** so *request* của pod với phần còn lại: `kubectl describe node | grep -A8 "Allocated resources"`. Nhớ là request, không phải mức dùng. Request lớn hơn *mọi* node thì thêm node cùng cỡ cũng vô ích.
3. **Taint / affinity / topology spread:** ràng buộc của chính bạn.
4. **PVC:** `kubectl get pvc`; `Pending` hoặc ổ ở AZ khác ([CTR-13](../13-storage-pv-pvc/README.md)).
5. **Không có event nào:** scheduler không chạy, hoặc `schedulerName` sai.
6. Có Cluster Autoscaler: event `TriggeredScaleUp` (chờ) hay `NotTriggerScaleUp` (kèm lý do).

*Không thấy pod nào cả* là bệnh khác: xem ReplicaSet.

### 3.4 CrashLoopBackOff
`logs --previous` trước. Trống? App chết trước khi ghi log: sai lệnh (127), OOM ngay (137), sai kiến trúc (`exec format error`). Rồi `describe`: có `Liveness probe failed` không → app khỏe nhưng bị giết ([INC-16](../../../03-production-troubleshooting/incident-labs/16-k8s-crashloop-probes/README.md)).

Muốn nhìn bên trong mà nó chết quá nhanh: chạy bản sao với lệnh khác.
```bash
kubectl debug pod/X -it --copy-to=X-debug --container=app -- sh
```

### 3.5 Running mà vẫn lỗi
Đi từng chặng ([CTR-11 §5](../11-services-ingress-cni/README.md)): trong pod → IP pod → Service → DNS → ingress. DNS: `cat /etc/resolv.conf`, `nslookup tên`, `nslookup tên.` (có chấm). NetworkPolicy: timeout chứ không phải refused ([CTR-12](../12-networkpolicy/README.md)).

Phân biệt: **refused** = tới nơi, không ai nghe cổng đó. **timeout** = gói bị bỏ giữa đường. **no such host** = DNS.

### 3.6 Debug container distroless không có shell?
`kubectl exec … sh` báo `executable file not found`. Dùng **ephemeral container**: gắn thêm một container vào pod *đang chạy*, có công cụ, chung mạng, và chung không gian tiến trình với container đích:
```bash
kubectl debug -it X --image=nicolaka/netshoot --target=app -- bash
```
Trong đó:
- Mạng là của pod: `ss -tlnp`, `curl localhost:8080`, `tcpdump`.
- `ps aux` thấy tiến trình app (nhờ `--target`).
- Hệ tệp của app: `/proc/1/root/` (cần cùng user hoặc quyền đủ).

Với JVM, lấy thread dump mà không cần JDK trong image: `kill -3 1` → dump ra stdout của app → `kubectl logs`. Hoặc dùng image JDK cùng phiên bản và *cùng UID*: `jcmd 1 Thread.print`; cần truy cập `/tmp` của container đích qua `/proc/1/root/tmp`.

Ephemeral container không xóa được khỏi pod; nó biến mất khi pod bị thay. Cluster bật mức `restricted` có thể chặn: dùng `--profile=restricted`.

Node hỏng: `kubectl debug node/N -it --image=busybox` rồi `chroot /host`.

## 4. Code minh họa

### 4.1 Sai
```bash
kubectl delete pod X          # xóa luôn bằng chứng; nguyên nhân vẫn còn
kubectl edit deploy X         # thử từng thứ trên production
```

### 4.2 Đúng: gom bằng chứng trước, một lệnh
```bash
#!/usr/bin/env bash
# snapshot.sh <namespace> <pod>
set -u
ns=$1; pod=$2; out="snap-$pod-$(date +%H%M%S)"; mkdir "$out"
k() { kubectl -n "$ns" "$@"; }
k get pod "$pod" -o yaml            > "$out/pod.yaml"
k describe pod "$pod"               > "$out/describe.txt"
k logs "$pod" --all-containers --tail=2000 > "$out/logs.txt"
k logs "$pod" --all-containers --previous  > "$out/previous.txt" 2>&1
k get events --sort-by=.lastTimestamp      > "$out/events.txt"
k get deploy,rs,svc,endpointslice,pvc -o wide > "$out/around.txt"
echo "$out"
```
Chạy cái này *trước khi* rollback hay xóa: mất 5 giây, giữ được cả vụ. Đọc lại trước khi chia sẻ: `pod.yaml` có thể chứa biến môi trường nhạy cảm.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Chụp rồi mới phục hồi | khôi phục nhanh mà vẫn tìm được nguyên nhân | event và log mất theo pod |
| Ephemeral container thay vì image có sẵn công cụ | image production nhỏ, ít bề mặt tấn công | công cụ gắn vào khi cần |

### 4.3 Legacy corner
JBoss trong container: log ghi ra file, `kubectl logs` trống trơn. Cấu hình ghi stdout, hoặc symlink file log tới `/dev/stdout`. Trên VM, cùng tư duy: `systemctl status` ≈ describe, `journalctl -u x -b` ≈ logs, `dmesg | grep -i oom` ≈ OOMKilled.

## 5. Quan sát & đo đạc
```bash
kubectl get pod -A --field-selector=status.phase!=Running,status.phase!=Succeeded
kubectl get pod -A --sort-by='.status.containerStatuses[0].restartCount' | tail
kubectl events --for pod/X
kubectl top pod --containers
```
Đẩy event vào Loki (event exporter). Ghi thời gian sửa từng loại lỗi: loại nào lặp lại thì cần chặn ở CI.

## 6. Trade-offs & khi nào KHÔNG dùng
Đang sự cố: **phục hồi trước** (rollback), điều tra trên bản chụp. Chỉ debug tại chỗ khi rollback không giúp được.

`exec` và `debug` vào production là quyền mạnh, cần được ghi nhật ký. Nếu phải `exec` hằng tuần để xem một số, hãy biến số đó thành metric.

## 7. Cạm bẫy production
1. **Đọc `logs` mà quên `--previous`** → xem log của lần chạy đang khỏe.
2. **Pod nhiều container**, đọc nhầm container.
3. **Tăng RAM vì thấy 137** khi nguyên nhân là liveness.
4. **`kubectl port-forward` chạy được → "Service ổn"**: nó đi vòng qua Service.
5. **Sai context:** debug nhầm cluster. Hiện context trên dấu nhắc.
6. **Sửa bằng tay cho chạy rồi quên đưa vào git.**

## 8. Liên hệ thực tế công việc
- Ba lần pod hỏng gần nhất: mỗi lần mất bao lâu để *biết nguyên nhân*, và dòng nào đã nói sẵn điều đó?

## 9. Self-check — Explain-back
1. Năm trạng thái, năm lệnh kế tiếp?
2. Hai nghĩa của 137, phân biệt bằng gì?
3. Đọc một dòng `FailedScheduling` thế nào?
4. Refused, timeout, no such host khác nhau ra sao?
5. Ba thứ ephemeral container chia sẻ với app?

## 10. Cheatsheet 1 trang
- `get -o wide` → `describe` → `logs --previous` → exit code.
- 137 OOM/kill · 143 TERM · 127 sai lệnh · 1 app.
- `kubectl debug -it X --image=nicolaka/netshoot --target=app`.
- `kill -3 1` = thread dump vào log.
- Chụp trước, phục hồi, rồi điều tra.

## 11. Tài liệu tham khảo
- Kubernetes: [Debug Pods](https://kubernetes.io/docs/tasks/debug/debug-application/debug-pods/) · [Debug running pods](https://kubernetes.io/docs/tasks/debug/debug-application/debug-running-pod/) · [Determine reason for failure](https://kubernetes.io/docs/tasks/debug/debug-application/determine-reason-pod-failure/).
- [netshoot](https://github.com/nicolaka/netshoot).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-19](../19-operators-crd/README.md)
