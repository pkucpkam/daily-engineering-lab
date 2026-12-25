---
id: CTR-08
title: "Pod lifecycle & probes"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-08 · Pod lifecycle & probes

> **TL;DR** — Ba probe hỏi ba câu khác nhau, và hậu quả khác nhau:
> - **startup:** "khởi động xong chưa?" Chưa xong thì hai probe kia chưa chạy.
> - **readiness:** "nhận request được chưa?" Không → *rút khỏi Service*, không giết.
> - **liveness:** "có bị kẹt vô phương cứu chữa không?" Không đạt → **giết và chạy lại**.
> - Liveness không bao giờ được kiểm DB, Redis hay service khác: một DB chậm sẽ khiến K8s giết *toàn bộ* app.
> - Khi tắt pod: việc gỡ khỏi endpoint và `SIGTERM` xảy ra *song song*. `preStop: sleep` vài giây + graceful shutdown mới hết rơi request.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-07](../07-k8s-architecture/README.md) |

**Phạm vi bắt buộc**
- phases
- init container
- liveness/readiness/startup probe
- graceful termination (preStop, terminationGracePeriod)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Liveness probe sai có thể gây sự cố dây chuyền thế nào? → §3.4
- Vì sao request lỗi khi rolling update dù có readiness? → §3.6

