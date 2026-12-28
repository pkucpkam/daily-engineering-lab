---
id: CQ-09
title: "Viết design doc và ADR"
domain: 01-software-engineering/code-quality
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CQ-02]
related_lessons: [ARCH-11, ARCH-13, SD-01, SEC-06, OBS-10]
related_existing: []
last_updated: 2026-12-28
---

# CQ-09 · Viết design doc và ADR

> **TL;DR** — Design doc là chỗ **sai cho rẻ**: sửa một đoạn văn tốn 10 phút, sửa một hệ đã chạy tốn cả quý.
> - Viết để *ra một quyết định*, không phải để có tài liệu. Dòng đầu tiên nên nói quyết định đó là gì.
> - Bốn phần tạo ra giá trị: **vấn đề có số**, **không phải mục tiêu**, **phương án khác**, **khi hỏng thì sao**. Sơ đồ đẹp không thay được chúng.
> - **ADR** ghi lại *một* quyết định đã chốt, trong một trang, và không sửa về sau: đổi ý thì viết ADR mới thay thế.
> - Việc nhỏ, dễ quay lại thì đừng viết doc.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Code Quality, Refactoring & Testing |
| **Tiên quyết** | [CQ-02](../02-cohesion-coupling-deep-modules/README.md) |

**Phạm vi bắt buộc**
- khi nào cần design doc, khi nào ADR, khi nào không cần gì
- goals và non-goals đo được
- phương án khác, gồm "không làm gì"
- failure mode, rollout, rollback
- quy trình review và cách góp ý
- ADR: ghi một quyết định, không sửa lịch sử

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao mục "không phải mục tiêu" quan trọng ngang mục tiêu? → §3.2
- Design doc khác ADR ở đâu? → §3.1
- Vì sao một doc được mọi người khen mà dự án vẫn hỏng? → §3.5

