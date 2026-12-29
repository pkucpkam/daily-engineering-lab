---
id: LEAD-03
title: "Tạo đồng thuận kỹ thuật và ảnh hưởng không cần chức danh"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [CQ-09, LEAD-01]
related_lessons: [CQ-09, LEAD-01, LEAD-04, LEAD-07]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-03 · Tạo đồng thuận kỹ thuật và ảnh hưởng không cần chức danh

> **TL;DR** — Ý đúng mà không ai làm theo thì kết quả bằng ý sai.
> - Quyết định phần lớn xảy ra **trước** cuộc họp, trong các cuộc nói chuyện 1–1.
> - Nói rõ ai quyết, quyết kiểu gì, trước ngày nào. Phần lớn tranh cãi kéo dài là vì thiếu ba điều đó.
> - Tìm *lợi ích* phía sau ý kiến. Hai người cãi về Kafka thường đang lo hai chuyện khác nhau.
> - Bất đồng thì viết ra điều kiện nào sẽ làm bạn đổi ý, rồi đi đo.
> - Quyết rồi thì làm hết sức, kể cả khi không phải ý mình.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [CQ-09](../../code-quality/09-design-docs-adr/README.md), [LEAD-01](../01-architecture-from-quality-attributes/README.md) |

**Phạm vi bắt buộc**
- vòng đời một RFC từ ý tưởng tới triển khai
- kiểu ra quyết định, vai trò
- xử lý bất đồng, phản biện
- ảnh hưởng: uy tín, thí điểm, câu chuyện

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao RFC hay nhận 60 comment rồi chết? → §3.1
- Đồng thuận có nghĩa là mọi người phải đồng ý không? → §3.2
- Hai người giỏi bất đồng và ai cũng có lý: đi tiếp thế nào? → §3.3
- Không có chức danh thì thay đổi thói quen của đội khác bằng cách nào? → §3.5

