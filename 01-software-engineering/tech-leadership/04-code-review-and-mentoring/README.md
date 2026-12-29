---
id: LEAD-04
title: "Code review có chiều sâu và kèm người khác"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [CQ-02, CQ-07]
related_lessons: [CQ-02, CQ-03, CQ-07, AI-01, SEC-01, LEAD-03]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-04 · Code review có chiều sâu và kèm người khác

> **TL;DR** — Review tốt làm hai việc: chặn lỗi đắt, và làm người viết giỏi lên.
> - Đọc theo thứ tự: mục đích → thiết kế → đúng đắn → test → dễ đọc. Đừng bắt đầu bằng tên biến.
> - Máy bắt được thì để máy bắt. Người lo thứ máy không thấy.
> - Mỗi nhận xét nói rõ: chặn hay gợi ý, hậu quả cụ thể, hướng sửa.
> - Trả lời trong ngày. Review chậm làm PR to ra, PR to làm review hời hợt.
> - Kèm người là giao việc *hơi quá sức* rồi đỡ đúng lúc, không phải làm thay.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [CQ-02](../../code-quality/02-cohesion-coupling-deep-modules/README.md), [CQ-07](../../code-quality/07-test-pyramid-mocking/README.md) |

**Phạm vi bắt buộc**
- quy trình đọc một PR
- viết nhận xét
- tốc độ và kích thước PR, review code do AI viết
- kèm người: giao việc, hỏi, phản hồi

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- PR 1.200 dòng, có 30 phút: đọc gì trước? → §3.1
- Làm sao nhận xét mà không làm người ta co lại? → §3.3
- Review code AI sinh ra khác gì? → §3.5
- Khi nào nên cho câu trả lời, khi nào nên hỏi lại? → §3.6

