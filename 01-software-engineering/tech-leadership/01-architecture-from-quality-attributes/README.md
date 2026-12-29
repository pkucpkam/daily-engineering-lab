---
id: LEAD-01
title: "Kiến trúc bắt đầu từ thuộc tính chất lượng"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [SD-01, CQ-09, ARCH-11]
related_lessons: [SD-01, CQ-09, ARCH-10, ARCH-11, OBS-07, SEC-06, LEAD-05, LEAD-07, SD-10]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-01 · Kiến trúc bắt đầu từ thuộc tính chất lượng

> **TL;DR** — Chức năng hiếm khi quyết định kiến trúc. "Nhanh bao nhiêu, chết thì sao, đổi dễ không" mới quyết định.
> - Biến tính từ ("nhanh", "ổn định") thành **kịch bản có số**. Không có số thì không thiết kế, cũng không cãi nhau có ích được.
> - Các thuộc tính kéo nhau: thêm cái này là bớt cái kia. Việc của kiến trúc sư là làm cho sự đánh đổi *hiện ra*.
> - Thành phần nối tiếp thì **nhân** độ sẵn sàng. Năm cái 99,9% chỉ còn 99,5%.
> - Dự phòng chỉ có giá trị tới mức các bản hỏng *độc lập*.
> - Quyết định không được máy kiểm thì sẽ mòn dần: dùng fitness function.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [SD-01](../../system-design/framework-estimation.md), [CQ-09](../../code-quality/09-design-docs-adr/README.md), [ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md) |

**Phạm vi bắt buộc**
- kịch bản thuộc tính chất lượng, xếp ưu tiên
- đánh đổi và quyết định khó đảo ngược
- tính độ sẵn sàng của cả chuỗi
- đánh giá kiến trúc, risk storming, fitness function

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- "Hệ thống phải nhanh và ổn định": hỏi lại câu gì? → §3.1
- Năm service 99,9% ghép lại được bao nhiêu? → §3.3
- Vì sao bản dự phòng thứ ba thường không giúp gì? → §3.4
- Sáu tháng nữa làm sao biết kiến trúc còn đúng như đã vẽ? → §3.6