**Ý tưởng lab / demo**
- Một RFC có 9 comment thật như đời: phân loại, trả lời, viết quyết định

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
| 1 (60') | §1–§3.2 | E1–E3 | nói được ai quyết trong ba quyết định gần nhất của đội |
| 2 (90') | §3.3–§3.4 | [lab/](./lab/README.md) | viết được đoạn quyết định dưới 150 chữ |
| 3 (75') | §3.5–§8 | E6–E8 | chọn được một thay đổi nhỏ để thí điểm |

**Hướng tiếp cận:** [CQ-09](../../code-quality/09-design-docs-adr/README.md) dạy *viết* design doc. Bài này về phần khó hơn: làm cho nó được đọc, được quyết, và được làm. Luyện trên thay đổi nhỏ trước; uy tín tích từ từ.

## 1. Vấn đề: tại sao phải biết cái này?

Bạn viết RFC 12 trang đề nghị chuẩn hóa cách xử lý lỗi. 60 comment, một nửa về tên biến. Hai kỹ sư lâu năm phản đối vì hai lý do khác nhau. Cuộc họp 90 phút kết thúc bằng "để suy nghĩ thêm". Ba tháng sau, năm service có năm kiểu lỗi.

Ý tưởng không sai. Thứ thiếu là quy trình đưa một nhóm người tới một quyết định. Từ mức senior trở lên, đây là phần lớn công việc.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** xin phép xây nhà. Bạn gặp hàng xóm *trước*, biết ai lo che nắng, sửa bản vẽ, rồi mới nộp đơn. Buổi họp phường chỉ còn là thủ tục.

```mermaid
flowchart LR
    A["Vấn đề có số đo"] --> B["1–1 với 3–5 người<br/>bị ảnh hưởng nhất"]
    B --> C["RFC ngắn<br/>ghi rõ ai quyết, hạn góp ý"]
    C --> D["Góp ý bằng chữ<br/>phân loại, trả lời hết"]
    D --> E{"Còn điểm bất đồng<br/>thật sự?"}
    E -->|không| G["Quyết, ghi ADR"]
    E -->|có| F["Họp 30' chỉ về điểm đó,<br/>hoặc thử nghiệm"]
    F --> G --> H["Thí điểm → đo → mở rộng"]
```

**Chỗ ẩn dụ không còn đúng:** hàng xóm không phải ở trong nhà bạn. Đồng nghiệp sẽ *sống cùng* quyết định, và người bị ép sẽ tìm cách lách. Vì vậy cách quyết quan trọng gần bằng nội dung quyết.

## 3. Cơ chế bên trong

### 3.1 Vì sao RFC chết
| Triệu chứng | Nguyên nhân | Cách tránh |
| :--- | :--- | :--- |
| 60 comment vụn vặt | người đọc không biết bạn cần gì | đầu RFC ghi: "Cần ý kiến về §3 và §5. Tên và định dạng sẽ bàn trong PR" |
| Phản đối nặng ở phút cuối | người bị ảnh hưởng nhất đọc lần đầu cùng mọi người | nói chuyện 1–1 trước |
| "Để suy nghĩ thêm" | không ai biết mình có quyền quyết | ghi tên người quyết và ngày |
| Không ai comment | quá dài, hoặc không ai thấy liên quan | 2 trang đầu đủ để quyết; hỏi đích danh từng người một câu cụ thể |
| Duyệt rồi không ai làm | duyệt ý tưởng, không duyệt công việc | RFC có người làm, bước đầu tiên, ngày |

Khi nói 1–1, mang **vấn đề** đi trước giải pháp: "Tuần qua tôi thấy 3 sự cố do lỗi bị nuốt. Phía anh có gặp không?" Người góp vào định nghĩa vấn đề sẽ bênh giải pháp.

### 3.2 Bốn kiểu quyết định
| Kiểu | Dùng khi |
| :--- | :--- |
| Một người quyết, báo lại | dễ đảo ngược, ảnh hưởng hẹp |
| **Một người quyết sau khi hỏi** | mặc định cho quyết định kỹ thuật |
| Đồng ý không phản đối (*consent*) | cả nhóm phải sống cùng nó |
| Đồng thuận hoàn toàn | hiếm, chậm; chỉ khi thật sự cần mọi người |

*Consent* hỏi "có ai thấy điều này **gây hại tới mức không chấp nhận được** không?", khác với "ai cũng thích chứ?". Phần lớn tranh luận vô tận là do hỏi câu thứ hai.

Nói trước đang dùng kiểu nào. Hỏi ý kiến khi đã quyết xong rồi là cách nhanh nhất để lần sau không ai góp ý nữa.

### 3.3 Bất đồng
1. **Nhắc lại ý họ tới khi họ nói "đúng".** Thường ở bước này đã thấy hai bên nói về hai chuyện.
2. **Tìm lợi ích sau lập trường.** "Không dùng Kafka" có thể là: sợ trực đêm, hết ngân sách, hay từng bị nó làm khổ. Mỗi cái có lời giải riêng, không cái nào là "chứng minh Kafka tốt".
3. **Tách loại bất đồng.** Về *sự thật* ("nó có chịu được 5.000 msg/s không?") thì đo. Về *ưu tiên* ("đơn giản hay nhanh?") thì người chịu trách nhiệm về mục tiêu quyết. Đo không giải quyết được loại thứ hai.
4. **Hỏi điều kiện đổi ý.** "Số liệu nào sẽ làm anh đổi ý?" và tự trả lời trước. Người không có điều kiện nào thì không đang tranh luận về kỹ thuật.
5. **Vẫn kẹt sau một vòng?** Hai bên viết *chung* nửa trang: đồng ý gì, bất đồng gì, mỗi hướng mất gì. Đưa cho người quyết. Đưa lên cấp trên theo cách này là bình thường; đi riêng một mình thì không.

### 3.4 Quyết rồi thì theo
"Không đồng ý nhưng cam kết" có hai nửa. Trước khi quyết, bạn có *nghĩa vụ* nói ra. Sau khi quyết, bạn làm hết sức, không nói "đã bảo mà". Để làm được, bản quyết định phải **ghi lại phản đối** kèm dấu hiệu xem lại: "Nam lo chi phí vận hành. Nếu quá 4 giờ mỗi tuần sau 2 tháng, ta bàn lại." Người được ghi lại sẽ dễ cam kết hơn người bị bác.

### 3.5 Ảnh hưởng khi không có quyền
Không ra lệnh được cho đội khác thì làm cho việc đúng **dễ hơn** việc cũ:

1. **Làm cho mình trước.** Một service, có số trước và sau.
2. **Tìm một đội đang đau.** Người đang khổ vì vấn đề này sẽ thử. Đừng bắt đầu với người hoài nghi nhất.
3. **Giảm chi phí theo.** Thư viện, template, PR làm sẵn cho họ. "Đọc tài liệu 20 trang" là chi phí; "merge PR này" thì không.
4. **Để họ kể.** Một đội khác nói "bớt được nửa số lần bị gọi đêm" mạnh hơn mười slide của bạn.
5. **Đặt làm mặc định.** Project mới sinh ra đã có sẵn.

Uy tín là tài khoản: nạp bằng việc giữ lời, nhận sai công khai, giúp người khác được ghi công; rút mỗi lần bạn đòi người ta tin khi chưa có bằng chứng.

### 3.6 Nói với người không làm kỹ thuật
Kết luận trước, lý do sau. Đổi thuật ngữ thành hậu quả: không phải "hệ thống thiếu idempotency", mà là "tháng trước 40 khách bị trừ tiền hai lần; sửa mất hai tuần". Đưa ra lựa chọn thay vì một yêu cầu, và nói rõ bạn đề nghị cái nào.

## 4. Minh họa

### 4.1 Sai
> "Theo best practice thì phải dùng event-driven. Google cũng làm vậy. Mọi người xem RFC và cho ý kiến nhé."

### 4.2 Đúng
> "Quý này 3 trong 5 sự cố nặng do gọi đồng bộ sang kho. Đề nghị chuyển *riêng* bước giữ hàng sang sự kiện. Mất: đơn có trạng thái 'đang xử lý' vài giây. Phương án khác: circuit breaker, rẻ hơn, chặn được 1 trong 3. **Người quyết: Hà. Hạn góp ý: thứ Sáu.** Cần nhất: ý kiến của đội kho về §4, của CSKH về màn hình 'đang xử lý'."

### 4.3 Legacy corner
Ở đội giữ hệ cũ lâu năm, "từ trước tới nay vẫn thế" thường che một lý do có thật mà không ai còn nhớ. Hỏi "lần gần nhất có người đổi chỗ này thì chuyện gì xảy ra?". Bạn được hai thứ: một ràng buộc chưa có trong tài liệu, và lòng tin của người kể.

## 5. Quan sát & đo đạc

- Thời gian từ lúc mở RFC tới lúc quyết. Quá 3 tuần là quy trình có vấn đề, không phải nội dung.
- Bao nhiêu quyết định được *làm* sau 3 tháng?
- Ai chưa từng nói gì trong các cuộc họp? Hỏi riêng họ.

## 6. Trade-offs & khi nào KHÔNG dùng

| Tình huống | Làm |
| :--- | :--- |
| Đang có sự cố | một người chỉ huy quyết ngay; bàn sau ([OBS-10](../../../02-devops-and-cloud/observability-sre/10-incident-management/README.md)) |
| Đảo ngược trong một ngày | cứ làm, báo lại |
| Ảnh hưởng ba đội trở lên, khó đảo ngược | đủ quy trình |
| Đã có quyết định từ trên | đừng giả vờ hỏi ý kiến; chỉ bàn cách làm |

## 7. Cạm bẫy

1. **Thắng tranh luận, thua đội** → họ làm chậm, làm nửa vời → chọn điểm đáng đấu; nhường phần còn lại.
2. **Đồng thuận giả** → im lặng được hiểu là đồng ý → hỏi đích danh: "Điều gì làm chị lo nhất?"
3. **Lấy tên hãng lớn làm lý do** → họ có ràng buộc khác bạn → dùng số của mình.
4. **Người to tiếng quyết** → viết trước, nói sau; vòng đầu ai cũng viết.

## 8. Liên hệ thực tế công việc

Chọn một phiền toái *nhỏ* mà cả đội cùng than. Đo nó trong một tuần (bao nhiêu phút, bao nhiêu lần). Nói với ba người. Viết một trang. Làm thử trong hai tuần. Đây là bài tập đầy đủ, chỉ thu nhỏ.

## 9. Self-check — Explain-back

1. Vì sao nên nói chuyện 1–1 trước khi gửi RFC, và mang gì tới cuộc nói chuyện đó?
2. "Consent" khác "đồng thuận hoàn toàn" ở câu hỏi nào?
3. Phân biệt bất đồng về sự thật và bất đồng về ưu tiên. Mỗi loại giải quyết thế nào?
4. "Không đồng ý nhưng cam kết" đòi hỏi gì ở người phản đối, và gì ở người quyết?
5. Nêu ba cách làm một đội khác thay đổi khi bạn không có quyền ra lệnh.

## 10. Cheatsheet 1 trang

- Vấn đề có số → 1–1 → RFC 2 trang → trả lời hết → quyết → thí điểm.
- Đầu RFC: ai quyết, kiểu gì, hạn nào, cần ý kiến về mục nào.
- Lập trường → lợi ích → điều kiện đổi ý.
- Sự thật thì đo; ưu tiên thì người chịu trách nhiệm quyết.
- Ghi lại phản đối và dấu hiệu xem lại.
- Làm cho việc đúng thành việc dễ nhất.

## 11. Tài liệu tham khảo

- *Staff Engineer* (Will Larson) và [staffeng.com](https://staffeng.com/): ảnh hưởng không cần chức danh.
- *The Staff Engineer's Path* (Tanya Reilly).
- *Getting to Yes* (Fisher, Ury): lợi ích và lập trường.
- [RFC 7282](https://www.rfc-editor.org/rfc/rfc7282): "rough consensus" ở IETF, xử lý phản đối bằng lý lẽ thay vì đếm phiếu.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