**Ý tưởng lab / demo**
- PR 60 dòng có 7 vấn đề ở nhiều mức; viết nhận xét rồi so

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | [lab/](./lab/README.md) | tìm được lỗi nặng nhất trước lỗi đặt tên |
| 2 (75') | §3.4–§3.7 | E5, E6 | viết lại được nhận xét gắt thành nhận xét có ích |
| 3 (60') | §4–§8 | E7, E8 | có kế hoạch 6 tuần cho một người thật |

**Hướng tiếp cận:** xem lại 10 nhận xét gần nhất của chính bạn. Bao nhiêu cái máy làm được? Bao nhiêu cái dạy được điều gì?

## 1. Vấn đề: tại sao phải biết cái này?

PR có 14 nhận xét: 11 về dấu cách và tên biến, 3 chữ "LGTM". Lên production, hai request cùng lúc trừ kho hai lần. Mọi người đều đã đọc đoạn đó; ai cũng tưởng người khác đã nghĩ tới.

Ở mức staff, lượng code bạn tự viết không còn quyết định gì nhiều. Thứ nhân lên là chất lượng quyết định của *những người khác*, và review là nơi bạn chạm vào nó mỗi ngày.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** biên tập viên. Biên tập giỏi không bắt đầu bằng lỗi chính tả. Họ hỏi: bài này nói gì, có đúng không, thiếu gì. Và bài vẫn là của tác giả.

```mermaid
flowchart TB
    A["1. Mục đích: vì sao có PR này? Có nên làm không?"] --> B["2. Thiết kế: đặt đúng chỗ? Đảo ngược được không?"]
    B --> C["3. Đúng đắn: ranh giới, lỗi, đồng thời, dữ liệu cũ"]
    C --> D["4. An toàn: quyền, đầu vào, bí mật, dữ liệu cá nhân"]
    D --> E["5. Test: có đỏ nếu code sai không?"]
    E --> F["6. Vận hành: log, metric, rollback, migration"]
    F --> G["7. Dễ đọc"]
    A -. "sai ở tầng 1–2 thì DỪNG, nói chuyện" .-> X["đừng viết 20 nhận xét dòng"]
```

**Chỗ ẩn dụ không còn đúng:** bài báo in xong là xong. Code còn được người khác sửa trong nhiều năm, nên câu hỏi "người sau có hiểu không?" nặng hơn.

## 3. Cơ chế bên trong

### 3.1 Đọc 1.200 dòng trong 30 phút
Không đọc nổi. Nghiên cứu ở Cisco do SmartBear công bố thấy khả năng tìm lỗi giảm rõ khi vượt khoảng 200–400 dòng một lần. Vậy:
1. (5') Đọc mô tả và ticket. Không rõ mục đích thì hỏi và *dừng*.
2. (5') Đọc test và file migration: chúng nói PR thật sự đổi gì.
3. (15') Tìm phần rủi ro nhất: tiền, quyền, đồng thời, dữ liệu không quay lại được. Đọc kỹ *chỉ* phần đó.
4. (5') Nói rõ bạn đã đọc gì: "Tôi đọc kỹ `StockService` và migration, chưa đọc phần UI."

Rồi đề nghị tách PR. "LGTM" trên 1.200 dòng là chữ ký khống.

### 3.2 Sáu câu hỏi tìm ra lỗi đắt
- Hai request cùng chạy đoạn này thì sao?
- Chết ở giữa thì sao? Chạy lại thì sao?
- Dữ liệu *đã có* trong production có thỏa giả định này không?
- Lúc deploy, bản cũ và bản mới cùng chạy thì sao?
- Người dùng khác gọi API này với id không phải của mình thì sao?
- Khi nó hỏng lúc 2 giờ sáng, log cho biết gì?

Sáu câu này đáng giá hơn mọi quy tắc trình bày, và chúng *dạy được*: đặt chúng dưới dạng câu hỏi thì lần sau người viết tự hỏi trước.

### 3.3 Viết nhận xét
Ba phần: **mức độ**, **hậu quả cụ thể**, **hướng đi**.

| Thay vì | Viết |
| :--- | :--- |
| "Sai rồi." | "**Chặn:** hai người đặt cùng lúc đều đọc `stock = 1` và cùng qua dòng 42, nên bán hai cái. Thử `UPDATE … WHERE stock >= ?` rồi kiểm số dòng nhé, ví dụ ở `WalletRepository`." |
| "Sao lại làm thế này?" | "**Hỏi:** có lý do gì không dùng `Clock` ở đây không? Tôi sợ test đỏ vào cuối tháng." |
| "Tên dở." | "**Nhỏ, không chặn:** `data` → `pendingOrders` thì đỡ phải kéo lên xem." |
| (im lặng khi thấy hay) | "Cách tách bước kiểm ra hàm riêng làm test gọn hẳn. Tôi sẽ mượn." |

Nói về code, không nói về người: "đoạn này" chứ không phải "bạn lại". Trên ba lượt qua lại mà chưa xong thì gọi điện, rồi ghi kết luận vào PR.

Mức độ rõ ràng quan trọng vì người mới không phân biệt được "tôi thích thế này" với "không sửa thì không merge", và họ sẽ sửa tất cả.

Chuẩn duyệt: PR làm hệ thống **tốt hơn trước**, không phải *hoàn hảo*. Phần còn lại mở ticket.

### 3.4 Tốc độ
Chờ review hai ngày thì người viết gộp nhiều thay đổi vào một PR cho đỡ phải chờ. PR to hơn, review chậm và hời hợt hơn. Vòng xoáy này phá bằng tốc độ: phản hồi đầu tiên trong vài giờ làm việc, dưới một ngày. PR dưới khoảng 300 dòng; tách phần dọn dẹp khỏi phần đổi hành vi.

Dấu cách, import, độ phủ, lỗi null hiển nhiên: formatter và phân tích tĩnh lo. Bạn đang nhận xét tay một thứ lần thứ ba thì viết nó thành luật.

### 3.5 Code do AI viết
Code đọc trôi chảy, tên đẹp, có chú thích, và *tự tin như nhau* dù đúng hay sai. Các dấu hiệu "code cẩu thả" quen thuộc biến mất. Vì vậy:
- Người mở PR chịu trách nhiệm từng dòng. Câu kiểm tra: "Giải thích giúp tôi đoạn này." Không giải thích được thì chưa sẵn sàng review.
- Kiểm API có thật không, phiên bản nào ([AI-01](../../ai-engineering/01-ai-assisted-dev-playbook/README.md)).
- Đọc test kỹ hơn thường lệ: test sinh ra từ code sẽ *xác nhận* hành vi hiện có, kể cả hành vi sai.
- Cảnh giác lượng: 800 dòng sinh trong 5 phút vẫn cần 800 dòng công đọc. Đẩy chi phí đó sang người review là không công bằng.

### 3.6 Kèm người
Người ta lớn lên từ việc *vừa quá sức một chút* và phản hồi nhanh. Mức độ tự chủ theo từng **loại việc**, không theo từng người:

| Mức | Bạn nói |
| :--- | :--- |
| 1. Làm mẫu | "Xem tôi làm, tôi nói ra điều tôi nghĩ" |
| 2. Làm cùng | "Bạn cầm bàn phím" |
| 3. Làm rồi xem | "Viết nửa trang cách làm trước, ta bàn 15 phút" |
| 4. Báo kết quả | "Bạn quyết, xong báo tôi" |

Lỗi hay gặp: nhảy từ 1 sang 4 rồi trách. Lỗi ngược lại: giữ người giỏi ở mức 2 mãi.

**Hỏi hay trả lời?** Họ có đủ mảnh ghép và còn thời gian thì hỏi: "Em đã loại trừ gì rồi?", "Nếu đúng như em nghĩ thì ta sẽ thấy gì trong log?". Thiếu kiến thức nền, hoặc đang có sự cố, thì trả lời thẳng rồi giải thích sau. Hỏi vòng vo khi người ta chỉ cần một câu lệnh là hành hạ, không phải dạy.

### 3.7 Phản hồi
Cụ thể, sớm, về hành vi: **tình huống → hành vi → ảnh hưởng → bàn tiếp**. "Trong buổi demo hôm qua, khi khách hỏi về trễ dữ liệu, em trả lời 'không có vấn đề gì'. Sau đó họ phát hiện trễ 10 phút và hỏi lại tôi. Lúc đó em đang nghĩ gì?" Câu hỏi cuối là thật, không phải bẫy.

Khen cũng phải cụ thể như chê. "Làm tốt lắm" không cho biết phải lặp lại điều gì.

## 4. Minh họa

### 4.1 Sai
> "Nhiều vấn đề quá. Đọc lại Clean Code đi. Không dùng field injection!!! Sao không có test?"

### 4.2 Đúng
> "Mục đích rõ và phần tách `PriceRule` gọn. Có **một điểm chặn**: trừ kho chưa an toàn khi hai người đặt cùng lúc (comment ở dòng 42). Hai câu hỏi và ba điểm nhỏ, không chặn. Sửa xong điểm chặn là tôi duyệt; phần test đồng thời nếu cần, mình ngồi cùng 20 phút."

### 4.3 Legacy corner
Trong hệ cũ, mọi file đều "xấu". Bắt người sửa hai dòng phải dọn cả class 3.000 dòng thì lần sau không ai dám đụng vào. Luật dùng được: phần *bị chạm tới* phải tốt hơn trước một chút, và có test cho hành vi vừa đổi.

## 5. Quan sát & đo đạc

- Thời gian tới phản hồi đầu tiên, trung vị và p90. Kích thước PR trung vị.
- Lỗi lọt qua review: phân loại theo sáu câu ở §3.2 để biết đội đang mù chỗ nào.
- Ai review cho ai? Một người duyệt 70% PR là nút thắt và là rủi ro.
- Đừng đếm số nhận xét để đánh giá người: bạn sẽ nhận được nhiều nhận xét.

## 6. Trade-offs & khi nào KHÔNG dùng

| Hình thức | Hợp khi |
| :--- | :--- |
| Review trước khi merge | mặc định |
| Lập trình cặp | việc khó, người mới, cần nhanh |
| Review thiết kế trước khi code | trên 3 ngày công |
| Merge rồi review sau | thay đổi rủi ro thấp, test và rollback tự động tốt |

## 7. Cạm bẫy

1. **Duyệt vì nể** → PR của người lâu năm không ai hỏi → người lâu năm chủ động mời: "Tôi không chắc dòng 80."
2. **Review thành cuộc thi** → 40 nhận xét → tối đa 5–7 điểm quan trọng mỗi vòng.
3. **Người gác cổng** → mọi thứ phải qua một người → chỉ định người duyệt thứ hai theo vùng code, dạy họ sáu câu hỏi.
4. **Làm thay** → "để anh sửa cho nhanh" → nhanh hôm nay, chậm cả năm.

## 8. Liên hệ thực tế công việc

Trong hai tuần, bắt đầu mọi nhận xét bằng `Chặn:`, `Hỏi:` hoặc `Nhỏ:`. Sau đó đếm tỉ lệ. Hỏi hai đồng nghiệp: "Nhận xét nào của tôi tháng này có ích nhất? Cái nào phiền nhất?"

## 9. Self-check — Explain-back

1. Thứ tự đọc một PR là gì? Phát hiện sai ở tầng thiết kế thì làm gì?
2. Ba phần của một nhận xét tốt? Vì sao phải ghi mức độ?
3. Review chậm làm chất lượng giảm qua cơ chế nào?
4. Review code do AI viết cần để ý thêm điều gì?
5. Khi kèm người, lúc nào nên hỏi lại, lúc nào nên trả lời thẳng?

## 10. Cheatsheet 1 trang

- Mục đích → thiết kế → đúng → an toàn → test → vận hành → dễ đọc.
- Hai request? Chết giữa chừng? Dữ liệu cũ? Hai phiên bản? Người khác? 2 giờ sáng?
- `Chặn / Hỏi / Nhỏ` + hậu quả + hướng sửa.
- Phản hồi trong ngày, PR dưới 300 dòng.
- Tốt hơn trước, không cần hoàn hảo.
- Tình huống → hành vi → ảnh hưởng.

## 11. Tài liệu tham khảo

- Google: [Code Review Developer Guide](https://google.github.io/eng-practices/review/).
- [Conventional Comments](https://conventionalcomments.org/): nhãn cho nhận xét.
- SmartBear: [Best Practices for Peer Code Review](https://smartbear.com/learn/code-review/best-practices-for-peer-code-review/) (nghiên cứu tại Cisco).
- *The Manager's Path* (Fournier), chương 2–3: mentoring, tech lead.
- *Accelerate* (Forsgren, Humble, Kim): lô nhỏ và chất lượng.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
