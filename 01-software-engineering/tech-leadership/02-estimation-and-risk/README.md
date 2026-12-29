---
id: LEAD-02
title: "Ước lượng, dự báo và quản lý rủi ro dự án"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [CQ-09, PERF-01]
related_lessons: [CQ-09, PERF-01, PERF-02, LEAD-01, LEAD-05, LEAD-06]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-02 · Ước lượng, dự báo và quản lý rủi ro dự án

> **TL;DR** — Ước lượng là một **phân phối**, không phải một con số. Cam kết là một quyết định dựa trên nó.
> - Lấy việc chia cho tốc độ trung bình ra ngày mà bạn chỉ có khoảng 50% cơ hội kịp.
> - Dự báo từ dữ liệu quá khứ của đội tốt hơn cộng các con số đoán.
> - Phạm vi luôn phình. Không tính điều đó, xác suất kịp trong lab rơi từ 54% xuống 8%.
> - Làm phần rủi ro nhất trước. Dự án "xong 90%" trong nhiều tháng là dự án để rủi ro ở cuối.
> - Tin xấu báo sớm là thông tin. Báo muộn là sự cố.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [CQ-09](../../code-quality/09-design-docs-adr/README.md), [PERF-01](../../performance/01-measure-first/README.md) |

**Phạm vi bắt buộc**
- ước lượng, mục tiêu, cam kết
- dự báo từ thông lượng, Monte Carlo
- chia nhỏ, lát cắt dọc, spike
- sổ rủi ro, báo cáo trạng thái trung thực

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Sếp hỏi "bao lâu?" ngay trong cuộc họp: trả lời gì? → §3.1
- Vì sao lấy trung bình lại trễ một nửa số lần? → §3.2
- Bị ép hạn chót thì thương lượng cái gì? → §3.5
- Phát hiện dự án trễ sớm bằng dấu hiệu nào? → §3.6

