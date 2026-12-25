---
id: OBS-09
title: "Runbook & on-call"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-09 · Runbook & on-call

> **TL;DR** — Runbook viết cho *người mệt, lúc 3 giờ sáng, chưa từng đụng hệ này*. Lệnh dán được, kết quả mong đợi, và khi nào thì dừng để gọi người khác.
> - Thứ tự: **ảnh hưởng → giảm thiểu → chẩn đoán → leo thang**. Giảm thiểu đứng trước tìm nguyên nhân.
> - Mỗi cảnh báo đánh thức người có đúng một link runbook.
> - Runbook chỉ gồm lệnh cố định = nên viết thành script.
> - On-call khỏe đo bằng số: ≤ 2 sự cố mỗi ca, ít lần bị đánh thức, có bù nghỉ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-08](../08-symptom-based-alerting/README.md) |

**Phạm vi bắt buộc**
- cấu trúc runbook
- link từ alert tới runbook
- on-call ergonomics
- escalation

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Runbook tốt khác wiki thường ở đâu? → §3.1
- Đo sức khỏe on-call bằng gì? → §3.5

**Ý tưởng lab / demo**
- Runbook cho 3 alert của Project 1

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

## 🗓️ Lộ trình học bài này (1 buổi đọc + 1 buổi viết)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§6 | E1, E2, E3, E4 | chỉ ra 5 lỗi trong một runbook tệ |
| 2 (90') | §7–§10 | [lab/](./lab/README.md), E5–E8 | người khác xử lý được sự cố giả *chỉ bằng* runbook của bạn, bạn ngồi im |

**Hướng tiếp cận:** viết runbook *ngay sau* khi xử lý sự cố, từ lịch sử lệnh thật trong terminal. Viết từ trí tưởng tượng thì thiếu đúng bước quan trọng.

## 1. Vấn đề: tại sao phải biết cái này?

"Consumer lag cao". Runbook: "Kiểm tra consumer và khởi động lại nếu cần." Người trực mới: consumer *nào*? Kiểm *bằng gì*? Restart có mất message không? Gọi người biết. Người biết đang trên máy bay.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** danh mục khẩn cấp trong buồng lái. Phi công có hàng nghìn giờ bay vẫn *đọc từng dòng*. Căng thẳng làm người giỏi quên bước cơ bản. Danh mục không dạy lái máy bay; nó giữ cho không ai bỏ sót.

```mermaid
flowchart LR
    A["📟 cảnh báo<br/>+ link"] --> I["1. Ảnh hưởng<br/>ai đau, nặng cỡ nào"]
    I --> M["2. Giảm thiểu<br/>rollback, tắt flag, scale"]
    M --> D["3. Chẩn đoán<br/>nếu… thì…"]
    D --> E["4. Leo thang<br/>sau 15 phút không tiến triển"]
    D --> P["post-mortem"]
    P -->|"cập nhật"| A
```
**Chỗ ẩn dụ không còn đúng:** máy bay gần như không đổi. Hệ của bạn đổi mỗi tuần, nên runbook *mục nát* nếu không có cơ chế giữ tươi.

## 3. Cơ chế bên trong

### 3.1 Runbook tốt khác wiki thường ở đâu?
| | Wiki | Runbook |
| :--- | :--- | :--- |
| Người đọc | tò mò, có thời gian | mệt, vội, lạ hệ thống |
| Trả lời | nó hoạt động ra sao | *bây giờ làm gì* |
| Lệnh | mô tả | dán được nguyên văn, có tham số rõ |
| Sau mỗi bước | | "phải thấy X; nếu thấy Y thì tới bước 4" |
| Tìm thấy | tìm kiếm | link ngay trong cảnh báo |
| Rủi ro | | bước nguy hiểm được đánh dấu, có cách quay lại |
| Tươi | hiếm khi | ngày kiểm chứng cuối, có chủ |

Phép thử: đưa cho người *ngoài đội*. Họ phải hỏi câu nào thì runbook thiếu câu đó.

### 3.2 Cấu trúc
1. **Tiêu đề = tên cảnh báo**, chủ, ngày kiểm chứng.
2. **Nghĩa là gì** (một câu) và **ảnh hưởng khách**.
3. **Kiểm mức độ** (1 phút): một link dashboard, một con số.
4. **Giảm thiểu**: hành động nhanh, an toàn, đảo ngược được.
5. **Chẩn đoán**: 3–5 nhánh, xếp theo *tần suất đã gặp*.
6. **Leo thang**: khi nào, cho ai, mang theo gì.
7. **Lịch sử**: ba lần gần nhất và nguyên nhân.

Dài hơn hai màn hình thì tách.

### 3.3 Từ runbook tới tự động
Bậc thang: (1) mô tả; (2) lệnh dán được; (3) script một lệnh; (4) nút bấm có người xác nhận; (5) tự động hoàn toàn.

Ba lần làm đúng các bước như nhau, không cần phán đoán → lên bậc tiếp theo. Nhưng dừng ở bậc 4 với hành động có thể *làm sự cố nặng thêm* (failover DB, xóa dữ liệu). Và tự restart che nguyên nhân: nếu tự động, phải đếm và mở ticket khi vượt ngưỡng.

### 3.4 Leo thang
Viết thành luật để không ai phải *ngại*:
- 5 phút không ai nhận → người trực phụ. 15 phút → trưởng nhóm.
- 15 phút không tiến triển → gọi thêm người. Đó là *quy trình*, không phải yếu kém.
- Ảnh hưởng lớn → mở sự cố chính thức ngay ([OBS-10](../10-incident-management/README.md)).

Khi gọi, nói bốn câu: chuyện gì, ảnh hưởng, đã làm gì, *cần gì ở bạn*.

### 3.5 Đo sức khỏe on-call bằng gì?
| Số đo | Khỏe | Báo động |
| :--- | :--- | :--- |
| Sự cố mỗi ca | ≤ 2 | > 5 |
| Bị đánh thức ngoài giờ mỗi tuần | ≤ 1 | > 3 |
| % cảnh báo dẫn tới hành động | > 70% | < 30% |
| % thời gian ca trực cho việc phản ứng | < 25% | > 50% |
| Cảnh báo không có runbook | 0 | |
| Cùng một cảnh báo lặp lại | giảm dần | tăng |
| Khảo sát: "tôi sẵn sàng trực ca tới" | | xin rút khỏi lịch |

Số đo cuối nói lên nhiều nhất. Số còn lại giải thích *vì sao*.

### 3.6 Ca trực tử tế
- Tối thiểu 6–8 người cho lịch 24/7 một địa điểm; ít hơn là mỗi người trực quá dày.
- Ca một tuần, có **trực phụ**. Người mới *đi kèm* hai ca trước khi trực chính.
- Đêm bị gọi → sáng nghỉ. Bù bằng tiền hoặc ngày nghỉ, theo luật lao động nơi bạn ở.
- **Bàn giao** 15 phút: chuyện gì đã xảy ra, đang treo gì, sắp có thay đổi nào.
- Tuần trực không nhận việc sprint đầy đủ. Lúc rảnh: sửa cảnh báo và runbook.
- Người viết mã cũng trực: vòng phản hồi ngắn nhất để mã bớt hỏng.

## 4. Code minh họa

### 4.1 Sai
> **Lag cao.** Kiểm tra consumer. Nếu có vấn đề thì restart. Liên hệ team Kafka nếu cần.

### 4.2 Đúng
````markdown
# InvoiceConsumerLagHigh
**Chủ:** đội Billing · **Kiểm chứng lần cuối:** 2026-12-10, bằng diễn tập

**Nghĩa là:** hóa đơn đang được gửi trễ hơn 10 phút. **Khách:** nhận hóa đơn muộn, KHÔNG mất đơn, KHÔNG mất tiền.
**Gấp cỡ nào:** trước 23:30 phải xong (đối soát chạy 23:45). Ban ngày: có thời gian.

## 1. Nặng cỡ nào? (1 phút)
```bash
kubectl -n billing exec deploy/kafka-tools -- kafka-consumer-groups.sh \
  --bootstrap-server kafka.kafka:9092 --describe --group invoice
```
- LAG lớn ở **mọi** partition → 2A. LAG lớn ở **một** partition, các partition khác ≈ 0 → 2B. Không có dòng nào có CONSUMER-ID → 2C.

## 2. Giảm thiểu
**2A. Thiếu sức.** `kubectl -n billing scale deploy/invoice-consumer --replicas=12` (tối đa 12 = số partition).
Phải thấy: LAG giảm sau 3 phút. Quay lại: `--replicas=4`.

**2B. Một message chặn partition.** Xem log: `{app="invoice-consumer"} |= "offset" | json | level="ERROR"`.
⚠️ KHÔNG tự bỏ qua offset: mỗi message là một hóa đơn. Bật chuyển sang DLQ:
`kubectl -n billing set env deploy/invoice-consumer DLQ_ENABLED=true`. Phải thấy: LAG giảm, DLQ tăng 1.

**2C. Consumer chết.** `kubectl -n billing get pod -l app=invoice-consumer` → xem runbook `PodCrashLooping`.
Deploy trong 1 giờ qua? → `kubectl -n billing rollout undo deploy/invoice-consumer`.

## 3. Leo thang
Sau 15 phút LAG không giảm, hoặc đã quá 22:30: gọi trực phụ Billing. Mang theo: kết quả bước 1, việc đã thử.

## 4. Sau đó
DLQ có message → mở ticket cho Billing, đính offset.
**Lịch sử:** 11/2026 message sai định dạng (2B) · 09/2026 DB chậm do thiếu index (2A không giúp, xem p99 DB).
````

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Nói rõ "không mất tiền" và hạn 23:30 | người trực biết nên vội tới đâu | tránh hành động liều |
| "Phải thấy…" sau mỗi lệnh | biết đã đúng chưa | không làm tiếp khi giả định sai |
| Cách quay lại | dám hành động | mọi bước đảo ngược được |
| Cấm bỏ offset | mỗi message là tiền | hành động không đảo ngược cần người chủ |

### 4.3 Legacy corner
Hệ cũ chỉ một người hiểu: ngồi cạnh họ trong lần sự cố tới, *bạn gõ, họ nói*, ghi lại từng lệnh. Một buổi như thế đáng giá hơn mọi tài liệu cũ. Viết cho ba tình huống hay gặp nhất, không viết hết.

## 5. Quan sát & đo đạc
CI kiểm: mọi luật `severity: page` có `runbook_url` trỏ tới file tồn tại. Báo cáo tháng: bảng §3.5. Sau mỗi lần dùng runbook, một câu hỏi: "bước nào sai hoặc thiếu?", sửa ngay trong ngày.

## 6. Trade-offs & khi nào KHÔNG dùng
Đừng viết runbook cho cảnh báo nên xóa. Đừng viết trước cho mọi thứ có thể xảy ra: viết cho 5 cảnh báo hay kêu nhất. Không ai phải trực 24/7 cho hệ nội bộ chỉ dùng giờ hành chính: thỏa thuận SLO theo giờ rẻ hơn nhiều.

## 7. Cạm bẫy production
1. **Runbook nằm trong hệ thống đang hỏng** (wiki chạy trên cluster vừa chết). Có bản sao trong git/máy.
2. **Lệnh có `<tên-pod>`** mà không nói lấy ở đâu.
3. **Quyền:** người trực không có quyền chạy bước 2. Thử *trước* bằng tài khoản của họ.
4. **Bí mật trong runbook.**
5. **Anh hùng:** một người luôn giải được mọi việc → không ai học, và người đó kiệt sức.
6. **"Khởi động lại là hết"** ghi thành giải pháp, không ai tìm gốc.

## 8. Liên hệ thực tế công việc
- Nếu bạn nghỉ hai tuần không điện thoại, việc nào sẽ không ai làm được? Đó là runbook tiếp theo.

## 9. Self-check — Explain-back
1. Bảy phần của một runbook?
2. Vì sao giảm thiểu đứng trước chẩn đoán?
3. Khi nào một runbook nên thành script, và khi nào không nên tự động hoàn toàn?
4. Bốn số đo sức khỏe on-call?
5. Bốn câu khi leo thang?

## 10. Cheatsheet 1 trang
- Ảnh hưởng → giảm thiểu → chẩn đoán → leo thang.
- Lệnh dán được + "phải thấy" + quay lại.
- 5' không nhận, 15' không tiến → gọi.
- ≤ 2 sự cố/ca; đêm bị gọi thì sáng nghỉ.
- Diễn tập với người ngoài đội.

## 11. Tài liệu tham khảo
- Google *SRE Book*: [Being on-call](https://sre.google/sre-book/being-on-call/) · *Workbook*: [On-call](https://sre.google/workbook/on-call/) · [Eliminating toil](https://sre.google/workbook/eliminating-toil/).
- PagerDuty, [Incident response docs](https://response.pagerduty.com/) · [Prometheus Operator runbooks](https://runbooks.prometheus-operator.dev/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-10](../10-incident-management/README.md)
