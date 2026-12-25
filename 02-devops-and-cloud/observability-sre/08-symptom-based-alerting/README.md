---
id: OBS-08
title: "Alerting theo triệu chứng & burn rate"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-08 · Alerting theo triệu chứng & burn rate

> **TL;DR** — Đánh thức người khi *khách đang đau* và *con người làm được gì đó ngay*. Mọi thứ khác là ticket hoặc dashboard.
> - Triệu chứng (tỉ lệ lỗi, chậm) ít và bền. Nguyên nhân (CPU, RAM) thì vô số, và thường vô hại.
> - Cảnh báo theo **burn rate**: nhanh khi cháy lớn, chậm rãi khi cháy nhỏ.
> - **Hai cửa sổ**: dài để chắc là thật, ngắn để tự tắt khi đã hết.
> - Mỗi cảnh báo phải có chủ, mức độ, runbook. Kêu mà không ai làm gì hai lần liền → sửa hoặc xóa.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-07](../07-sli-slo-error-budget/README.md) |

**Phạm vi bắt buộc**
- alert theo triệu chứng không theo nguyên nhân
- multi-window multi-burn-rate
- Alertmanager routing, inhibition
- alert fatigue

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Alert CPU > 80% có tốt không? → §3.1
- Multi-window burn rate giảm false positive thế nào? → §3.3

**Ý tưởng lab / demo**
- Alert burn rate cho SLO, thử kích hoạt