**Ý tưởng lab / demo**
- Review một design doc có lỗi cài sẵn, rồi viết lại

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2, E3 | viết lại được một mục tiêu mơ hồ thành đo được |
| 2 (75') | §3.4–§5 | [lab/](./lab/README.md): review doc có lỗi | tìm được ít nhất 8 trên 12 vấn đề |
| 3 (cuối tuần) | §6–§8 | E5–E7 | có một ADR thật trong Project 1 |

**Hướng tiếp cận:** viết mục 2, 3, 7 (vấn đề, mục tiêu, phương án khác) **trước** mục thiết kế. Nếu ba mục đó khó viết thì bạn chưa hiểu bài toán, và đó là phát hiện giá trị nhất của cả bài doc.

## 1. Vấn đề: tại sao phải biết cái này?

Một kỹ sư làm 6 tuần cho hệ thông báo mới. Ở buổi demo, người của đội vận hành hỏi: "Khi nhà cung cấp SMS chết thì sao?" Không ai biết. Người của đội pháp chế hỏi: "Số điện thoại lưu bao lâu?" Phải làm lại 3 tuần.

Cả hai câu hỏi trả lời được trong một giờ, nếu có ai hỏi ở tuần đầu.

Một năm sau có người mới vào: "Sao lại dùng RabbitMQ mà không phải Kafka?" Người quyết định đã nghỉ. Không ai dám đổi, cũng không ai biết có *nên* đổi không.

Tình huống đầu thiếu design doc. Tình huống sau thiếu ADR.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** design doc là **bản vẽ đưa cho hàng xóm xem trước khi xây**. Mục đích không phải khoe bản vẽ mà để ai đó nói "chỗ này có ống nước ngầm". ADR là **biển đồng gắn trên tường**: năm nào, vì sao tường ở đây.

```mermaid
flowchart LR
    I[Ý tưởng] --> Q{"Khó quay lại, hoặc chạm nhiều đội?"}
    Q -->|không| C[Viết code, mô tả trong PR]
    Q -->|có| D[Nháp design doc]
    D --> R[Review: tìm chỗ sai]
    R -->|vấn đề chưa rõ| D
    R --> K[Quyết định]
    K --> A["ADR cho từng lựa chọn lớn"]
    K --> B[Làm]
    B -->|thực tế khác giả định| A2["ADR mới, thay thế ADR cũ"]
```

**Chỗ ẩn dụ không còn đúng:** nhà xây xong giống bản vẽ. Phần mềm sẽ khác design doc sau vài tháng, và đó là bình thường. Doc là ảnh chụp *lúc quyết định*, không phải tài liệu mô tả hệ hiện tại.

## 3. Cơ chế bên trong

### 3.1 Chọn đúng loại tài liệu

| | Mô tả trong PR | ADR | Design doc |
| :--- | :--- | :--- | :--- |
| Trả lời | thay đổi này làm gì | *vì sao chọn X* | *giải bài toán này thế nào* |
| Dài | vài dòng | một trang | 3–10 trang |
| Viết khi | luôn | lựa chọn sẽ bị hỏi lại | trước khi làm |
| Sống bao lâu | theo commit | mãi mãi, không sửa | tới khi làm xong |

Viết design doc khi có ít nhất hai điều: hơn hai tuần công; chạm từ hai đội trở lên; đụng dữ liệu, tiền hoặc bảo mật; **khó quay lại**; có người giỏi đang không đồng ý với nhau.

"Khó quay lại" là tiêu chí nặng nhất. Thư viện log đổi được trong một ngày, cứ chọn đi. Khóa phân vùng Kafka và cấu trúc DB thì theo bạn nhiều năm.

### 3.2 Mục tiêu và *không phải mục tiêu*

Mục tiêu tốt có thể **trượt**. "Hệ thống nhanh và ổn định" thì không trượt được, nên vô dụng.

| Mơ hồ | Đo được |
| :--- | :--- |
| Nhanh hơn | p99 của `POST /orders` từ 800 ms xuống dưới 200 ms ở 300 req/s |
| Đáng tin | không mất thông báo giao dịch; trễ tối đa 60 giây trong 99,9% trường hợp |
| Dễ mở rộng | thêm một kênh gửi mới trong 2 ngày, không sửa service khác |

**Không phải mục tiêu** là thứ người đọc *hợp lý mà tưởng là có*, và bạn chủ động không làm: "Không hỗ trợ gửi theo lịch". "Không làm website" cho một hệ backend thì chẳng ai tưởng, không cần ghi.

Vì sao nó quan trọng ngang mục tiêu? Đa số tranh cãi muộn đến từ kỳ vọng không nói ra. Mục này kéo cuộc tranh cãi về lúc nó còn rẻ, và cho bạn chỗ để trỏ vào khi phạm vi phình ra.

### 3.3 Phương án khác: phần chứng minh bạn đã suy nghĩ

- Luôn có dòng **"không làm gì"**. Đôi khi nó thắng.
- Trình bày phương án khác đủ hấp dẫn để *người ủng hộ nó gật đầu*. Phương án dựng lên để đánh đổ thì ai cũng thấy.
- Loại vì **tiêu chí đã nêu** ở mục mục tiêu và ràng buộc, không vì tiêu chí mới xuất hiện ở đây.
- Nêu cái giá của phương án bạn chọn. Doc không có nhược điểm là doc chưa xong.

### 3.4 Khi hỏng thì sao, và làm sao quay lại

Đi qua từng mũi tên trong sơ đồ, hỏi bốn câu: bên kia **chết**? **chậm**? trả lời **hai lần**? trả lời **sai**? ([DIST-01](../../distributed-systems/01-fallacies/README.md)). Mỗi câu ghi ba thứ: người dùng thấy gì, hệ thống làm gì, *ai biết và biết bằng cách nào*.

Mục triển khai phải chỉ ra **điểm không quay lại**: bước mà sau đó rollback code không cứu được (đã xóa cột, đã gửi email, đã phát event). Đặt kiểm tra kỹ nhất ngay trước bước đó.

Ước lượng tải bằng phép tính ghi ra giấy như [SD-01](../../system-design/framework-estimation.md): người đọc kiểm tra được phép tính, không kiểm tra được cảm giác.

### 3.5 Review: vì sao doc được khen mà dự án vẫn hỏng?

Vì mọi người góp ý *chữ* thay vì *quyết định*: sửa chính tả ở mục 1, không ai hỏi về mục 6. Cách tránh:

**Người viết**
1. Cho *một* người xem bản nháp xấu trước, để biết có đang giải đúng bài toán không.
2. Mời đích danh người có thể nói "không": người vận hành, người bảo mật, người từng thất bại với việc tương tự.
3. Nói rõ cần góp ý gì: "Tôi lo nhất mục 5.2 và bước 3 của triển khai".
4. Đặt hạn. Im lặng đến hết hạn thì sao cũng nói trước.
5. Trả lời mọi góp ý, kể cả "không làm, vì…". Góp ý lặp lại ba lần nghĩa là doc viết chưa rõ.

**Người review**, đọc theo thứ tự: (1) vấn đề có thật không? (2) mục tiêu có đo được không? (3) có phương án rẻ hơn không? (4) hỏng thì sao? (5) quay lại thế nào? Đánh nhãn góp ý: **chặn**, **câu hỏi**, **gợi ý**. Góp ý vào thiết kế, không vào người.

Khi hai bên không thống nhất: viết rõ *hai bên đồng ý điều gì, khác nhau ở giả định nào*, rồi tìm cách đo giả định đó. Không đo được thì người chịu trách nhiệm quyết, và ý kiến phản đối được ghi lại trong ADR.

### 3.6 ADR: một quyết định, một trang

Theo [template của repo](../../../docs/templates/adr-template.md): Context, Options, Decision, Consequences. Luật:

- **Không sửa ADR đã chấp nhận.** Đổi ý thì viết ADR mới, đánh dấu cái cũ `Superseded by ADR-0012`. Giá trị nằm ở lịch sử suy nghĩ.
- Context viết cho người đọc *hai năm sau*, không biết gì: số tải, số người, hạn chót lúc đó.
- Consequences phải có phần xấu và **điều kiện xem lại**: "xem lại khi vượt 5.000 tin/giây hoặc có đội thứ ba cần đọc".
- Để trong git cạnh code. Tài liệu ở nơi khác sẽ thất lạc.

## 4. Minh họa: cùng một quyết định, hai cách viết

**Kém:**
> Chúng tôi chọn Kafka vì nó có khả năng mở rộng cao, hiệu năng tốt và được nhiều công ty lớn sử dụng.

Không có bài toán, không có số, không có phương án khác. Câu này đúng cho mọi dự án nên không nói gì về dự án này.

**Tốt:**
> **Context.** Đơn hàng cần báo cho 3 hệ (kho, email, báo cáo). Đỉnh 60 đơn/giây. Đội 4 người, đang vận hành PostgreSQL, chưa ai vận hành Kafka. Báo cáo cần đọc lại dữ liệu 30 ngày.
> **Options.** (1) Bảng outbox và polling trên PostgreSQL. (2) RabbitMQ. (3) Kafka.
> **Decision.** (1). 60/giây nằm trong khả năng của PostgreSQL, và không thêm hệ mới để trực. RabbitMQ không cho đọc lại. Kafka đáp ứng hết nhưng cần người vận hành mà ta chưa có.
> **Consequences.** Ba hệ phụ thuộc bảng `outbox`; polling thêm trễ khoảng 1 giây; phải tự dọn bảng. **Xem lại khi** có hệ thứ sáu cần đọc, hoặc vượt 1.000/giây.

Người đọc không đồng ý vẫn biết chính xác cần phản bác con số nào.

### 4.1 Khi công ty chưa có văn hóa này

Đừng đề xuất "quy trình mới". Tự viết một trang cho việc *của bạn*, gửi hai người kèm một câu hỏi cụ thể. Ở nơi bắt buộc tài liệu Word theo mẫu, vẫn chèn được ba mục hữu ích nhất: phương án khác, khi hỏng, cách quay lại.

## 5. Quan sát & đo đạc: doc có tốt không?

- **Thử 5 phút:** người ngoài đội đọc mục 1 rồi nói lại vấn đề và quyết định. Nói sai thì viết lại mục 1.
- Số câu hỏi *phát hiện lúc review* so với *lúc đã code*.
- Sau 3 tháng, đọc lại: giả định nào sai? Ghi vào cuối doc. Đây là cách ước lượng giỏi lên.
- ADR nào bị hỏi lại nhiều lần? Context của nó thiếu.

## 6. Trade-offs & khi nào KHÔNG dùng

| Tình huống | Làm gì |
| :--- | :--- |
| Sửa lỗi, việc vài ngày, dễ quay lại | mô tả trong PR |
| Chưa biết có làm được không | **làm thử** 1–2 ngày rồi mới viết, kèm kết quả |
| Chọn thư viện trong một service | ADR ngắn |
| Đang cháy | xử lý trước, post-mortem sau ([OBS-10](../../../02-devops-and-cloud/observability-sre/10-incident-management/README.md)) |
| Quyết định đã chốt từ trên | ADR ghi thật là đã chốt vì sao; đừng diễn một cuộc review |

Doc dài hơn 10 trang thường là hai doc.

## 7. Cạm bẫy thường gặp

1. **Viết sau khi code xong** — review thành thủ tục → doc bị coi là giấy tờ → viết khi còn đổi được ý.
2. **Giải pháp nằm trong tiêu đề** ("Chuyển sang Kafka") — không ai còn bàn về vấn đề → đặt tên theo vấn đề ("Báo đơn hàng cho nhiều hệ").
3. **Mục tiêu không trượt được** — không biết khi nào xong → thêm số và cách đo.
4. **Không có nhược điểm** — người đọc mất tin → tự nêu ba điều đáng lo nhất.
5. **Duyệt bởi "cả team"** — không ai thật sự đọc → tên người cụ thể và hạn.
6. **Sửa ADR cũ cho khớp hiện tại** — mất lý do lịch sử → ADR mới thay thế.
7. **Để AI viết cả bài** — chữ trơn tru, không có suy nghĩ, tác giả không bảo vệ được → tự viết mục 2, 3, 7 trước, rồi dùng AI *phản biện* ("tìm failure mode tôi bỏ sót").

## 8. Liên hệ thực tế công việc

Tuần này: tìm một quyết định trong hệ của bạn mà người mới hay hỏi "sao lại thế". Hỏi người còn nhớ, viết một ADR hồi tố (ghi rõ là hồi tố, ngày viết và ngày quyết định). Một trang, 30 phút.

## 9. Self-check — Explain-back

1. Khi nào viết design doc, khi nào ADR, khi nào không viết gì?
2. Cho ví dụ một "không phải mục tiêu" tốt và một cái vô dụng.
3. Bốn câu hỏi cho mỗi mũi tên trong sơ đồ là gì?
4. "Điểm không quay lại" là gì? Cho ví dụ.
5. Vì sao không sửa ADR đã chấp nhận?

## 10. Cheatsheet 1 trang

- Viết vấn đề, mục tiêu, phương án khác trước. Thiết kế sau.
- Mục tiêu phải trượt được. Không-phải-mục-tiêu phải là thứ người ta tưởng là có.
- Luôn có "không làm gì" và nhược điểm của phương án được chọn.
- Mỗi mũi tên: chết, chậm, lặp, sai.
- Đánh dấu điểm không quay lại.
- Review: chặn / câu hỏi / gợi ý. Người duyệt có tên, có hạn.
- ADR: một trang, bất biến, có điều kiện xem lại.

## 11. Tài liệu tham khảo

- Malte Ubl — [Design Docs at Google](https://www.industrialempathy.com/posts/design-docs-at-google/).
- Michael Nygard — [Documenting Architecture Decisions](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions): bài gốc về ADR.
- [adr.github.io](https://adr.github.io/) — các mẫu ADR.
- [Google Technical Writing](https://developers.google.com/tech-writing) — khóa miễn phí về viết rõ.
- Template của repo: [design-doc](../../../docs/templates/design-doc-template.md), [ADR](../../../docs/templates/adr-template.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
