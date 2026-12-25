---
id: CTR-19
title: "Operators & CRD"
domain: 02-devops-and-cloud/containers-k8s
phase: Y3Q1
kind: lesson
status: draft
prerequisites: [CTR-18]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-19 · Operators & CRD

> **TL;DR** — **CRD** dạy Kubernetes một danh từ mới (`App`). **Controller** là vòng lặp giữ cho thực tế khớp với danh từ đó. **Operator** = CRD + controller + kiến thức vận hành.
> - Reconcile nhận *tên đối tượng*, không nhận "chuyện gì vừa xảy ra". Đọc trạng thái, so, sửa phần lệch.
> - Nó sẽ bị gọi lại bất cứ lúc nào, nhiều lần, sau khi chết giữa chừng → phải **idempotent**.
> - Tài nguyên con có `ownerReference` thì tự bị dọn. Thứ *ngoài* cluster cần **finalizer**.
> - Đa số đội nên *dùng* operator, không nên *viết*. Helm đủ cho việc chỉ tạo YAML.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q1 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-18](../18-debugging-k8s/README.md) |

**Phạm vi bắt buộc**
- CRD
- controller pattern
- operator SDK/kubebuilder (hoặc Java Operator SDK)
- reconcile idempotent

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Viết controller khác viết script ở điểm nào? → §3.3
- Reconcile loop phải idempotent vì sao? → §3.4