**Ý tưởng lab / demo**
- Monte Carlo từ thông lượng 12 tuần, có và không có phình phạm vi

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
| 1 (60') | §1–§3.2 | E1–E3; [lab/](./lab/README.md) | nói được P50 và P85 bằng lời thường |
| 2 (75') | §3.3–§3.6 | E5, E6 | chia được một epic thành lát cắt dọc |
| 3 (90') | §4–§8 | E7, E8 | viết được báo cáo trạng thái có tin xấu |

**Hướng tiếp cận:** từ hôm nay, mỗi lần ước lượng hãy ghi lại *khoảng* của bạn, rồi ghi thời gian thật. Sau 20 lần, bạn biết mình lạc quan bao nhiêu. Không ai khác biết điều đó thay bạn.

## 1. Vấn đề: tại sao phải biết cái này?

"40 việc, đội xong trung bình 4 việc mỗi tuần, vậy 10 tuần." Đúng phép tính, sai lời hứa: với dữ liệu trong lab, 10 tuần chỉ kịp **54%** số lần. Tung đồng xu cũng gần như vậy. Kinh doanh đã đặt quảng cáo theo tuần thứ 10.

Người ta không mất lòng tin vì ước lượng sai. Họ mất lòng tin vì bị báo muộn.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** dự báo thời tiết. Không ai nói "mai mưa 14 mm". Họ nói "70% khả năng mưa", và bạn tự quyết có mang ô không. Quyết định phụ thuộc vào *cái giá nếu sai*, không chỉ vào xác suất.

```mermaid
flowchart LR
    H["Dữ liệu cũ:<br/>số việc xong mỗi tuần"] --> M["Mô phỏng<br/>100.000 lần"]
    M --> D["Phân phối ngày xong"]
    D --> P50["P50: mục tiêu nội bộ"]
    D --> P85["P85: hứa ra ngoài"]
    D --> P95["P95: có phạt hợp đồng"]
```

**Chỗ ẩn dụ không còn đúng:** thời tiết không nghe dự báo. Dự án thì có: công bố 15 tuần thì công việc hay giãn ra cho đủ 15 tuần. Vì vậy mục tiêu nội bộ và lời hứa bên ngoài là hai con số.

## 3. Cơ chế bên trong

### 3.1 Ba thứ hay bị trộn
| | Là gì | Ai đặt |
| :--- | :--- | :--- |
| **Ước lượng** | "theo dữ liệu, 85% khả năng xong trong 12 tuần" | người làm |
| **Mục tiêu** | "nên có trước hội chợ tháng 6" | kinh doanh |
| **Cam kết** | "chúng tôi sẽ giao A và B trước 01/06" | hai bên thỏa thuận |

Bị hỏi bất ngờ, đừng nói một con số: nó sẽ thành cam kết. Trả lời: "Cỡ *tuần* hay cỡ *tháng* thì tôi đoán là tháng. Cho tôi tới thứ Năm, tôi đưa khoảng kèm hai điều chưa biết." Nếu buộc phải nói, nói khoảng kèm giả định.

### 3.2 Vì sao trung bình làm bạn trễ?
Thời gian phần mềm **lệch phải**: một việc 2 ngày có thể mất 10 ngày, nhưng không thể mất âm 6 ngày. Các lần chậm kéo dài hơn các lần nhanh bù lại. Và nhiều nhánh phải xong cùng lúc thì nhánh *chậm nhất* quyết định: ba nhánh, mỗi nhánh 80% kịp, cùng kịp chỉ còn 51%.

Cộng lạc quan của con người vào: ta tưởng tượng việc diễn ra suôn sẻ. Cách chữa là **nhìn từ ngoài vào**: "lần trước làm việc giống thế này mất bao lâu?" thay vì "việc này gồm những bước nào?".

### 3.3 Dự báo từ thông lượng
Lấy số việc xong mỗi tuần trong 12 tuần gần nhất: `5, 3, 6, 0, 4, 7, 2, 5, 1, 6, 4, 5`. Mô phỏng: mỗi tuần tương lai bốc ngẫu nhiên một tuần quá khứ, tới khi hết 40 việc. Lặp 100.000 lần:

| | P50 | P85 | P95 | Kịp trong 10 tuần |
| :--- | ---: | ---: | ---: | ---: |
| Phạm vi không đổi | 10 tuần | 12 | 13 | 54% |
| Phạm vi phình 10–40% | 13 tuần | 15 | 17 | **8%** |

Tuần có 0 việc (nghỉ lễ, sự cố) nằm sẵn trong dữ liệu, nên không cần "nhân hệ số an toàn". Điều kiện: các việc cỡ tương tự nhau (đa số dưới 3 ngày), đội không đổi, và tương lai giống quá khứ. Đội vừa mất hai người thì dữ liệu cũ không còn dùng được, và hãy nói rõ điều đó.

Hàng thứ hai là bài học lớn hơn: phần bạn *không* liệt kê ra quan trọng hơn sai số của phần đã liệt kê. Đo tỉ lệ phình thật từ ba dự án trước.

### 3.4 Chia việc
- **Lát cắt dọc:** mỗi phần đi từ giao diện tới DB và *dùng được*. "Đặt hàng một sản phẩm, trả tiền mặt" là một lát. "Làm xong tầng DB" thì không: chưa biết nó đúng chưa.
- **Rủi ro trước:** tích hợp với đối tác chưa từng làm, hiệu năng chưa từng thử, dữ liệu cũ chưa ai xem. Làm một bản mỏng nối đủ mọi thành phần ngay tuần đầu.
- **Spike:** không biết đủ để ước lượng thì mua thông tin. "2 ngày, trả lời câu: API của họ có hỗ trợ hoàn tiền một phần không?" Kết quả là câu trả lời, không phải code.

### 3.5 Thương lượng
Bị ép "phải xong trong 8 tuần", đừng nhận và cũng đừng cãi về ước lượng. Ước lượng không thay đổi vì ai đó muốn. Thứ đổi được là **phạm vi**, ngày, người, và chất lượng (đừng đổi cái cuối trong im lặng).

> "8 tuần: 85% khả năng có đặt hàng và thanh toán thẻ. Muốn thêm trả góp thì 85% là tuần 12. Hội chợ cần cái nào nhất?"

Thêm người vào dự án đang trễ thường làm nó trễ hơn: người mới cần người cũ hướng dẫn, và số đường liên lạc tăng theo `n(n−1)/2` (từ 5 lên 8 người là từ 10 lên 28).

### 3.6 Rủi ro và trạng thái
Sổ rủi ro chỉ cần năm cột: chuyện gì, khả năng, hậu quả, **dấu hiệu sớm**, việc làm trước. Không có dấu hiệu sớm thì nó chỉ là nỗi lo.

Dấu hiệu dự án đang trễ, theo thứ tự xuất hiện:
1. Số việc còn lại không giảm, vì phạm vi tăng bằng tốc độ làm.
2. "Xong 90%" hai tuần liền.
3. Phần tích hợp bị dời ra sau.
4. Mọi mục màu xanh, trừ những câu nói ở hành lang.

Trạng thái trung thực: *dự báo hiện tại (P85), đổi gì so với tuần trước, rủi ro lớn nhất, cần ai quyết gì trước ngày nào.* Vàng nghĩa là "cần giúp", không phải "có lỗi". Nếu người báo vàng bị trách, từ tuần sau bạn chỉ nhận được màu xanh.

## 4. Minh họa

### 4.1 Sai
> "Dự án đang theo kế hoạch, hoàn thành 85%. Có một số khó khăn nhỏ với đối tác, đội đang cố gắng."

### 4.2 Đúng
> "Dự báo: 85% xong trước 20/06, trễ 2 tuần so với bản trước. Lý do: API hoàn tiền của đối tác không có môi trường thử (rủi ro R3, đã nêu 12/05). Lựa chọn: (a) ra mắt 06/06 không có hoàn tiền tự động, tổng đài xử lý tay khoảng 15 ca mỗi ngày; (b) chờ tới 20/06. Cần chị Lan quyết trước thứ Tư. Tôi đề nghị (a)."

### 4.3 Legacy corner
Ước lượng trên hệ cũ lệch nhiều hơn vì không ai biết hết các ràng buộc. Dành 1–2 ngày sửa thử *một* thay đổi nhỏ từ đầu tới lúc lên production, rồi mới ước lượng phần còn lại. Thời gian build, xin quyền, chờ cửa sổ deploy thường lớn hơn thời gian code.

## 5. Quan sát & đo đạc

- Tỉ lệ kịp của các lời hứa P85: phải khoảng 85%. Cao hơn hẳn là đang thổi phồng; thấp hơn là đang lạc quan.
- Tỉ lệ phình phạm vi: (việc cuối − việc đầu) / việc đầu.
- Tuổi của việc đang làm. Việc nằm quá 2 lần trung bình là chỗ cần hỏi *hôm nay*.

## 6. Trade-offs & khi nào KHÔNG dùng

| Cách | Hợp khi | Yếu ở |
| :--- | :--- | :--- |
| Monte Carlo từ thông lượng | đội ổn định, có lịch sử | việc mới lạ, cỡ rất khác nhau |
| So với dự án tương tự | đầu dự án, chưa chia việc | cần dữ liệu dự án cũ |
| Ba điểm (tốt, thường, xấu) | việc đơn lẻ, ít dữ liệu | dựa trên cảm nhận |
| Không ước lượng, làm theo thứ tự ưu tiên | việc nhỏ, giao liên tục | bên ngoài cần một ngày |

Độ chính xác tốn tiền. Hỏi trước: *quyết định nào sẽ đổi theo con số này?* Không quyết định nào đổi thì ước lượng cỡ tuần/tháng là đủ.

## 7. Cạm bẫy

1. **Con số nói vui thành hạn chót** → không ghi giả định → luôn trả lời bằng văn bản, có khoảng và giả định.
2. **Đệm bị cắt** → "15 tuần? Làm 12 đi" → đưa dữ liệu và xác suất, không đưa con số trần.
3. **Dùng story point để so các đội** → điểm lạm phát ngay tháng sau → đo thông lượng để *dự báo*, không để đánh giá người.
4. **Phần khó để cuối** → 90% mãi mãi → bản mỏng nối đủ ngay tuần đầu.

## 8. Liên hệ thực tế công việc

Lấy ngày đóng của các ticket trong 12 tuần qua, đếm theo tuần, đưa vào lab. So P85 với ngày mà đội đang hứa. Đừng gửi kết quả ngay cho cả công ty; hãy đưa cho trưởng nhóm trước và hỏi: "Số này có hợp với cảm nhận của anh/chị không?"

## 9. Self-check — Explain-back

1. Ước lượng, mục tiêu và cam kết khác nhau thế nào?
2. Vì sao chia cho tốc độ trung bình chỉ cho khoảng 50% khả năng kịp?
3. Monte Carlo từ thông lượng làm thế nào, và khi nào dữ liệu cũ không dùng được?
4. Bị ép 8 tuần trong khi P85 là 12: bạn nói gì?
5. Kể ba dấu hiệu sớm cho thấy dự án đang trễ dù báo cáo màu xanh.

## 10. Cheatsheet 1 trang

- Khoảng + xác suất + giả định. Không bao giờ một con số trần.
- P50 nội bộ, P85 ra ngoài, P95 khi có phạt.
- Lát cắt dọc, rủi ro trước, spike có hạn giờ.
- Bị ép: đổi phạm vi, không đổi ước lượng.
- Báo xấu sớm, kèm lựa chọn và ngày cần quyết.

## 11. Tài liệu tham khảo

- *Software Estimation: Demystifying the Black Art* (McConnell): ước lượng, mục tiêu, cam kết.
- *The Mythical Man-Month* (Brooks): thêm người vào dự án trễ.
- *Actionable Agile Metrics for Predictability* (Vacanti): thông lượng và Monte Carlo.
- *Thinking, Fast and Slow* (Kahneman), chương về planning fallacy và góc nhìn từ ngoài.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
