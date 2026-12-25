---
id: OBS-07
title: "SLI, SLO, SLA & Error budget"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-07 · SLI, SLO, SLA & Error budget

> **TL;DR** — **SLI** là số đo điều khách cảm nhận. **SLO** là mức mình cam kết với chính mình. **SLA** là hợp đồng, vi phạm thì đền tiền.
> - SLI = *sự kiện tốt ÷ sự kiện hợp lệ*. Đo càng gần khách càng tốt.
> - **Error budget** = 1 − SLO. Đó là số lỗi *được phép tiêu*, để đổi lấy tốc độ.
> - 100% là mục tiêu sai: khách không phân biệt được, và bạn không bao giờ deploy nữa.
> - SLO không có hậu quả khi vi phạm thì chỉ là biểu đồ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-06](../06-opentelemetry-tracing/README.md) |

**Phạm vi bắt buộc**
- chọn SLI đúng
- SLO window
- error budget và chính sách release
- burn rate

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- SLO 99.9% cho phép bao nhiêu phút lỗi/tháng? → §3.3
- Hết error budget thì team làm gì? → §3.5

**Ý tưởng lab / demo**
- Định nghĩa SLO cho API Project 1 bằng PromQL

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
| 1 (45') | §1–§3.4 | E1, E2, E3 | viết được một SLI dạng tốt/hợp lệ cho API và cho batch |
| 2 (45') | §3.5–§6 | E4, E5 | một trang chính sách error budget mà sếp chịu ký |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | biết còn bao nhiêu ngân sách ngay lúc này |

**Hướng tiếp cận:** bắt đầu từ *hành trình của khách* (đăng nhập, tìm, đặt, trả tiền), không từ metric đang có. Hai hoặc ba SLO là đủ cho năm đầu.

## 1. Vấn đề: tại sao phải biết cái này?

Đội vận hành: "đừng deploy nữa, vừa ổn định". Đội sản phẩm: "chậm quá, đối thủ ra tính năng rồi". Tranh cãi bằng cảm giác, người to tiếng thắng. SLO biến câu hỏi thành số: *còn ngân sách thì đi nhanh, hết thì dừng lại sửa*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** ngân sách chi tiêu hằng tháng. Bạn *không* cố chi 0 đồng; bạn chi cho thứ đáng. Deploy, thử nghiệm, bảo trì đều tiêu ngân sách. Hết tiền giữa tháng thì ăn cơm nhà tới cuối tháng.

```mermaid
flowchart LR
    U["hành trình của khách"] --> I["SLI: tốt / hợp lệ"]
    I --> O["SLO: 99,9% trong 28 ngày"]
    O --> B["error budget: 0,1%"]
    B -->|"còn"| F["deploy nhanh, thử nghiệm"]
    B -->|"cạn"| S["ưu tiên độ tin cậy"]
    B --> A["burn rate → cảnh báo"]
```
**Chỗ ẩn dụ không còn đúng:** tiền chưa tiêu để dành được. Ngân sách lỗi thì không: cửa sổ trượt qua là mất. Dư nhiều liên tục là dấu hiệu bạn đi quá chậm, hoặc SLO quá dễ.

## 3. Cơ chế bên trong

### 3.1 Ba chữ
| | Ai đặt | Vi phạm thì |
| :--- | :--- | :--- |
| SLI | kỹ thuật | là số đo, không có "vi phạm" |
| SLO | kỹ thuật + sản phẩm | đổi ưu tiên |
| SLA | kinh doanh + pháp lý | đền bù |

SLA phải *lỏng hơn* SLO: SLO 99,9%, SLA 99,5%. Khoảng giữa là thời gian để phản ứng trước khi mất tiền.

### 3.2 Chọn SLI đúng
Dạng chung: `tốt / hợp lệ`. Định nghĩa rõ cả hai.

| Loại hệ | SLI |
| :--- | :--- |
| API | % request không phải 5xx; % request dưới 300 ms |
| Batch/pipeline | % ngày dữ liệu xong trước 6:00; độ tươi |
| Consumer | % message xử lý trong 60 giây từ lúc tạo |
| Lưu trữ | % đọc lại đúng thứ đã ghi |

Quyết định phải viết ra: 4xx có hợp lệ không? (Thường: hợp lệ và *tốt*, trừ 429 do mình; nhưng 4xx tăng vọt sau deploy là lỗi của mình.) Bot, health check: loại khỏi mẫu số. Đo ở đâu? Tại load balancer thì thấy cả lúc app chết; trong app thì không thấy request không tới nơi.

SLI tệ: CPU, số pod, "uptime của server". Khách không cảm nhận CPU.

### 3.3 SLO 99.9% cho phép bao nhiêu phút lỗi/tháng?
30 ngày = 43.200 phút × 0,1% = **43,2 phút**.

| SLO | 30 ngày | Mỗi năm |
| :--- | ---: | ---: |
| 99% | 7,2 giờ | 3,65 ngày |
| 99,5% | 3,6 giờ | 1,83 ngày |
| 99,9% | 43,2 phút | 8,76 giờ |
| 99,95% | 21,6 phút | 4,38 giờ |
| 99,99% | 4,3 phút | 52,6 phút |

Đó là hỏng *hoàn toàn*. Hỏng 10% request thì được 432 phút. Tính theo request thì tự nhiên hơn: 10 triệu request/tháng → **10.000 request** được phép lỗi.

Hệ quả của con số: 4,3 phút mỗi tháng nghĩa là *con người không kịp phản ứng*. 99,99% chỉ khả thi khi phục hồi tự động, và đắt hơn 99,9% nhiều lần.

Phụ thuộc nối tiếp nhân với nhau: app 99,95% × DB 99,95% × đối tác 99,9% ≈ **99,8%**. Không thể hứa 99,9% trên nền đó nếu không có dự phòng hay cache.

### 3.4 Đặt mức và cửa sổ
Bắt đầu từ *số đo thật* 4 tuần qua, đặt thấp hơn một chút, rồi hỏi: ở mức này khách có phàn nàn không? Có → siết. SLO xanh mà khách kêu thì **SLI sai**.

Cửa sổ trượt **28 ngày**: luôn có 4 cuối tuần, không "xóa nợ" ngày mùng 1. Theo tháng lịch thì dễ báo cáo hơn nhưng khuyến khích liều cuối tháng.

### 3.5 Hết error budget thì team làm gì?
Phải viết ra **trước**, có chữ ký của sản phẩm và kỹ thuật:

| Còn lại | Hành động |
| :--- | :--- |
| > 50% | bình thường; dư liên tục 3 tháng → siết SLO hoặc deploy nhanh hơn |
| 20–50% | deploy bình thường, canary bắt buộc; xem lại thay đổi rủi ro |
| < 20% | chỉ thay đổi ít rủi ro; ưu tiên việc giảm lỗi |
| Hết | ngừng phát hành tính năng tới khi ngân sách dương; ngoại lệ: sửa lỗi, bảo mật, yêu cầu pháp lý, do *một người có tên* duyệt |

Kèm: một sự cố ăn > 20% ngân sách → bắt buộc post-mortem. Lỗi do *phụ thuộc* bên ngoài vẫn tính: khách không quan tâm lỗi của ai; cuộc nói chuyện chuyển thành "có cần dự phòng không?".

"Ngừng phát hành" không phải hình phạt. Nó trả lời câu "tuần này làm gì?" bằng dữ liệu.

### 3.6 Burn rate
Tốc độ tiêu so với mức tiêu đều hết đúng cuối cửa sổ:
```text
burn rate = tỉ lệ lỗi hiện tại ÷ (1 − SLO)
```
SLO 99,9%, đang lỗi 1,44% → burn 14,4 → hết ngân sách 30 ngày trong ~50 giờ. Đây là nền của cảnh báo ([OBS-08](../08-symptom-based-alerting/README.md)).

## 4. Code minh họa

### 4.1 Sai
```promql
avg(up{job="orders"})       -- "uptime": pod sống nhưng trả 500 cho mọi khách vẫn là 100%
```

### 4.2 Đúng: hai SLI, đo bằng PromQL
```yaml
groups:
  - name: orders-slo
    interval: 30s
    rules:
      - record: orders:sli_errors:ratio_rate5m
        expr: |
          sum(rate(http_server_requests_seconds_count{application="orders", uri!~"/actuator.*", status=~"5.."}[5m]))
          / sum(rate(http_server_requests_seconds_count{application="orders", uri!~"/actuator.*"}[5m]))
      - record: orders:sli_errors:ratio_rate1h
        expr: |
          sum(rate(http_server_requests_seconds_count{application="orders", uri!~"/actuator.*", status=~"5.."}[1h]))
          / sum(rate(http_server_requests_seconds_count{application="orders", uri!~"/actuator.*"}[1h]))
      - record: orders:sli_slow:ratio_rate1h
        expr: |
          1 - sum(rate(http_server_requests_seconds_bucket{application="orders", uri="/orders", le="0.3"}[1h]))
            / sum(rate(http_server_requests_seconds_count{application="orders", uri="/orders"}[1h]))
```
Ngân sách còn lại, 28 ngày (SLO 99,9%):
```promql
1 - (
  sum(increase(http_server_requests_seconds_count{application="orders", uri!~"/actuator.*", status=~"5.."}[28d]))
  / sum(increase(http_server_requests_seconds_count{application="orders", uri!~"/actuator.*"}[28d]))
) / 0.001
```
Đọc: 1 = còn nguyên; 0 = hết; âm = vượt. Truy vấn 28 ngày nặng: ghi lại theo giờ bằng recording rule. Đừng lấy `avg_over_time` của *tỉ lệ*: giờ vắng và giờ đông sẽ nặng như nhau.

Sloth hoặc Pyrra sinh các rule này từ vài dòng YAML.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Tách lỗi và chậm thành hai SLO | biết đang mất khách vì cái gì | ngân sách riêng, hành động riêng |
| `le="0.3"` là một thùng thật | con số cam kết đo chính xác | không nội suy |
| Đếm theo request | giờ cao điểm hỏng nặng hơn 3 giờ sáng | trọng số theo khách |

### 4.3 Legacy corner
Không có metric trong app: access log của nginx/ALB có `status` và `request_time`, đủ cho cả hai SLI. Hệ batch: ghi `last_success_timestamp`, SLO "95% số ngày xong trước 6:00 trong 90 ngày".

## 5. Quan sát & đo đạc
Mỗi tuần 10 phút: còn bao nhiêu; top 3 thứ đã tiêu ngân sách; một việc sẽ làm. Mỗi quý: SLO có khớp với ticket của khách không? Lập bảng 2×2: *SLO đỏ/xanh* × *khách kêu/không*. Hai ô lệch nhau là chỗ phải sửa SLI.

## 6. Trade-offs & khi nào KHÔNG dùng
Lưu lượng quá thấp (100 request/ngày): một lỗi đã là 1%. Dùng cửa sổ dài hơn, kiểm tra tổng hợp (synthetic), hoặc đếm số sự cố.

Sản phẩm chưa có khách: đừng. Quá nhiều SLO: không ai nhớ; 2–3 cho mỗi hành trình quan trọng.

## 7. Cạm bẫy production
1. **SLO = 100%.**
2. **Đo trong app** nên không thấy lúc app chết.
3. **Trung bình của tỉ lệ.**
4. **Mẫu số phình bởi health check và bot** → số đẹp giả.
5. **Không ai ký chính sách** → lúc hết ngân sách vẫn deploy.
6. **Hứa SLA bằng đúng SLO.**
7. **Dùng SLO để chấm điểm cá nhân** → người ta tìm cách làm đẹp số.

## 8. Liên hệ thực tế công việc
- Viết một SLO cho hệ của bạn dưới dạng một câu mà người không làm kỹ thuật hiểu. Ai phải đồng ý với câu đó?

## 9. Self-check — Explain-back
1. SLI, SLO, SLA khác nhau ở *ai* và *hậu quả*?
2. 99,9% là bao nhiêu phút, và bao nhiêu request nếu có 5 triệu?
3. Vì sao SLA phải lỏng hơn SLO?
4. Chính sách khi hết ngân sách gồm những gì?
5. SLO xanh mà khách kêu nghĩa là gì?

## 10. Cheatsheet 1 trang
- tốt / hợp lệ, đo gần khách.
- 99,9% = 43 phút/30 ngày = 1 trên 1.000 request.
- burn = lỗi hiện tại ÷ (1 − SLO).
- 28 ngày trượt; 2–3 SLO; chính sách có chữ ký.
- Phụ thuộc nối tiếp: nhân.

## 11. Tài liệu tham khảo
- Google: *SRE Book*, [Service level objectives](https://sre.google/sre-book/service-level-objectives/) · *SRE Workbook*, [Implementing SLOs](https://sre.google/workbook/implementing-slos/) · [Error budget policy](https://sre.google/workbook/error-budget-policy/).
- [Sloth](https://sloth.dev/) · [Pyrra](https://github.com/pyrra-dev/pyrra).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-08](../08-symptom-based-alerting/README.md)