**Tài liệu gốc gợi ý**
- Site Reliability Engineering & SRE Workbook (sre.google)
- Observability Engineering
- Prometheus docs
- OpenTelemetry docs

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
| 1 (45') | §1–§3.2 | E1, E2, E3 | phân loại 10 cảnh báo: đánh thức, ticket, xóa |
| 2 (45') | §3.3–§6 | E4, E5 | tự suy ra được con số 14,4 |
| 3 (75') | §7–§10 | [lab/](./lab/README.md), E6–E8 | kích hoạt cháy nhanh và cháy chậm, mỗi loại đúng một cảnh báo |

**Hướng tiếp cận:** đừng bắt đầu bằng viết luật mới. Xuất danh sách cảnh báo 30 ngày qua, đánh dấu cái nào *dẫn tới hành động*. Thường dưới 20%.

## 1. Vấn đề: tại sao phải biết cái này?

Một tuần trực: 214 cảnh báo, 9 cái cần làm gì đó. Đến thứ Năm người trực tắt chuông. Tối thứ Năm, cảnh báo thật nằm giữa 30 cái "CPU > 80%". Ba tiếng sau khách gọi.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** chuông báo cháy. Nó kêu vì *khói*, không vì "bếp đang bật". Chuông kêu mỗi lần nướng bánh thì người ta tháo pin, và đó là lúc nguy hiểm nhất.

```mermaid
flowchart TD
    A{"khách bị ảnh hưởng<br/>hoặc chắc chắn sắp bị?"} -->|không| D["dashboard / báo cáo"]
    A -->|có| B{"cần làm NGAY?"}
    B -->|"không, trong vài ngày"| T["ticket, giờ hành chính"]
    B -->|có| C{"con người làm được gì?"}
    C -->|không| AU["tự động hóa, hoặc bỏ"]
    C -->|có| P["📟 đánh thức + runbook"]
```
**Chỗ ẩn dụ không còn đúng:** cháy thì chỉ có hai trạng thái. Hệ thống luôn "hơi cháy" một chút; câu hỏi là *cháy nhanh cỡ nào so với ngân sách*.

## 3. Cơ chế bên trong

### 3.1 Alert CPU > 80% có tốt không?
**Không, nếu nó đánh thức người.**
- CPU 90% mà latency tốt là bạn đang dùng tiền *hiệu quả*.
- Nó báo khi không hỏng (batch đêm), và im khi hỏng (chờ DB, CPU 5%).
- Người bị đánh thức không biết làm gì ngoài nhìn.

Khách đau vì *lỗi và chậm*. Cảnh báo hai thứ đó bắt được *mọi* nguyên nhân, kể cả nguyên nhân chưa ai nghĩ ra. CPU để ở dashboard cho bước điều tra.

Ngoại lệ hợp lý của cảnh báo theo nguyên nhân: thứ **chắc chắn sẽ hỏng và cần thời gian để xử lý**: đĩa đầy trong 24 giờ, chứng chỉ hết hạn trong 14 ngày, consumer lag tăng đều, backup đêm qua không chạy. Phần lớn là ticket.

### 3.2 Ngưỡng cố định sai ở đâu?
"Tỉ lệ lỗi > 1% trong 5 phút": với SLO 99,9%, 0,9% lỗi kéo dài cả tuần thì *không báo gì* mà đã tiêu sạch ngân sách từ ngày thứ ba. Còn đỉnh 2% trong 5 phút lúc 3 giờ sáng (4 request lỗi) thì đánh thức người.

**Burn rate** ([OBS-07 §3.6](../07-sli-slo-error-budget/README.md)) chữa cả hai: hỏi "với tốc độ này bao lâu thì hết ngân sách?".

### 3.3 Multi-window burn rate giảm false positive thế nào?
**Nhiều tốc độ:** cháy nhanh thì báo ngay, cháy chậm thì mở ticket.

| Mức | Burn | Cửa sổ dài | Cửa sổ ngắn | Ngân sách đã tiêu lúc báo (30 ngày) |
| :--- | ---: | :--- | :--- | ---: |
| 📟 trang | 14,4 | 1 giờ | 5 phút | 2% |
| 📟 trang | 6 | 6 giờ | 30 phút | 5% |
| 🎫 ticket | 3 | 1 ngày | 2 giờ | 10% |
| 🎫 ticket | 1 | 3 ngày | 6 giờ | 10% |

Số 14,4 từ đâu? Tiêu 2% của 720 giờ (30 ngày) trong 1 giờ: `0,02 × 720 ÷ 1 = 14,4`.

**Hai cửa sổ, cả hai phải vượt:**
- Chỉ cửa sổ dài (1 giờ): báo đúng, nhưng sau khi đã sửa xong, trung bình 1 giờ vẫn cao → chuông kêu thêm gần một tiếng.
- Chỉ cửa sổ ngắn (5 phút): một đỉnh nhỏ cũng kêu.
- *Và* cả hai: dài xác nhận "đủ nghiêm trọng", ngắn xác nhận "đang còn xảy ra". Hết lỗi thì tắt trong khoảng 5 phút.

Vì dùng tỉ lệ nên có một lỗ hổng: **lưu lượng thấp**. 3 request, 1 lỗi = 33%. Thêm điều kiện tối thiểu, ví dụ `and sum(rate(...[1h])) > 0.1`, hoặc tạo lưu lượng giả đều đặn.

### 3.4 Alertmanager
Prometheus *quyết định* có cảnh báo; Alertmanager *gửi*.
- **Grouping:** 40 pod cùng lỗi → một tin.
- **Inhibition:** `ClusterDown` đang kêu thì nén mọi cảnh báo của service trong cluster.
- **Silence:** tắt có thời hạn, có lý do, có tên người.
- **Routing:** theo `team` và `severity`: trang tới điện thoại, ticket tới hàng đợi.
- `for: 2m`: điều kiện phải giữ liên tục. Với burn rate thường không cần dài, vì cửa sổ đã lọc.

### 3.5 Alert fatigue
Người trực chịu được ít: Google gợi ý khoảng **2 sự cố mỗi ca**. Đo và cắt:
- **Tỉ lệ hành động** = cảnh báo dẫn tới việc làm / tổng. Dưới 50% là có vấn đề.
- Rà mỗi tuần 15 phút: mỗi cảnh báo đã kêu → *giữ, chỉnh, hạ xuống ticket, xóa*.
- Xóa phải dễ như thêm.

## 4. Code minh họa

### 4.1 Sai
```yaml
- alert: HighCPU
  expr: node_cpu_usage > 80
  labels: { severity: critical }          # ai cũng critical thì không gì critical
  annotations: { summary: "CPU high" }    # rồi sao nữa?
```

### 4.2 Đúng
```yaml
groups:
  - name: orders-slo-alerts
    rules:
      - alert: OrdersErrorBudgetFastBurn
        expr: |
          orders:sli_errors:ratio_rate1h > (14.4 * 0.001)
          and orders:sli_errors:ratio_rate5m > (14.4 * 0.001)
        labels: { severity: page, team: orders }
        annotations:
          summary: "Đặt hàng đang lỗi {{ $value | humanizePercentage }} (1h). Hết ngân sách tháng trong khoảng 2 ngày nếu tiếp tục."
          impact: "Khách không đặt được hàng"
          runbook_url: "https://github.com/acme/runbooks/blob/main/orders-errors.md"
          dashboard: "https://grafana.example/d/red?var-service=orders"
      - alert: OrdersErrorBudgetSlowBurn
        expr: |
          orders:sli_errors:ratio_rate1d > (3 * 0.001)
          and orders:sli_errors:ratio_rate2h > (3 * 0.001)
        labels: { severity: ticket, team: orders }
        annotations: { summary: "Đặt hàng lỗi rải rác, tiêu ngân sách gấp 3 mức cho phép" }
      - alert: OrdersNoTraffic
        expr: absent(http_server_requests_seconds_count{application="orders"}) or sum(rate(http_server_requests_seconds_count{application="orders"}[10m])) == 0
        for: 5m
        labels: { severity: page, team: orders }
        annotations: { summary: "Không có request nào tới orders trong 10 phút" }
```
Cảnh báo cuối bịt lỗ hổng: tỉ lệ lỗi của 0 request là NaN, và NaN *không bao giờ* kêu.

```yaml
# alertmanager.yml
route:
  receiver: tickets
  group_by: [alertname, team]
  group_wait: 30s
  group_interval: 5m
  repeat_interval: 4h
  routes:
    - matchers: ['alertname="Watchdog"']
      receiver: heartbeat
      repeat_interval: 1m
    - matchers: ['severity="page"']
      receiver: oncall
inhibit_rules:
  - source_matchers: ['alertname="ClusterDown"']
    target_matchers: ['severity=~"page|ticket"', 'alertname!="ClusterDown"']
    equal: [cluster]
receivers:
  - name: oncall
    webhook_configs: [{ url: "http://pager-bridge:8080/page" }]
  - name: tickets
    webhook_configs: [{ url: "http://ticket-bridge:8080/create" }]
  - name: heartbeat
    webhook_configs: [{ url: "https://heartbeat.example/ping" }]
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Chỉ hai mức: page, ticket | người trực biết ngay phải dậy hay không | định tuyến rõ ràng |
| Tóm tắt nói *ảnh hưởng* | hiểu trong 5 giây lúc 3 giờ sáng | không cần tra metric |
| Watchdog tới dịch vụ ngoài | biết khi chính hệ cảnh báo chết | im lặng = hỏng |

### 4.3 Legacy corner
Zabbix/Nagios với 1.200 luật theo máy: đừng chuyển từng luật. Dựng 5 cảnh báo triệu chứng cho 5 hành trình chính từ access log, chạy song song một tháng, so xem luật cũ nào từng bắt được thứ mà 5 cái kia bỏ sót. Giữ chừng đó.

## 5. Quan sát & đo đạc
Cảnh báo mỗi ca; % ngoài giờ; % có hành động; MTTA (thời gian nhận); số sự cố do *khách* báo trước (mục tiêu 0). Kiểm luật bằng `promtool test rules`: cho chuỗi giả, khẳng định lúc nào kêu, lúc nào tắt.

## 6. Trade-offs & khi nào KHÔNG dùng
Burn rate cần SLO và lưu lượng đủ. Chưa có: một ngưỡng tỉ lệ lỗi đơn giản + kiểm tra từ bên ngoài mỗi phút là khởi đầu tốt. Đừng dựng đủ bốn mức cho 20 service trong tuần đầu; bắt đầu với cặp nhanh (1h/5m) và chậm (1d/2h).

## 7. Cạm bẫy production
1. **Chuỗi biến mất → không kêu.** Luôn có `absent` hoặc phép kiểm "không có traffic".
2. **Cảnh báo cho từng pod** thay vì cho service.
3. **`for: 15m`** cộng cửa sổ dài → biết trễ nửa giờ.
4. **Silence không hạn.**
5. **Alertmanager chung cluster với thứ nó canh.**
6. **Sao chép cảnh báo từ internet** với ngưỡng của người khác.

## 8. Liên hệ thực tế công việc
- Ba cảnh báo kêu nhiều nhất tháng qua: lần gần nhất ai đó làm gì với chúng là khi nào?

## 9. Self-check — Explain-back
1. Ba câu hỏi để quyết định đánh thức?
2. Vì sao CPU không phải cảnh báo tốt, và ngoại lệ nào của cảnh báo nguyên nhân là hợp lý?
3. Suy ra 14,4 và 6.
4. Cửa sổ ngắn để làm gì?
5. Vì sao "không có traffic" cần luật riêng?

## 10. Cheatsheet 1 trang
- Đau + ngay + làm được = page.
- 14,4 (1h & 5m) · 6 (6h & 30m) · 3 (1d & 2h) · 1 (3d & 6h).
- `burn = %ngân sách × 720h ÷ cửa sổ`.
- Nhóm, nén, im có hạn, watchdog.
- Rà hằng tuần, xóa thoải mái.

## 11. Tài liệu tham khảo
- Google *SRE Workbook*: [Alerting on SLOs](https://sre.google/workbook/alerting-on-slos/) · Rob Ewaschuk, [My philosophy on alerting](https://docs.google.com/document/d/199PqyG3UsyXlwieHaqbGiWVa8eMWi8zzAn0YfcApr8Q/).
- Prometheus: [Alerting rules](https://prometheus.io/docs/prometheus/latest/configuration/alerting_rules/) · [Alertmanager](https://prometheus.io/docs/alerting/latest/alertmanager/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-09](../09-runbooks-oncall/README.md)
