---
id: CICD-09
title: "Automated rollback"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-09 · Automated rollback

> **TL;DR** — Phần lớn thời gian phục hồi không nằm ở thao tác quay lại mà ở *phát hiện* và *dám quyết định*. Tự động hóa cắt đúng hai phần đó.
> - Quyết định dựa trên thứ người dùng cảm thấy: tỉ lệ lỗi, latency, tỉ lệ giao dịch thành công. Không dựa trên CPU.
> - So với **baseline cùng thời điểm**, không chỉ với ngưỡng cố định.
> - "Không có dữ liệu" phải là *không đạt*, không phải *đạt*.
> - Rollback trước, điều tra sau; trừ khi dữ liệu đã đi quá điểm quay lại.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-08](../08-feature-flags/README.md) |

**Phạm vi bắt buộc**
- health check, error rate, SLO làm tiêu chí
- analysis template
- rollback vs roll-forward

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Rollback tự động dựa vào metric nào? → §3.2
- Khi nào roll-forward tốt hơn rollback? → §3.4

**Ý tưởng lab / demo**
- Deploy bản lỗi có chủ đích, rollback tự động theo error rate

**Tài liệu gốc gợi ý**
- Continuous Delivery (Humble, Farley)
- GitHub Actions docs
- Jenkins docs
- Argo CD docs
- DORA research (dora.dev)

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | chọn được metric và ngưỡng, nói được mỗi cái bỏ sót gì |
| 2 (45') | §3.4–§6 | E4, E5 | trả lời được rollback hay sửa tiếp cho 5 tình huống |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | thấy tận mắt đánh đổi giữa phát hiện nhanh và báo nhầm |

**Hướng tiếp cận:** xem lại ba sự cố do deploy gần nhất. Với mỗi cái ghi: lúc lỗi bắt đầu, lúc biết, lúc quyết định, lúc xong. Khoảng dài nhất là thứ đáng tự động hóa.

## 1. Vấn đề: tại sao phải biết cái này?

17:02 deploy. 17:04 lỗi bắt đầu. 17:21 có người báo. 17:21–17:48 bàn trong chat: "có phải do bản mới không?". 17:50 bấm quay lại, 17:53 xong. 49 phút sự cố, 3 phút là thao tác.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** cầu dao điện. Nó không biết thiết bị nào hỏng và không cần biết: dòng vượt ngưỡng thì ngắt. Người ta tìm nguyên nhân khi nhà đã an toàn.

```mermaid
flowchart LR
    D["deploy v2"] --> C["canary 10%"]
    C --> M{"mỗi 30 giây:<br/>đủ request?"}
    M -->|chưa| W["chờ / hết hạn → không đạt"]
    M -->|đủ| Q{"lỗi v2 > lỗi v1 + δ<br/>hoặc p99 > 1,3×?"}
    Q -->|"không, đủ số lần đạt"| P["thăng cấp"]
    Q -->|"có, N lần"| R["traffic về v1<br/>đóng băng deploy, gọi người"]
```
**Chỗ ẩn dụ không còn đúng:** cầu dao ngắt thì mạch trở lại như cũ. Rollback mã không đưa *dữ liệu* trở lại.

## 3. Cơ chế bên trong

### 3.1 Phân tích thời gian phục hồi
```text
MTTR = phát hiện + quyết định + thực hiện + xác nhận
```
Tự động rollback đưa "phát hiện + quyết định" từ chục phút về 1–3 phút. Điều kiện: "thực hiện" phải nhanh và chắc, tức là image cũ còn, schema tương thích, và đã *diễn tập*.

### 3.2 Rollback tự động dựa vào metric nào?
**Dùng:**

| Metric | Bắt được | Lưu ý |
| :--- | :--- | :--- |
| Tỉ lệ 5xx, từ LB hoặc client | lỗi rõ | loại health check; tách theo phiên bản |
| p95/p99 latency | chậm đi | JVM chưa nóng: bỏ 2–3 phút đầu |
| Tỉ lệ giao dịch thành công | sai nghiệp vụ mà HTTP 200 | mạnh nhất, ít mẫu nhất |
| Restart, OOMKilled | chết lặp | tín hiệu sớm |
| Tốc độ đốt error budget | mức nghiêm trọng thật | [OBS-07](../../observability-sre/07-sli-slo-error-budget/README.md) |

**Không dùng làm tiêu chí tự động:** CPU, bộ nhớ, số log ERROR, lỗi 4xx nói chung. CPU tăng 20% có thể vì bản mới làm nhiều việc có ích hơn. 4xx tăng có thể do bot. Chúng là gợi ý điều tra.

Phép thử cho mỗi metric: *nếu chỉ số này xấu mà rollback, có chắc người dùng được lợi không?*

### 3.3 Ngưỡng và quy tắc
**Tuyệt đối** ("lỗi < 1%"): đơn giản, nhưng hôm đối tác thanh toán hỏng, cả v1 lẫn v2 đều 5%, và bạn quay lại một bản vô tội. **Tương đối** ("v2 không tệ hơn v1 quá 1 điểm"): miễn nhiễm với nguyên nhân chung. Dùng cả hai: tương đối để quy trách nhiệm, tuyệt đối làm lưới cuối.

**Số lần liên tiếp:** một mẫu xấu có thể là nhiễu. Đòi 3 trên 5 lần đo xấu, chu kỳ 30 giây: trễ thêm ~1 phút, giảm mạnh báo nhầm. Đây là đánh đổi bạn sẽ đo trong lab.

**Số mẫu tối thiểu:** 10 request, 1 lỗi là "10%". Dưới ngưỡng mẫu thì chưa kết luận; hết thời gian chờ mà vẫn chưa đủ thì *không đạt*.

**Không có dữ liệu:** truy vấn trả rỗng, NaN, Prometheus chết → không đạt. Hệ coi rỗng là "0 lỗi" sẽ thăng cấp một bản chết.

### 3.4 Khi nào roll-forward tốt hơn rollback?
Mặc định là **rollback**: nhanh, đã biết trạng thái đích, không cần hiểu nguyên nhân. Sửa tiếp (roll-forward) khi:

1. **Dữ liệu đã đi quá điểm quay lại:** v2 đã ghi dạng mà v1 không đọc được, migration đã xóa cột.
2. **Bản cũ còn tệ hơn:** v2 mang bản vá bảo mật đang bị khai thác.
3. **Lỗi đã có từ trước,** v2 chỉ làm lộ ra; quay lại không giúp gì.
4. **Đã tắt được bằng flag** ([CICD-08](../08-feature-flags/README.md)): nhanh hơn cả hai.
5. **Bên ngoài đã đổi theo:** đối tác đã chuyển sang API mới.

Bẫy tâm lý: "chỉ một dòng, sửa nhanh thôi". Bản sửa vội chưa qua review, pipeline 12 phút, và thường sai lần đầu. Quy tắc: *rollback trước, viết bản sửa trong lúc hệ đã yên*. Muốn sửa tiếp thì phải nói được vì sao rollback *không thể*.

### 3.5 Rollback những gì?
Mã: đổi image. Cấu hình: phải nằm cùng phiên bản với mã, nếu không mã cũ gặp cấu hình mới. Schema: **không** rollback tự động; nhờ expand–contract, mã cũ chạy được với schema mới ([CICD-10](../10-db-migration-expand-contract/README.md)). Message đã phát, email đã gửi: không quay lại được, cần bù trừ.

GitOps: rollback bằng `git revert`; nếu quay lại bằng `kubectl` thì Argo CD sẽ kéo về bản trong git ([CICD-11](../11-gitops-argocd/README.md)).

### 3.6 Sau khi rollback
Đóng băng deploy cho service đó, nếu không pipeline kế tiếp đưa đúng bản lỗi lên lại. Giữ lại một pod lỗi (rút khỏi traffic) hoặc heap dump, log. Mở ticket kèm liên kết dashboard đúng khoảng thời gian.

## 4. Code minh họa

### 4.1 Sai
```yaml
- run: ./deploy.sh v2
- run: sleep 30 && curl -f https://orders.example.com/health || ./rollback.sh
```
Health xanh không nói gì về nghiệp vụ; 30 giây chưa đủ; `./rollback.sh` chưa ai chạy thử bao giờ.

### 4.2 Argo Rollouts AnalysisTemplate
```yaml
apiVersion: argoproj.io/v1alpha1
kind: AnalysisTemplate
metadata: { name: error-rate }
spec:
  args: [{ name: canary-hash }, { name: stable-hash }]
  metrics:
    - name: enough-traffic
      initialDelay: 3m
      count: 1
      successCondition: len(result) > 0 && result[0] >= 500
      provider:
        prometheus:
          address: http://prometheus.monitoring:9090
          query: sum(increase(http_server_requests_seconds_count{pod_hash="{{args.canary-hash}}",uri!~"/actuator.*"}[3m]))
    - name: error-rate-delta
      initialDelay: 3m
      interval: 30s
      count: 10
      failureLimit: 2                       # lần xấu thứ 3 thì hỏng
      successCondition: len(result) > 0 && result[0] <= 0.01
      provider:
        prometheus:
          address: http://prometheus.monitoring:9090
          query: |
            (sum(rate(http_server_requests_seconds_count{pod_hash="{{args.canary-hash}}",status=~"5.."}[2m])) or vector(0))
              / sum(rate(http_server_requests_seconds_count{pod_hash="{{args.canary-hash}}"}[2m]))
            -
            (sum(rate(http_server_requests_seconds_count{pod_hash="{{args.stable-hash}}",status=~"5.."}[2m])) or vector(0))
              / sum(rate(http_server_requests_seconds_count{pod_hash="{{args.stable-hash}}"}[2m]))
```
`or vector(0)`: chưa có lỗi 5xx nào thì chuỗi không tồn tại, phép chia ra rỗng. Chỉ thêm vào *tử số*; thêm vào mẫu số sẽ che trường hợp không có traffic. Nhãn `pod_hash` phải được gắn khi scrape từ nhãn `rollouts-pod-template-hash` của pod.

### 4.3 Không có K8s: bộ phán quyết thuần Java
```java
public record Sample(long requests, long errors) {
    double errorRate() { return requests == 0 ? Double.NaN : (double) errors / requests; }
}
public enum Verdict { PASS, FAIL, WAIT }

public final class CanaryJudge {
    private final long minRequests;
    private final double maxDelta;
    private final int failureLimit;
    private int failures;

    public CanaryJudge(long minRequests, double maxDelta, int failureLimit) {
        this.minRequests = minRequests;
        this.maxDelta = maxDelta;
        this.failureLimit = failureLimit;
    }

    /** Gọi mỗi chu kỳ. WAIT quá hạn thì bên gọi phải coi là FAIL. */
    public Verdict judge(Sample stable, Sample canary) {
        if (canary.requests() < minRequests || stable.requests() < minRequests) return Verdict.WAIT;
        if (canary.errorRate() - stable.errorRate() > maxDelta) failures++;
        return failures > failureLimit ? Verdict.FAIL : Verdict.PASS;
    }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| So với stable cùng lúc | không đổ lỗi cho bản mới khi đối tác hỏng | nguyên nhân chung triệt tiêu |
| Cần 3 lần xấu | không hủy bản tốt vì một phút nhiễu | giảm báo nhầm |
| Thiếu dữ liệu = chờ, rồi hỏng | bản chết không được thăng cấp | không suy từ "không thấy lỗi" |

### 4.4 Legacy corner
Hai máy JBoss sau LB, không có K8s: script deploy máy A, chờ 10 phút, đếm dòng 5xx trong access log của A và B, lệch quá thì copy lại EAR cũ. Giữ 5 EAR gần nhất ngay trên máy. Nửa ngày viết script này có thể đáng giá hơn cả một platform.

## 5. Quan sát & đo đạc
- Tỉ lệ rollback; trong đó bao nhiêu *oan*. Oan quá nhiều thì người ta tắt cơ chế.
- Số bản lỗi lọt qua cổng.
- Thời gian từ deploy tới rollback.
- Diễn tập mỗi quý: cố ý deploy bản lỗi.

## 6. Trade-offs & khi nào KHÔNG dùng
Nhạy hơn: phát hiện nhanh, báo nhầm nhiều. Chậm hơn: ngược lại. Không có điểm hoàn hảo, chỉ có điểm hợp với giá của mỗi loại sai.

Không tự động khi: quá ít traffic; service có trạng thái mà quay lại có thể mất dữ liệu; metric chưa đáng tin. Khi đó: tự động *phát hiện và gọi người*, kèm nút quay lại.

## 7. Cạm bẫy production
1. **Rỗng = 0 lỗi** (§3.3).
2. **Cảnh báo trên lỗi tổng** → canary 5% chìm.
3. **Rollback qua lại:** hai hệ tự động giằng nhau (Argo CD và script).
4. **Image cũ đã bị dọn** khỏi registry.
5. **Rollback lần đầu tiên là trong sự cố thật.**
6. **Lỗi chậm:** rò bộ nhớ lộ sau 6 giờ, khi cửa sổ phân tích đã đóng. Vẫn cần cảnh báo thường trực.

## 8. Liên hệ thực tế công việc
- Bấm giờ: quay lại bản trước ở chỗ bạn mất mấy phút, ai có quyền làm, lần cuối làm là khi nào?

## 9. Self-check — Explain-back
1. Bốn thành phần của thời gian phục hồi; tự động hóa cắt phần nào?
2. Vì sao không dùng CPU?
3. Ngưỡng tương đối tốt hơn tuyệt đối khi nào?
4. Ba trường hợp nên sửa tiếp thay vì quay lại?
5. Vì sao phải đóng băng deploy sau rollback?

## 10. Cheatsheet 1 trang
- Lỗi, latency, giao dịch; so với stable cùng lúc.
- Tối thiểu 500 request; 3 lần xấu; rỗng = hỏng.
- Rollback mã, không rollback schema.
- Rollback trước, hiểu sau. Diễn tập hằng quý.

## 11. Tài liệu tham khảo
- [Argo Rollouts: Analysis](https://argo-rollouts.readthedocs.io/en/stable/features/analysis/) · Google SRE Workbook, [Canarying Releases](https://sre.google/workbook/canarying-releases/).
- AWS Builders' Library, [Ensuring rollback safety during deployments](https://aws.amazon.com/builders-library/ensuring-rollback-safety-during-deployments/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-10](../10-db-migration-expand-contract/README.md)
