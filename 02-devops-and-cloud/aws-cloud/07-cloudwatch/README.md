---
id: AWS-07
title: "CloudWatch: metrics, logs, alarms"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-07 · CloudWatch: metrics, logs, alarms

> **TL;DR** — CloudWatch gồm ba thứ: **metrics** (số theo thời gian), **logs** (chữ), **alarms** (so số với ngưỡng rồi báo).
> - Mỗi tổ hợp *namespace + tên + dimension* là một metric riêng, tính tiền riêng. `userId` làm dimension là tự phá sản.
> - Alarm độ trễ theo **percentile**, không theo trung bình.
> - Tiền log nằm ở **nạp vào** (ingest), không phải lưu trữ. Và mặc định log được giữ *mãi mãi*.
> - Chọn cách xử lý khi thiếu dữ liệu cho từng alarm: im lặng đôi khi là lúc hệ chết.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-06](../06-alb-route53/README.md) |

**Phạm vi bắt buộc**
- metric, namespace, dimension
- log groups & insights
- alarm
- agent

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Alarm theo trung bình hay percentile? → §3.3
- Chi phí log CloudWatch tăng vì đâu? → §3.5

**Ý tưởng lab / demo**
- Alarm p99 latency của ALB

**Tài liệu gốc gợi ý**
- AWS Well-Architected Framework
- AWS docs
- AWS Skill Builder
- Adrian Cantrill courses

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
| 1 (60') | §1–§3.3 | E1, E2 | giải thích được alarm "3 trong 5 điểm" |
| 2 (60') | §3.4–§4 | E3, E4 | viết được 5 câu Logs Insights và ước tính tiền log |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | có alarm p99 kêu đúng khi bạn làm chậm app |

**Hướng tiếp cận:** đi ngược từ câu hỏi "lúc nào cần đánh thức người?". Viết 3 alarm trước, rồi mới quyết cần metric và log nào. Lý thuyết chung ở chủ đề [Observability](../../observability-sre/README.md); bài này là cách làm của AWS.

## 1. Vấn đề: tại sao phải biết cái này?

Bảng điều khiển: độ trễ trung bình 180 ms, xanh. 2% khách chờ 9 giây và bỏ giỏ hàng. Trung bình giấu họ. Cùng lúc hóa đơn CloudWatch tháng này lớn hơn hóa đơn EC2, vì ai đó bật log DEBUG và quên.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** metrics là đồng hồ trên bảng xe, logs là hộp đen, alarm là đèn cảnh báo. Không ai lái xe bằng cách đọc hộp đen, và không ai điều tra tai nạn bằng đồng hồ tốc độ.

```mermaid
flowchart LR
    AWS["ALB, RDS, EC2"] -->|có sẵn| M[(Metrics)]
    APP["App"] -->|"EMF trong log / Micrometer"| M
    AG["CloudWatch agent"] -->|"RAM, đĩa"| M
    APP -->|stdout| L[(Log groups)]
    L -->|metric filter| M
    M --> AL{Alarm} --> SNS --> P["Người trực"]
    AL --> ASG[Auto Scaling]
    L --> I[Logs Insights]
```
**Chỗ ẩn dụ không còn đúng:** đồng hồ trên xe miễn phí. Ở đây thêm một chiếc đồng hồ là thêm một dòng hóa đơn.

## 3. Cơ chế bên trong

### 3.1 Metric, namespace, dimension
`AWS/ApplicationELB` / `TargetResponseTime` / `{LoadBalancer=app/shop, TargetGroup=…}`. Mỗi tổ hợp dimension là *một* metric; CloudWatch **không tự cộng** qua dimension của custom metric.

Độ phân giải: 1 phút (tùy chỉnh tới 1 giây, đắt hơn). EC2 cơ bản: 5 phút, bật *detailed* để có 1 phút. Giữ: điểm 1 phút trong 15 ngày, 5 phút trong 63 ngày, 1 giờ trong 455 ngày. So "cùng ngày năm ngoái" chỉ còn điểm 1 giờ.

Custom metric khoảng $0,30/tháng mỗi cái (us-east-1, tham khảo): 10 endpoint × 5 mã × 4 instance × 6 thống kê = 1.200 metric = $360.

### 3.2 Alarm hoạt động thế nào
Ba trạng thái: `OK`, `ALARM`, `INSUFFICIENT_DATA`. Tham số: *period* (60 giây), *evaluation periods* N, *datapoints to alarm* M: "M trong N". `3 trong 5` chịu được một điểm nhiễu mà vẫn phản ứng trong ~3–5 phút.

**Treat missing data:**
| Giá trị | Dùng khi |
| :--- | :--- |
| `notBreaching` | metric chỉ có khi có lỗi (5XX): không có dữ liệu là tốt |
| `breaching` | nhịp tim, job đêm: im lặng là hỏng |
| `missing` | mặc định → `INSUFFICIENT_DATA` |
| `ignore` | giữ trạng thái cũ |

**Composite alarm:** chỉ gọi người khi (p99 cao) VÀ (có đủ traffic), giảm báo giả.

### 3.3 Alarm theo trung bình hay percentile?
**Percentile** cho độ trễ. 98 request 100 ms và 2 request 9.000 ms: trung bình 278 ms, p50 100 ms, p99 9.000 ms.
- **p50:** trải nghiệm điển hình. **p95/p99:** người đen đủi, thường là khách lớn (nhiều dữ liệu).
- Lưu lượng thấp: p99 của 20 request là *chính request chậm nhất* → báo giả. CloudWatch có tùy chọn bỏ qua khi quá ít mẫu (`evaluateLowSampleCountPercentile=ignore`).
- **Không lấy trung bình của các p99.** p99 của toàn hệ không tính được từ p99 từng máy.
- Trung bình vẫn đúng cho: CPU, dùng RAM. `Sum` cho số lỗi. `Max` cho hàng đợi, đĩa.
- Tốt hơn nữa: tỉ lệ request dưới ngưỡng, theo SLO ([OBS-07](../../observability-sre/07-sli-slo-error-budget/README.md)). CloudWatch có thống kê `PR(:0.3)` cho phần trăm mẫu dưới 0,3 giây.

### 3.4 Logs
Log group (chính sách giữ) → stream (mỗi instance) → sự kiện. Log dạng **JSON một dòng** để Logs Insights tự tách trường:
```text
fields @timestamp, traceId, durationMs, path
| filter level = "ERROR" and path like /payments/
| stats count() as errors, pct(durationMs, 99) as p99 by bin(5m), path
| sort errors desc | limit 20
```
Insights tính tiền theo *dung lượng quét*: thu hẹp thời gian và log group trước khi chạy. Lớp *Infrequent Access* rẻ hơn khoảng một nửa khi nạp, bớt tính năng.

### 3.5 Chi phí log CloudWatch tăng vì đâu?
Tham khảo us-east-1: nạp ~$0,50/GB, lưu ~$0,03/GB-tháng, quét ~$0,005/GB. Nạp 1 GB đắt bằng *lưu* nó 17 tháng.
1. **DEBUG ở production** hoặc log cả body.
2. **Mỗi request 20 dòng** thay vì một dòng tổng hợp.
3. **Health check:** 2 node ALB × 6 lần/phút × 10 máy × 30 ngày ≈ 5,2 triệu dòng vô ích.
4. **VPC Flow Logs, EKS control plane log** gửi vào CloudWatch: chuyển sang S3.
5. **Vòng lặp lỗi** in stack trace 200 dòng.
6. **Giữ mãi mãi:** mặc định *Never expire*.

`1.000 req/s × 5 dòng × 400 B = 173 GB/ngày = 5,2 TB/tháng ≈ $2.600`. Một dòng 600 B: khoảng $780. Lấy mẫu 10% request thành công, giữ 100% lỗi: dưới $100.

### 3.6 Agent và metric của app
EC2 không tự gửi RAM và đĩa: cài CloudWatch agent. App: **EMF** (in JSON đặc biệt ra log, CloudWatch tự rút metric; không cần gọi API trong request) hoặc Micrometer registry. Đã có Prometheus thì giữ Prometheus, CloudWatch chỉ cho tài nguyên AWS.

## 4. Code minh họa
```bash
aws cloudwatch put-metric-alarm --alarm-name shop-p99-latency \
  --namespace AWS/ApplicationELB --metric-name TargetResponseTime \
  --dimensions Name=LoadBalancer,Value=$LB Name=TargetGroup,Value=$TG \
  --extended-statistic p99 --evaluate-low-sample-count-percentile ignore \
  --period 60 --evaluation-periods 5 --datapoints-to-alarm 3 --threshold 1 --comparison-operator GreaterThanThreshold \
  --treat-missing-data notBreaching --alarm-actions $SNS --ok-actions $SNS \
  --alarm-description "p99 > 1s. Runbook: https://wiki.example.com/runbooks/latency"
```
Tỉ lệ lỗi bằng metric math: `100 * (m5xx / requests)`, thay vì số lỗi tuyệt đối.

```java
/** Một dòng cho mỗi request; EMF biến nó thành metric mà không cần gọi API. */
String emf(String route, int status, long millis) {
    return """
        {"_aws":{"Timestamp":%d,"CloudWatchMetrics":[{"Namespace":"Shop","Dimensions":[["route"]],"Metrics":[{"Name":"durationMs","Unit":"Milliseconds"}]}]},"route":"%s","status":%d,"durationMs":%d}"""
        .formatted(System.currentTimeMillis(), route, status, millis);
}
```
`route` là mẫu `/orders/{id}`, không phải URL thật.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Ngưỡng 1 giây ở p99 | hơn mức này khách bỏ giỏ | percentile thấy được phần đuôi |
| 3 trong 5 | không đánh thức vì một điểm nhiễu | vẫn dưới 5 phút |
| Link runbook trong mô tả | người trực mới vào cũng xử lý được | alarm mang theo ngữ cảnh |

### 4.1 Legacy corner
App ghi `/var/log/app/app.log` dạng chữ: agent đẩy lên + *metric filter* đếm `ERROR`. Rẻ, không sửa code. Sau đó mới chuyển sang JSON.

## 5. Quan sát & đo đạc
- Theo dõi chính CloudWatch: metric `IncomingBytes` theo log group; sắp giảm dần: thủ phạm luôn ở 3 dòng đầu.
- Mỗi tháng: alarm nào kêu mà không ai làm gì? Xóa hoặc sửa.
- Kiểm tra đường báo: `aws cloudwatch set-alarm-state --state-value ALARM`.

## 6. Trade-offs & khi nào KHÔNG dùng
CloudWatch: có sẵn, không phải vận hành; truy vấn kém linh hoạt hơn PromQL, đắt khi nhiều metric/log. Prometheus + Grafana + Loki: mạnh, rẻ ở quy mô lớn, *bạn* phải trực nó. Phổ biến: CloudWatch cho hạ tầng AWS, Prometheus cho app, Grafana xem cả hai.

## 7. Cạm bẫy production
1. **SNS chưa xác nhận email** → alarm kêu trong im lặng.
2. **Dimension có giá trị vô hạn** (userId, URL).
3. **`missing` cho job đêm** → job không chạy, không ai biết.
4. **Log có dữ liệu cá nhân, token** ([SEC-05](../../../01-software-engineering/security/05-secret-handling/README.md)).
5. **Alarm CPU 80%** đánh thức người dù khách không bị gì ([OBS-08](../../observability-sre/08-symptom-based-alerting/README.md)).

## 8. Liên hệ thực tế công việc
- Lấy số GB log mỗi ngày của hệ bạn. Đọc 100 dòng ngẫu nhiên: bao nhiêu dòng từng giúp ai điều tra?

## 9. Self-check — Explain-back
1. Vì sao trung bình 278 ms mà vẫn có khách chờ 9 giây?
2. Chọn missing data cho: 5XX, job đêm, CPU.
3. Ba nguồn tốn tiền log hàng đầu.
4. Vì sao không trung bình các p99?
5. Alarm "3 trong 5" phản ứng sau bao lâu?

## 10. Cheatsheet 1 trang
- Latency: percentile. Lỗi: tỉ lệ. Hàng đợi: max.
- Dimension ít giá trị.
- Đặt retention cho *mọi* log group.
- Một dòng JSON mỗi request; lấy mẫu phần thành công.
- Alarm có runbook và đã được bấm thử.

## 11. Tài liệu tham khảo
- [CloudWatch User Guide](https://docs.aws.amazon.com/AmazonCloudWatch/latest/monitoring/WhatIsCloudWatch.html) · [Alarms & missing data](https://docs.aws.amazon.com/AmazonCloudWatch/latest/monitoring/AlarmThatSendsEmail.html).
- [Logs Insights query syntax](https://docs.aws.amazon.com/AmazonCloudWatch/latest/logs/CWL_QuerySyntax.html) · [EMF](https://docs.aws.amazon.com/AmazonCloudWatch/latest/monitoring/CloudWatch_Embedded_Metric_Format.html).
- [Giá CloudWatch](https://aws.amazon.com/cloudwatch/pricing/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