**Ý tưởng lab / demo**
- Operator nhỏ tạo Deployment + Service từ CRD "App"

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | giải thích level-triggered bằng một ví dụ không liên quan máy tính |
| 2 (45') | §3.5–§6 | E4, E5 | nói được *không* nên viết operator khi nào |
| 3 (120') | §7–§10 | [lab/](./lab/README.md), E6–E8 | xóa Deployment con, nó tự mọc lại |

**Hướng tiếp cận:** viết reconcile bằng tiếng Việt trước: "Tôi muốn có… Tôi đang có… Vậy tôi…". Nếu câu có chữ "vừa mới" hoặc "lần đầu", viết lại.

## 1. Vấn đề: tại sao phải biết cái này?

Mỗi đội xin app mới: Deployment, Service, Ingress, HPA, PDB, NetworkPolicy, ServiceMonitor. 200 dòng, chép từ đội khác, sai ở chỗ khó thấy. Đội nền tảng muốn họ viết 8 dòng: *"tôi có app tên này, image này, 3 bản, mở ra ngoài"*, và phần còn lại luôn đúng chuẩn, kể cả khi chuẩn đổi năm sau.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** máy điều hòa. Nó không hỏi "ai vừa mở cửa sổ?". Nó đọc nhiệt độ, so với mức đặt, và chạy. Mất điện rồi có lại, nó *đọc lại nhiệt độ*, không cần nhớ gì.

```mermaid
flowchart LR
    U["App: image, replicas, host"] --> Q["hàng đợi tên<br/>shop/orders"]
    W["watch Deployment, Service con"] -->|"có gì đổi → tên chủ"| Q
    T["hẹn giờ"] --> Q
    Q --> R["reconcile(shop/orders)"]
    R -->|"1. đọc mong muốn"| U
    R -->|"2. đọc thực tế, 3. sửa phần lệch"| K["Deployment, Service"]
    R -->|"4. ghi status"| U
```
**Chỗ ẩn dụ không còn đúng:** điều hòa là bộ điều khiển duy nhất trong phòng. Trong cluster có nhiều controller cùng sửa một đối tượng (HPA sửa `replicas`), nên phải thỏa thuận ai làm chủ trường nào.

## 3. Cơ chế bên trong

### 3.1 CRD
Khai một loại tài nguyên mới; API server lo lưu trữ, phân quyền, `kubectl get`, watch. Schema OpenAPI là *bắt buộc* và là tuyến phòng thủ đầu: kiểu, min/max, enum, và luật CEL (`self.min <= self.max`).

`spec` do người dùng ghi, `status` do controller ghi, tách bằng `subresources.status`: ghi status không làm tăng `generation`.

Có CRD mà không có controller thì chỉ là một dòng trong etcd: không có gì xảy ra.

### 3.2 Controller
**Informer** giữ bản sao cục bộ của các đối tượng nhờ list + watch, nên đọc không tốn lời gọi API. Có thay đổi → *tên* vào hàng đợi. Nhiều thay đổi dồn dập của cùng một đối tượng gộp thành **một** lần reconcile. Lỗi → vào lại hàng đợi với backoff. Cùng một tên không bao giờ được xử lý song song.

### 3.3 Viết controller khác viết script ở điểm nào?
| | Script | Controller |
| :--- | :--- | :--- |
| Chạy khi | có người/cron gọi | liên tục |
| Phản ứng với | sự kiện (edge) | **trạng thái** (level) |
| Ai xóa Deployment lúc 3 giờ | không ai biết tới lần chạy sau | tạo lại trong một giây |
| Chết giữa chừng | dở dang, phải dọn tay | lần sau làm tiếp phần thiếu |
| Hướng | "làm bước 1, 2, 3" | "nên là thế này" |
| Kết quả | exit code | `status.conditions` |

Khác biệt cốt lõi: script mô tả *hành động*, controller mô tả *đích*. "Edge-triggered" bỏ lỡ một sự kiện là sai mãi; "level-triggered" thì lần đọc sau tự đúng.

### 3.4 Reconcile loop phải idempotent vì sao?
Vì nó **chắc chắn** bị gọi lại khi không có gì đổi:
1. controller khởi động lại → mọi đối tượng được reconcile lại;
2. resync định kỳ;
3. lỗi ở bước 3 → chạy lại *từ đầu*, bước 1 và 2 đã xong;
4. chính nó ghi status, hoặc tài nguyên con đổi → lại được gọi;
5. đổi leader giữa chừng.

Không idempotent: `create()` lần hai báo lỗi "already exists", hoặc tệ hơn, tạo hai cơ sở dữ liệu trên cloud.

Cách viết: tên con **suy ra được** từ tên cha (không ngẫu nhiên); **server-side apply** thay cho create/update; so trước khi gọi ra ngoài; ghi định danh của thứ ngoài vào `status`/annotation *trước hoặc bằng* một khóa chống trùng.

Bẫy nằm sâu hơn: **bộ đệm trễ**. Vừa tạo xong, đọc informer có thể chưa thấy. Tên suy ra được + apply làm cho việc "tạo lại" vô hại.

### 3.5 ownerReference và finalizer
**ownerReference:** con trỏ tới cha; xóa cha → bộ dọn rác xóa con. Chỉ trong *cùng namespace* (hoặc cha cấp cluster).

**Finalizer:** với thứ ngoài cluster (bucket S3, bản ghi DNS). Đối tượng bị xóa chỉ được đánh dấu `deletionTimestamp`; controller dọn xong mới gỡ finalizer. Controller chết hoặc bị gỡ *trước* → đối tượng kẹt `Terminating` mãi, kéo cả namespace kẹt theo.

### 3.6 Status
Trả lời được "sao chưa chạy?" bằng một lệnh `kubectl describe`:
```yaml
status:
  observedGeneration: 4            # status này nói về bản spec nào
  conditions:
    - { type: Ready, status: "False", reason: ImagePullFailed, message: "không kéo được ghcr.io/acme/orders:1.9" }
```
Thiếu `observedGeneration`: người dùng vừa sửa spec, đọc `Ready=True` *của bản cũ* và tưởng đã xong.

### 3.7 Công cụ
| | Ngôn ngữ | Ghi chú |
| :--- | :--- | :--- |
| kubebuilder / Operator SDK | Go | chuẩn mực, tài liệu nhiều nhất |
| **Java Operator SDK** (JOSDK) | Java | hợp đội Java; sinh CRD từ class; tốn RAM hơn (native image giảm được) |
| kro, Crossplane Composition | YAML | gộp nhiều tài nguyên thành một API mà *không viết mã* |

Thử hàng cuối trước khi viết operator chỉ để gộp YAML.

## 4. Code minh họa

### 4.1 Sai
```java
if (event.isCreate()) {                                    // bỏ lỡ sự kiện là mất luôn
    client.resource(deployment("app-" + UUID.randomUUID())).create();     // gọi lại = thêm một cái nữa
}
```

### 4.2 Đúng: JOSDK v5
Theo tài liệu JOSDK 5.x; chưa biên dịch.
```java
@Group("platform.acme.dev")
@Version("v1alpha1")
public class App extends CustomResource<AppSpec, AppStatus> implements Namespaced {
}

public record AppSpec(@Required String image, @Min(1) @Max(20) int replicas, @Default("8080") int port) {
}

public class AppStatus {
    private Long observedGeneration;
    private int readyReplicas;
    // getter/setter
}
```
```java
@ControllerConfiguration
public class AppReconciler implements Reconciler<App> {
    private static final String MANAGED_BY = "app.kubernetes.io/managed-by=app-operator";

    @Override
    public List<EventSource<?, App>> prepareEventSources(EventSourceContext<App> context) {
        var deployments = InformerEventSourceConfiguration.from(Deployment.class, App.class)
                .withLabelSelector(MANAGED_BY)
                .build();
        return List.of(new InformerEventSource<>(deployments));
    }

    @Override
    public UpdateControl<App> reconcile(App app, Context<App> context) {
        KubernetesClient client = context.getClient();
        client.resource(AppResources.deployment(app)).forceConflicts().serverSideApply();     // tên = tên App
        client.resource(AppResources.service(app)).forceConflicts().serverSideApply();

        int ready = context.getSecondaryResource(Deployment.class)
                .map(deployment -> deployment.getStatus())
                .map(status -> status.getReadyReplicas())
                .orElse(0);
        AppStatus status = new AppStatus();
        status.setObservedGeneration(app.getMetadata().getGeneration());
        status.setReadyReplicas(ready);
        app.setStatus(status);
        return UpdateControl.patchStatus(app);
    }
}
```
`AppResources.deployment(app)` là hàm thuần `App → Deployment`: dựng object, gắn nhãn và `addOwnerReference(app)`. Vì là hàm thuần nên test không cần cluster.

Khởi động:
```java
Operator operator = new Operator();
operator.register(new AppReconciler());
operator.start();
```

Người dùng chỉ viết:
```yaml
apiVersion: platform.acme.dev/v1alpha1
kind: App
metadata: { name: orders, namespace: shop }
spec: { image: "ghcr.io/acme/orders:1.4.2", replicas: 3 }
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Spec 3 trường | đội app không cần học 7 loại tài nguyên | API nhỏ dễ giữ tương thích |
| Server-side apply | sửa tay bị kéo về chuẩn | idempotent, có chủ của từng trường |
| Watch Deployment con | xóa nhầm tự phục hồi | sự kiện của con → reconcile cha |

### 4.3 Legacy corner
Một script `provision.sh` chạy tay hai năm nay là *bản đặc tả* tốt cho reconcile: mỗi bước thành "có chưa? chưa thì tạo". Thường chỉ cần làm script idempotent và chạy mỗi 5 phút bằng CronJob là được 70% lợi ích, không cần CRD.

## 5. Quan sát & đo đạc
- Số lần reconcile/phút khi *không ai đụng gì*: phải gần 0. Cao = tự kích mình.
- Tỉ lệ lỗi, độ sâu hàng đợi, thời gian từ đổi spec tới `Ready`.
- Test: hàm thuần bằng unit test; vòng lặp bằng API server thật thu gọn (envtest/kind). Ca bắt buộc: gọi reconcile *hai lần* → không đổi gì ở lần hai.

## 6. Trade-offs & khi nào KHÔNG dùng
Operator là *phần mềm production* có quyền rộng: phải trực, nâng cấp, chuyển phiên bản CRD. Đáng khi: có kiến thức vận hành liên tục (sao lưu, failover, nâng cấp có thứ tự), hoặc API nền tảng cho nhiều đội.

Không đáng khi: chỉ tạo YAML một lần → Helm ([CTR-15](../15-helm/README.md)) hoặc kro; dưới ~5 đội dùng; đã có operator tốt (CloudNativePG, Strimzi, cert-manager).

## 7. Cạm bẫy production
1. **Vòng lặp tự kích:** ghi vào spec/annotation mỗi lần, hoặc ghi thời gian hiện tại vào status.
2. **Giằng với HPA** ở `replicas`: có HPA thì đừng apply trường đó.
3. **Gỡ operator trước khi xóa CR** → finalizer kẹt.
4. **Xóa CRD = xóa mọi CR** của nó, và mọi con theo ownerReference.
5. **Đổi schema CRD không tương thích** → cần phiên bản mới + webhook chuyển đổi.
6. **ClusterRole `*`** cho operator.
7. **Hai bản operator không có leader election.**

## 8. Liên hệ thực tế công việc
- Việc vận hành nào ở chỗ bạn lặp lại, có quy tắc rõ, và cần làm *liên tục* chứ không một lần?

## 9. Self-check — Explain-back
1. CRD không có controller thì sao?
2. Level-triggered và edge-triggered khác nhau thế nào khi mất một sự kiện?
3. Năm lý do reconcile bị gọi lại?
4. ownerReference và finalizer: khi nào dùng cái nào?
5. `observedGeneration` tránh hiểu nhầm gì?

## 10. Cheatsheet 1 trang
- Đọc mong muốn → đọc thực tế → apply → ghi status.
- Tên suy ra được + server-side apply = idempotent.
- Con: ownerReference. Ngoài cluster: finalizer.
- Đứng yên thì reconcile ≈ 0.
- Trước khi viết: Helm, kro, operator có sẵn?

## 11. Tài liệu tham khảo
- Kubernetes: [Custom resources](https://kubernetes.io/docs/concepts/extend-kubernetes/api-extension/custom-resources/) · [Controllers](https://kubernetes.io/docs/concepts/architecture/controller/) · [Operator pattern](https://kubernetes.io/docs/concepts/extend-kubernetes/operator/) · [Finalizers](https://kubernetes.io/docs/concepts/overview/working-with-objects/finalizers/).
- [Java Operator SDK](https://javaoperatorsdk.io/docs/) · [Kubebuilder book](https://book.kubebuilder.io/) · [kro](https://kro.run/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