**Ý tưởng lab / demo**
- Tính độ sẵn sàng nối tiếp, dự phòng, và dự phòng có điểm hỏng chung

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.2 | E1–E3 | viết được kịch bản sáu phần cho hệ ở công ty |
| 2 (75') | §3.3–§3.4 | [lab/](./lab/README.md), E5 | tính nhẩm được ngân sách phút hỏng |
| 3 (120') | §3.5–§8 | E6–E8 | chạy được một buổi risk storming 60 phút |

**Hướng tiếp cận:** lấy một hệ bạn đang làm và viết ra ba con số nó *phải* đạt. Rất có thể không ai trong đội biết. Đó là phát hiện đầu tiên.

## 1. Vấn đề: tại sao phải biết cái này?

Hai đội cùng làm "đặt hàng". Một đội phục vụ 50 nhân viên nội bộ, một đội bán vé concert cho 200.000 người trong 5 phút. Danh sách chức năng gần như giống hệt. Kiến trúc thì không có gì chung.

Phần khác nhau không nằm trong tài liệu yêu cầu. Nó xuất hiện sau sáu tháng, dưới dạng câu "sao chậm thế?", khi sửa đã đắt gấp nhiều lần. Người ở mức staff là người hỏi những câu đó **trước khi** vẽ ô đầu tiên.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** kiến trúc sư xây dựng. Số phòng chỉ là một phần. Đất yếu hay cứng, có động đất không, ngân sách bao nhiêu mới quyết định móng. Và móng là thứ khó đổi nhất.

```mermaid
flowchart LR
    G["Mục tiêu kinh doanh"] --> S["Kịch bản có số<br/>(5–8 cái, xếp hạng)"]
    S --> O["2–3 phương án"]
    O --> T["Đánh đổi hiện ra<br/>điểm nhạy cảm, rủi ro"]
    T --> D["Quyết định (ADR)"]
    D --> F["Fitness function<br/>máy kiểm mỗi ngày"]
    F -. "vỡ → xem lại" .-> S
```

**Chỗ ẩn dụ không còn đúng:** nhà xây xong thì đứng yên. Phần mềm bị sửa mỗi ngày bởi người không có mặt trong buổi thiết kế. Vì vậy kiến trúc phải *được canh giữ*, không chỉ được vẽ.

## 3. Cơ chế bên trong

### 3.1 Từ tính từ tới kịch bản
Một kịch bản có sáu phần: **ai/cái gì** gây ra, **sự kiện**, **bộ phận** bị tác động, **trong hoàn cảnh nào**, **hệ phản ứng** ra sao, **đo** bằng gì.

| Nghe được | Viết lại |
| :--- | :--- |
| "Phải nhanh" | 2.000 khách cùng mở trang sản phẩm lúc flash sale; trang trả lời p99 dưới 400 ms |
| "Phải ổn định" | một máy DB chết lúc giờ cao điểm; đặt hàng chạy lại trong 60 giây, không mất đơn đã xác nhận |
| "Dễ mở rộng" | thêm một cổng thanh toán mới; một người làm trong 5 ngày, không sửa module đơn hàng |
| "Bảo mật" | nhân viên nghỉ việc; mọi quyền bị thu trong 15 phút |

Phần hay thiếu nhất là *hoàn cảnh*. "p99 400 ms" lúc nửa đêm và lúc flash sale là hai hệ khác nhau.

Người làm kinh doanh không trả lời được "bao nhiêu số chín". Hỏi kiểu khác: *"Nếu hỏng một giờ chiều thứ Sáu thì chuyện gì xảy ra? Mất bao nhiêu đơn? Có ai gọi báo chí không?"* Rồi đưa ra hai mức kèm giá: "Hỏng tối đa 4 giờ mỗi tháng, chi phí như hiện nay. Hỏng tối đa 5 phút thì thêm 60 triệu mỗi tháng và hai người trực." Giá tiền làm cho yêu cầu trở nên thật.

### 3.2 Xếp hạng và chọn
Mọi thứ đều quan trọng nghĩa là không có gì quan trọng. Cho mỗi kịch bản hai điểm: *quan trọng với kinh doanh* và *khó đạt về kỹ thuật*, mỗi điểm Cao/Vừa/Thấp. Các ô (Cao, Cao) là thứ kiến trúc phải giải quyết; thường không quá năm.

Khi so phương án, tìm hai loại điểm:
- **Điểm nhạy cảm:** một quyết định ảnh hưởng mạnh tới một thuộc tính. Ví dụ kích thước pool đối với p99.
- **Điểm đánh đổi:** một quyết định kéo hai thuộc tính theo hai hướng. Ví dụ nhân bản đồng bộ: tăng độ bền dữ liệu, tăng độ trễ ghi, và giảm độ sẵn sàng khi replica chết.

Dành thời gian theo **độ khó đảo ngược**. Chọn thư viện log: 10 phút. Chọn ranh giới service, khóa phân mảnh, định dạng sự kiện công khai: vài ngày, nhiều người xem.

### 3.3 Nối tiếp thì nhân
Đặt hàng cần gateway, auth, order, payment, DB cùng sống. Mỗi cái 99,9%:

| Cấu hình | Độ sẵn sàng | Hỏng mỗi tháng (30 ngày) |
| :--- | ---: | ---: |
| 1 thành phần | 99,9000% | 43 phút |
| 5 nối tiếp | 99,5010% | 216 phút |
| 3 nối tiếp, 2 cái chuyển sang bất đồng bộ | 99,7003% | 130 phút |

Rút ra hai điều. Hứa 99,9% mà đứng trên năm thứ 99,9% là hứa điều không thể. Và cách rẻ nhất để tăng độ sẵn sàng thường là *bớt thứ phải cùng sống*, không phải làm từng thứ tốt hơn: gửi email, tính điểm thưởng, ghi thống kê không cần nằm trong đường đặt hàng.

### 3.4 Dự phòng chỉ tốt bằng sự độc lập
Hai bản 99,9% hỏng độc lập cho 99,9999%: con số trong slide bán hàng. Thực tế có những thứ đánh sập mọi bản cùng lúc: cùng bản deploy lỗi, cùng cấu hình sai, cùng DB, cùng chứng chỉ hết hạn. Giả sử chỉ **10%** sự cố thuộc loại đó:

| | Độ sẵn sàng | Hỏng mỗi tháng |
| :--- | ---: | ---: |
| 2 bản, độc lập hoàn toàn | 99,9999% | dưới 0,1 phút |
| 2 bản, 10% nguyên nhân chung | 99,9899% | 4,4 phút |
| 3 bản, 10% nguyên nhân chung | 99,9900% | 4,3 phút |

Bản thứ ba gần như không thêm gì. Tiền nên đổ vào việc *tách nguyên nhân chung*: triển khai từng phần, cấu hình đổi dần, hai nhà cung cấp DNS. Tỉ lệ 10% là giả định; thay bằng số đếm từ các post-mortem của bạn.

### 3.5 Đánh giá kiến trúc trong một buổi
**Risk storming**, 60–90 phút, 4–6 người, gồm cả người vận hành và một người *không* thuộc đội:
1. (10') Vẽ sơ đồ lên bảng, chỉ các thành phần và mũi tên.
2. (10') Mỗi người *im lặng* viết rủi ro lên giấy nhớ, dán vào chỗ có rủi ro. Màu theo mức nặng.
3. (30') Nói về chỗ có nhiều giấy nhất, và chỗ mọi người chấm **khác nhau** nhất.
4. (10') Mỗi rủi ro nặng: giảm, chấp nhận (ai ký?), hoặc cần thử nghiệm.

Viết im lặng trước là để người mới nói được điều mà sếp chưa nói. Chỗ bất đồng quý hơn chỗ đồng ý: ở đó có người biết điều người khác không biết.

### 3.6 Canh giữ bằng máy
Fitness function là kiểm tra tự động cho một thuộc tính kiến trúc:

| Quyết định | Kiểm bằng |
| :--- | :--- |
| Module đơn hàng không biết module kho | ArchUnit, trong build ([ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md)) |
| p99 dưới 400 ms ở 2.000 req/s | load test mỗi đêm, so với ngưỡng |
| Service không gọi đồng bộ quá 2 tầng | đếm độ sâu trace hằng ngày |
| Khôi phục DB dưới 1 giờ | diễn tập mỗi quý, ghi thời gian |

Quyết định không viết được kiểm tra nào thì ít nhất phải có ngày xem lại trong ADR.

## 4. Minh họa

### 4.1 Sai
> "Chúng ta dùng microservices, Kafka và Kubernetes để hệ thống có khả năng mở rộng, hiệu năng cao và dễ bảo trì."

Không có số, không có đánh đổi, không có phương án bị loại. Câu này dán được vào mọi hệ thống, nên nó không nói gì về hệ này.

### 4.2 Đúng
> "Ba kịch bản quyết định: (1) flash sale 2.000 đơn/s trong 5 phút; (2) mất một AZ thì đặt hàng chạy lại dưới 60 s; (3) đội 6 người, thêm cổng thanh toán trong 5 ngày. Chọn modular monolith hai AZ với hàng đợi trước phần trừ kho. Mất: mọi module deploy cùng nhau. Xem lại khi quá 3 đội cùng sửa, hoặc khi đỉnh vượt 5.000 đơn/s."

### 4.3 Legacy corner
Hệ cũ có kiến trúc *thật*, khác với sơ đồ. Đo trước: lấy thời gian hỏng 12 tháng qua, p99 hiện tại, thời gian trung bình để thêm một tính năng. Đó là các kịch bản đang được đáp ứng. Mọi đề xuất "hiện đại hóa" phải nói nó làm con số nào tốt lên.

## 5. Quan sát & đo đạc

- Mỗi kịch bản hạng cao có một chỉ số và một người chịu trách nhiệm.
- Tỉ lệ sự cố có nguyên nhân chung, đếm từ post-mortem: đầu vào thật cho §3.4.
- Số ngoại lệ được cấp cho fitness function, và tuổi của chúng. Tăng dần là kiến trúc đang mòn.

## 6. Trade-offs & khi nào KHÔNG dùng

| Mức làm | Khi nào |
| :--- | :--- |
| Ba kịch bản viết trên giấy | mọi dự án trên hai tuần |
| Risk storming 60 phút | thay đổi khó đảo ngược, hoặc nhiều đội |
| Đánh giá chính thức (ATAM) | hệ lớn, nhiều bên, sai thì rất đắt |
| Không làm gì | bản thử nghiệm sẽ vứt đi, *và* có ngày vứt |

## 7. Cạm bẫy production

1. **SLA không thể đạt** → ký 99,95% trong khi phụ thuộc cổng thanh toán 99,9% → nhân cả chuỗi trước khi ký.
2. **Dự phòng chết cùng nhau** → hai bản dùng chung một cấu hình được đổi cùng lúc → đổi từng bản.
3. **Thiết kế cho 100 lần tải không bao giờ tới** → số do kỹ sư tự nghĩ → hỏi nguồn của con số; thiết kế cho 3–10 lần hiện tại, ghi điểm phải đổi.
4. **Sơ đồ đúng một ngày** → không có kiểm tra tự động → fitness function.

## 8. Liên hệ thực tế công việc

Tuần này: viết ba kịch bản cho hệ của bạn, đưa cho người phụ trách sản phẩm và người vận hành, *tách riêng*. So câu trả lời. Khoảng cách giữa hai người là việc đầu tiên của bạn.

## 9. Self-check — Explain-back

1. Sáu phần của một kịch bản chất lượng là gì? Viết lại "hệ thống phải ổn định" thành một kịch bản.
2. Điểm nhạy cảm và điểm đánh đổi khác nhau thế nào? Mỗi loại một ví dụ.
3. Năm thành phần 99,9% nối tiếp được khoảng bao nhiêu? Cách rẻ nhất để tăng?
4. Vì sao thêm bản dự phòng thứ ba có thể gần như vô ích?
5. Fitness function là gì? Cho một ví dụ không phải ArchUnit.

## 10. Cheatsheet 1 trang

- Tính từ → kịch bản có số và hoàn cảnh.
- Xếp hạng (quan trọng × khó), giải năm cái đầu.
- 99,9% = 43 phút mỗi tháng. Nối tiếp thì nhân.
- Bớt phụ thuộc đồng bộ trước, thêm bản dự phòng sau.
- Thời gian bàn tỉ lệ với độ khó đảo ngược.
- Quyết định nào cũng cần một thứ canh giữ nó.

## 11. Tài liệu tham khảo

- *Software Architecture in Practice* (Bass, Clements, Kazman): kịch bản sáu phần, ATAM.
- *Building Evolutionary Architectures* (Ford, Parsons, Kua): fitness function.
- [Risk storming](https://riskstorming.com/) (Simon Brown).
- Google SRE Book: [Embracing Risk](https://sre.google/sre-book/embracing-risk/).
- AWS: [Static stability using Availability Zones](https://aws.amazon.com/builders-library/static-stability-using-availability-zones/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
