# Observability & Site Reliability Engineering (SRE)

Khu vực nghiên cứu và triển khai giám sát hệ thống, đo lường độ tin cậy và tracing phân tán.

---

## 🎯 Nội dung trọng tâm

1. **Ba trụ cột Observability (Three Pillars)**:
   * **Metrics**: Định lượng trạng thái hệ thống theo thời gian (Prometheus, Grafana).
   * **Logs**: Ghi nhận sự kiện chi tiết (Loki, Promtail, ELK stack).
   * **Traces**: Theo dõi hành trình request xuyên qua các microservices (OpenTelemetry, Jaeger, Tempo).

2. **Khung phương pháp đo lường**:
   * **USE Method** (Utilization, Saturation, Errors) cho tài nguyên hạ tầng.
   * **RED Method** (Rate, Errors, Duration) cho service/API endpoints.
   * **Google 4 Golden Signals**: Latency, Traffic, Errors, Saturation.

3. **SRE Practices**:
   * Định nghĩa SLI (Service Level Indicator), SLO (Service Level Objective), SLA (Service Level Agreement).
   * Error Budgets và quy trình đưa ra quyết định release.
   * Alertmanager rules thiết kế đúng mức độ ưu tiên (chống alert fatigue).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** biết hệ hỏng trước khi khách gọi, tìm nguyên nhân bằng dữ liệu, và thống nhất với nghiệp vụ "đủ tốt" là bao nhiêu.

### Bản đồ
```mermaid
flowchart LR
    M["Metrics: có chuyện gì?"] --> T["Traces: ở đâu?"] --> L["Logs: vì sao?"]
    M --> S["SLI → SLO → error budget"] --> A["Alert theo burn rate"]
    A --> R["Runbook, on-call"] --> I["Sự cố"] --> P["Post-mortem"]
    P --> C["Chaos, game day"] --> S
```
Bắt đầu từ **người dùng**, không từ CPU. CPU 90% mà mọi request vẫn nhanh thì không ai cần dậy lúc 3 giờ sáng.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| SLI, SLO, SLA | số đo; mục tiêu nội bộ; cam kết có phạt | SLO phải chặt hơn SLA |
| Error budget | phần được phép hỏng: 99,9% ≈ 43 phút/tháng | là thứ để *tiêu* cho thay đổi |
| Cardinality | số chuỗi thời gian = tích các giá trị nhãn | đừng bao giờ đặt `user_id` làm nhãn |
| RED, USE | cho dịch vụ: rate, errors, duration; cho tài nguyên: utilization, saturation, errors | |
| Burn rate | tốc độ tiêu ngân sách lỗi | thay cho ngưỡng cố định |

### Thứ tự học
1. **Nhìn thấy:** [OBS-01](./01-three-pillars/README.md) → [OBS-02](./02-prometheus-promql/README.md) → [OBS-03](./03-cardinality/README.md) → [OBS-04](./04-grafana-red-use/README.md) → [OBS-05](./05-structured-logging-loki/README.md) → [OBS-06](./06-opentelemetry-tracing/README.md).
2. **Quyết định:** [OBS-07](./07-sli-slo-error-budget/README.md) → [OBS-08](./08-symptom-based-alerting/README.md) → [OBS-09](./09-runbooks-oncall/README.md).
3. **Học từ hỏng hóc:** [OBS-10](./10-incident-management/README.md) → [OBS-11](./11-chaos-engineering/README.md) → [OBS-12](./12-capacity-planning/README.md).

### Tự thí nghiệm
- Gắn metric vào Project 1, bắn tải, rồi nhờ người khác lén làm hỏng một thứ. Tìm ra chỉ bằng dashboard.
- Với mỗi alert đang có, hỏi: "nhận được lúc 3 giờ sáng thì tôi *làm gì*?". Không có câu trả lời thì xóa hoặc hạ xuống ticket.

### Kiểm tra cả chủ đề
<details><summary>p99 tăng gấp ba, không có lỗi nào. Đi tìm thế nào?</summary>

Metric: mọi endpoint hay một? Từ lúc nào, có trùng lần deploy? → Trace của request chậm: khúc nào dài ra? → Khúc đó là DB, dịch vụ ngoài hay *khoảng trống* (chờ thread, chờ connection, GC)? → Log theo `traceId` để thấy lý do. Luôn hỏi "điều gì vừa thay đổi?".
</details>
<details><summary>Vì sao không đặt SLO 100%?</summary>

Mạng và điện thoại của người dùng đã kém hơn thế, nên họ không nhận ra. 100% nghĩa là không được thay đổi gì. Mỗi số 9 thêm vào đắt hơn nhiều lần số trước.
</details>

**Bẫy khi học:** dựng 20 dashboard. Một dashboard RED cho mỗi service và ba alert đúng có ích hơn.
**Đọc thêm:** [Google SRE Books](https://sre.google/books/) (miễn phí), trước hết là chương về SLO và post-mortem.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| OBS-01 | [Observability vs Monitoring & 3 trụ cột](01-three-pillars/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-02 | [Prometheus: pull model & PromQL](02-prometheus-promql/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-03 | [Cardinality & chi phí metric](03-cardinality/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-04 | [Grafana dashboards: RED & USE](04-grafana-red-use/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-05 | [Structured logging & Loki](05-structured-logging-loki/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-06 | [Distributed tracing với OpenTelemetry](06-opentelemetry-tracing/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-07 | [SLI, SLO, SLA & Error budget](07-sli-slo-error-budget/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-08 | [Alerting theo triệu chứng & burn rate](08-symptom-based-alerting/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-09 | [Runbook & on-call](09-runbooks-oncall/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-10 | [Incident management & blameless post-mortem](10-incident-management/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-11 | [Chaos engineering & game day](11-chaos-engineering/README.md) | Năm 2 · Q4 | ✍️ |
| OBS-12 | [Capacity planning & load test quy mô lớn](12-capacity-planning/README.md) | Năm 2 · Q4 | ✍️ |

**Tài liệu gốc của chủ đề:** Site Reliability Engineering & SRE Workbook (sre.google) · Observability Engineering · Prometheus docs · OpenTelemetry docs

<!-- CURRICULUM:END -->