**Ý tưởng lab / demo**
- App Spring Boot với probe đúng/sai, quan sát khi rollout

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | tính được sau bao lâu một pod bị giết từ 4 con số của probe |
| 2 (45') | §3.5–§6 | E4, E5 | vẽ được dòng thời gian tắt pod, chỉ ra chỗ rơi request |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | rolling update dưới tải với 0 lỗi |

**Hướng tiếp cận:** với mỗi probe, tưởng tượng nó *trả lời sai* rồi hỏi: chuyện gì xảy ra với *tất cả* các pod cùng lúc?

## 1. Vấn đề: tại sao phải biết cái này?

DB chậm 20 giây vì một truy vấn nặng. Endpoint `/health` của app có kiểm DB, và liveness gọi vào đó. Cả 12 pod trượt liveness, bị giết cùng lúc. 12 JVM khởi động lại, mở 240 kết nối vào DB đang ngộp. DB chậm thêm. Một sự cố 20 giây thành sự cố 40 phút, do chính cơ chế "tự phục hồi" gây ra.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhân viên quầy. *Startup:* đã thay đồng phục xong chưa? *Readiness:* có đang rảnh nhận khách không? Bận thì treo biển "quầy tạm đóng", khách sang quầy khác. *Liveness:* có ngất không? Ngất thì gọi người khác thay.

```mermaid
stateDiagram-v2
    [*] --> Pending: lập lịch, kéo image
    Pending --> Init: init container, lần lượt
    Init --> Starting: container chính chạy
    Starting --> Live: startup đạt
    Starting --> Killed: startup hết hạn
    Live --> Ready: readiness đạt → vào Service
    Ready --> Live: readiness trượt → ra khỏi Service
    Live --> Killed: liveness trượt N lần
    Killed --> Starting: chạy lại, backoff 10s, 20s, 40s … 5 phút
    Ready --> Terminating: xóa / rolling update
    Terminating --> [*]
```
**Chỗ ẩn dụ không còn đúng:** thay một nhân viên bằng người khác thì có thêm sức. Khởi động lại container thì *cùng* chương trình, cùng cấu hình; nếu nguyên nhân ở ngoài, bạn chỉ mất thêm thời gian khởi động.

## 3. Cơ chế bên trong

### 3.1 Pha và trạng thái
`Pending → Running → Succeeded/Failed`. `CrashLoopBackOff` **không** phải pha: đó là lý do container đang *chờ* giữa hai lần chạy lại. Chờ tăng gấp đôi tới trần 5 phút, và trở về ban đầu sau 10 phút chạy ổn.

### 3.2 Init container và sidecar
Init container chạy tuần tự, mỗi cái phải thoát 0. Dùng cho: chờ quyền ghi file, tải cấu hình. Đừng dùng để "chờ DB sẵn sàng" vô hạn: DB hỏng thì pod kẹt `Init` mãi, và app vẫn phải biết kết nối lại sau này.

**Sidecar** đúng chuẩn là init container có `restartPolicy: Always`: khởi động trước app, tắt sau app.

### 3.3 Bốn con số của probe
```yaml
periodSeconds: 10        # hỏi mỗi 10 giây
timeoutSeconds: 1        # MẶC ĐỊNH 1 giây: một lần GC dài là trượt
failureThreshold: 3      # trượt liên tiếp mấy lần thì kết luận
initialDelaySeconds: 0   # chờ trước lần hỏi đầu
```
Thời gian từ lúc hỏng tới lúc kết luận ≈ `failureThreshold × periodSeconds` + `timeoutSeconds`. Với số trên: 20–31 giây.

**Startup probe** thay cho đoán `initialDelaySeconds`. `failureThreshold: 30 × periodSeconds: 5` cho phép tới 150 giây, mà app lên trong 12 giây thì được nhận ngay ở giây ~15. Đoán `initialDelay: 120` thì *lần nào* cũng chờ đủ 120 giây.

### 3.4 Liveness probe sai gây sự cố dây chuyền thế nào?
Ba con đường:

1. **Kiểm phụ thuộc chung.** DB chậm → mọi pod trượt cùng lúc → giết tất cả → bão kết nối khi khởi động lại → DB tệ hơn.
2. **Quá tải.** Traffic tăng → pod trả lời chậm hơn `timeoutSeconds` → bị giết → traffic dồn vào pod còn lại → pod kế tiếp chậm → bị giết. Sụp dần như domino, đúng lúc cần sức chứa nhất.
3. **Khởi động chậm.** JVM cần 60 giây, liveness cho 30 giây → giết trước khi kịp lên → `CrashLoopBackOff` vĩnh viễn ([INC-16](../../../03-production-troubleshooting/incident-labs/16-k8s-crashloop-probes/README.md)).

Điểm chung: *khởi động lại không chữa được nguyên nhân*, và mọi pod cùng chịu một điều kiện.

Liveness chỉ có ích cho lỗi **cục bộ, không tự hết, khởi động lại thì hết**: deadlock, event loop kẹt. Với đa số app Spring Boot, hãy hỏi thẳng: *có cần liveness không?* Tiến trình chết thì kubelet đã tự chạy lại mà không cần probe. Nếu dùng: nhẹ, không phụ thuộc gì, ngưỡng rộng (≥ 60 giây).

### 3.5 Readiness kiểm gì?
Kiểm: đã nạp cấu hình, đã làm nóng, chưa bắt đầu tắt. Phụ thuộc bên ngoài thì cân nhắc:
- DB là *bắt buộc cho mọi request*: đưa vào readiness thì khi DB chết, mọi pod bị rút và khách nhận 503 từ ingress thay vì 500 từ app. Không cứu được ai, còn mất khả năng trả lời bằng cache hoặc thông báo tử tế.
- Vì vậy mặc định tốt: **không** kiểm phụ thuộc chung; để app tự trả lỗi có nghĩa và circuit breaker lo phần còn lại ([ARCH-09](../../../01-software-engineering/backend-architecture/09-circuit-breaker-bulkhead/README.md)).

Readiness chạy *suốt đời* pod, không chỉ lúc khởi động.

### 3.6 Vì sao request lỗi khi rolling update dù có readiness?
Readiness bảo vệ pod *mới*. Lỗi đến từ pod *cũ* đang tắt. Khi pod bị xóa, hai việc chạy **song song**:

```text
t=0      pod → Terminating
         ├─ (A) kubelet: chạy preStop → SIGTERM cho tiến trình
         └─ (B) EndpointSlice gỡ pod → kube-proxy MỌI node cập nhật → ingress cập nhật
t=0,05s  app nhận SIGTERM, đóng cổng ngay
t=0,1–vài giây  các node vẫn còn luật cũ → gửi request tới cổng đã đóng → connection refused / 502
```
Sửa cả hai phía:
1. `preStop: sleep 5–10`: giữ app nhận request trong lúc (B) lan ra.
2. **Graceful shutdown** trong app: nhận SIGTERM → thôi nhận mới, làm xong việc đang dở → thoát.
3. `terminationGracePeriodSeconds` ≥ preStop + thời gian xong việc; hết hạn là `SIGKILL`. Mặc định 30 giây tính *gồm cả* preStop.
4. Ứng dụng phải *nhận được* SIGTERM: `ENTRYPOINT ["java", …]`, không phải dạng shell ([CTR-03](../03-dockerfile-best-practices/README.md)).

Còn kết nối keep-alive: client giữ kết nối cũ tới pod đang tắt; graceful shutdown của Tomcat xử lý phần lớn, client nên thử lại một lần với GET.

## 4. Code minh họa

### 4.1 Sai
```yaml
livenessProbe:
  httpGet: { path: /actuator/health, port: 8080 }   # tổng hợp cả DB, Redis, Kafka
  initialDelaySeconds: 30                            # máy chậm một hôm là chết lặp
```

### 4.2 Đúng
```yaml
spec:
  terminationGracePeriodSeconds: 45
  containers:
    - name: app
      image: ghcr.io/acme/orders:1.4.2
      ports: [{ name: http, containerPort: 8080 }]
      startupProbe:
        httpGet: { path: /actuator/health/liveness, port: http }
        periodSeconds: 5
        failureThreshold: 36            # tối đa 180 giây
      livenessProbe:
        httpGet: { path: /actuator/health/liveness, port: http }
        periodSeconds: 20
        timeoutSeconds: 5
        failureThreshold: 4             # chịu được 80 giây
      readinessProbe:
        httpGet: { path: /actuator/health/readiness, port: http }
        periodSeconds: 5
        timeoutSeconds: 2
        failureThreshold: 2
      lifecycle:
        preStop:
          sleep: { seconds: 8 }         # có từ K8s 1.30; cũ hơn: exec ["sleep","8"]
```
```yaml
# application.yml
server:
  shutdown: graceful                    # mặc định từ Spring Boot 3.4; ghi rõ cho bản cũ hơn
spring:
  lifecycle:
    timeout-per-shutdown-phase: 30s     # 8 + 30 < 45
management:
  endpoint:
    health:
      probes: { enabled: true }
```
Trong Spring Boot, nhóm `liveness` và `readiness` mặc định chỉ chứa trạng thái nội bộ của app, không kiểm DB. Đừng thêm vào.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Startup probe tới 180 giây | deploy trên node chậm vẫn thành công | tách "chưa xong" khỏi "bị kẹt" |
| Liveness thưa, chịu 80 giây | giờ cao điểm không tự giết mình | restart không chữa quá tải |
| preStop 8 giây | không khách nào thấy 502 lúc deploy | chờ luật mạng lan tới mọi node |

### 4.3 Khi nào app tự báo hỏng
```java
@Component
class WorkerWatchdog {
    private static final Duration STUCK = Duration.ofMinutes(5);
    private final ApplicationEventPublisher events;
    private volatile Instant lastProgress = Instant.now();

    WorkerWatchdog(ApplicationEventPublisher events) { this.events = events; }

    void onProgress() { lastProgress = Instant.now(); }

    @Scheduled(fixedDelay = 30_000)
    void check() {
        boolean stuck = Duration.between(lastProgress, Instant.now()).compareTo(STUCK) > 0;
        if (stuck) AvailabilityChangeEvent.publish(events, this, LivenessState.BROKEN);   // chỉ khi restart thật sự chữa được
    }
}
```
Cẩn thận: "không có tiến triển" có thể vì *không có việc*. Chỉ gọi hỏng khi có việc đang chờ.

### 4.4 Legacy corner
JBoss trong container, khởi động 4 phút: startup probe 5 phút, readiness gọi một servlet nhỏ, *không* đặt liveness lúc đầu. App không có endpoint health: `tcpSocket` cho readiness (chỉ biết cổng mở). Ứng dụng cũ không xử lý SIGTERM: `preStop` chạy lệnh dừng của server.

## 5. Quan sát & đo đạc
```bash
kubectl describe pod X | sed -n '/Events/,$p'         # "Liveness probe failed: …"
kubectl get pod -o custom-columns=N:.metadata.name,R:.status.containerStatuses[0].restartCount,L:.status.containerStatuses[0].lastState.terminated.reason
kubectl logs X --previous                             # log của lần chạy TRƯỚC khi bị giết
```
Metric: `kube_pod_container_status_restarts_total`, `prober_probe_total`. Exit code: **137** = SIGKILL (OOM, hoặc quá hạn tắt), **143** = SIGTERM (bị yêu cầu dừng, ví dụ do liveness).

## 6. Trade-offs & khi nào KHÔNG dùng
- Không liveness: deadlock phải chờ cảnh báo và người. Có liveness: rủi ro tự giết. Service có nhiều bản và cảnh báo tốt thường an toàn hơn *không có*.
- Probe `exec` tạo tiến trình mới mỗi lần; `java -jar check.jar` mỗi 5 giây tốn CPU hơn cả app.
- preStop dài hơn → deploy lâu hơn: 20 pod thay tuần tự × 8 giây.

## 7. Cạm bẫy production
1. **`timeoutSeconds: 1` mặc định** + CPU throttling → trượt giả ([CTR-10](../10-requests-limits-qos/README.md)).
2. **Liveness và readiness cùng endpoint, cùng ngưỡng** → bị giết trước khi kịp được rút ra nghỉ.
3. **Probe chạy chung thread pool với traffic** → bận là "chết". Tách cổng quản trị; nhưng khi đó probe xanh trong lúc cổng chính kẹt: biết mình đang đánh đổi gì.
4. **Consumer Kafka không có HTTP** → readiness vô nghĩa vì không ai gọi vào; dùng cảnh báo lag.
5. **Không có `--previous`** → mất log lần chết. Đưa log ra ngoài pod.

## 8. Liên hệ thực tế công việc
- `/health` ở chỗ bạn kiểm những gì? Nếu một trong số đó chậm 30 giây, hệ điều phối sẽ làm gì với tất cả các bản chạy?

## 9. Self-check — Explain-back
1. Ba probe, ba câu hỏi, ba hậu quả?
2. Vì sao liveness không kiểm DB?
3. Startup probe tốt hơn `initialDelaySeconds` lớn ở điểm nào?
4. Hai việc song song khi tắt pod, và `preStop` sửa cái gì?
5. Exit 137 và 143 nói gì?

## 10. Cheatsheet 1 trang
- Startup: rộng. Readiness: nhạy. Liveness: rất chậm, hoặc bỏ.
- Không phụ thuộc bên ngoài trong liveness.
- preStop 5–10 giây + `shutdown: graceful` + grace period lớn hơn tổng.
- `logs --previous`, `describe`, exit code.

## 11. Tài liệu tham khảo
- Kubernetes: [Pod lifecycle](https://kubernetes.io/docs/concepts/workloads/pods/pod-lifecycle/) · [Probes](https://kubernetes.io/docs/concepts/configuration/liveness-readiness-startup-probes/) · [Pod termination](https://kubernetes.io/docs/concepts/workloads/pods/pod-lifecycle/#pod-termination).
- Spring Boot, [Kubernetes probes](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes).
- AWS Builders' Library, [Implementing health checks](https://aws.amazon.com/builders-library/implementing-health-checks/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-09](../09-workloads/README.md)
