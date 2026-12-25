---
id: OBS-04
title: "Grafana dashboards: RED & USE"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-04 · Grafana dashboards: RED & USE

> **TL;DR** — Dashboard tốt trả lời *một* câu hỏi cho *một* người trong *một* tình huống. Không phải nơi trưng bày mọi metric.
> - **RED** cho thứ *phục vụ yêu cầu*: Rate, Errors, Duration.
> - **USE** cho *tài nguyên*: Utilization, Saturation, Errors.
> - Saturation (hàng chờ) báo sớm hơn utilization. Thiếu nó là lỗi phổ biến nhất.
> - Dashboard là code: nằm trong git, tự nạp, không ai sửa tay rồi mất.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-03](../03-cardinality/README.md) |

**Phạm vi bắt buộc**
- RED cho service
- USE cho tài nguyên
- 4 golden signals
- thiết kế dashboard theo câu hỏi
- tránh dashboard rác

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Dashboard tốt trả lời câu hỏi gì trong 30 giây đầu sự cố? → §3.3
- RED vs USE áp dụng ở đâu? → §3.2

**Ý tưởng lab / demo**
- Dashboard RED cho Project 1 dưới dạng code (JSON/provisioning)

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

## 🗓️ Lộ trình học bài này (1 buổi đọc + 1 buổi lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§6 | E1, E2, E3, E4 | vẽ dashboard ra giấy, mỗi ô kèm câu hỏi nó trả lời |
| 2 (75') | §7–§10 | [lab/](./lab/README.md), E5–E8 | người chưa biết hệ thống nhìn 30 giây và nói được "hỏng ở đâu" |

**Hướng tiếp cận:** vẽ trên giấy *trước* khi mở Grafana. Với mỗi ô, viết: "nếu số này xấu, tôi sẽ làm ___". Không điền được thì bỏ ô đó.

## 1. Vấn đề: tại sao phải biết cái này?

Sự cố lúc 2 giờ sáng. Mở dashboard "Orders – Overview": 46 ô, 12 ô "No data", ba màu đỏ đã đỏ từ tháng trước. Người trực đóng lại, `ssh` vào máy gõ `top`.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** bảng đồng hồ ô tô. Tốc độ, xăng, nhiệt độ, vài đèn cảnh báo. Xe có hàng trăm cảm biến; phần còn lại nằm trong máy chẩn đoán của thợ, *mở ra khi cần*.

```mermaid
flowchart TB
    L1["Tầng 1 — Toàn hệ: SLO của từng service, đèn xanh/đỏ"]
    L2["Tầng 2 — Một service: RED + phụ thuộc + mốc deploy"]
    L3["Tầng 3 — Tài nguyên: USE cho JVM, pool, node, DB"]
    T["trace / log của đúng khoảng thời gian"]
    L1 --> L2 --> L3
    L2 --> T
```
**Chỗ ẩn dụ không còn đúng:** tài xế nhìn đồng hồ liên tục. Không ai nhìn dashboard liên tục, và không nên phải nhìn: việc phát hiện là của cảnh báo ([OBS-08](../08-symptom-based-alerting/README.md)).

## 3. Cơ chế bên trong

### 3.1 Bốn tín hiệu vàng, RED, USE
| Google (SRE) | RED | USE |
| :--- | :--- | :--- |
| Traffic | **R**ate | |
| Errors | **E**rrors | **E**rrors |
| Latency | **D**uration | |
| Saturation | | **S**aturation, **U**tilization |

RED là góc nhìn của *khách*. USE là góc nhìn của *máy*. Bốn tín hiệu vàng = RED + saturation.

### 3.2 RED vs USE áp dụng ở đâu?
**RED:** mọi thứ nhận yêu cầu và trả lời: API, consumer (message/giây, lỗi, thời gian xử lý, *thêm lag*), và từng *phụ thuộc* nhìn từ phía gọi (DB, đối tác).

**USE:** mọi thứ *có hạn và có thể cạn*:

| Tài nguyên | Utilization | Saturation | Errors |
| :--- | :--- | :--- | :--- |
| CPU của pod | dùng/limit | **% khung bị throttle** | |
| Heap | sau GC / tối đa | % thời gian GC | OOM |
| Thread Tomcat | bận/tối đa | hàng chờ kết nối | bị từ chối |
| Hikari | active/max | **pending** | timeout lấy kết nối |
| Đĩa | % thời gian bận, % đầy | độ sâu hàng chờ | lỗi I/O |
| Kafka consumer | | lag | rebalance |

Thứ tự khi điều tra: RED cho biết *service nào, endpoint nào*; USE cho biết *vì sao*.

Pool 10/10 `active` chưa chắc xấu; 10/10 *và* `pending = 40` thì chắc chắn xấu. Vì vậy saturation đáng một ô riêng.

### 3.3 Dashboard tốt trả lời câu hỏi gì trong 30 giây đầu sự cố?
Năm câu, theo thứ tự từ trên xuống, trái sang phải:
1. **Khách có đang bị ảnh hưởng không, nặng cỡ nào?** → tỉ lệ thành công so với SLO, một con số lớn.
2. **Từ lúc nào?** → đường tỉ lệ lỗi và p99, 3 giờ.
3. **Vừa đổi gì?** → mốc deploy, flag, đổi cấu hình, vẽ đè lên biểu đồ.
4. **Khu vực nào?** → tách theo endpoint, bản, vùng.
5. **Do mình hay do phụ thuộc?** → RED của từng lời gọi ra ngoài + saturation của pool.

Trả lời xong năm câu là đủ để quyết định: rollback, chuyển hướng, hay gọi đội khác.

### 3.4 Nguyên tắc trình bày
- **Tối đa ~12 ô** không cần cuộn. Chi tiết gập trong hàng thu lại hoặc ở tầng 3.
- Cùng đơn vị, cùng trục thời gian; trục y bắt đầu từ 0 cho rate và tỉ lệ.
- **Màu có nghĩa cố định:** đỏ = vượt SLO. Không đỏ cho đẹp. Kèm số hoặc chữ, đừng chỉ dựa vào màu (người mù màu).
- Vẽ **đường ngưỡng SLO** ngay trên biểu đồ latency.
- p50 và p99 cùng một ô: khoảng cách giữa chúng nói nhiều hơn từng đường.
- Mỗi ô có mô tả: đo gì, xấu thì làm gì, link runbook.
- So với *tuần trước* bằng `offset 1w`: 300 rps là cao hay thấp?

### 3.5 Tránh dashboard rác
Dấu hiệu: không ai mở trong 90 ngày; không có chủ; tên "Test copy (2)"; ô "No data". Cách trị: mỗi service *một* dashboard chuẩn sinh từ một mẫu, có biến `service`; thư mục cá nhân tự do nhưng tự xóa; rà soát mỗi quý theo số lượt xem.

### 3.6 Dashboard as code
Sửa trên giao diện → mất khi Grafana dựng lại, không review được. Provisioning: Grafana đọc JSON từ thư mục lúc khởi động. JSON thô khó review; ở quy mô lớn sinh nó bằng Grafonnet, Grafana Foundation SDK, hoặc Terraform provider.

## 4. Code minh họa

### 4.1 Sai
Ô "CPU trung bình toàn cluster", ô "tổng số request từ trước tới nay" (counter thô), ô "p99" lấy trung bình. Không ô nào dẫn tới hành động.

### 4.2 Đúng: RED cho mọi service
```promql
# Rate, tách theo kết quả
sum by (outcome) (rate(http_server_requests_seconds_count{application="$service"}[$__rate_interval]))

# Errors: chỉ lỗi của mình
sum(rate(http_server_requests_seconds_count{application="$service", outcome="SERVER_ERROR"}[$__rate_interval]))
/ sum(rate(http_server_requests_seconds_count{application="$service"}[$__rate_interval]))

# Duration
histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket{application="$service"}[$__rate_interval])))

# Phụ thuộc, nhìn từ phía gọi
histogram_quantile(0.99, sum by (le, client_name) (rate(http_client_requests_seconds_bucket{application="$service"}[$__rate_interval])))

# Saturation
max by (pod) (hikaricp_connections_pending{application="$service"})
```

### 4.3 Provisioning
```yaml
# provisioning/datasources/prom.yaml
apiVersion: 1
datasources:
  - { name: Prometheus, uid: prom, type: prometheus, url: "http://prom:9090", isDefault: true, jsonData: { timeInterval: 15s } }
```
```yaml
# provisioning/dashboards/files.yaml
apiVersion: 1
providers:
  - { name: git, type: file, allowUiUpdates: false, options: { path: /var/lib/grafana/dashboards } }
```
Mốc deploy: pipeline gọi API annotation sau mỗi lần triển khai.
```bash
curl -s -H "Authorization: Bearer $GRAFANA_TOKEN" -H 'Content-Type: application/json' "$GRAFANA_URL/api/annotations" \
  -d "{\"tags\":[\"deploy\",\"orders\"],\"text\":\"orders $GIT_SHA\"}"
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Một mẫu, biến `$service` | người trực đọc được service lạ | bố cục giống nhau |
| `allowUiUpdates: false` | không mất công ai sửa tay | git là nguồn duy nhất |
| `uid` cố định cho datasource | cùng JSON chạy ở mọi môi trường | JSON tham chiếu theo uid |
| Mốc deploy | đa số sự cố do thay đổi | câu 3 trả lời bằng mắt |

### 4.4 Legacy corner
Hệ cũ chỉ có access log: RED tính được từ nginx/ALB. Batch đêm không có "rate": dashboard khác hẳn: lần chạy cuối thành công lúc nào, mất bao lâu, bao nhiêu bản ghi, còn bao lâu tới hạn chót.

## 5. Quan sát & đo đạc
Đo chính dashboard: lượt xem trong 90 ngày; và *phép thử 30 giây*: đưa cho người mới ảnh chụp lúc sự cố, bấm giờ tới câu trả lời đúng.

## 6. Trade-offs & khi nào KHÔNG dùng
Mẫu chung mất phần đặc thù: thêm *một* hàng riêng cho mỗi service (ví dụ đơn/phút). Đừng làm dashboard cho câu hỏi hỏi một lần: dùng Explore rồi bỏ.

Metric nghiệp vụ (đơn thành công/phút) thường phát hiện sự cố tốt hơn mọi metric kỹ thuật. Đặt nó ở ô đầu tiên.

## 7. Cạm bẫy production
1. **Chỉ có utilization, thiếu saturation.**
2. **p99 của mọi endpoint trộn chung:** `/health` nhanh và nhiều kéo số xuống.
3. **4xx tính là lỗi của mình**, hoặc ngược lại: 4xx tăng gấp 10 sau deploy mà không ai thấy.
4. **Khoảng thời gian mặc định 7 ngày** → mọi đỉnh bị làm phẳng.
5. **Ô nặng tự làm mới mỗi 5 giây** × 30 người lúc sự cố → Prometheus chết.
6. **Latency của request lỗi trộn với thành công:** lỗi nhanh làm p50 *đẹp lên* khi hỏng.

## 8. Liên hệ thực tế công việc
- Mở dashboard bạn dùng nhiều nhất. Mỗi ô: lần gần nhất nó làm bạn *làm gì đó* là khi nào?

## 9. Self-check — Explain-back
1. Năm câu hỏi của 30 giây đầu?
2. RED và USE: góc nhìn của ai?
3. Utilization khác saturation thế nào? Ví dụ với pool.
4. Vì sao dashboard nên là code?
5. Vì sao latency có thể đẹp lên khi hệ thống hỏng?

## 10. Cheatsheet 1 trang
- Trên cùng: khách có đau không. Rồi khi nào, vừa đổi gì, ở đâu, do ai.
- RED cho service và phụ thuộc; USE cho tài nguyên.
- ≤ 12 ô, có đường SLO, có mốc deploy, có chủ.
- Git → provisioning.

## 11. Tài liệu tham khảo
- Brendan Gregg, [The USE Method](https://www.brendangregg.com/usemethod.html) · Tom Wilkie, [The RED Method](https://grafana.com/blog/2018/08/02/the-red-method-how-to-instrument-your-services/).
- Grafana: [Dashboard best practices](https://grafana.com/docs/grafana/latest/dashboards/build-dashboards/best-practices/) · [Provisioning](https://grafana.com/docs/grafana/latest/administration/provisioning/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-05](../05-structured-logging-loki/README.md)
