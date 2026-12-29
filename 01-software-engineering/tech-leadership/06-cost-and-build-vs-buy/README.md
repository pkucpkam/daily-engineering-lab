---
id: LEAD-06
title: "Chi phí, ROI và quyết định tự làm hay mua"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [AWS-09, LEAD-02]
related_lessons: [AWS-09, SD-01, LEAD-01, LEAD-02, LEAD-05, LEAD-07]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-06 · Chi phí, ROI và quyết định tự làm hay mua

> **TL;DR** — Mọi quyết định kỹ thuật là quyết định đầu tư. Khác biệt là bạn có tính ra hay không.
> - Chi phí lớn nhất thường là **người**, và là người *nuôi* hệ sau khi làm xong.
> - Đơn vị đúng là chi phí trên một đơn hàng, một khách. Hóa đơn tăng chưa chắc là xấu.
> - Tự làm thứ tạo ra khác biệt; mua thứ ai cũng giống ai.
> - Đừng đưa một con số. Đưa khoảng, và nói giả định nào đổi thì kết luận đổi.
> - Chi phí **rời đi** phải tính trước khi ký, không phải lúc muốn đi.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [AWS-09](../../../02-devops-and-cloud/aws-cloud/09-cost-awareness/README.md), [LEAD-02](../02-estimation-and-risk/README.md) |

**Phạm vi bắt buộc**
- tổng chi phí sở hữu, chi phí trên đơn vị
- ROI, hòa vốn, phân tích độ nhạy
- tự làm, mua, mã nguồn mở
- khóa nhà cung cấp, viết đề xuất đầu tư

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- "Tự làm chỉ mất hai tuần" bỏ sót những gì? → §3.1
- Hóa đơn cloud tăng gấp đôi: xấu hay tốt? → §3.2
- Khi nào tự làm, khi nào mua? → §3.4
- Làm sao trình bày khi các con số chỉ là ước đoán? → §3.3

**Ý tưởng lab / demo**
- So chi phí ba năm, tìm điểm hòa vốn, rồi đổi từng giả định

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
| 1 (60') | §1–§3.3 | E1–E3; [lab/](./lab/README.md) | chỉ ra được giả định làm đổi kết luận |
| 2 (75') | §3.4–§3.6 | E4–E6 | viết được bảng so sánh có chi phí rời đi |
| 3 (75') | §4–§8 | E7, E8 | viết được đề xuất một trang |

**Hướng tiếp cận:** với mỗi con số, ghi cạnh nó: *đo được*, *hỏi được*, hay *đoán*. Người đọc tin bạn hơn khi biết phần nào là đoán.

## 1. Vấn đề: tại sao phải biết cái này?

"Dịch vụ gửi email này 20 triệu mỗi tháng. Mình tự viết, hai tuần là xong." Sáu tháng sau: ai đó trực khi email không đi, tên miền bị đưa vào danh sách đen, và một kỹ sư giỏi dành một phần tư thời gian cho thứ không khách nào khen.

Ngược lại: công ty mua một nền tảng 200 triệu mỗi năm rồi dùng 5% tính năng, và không rời đi được vì dữ liệu nằm trong định dạng của họ.

Cả hai đều do người giỏi kỹ thuật quyết, không ai tính.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nuôi chó. Con chó được cho miễn phí; thức ăn, bác sĩ, và mười năm dắt đi dạo thì không. Mã nguồn mở là "miễn phí như chó con", không phải như tờ rơi.

```mermaid
flowchart TB
    Q1{"Nó làm khách chọn ta<br/>thay vì đối thủ?"} -->|có| B["Tự làm, đầu tư kỹ"]
    Q1 -->|không| Q2{"Có sản phẩm đáp ứng<br/>khoảng 80% nhu cầu?"}
    Q2 -->|có| Q3{"Rời đi được trong<br/>một khoảng chấp nhận được?"}
    Q3 -->|có| M["Mua, và đổi quy trình<br/>cho vừa sản phẩm"]
    Q3 -->|không| N["Thương lượng đường ra,<br/>hoặc chọn bản khác"]
    Q2 -->|không| O["Mã nguồn mở, hoặc tự làm bản nhỏ nhất"]
```

**Chỗ ẩn dụ không còn đúng:** chó không tự tăng giá gấp ba khi hết hạn hợp đồng.

## 3. Cơ chế bên trong

### 3.1 Tổng chi phí sở hữu
| Phần | Hay quên |
| :--- | :--- |
| Làm ra | tích hợp, di chuyển dữ liệu, học, bảo mật duyệt |
| **Nuôi** | trực, vá lỗi, nâng phiên bản, trả lời câu hỏi, tuyển người biết nó |
| Hạ tầng | môi trường thử, backup, truyền dữ liệu, log |
| Phí | tăng theo số người dùng, theo dung lượng, theo năm |
| **Cơ hội** | thứ không làm được vì đang làm cái này |
| Rời đi | xuất dữ liệu, viết lại tích hợp |

Tính chi phí người: tổng chi phí công ty bỏ ra cho một người mỗi tháng, không phải lương họ nhận. Hỏi bộ phận nhân sự một con số trung bình để dùng chung; đừng đoán lương đồng nghiệp.

Với phần nuôi, nếu chưa có số liệu, một điểm bắt đầu là 10–20% công làm ra *mỗi năm*, cộng phần trực. Lab dùng nửa người mỗi tháng cho hệ quan trọng.

### 3.2 Chi phí trên đơn vị
Hóa đơn tăng từ 100 lên 200 triệu. Đơn hàng tăng từ 1 lên 4 triệu. Chi phí mỗi đơn giảm từ 100 đ xuống 50 đ: **tốt**. Ngược lại, hóa đơn đứng yên trong khi đơn giảm một nửa là **xấu**, và không cảnh báo nào kêu.

Chọn đơn vị mà kinh doanh hiểu: một đơn, một khách đang hoạt động, một GB xử lý. Theo dõi hằng tháng. Đơn vị này cũng cho biết giá sàn của sản phẩm.

### 3.3 Hòa vốn và độ nhạy
Lab so: tự làm (6 tháng công, nuôi 0,5 người, hạ tầng 5 triệu mỗi tháng) với mua (1 tháng công tích hợp, 0,1 người, phí 45 triệu mỗi tháng). Đơn vị triệu đồng, trong 3 năm:

| Giả định | Tự làm | Mua | Hòa vốn |
| :--- | ---: | ---: | :--- |
| Tháng công 40, đúng ước lượng | 1.140 | 1.804 | tháng 9 |
| Tháng công 40, làm chậm gấp đôi | 1.380 | 1.804 | tháng 19 |
| Tháng công 60 | 1.620 | 1.896 | tháng 19 |
| Tháng công 80 | 2.100 | 1.988 | tháng 51 |

Cùng một bài toán, kết luận **đảo ngược** khi chi phí người tăng gấp đôi. Vậy câu trả lời không phải "tự làm rẻ hơn 664 triệu". Câu trả lời là: *"tự làm rẻ hơn nếu một tháng công dưới khoảng 70–75 triệu và ta nuôi nó dưới nửa người; vượt thì mua."* Người quyết biết phải kiểm điều gì.

Cách làm: đổi từng giả định một, từ mức thấp tới mức cao hợp lý, xem cái nào làm đổi kết luận. Chỉ những cái đó đáng bỏ công đo cho kỹ.

Tiền năm sau đáng giá ít hơn tiền hôm nay. Với dự án trên 2–3 năm, tài chính sẽ hỏi về chiết khấu; nhờ họ công thức đang dùng.

### 3.4 Tự làm hay mua
- **Lõi và phụ trợ.** Cách tính giá vé động là lõi của hãng bay. Đăng nhập, gửi email, tính lương thì không. Hỏi: "Làm thứ này tốt gấp đôi đối thủ thì khách có để ý không?"
- **Mua thì đổi quy trình cho vừa sản phẩm.** Mua rồi tùy biến 60% là trả tiền hai lần và không nâng cấp được nữa.
- **"Chỉ mất hai tuần"** là thời gian làm phần 80% dễ. 20% còn lại (quyền, kiểm toán, nhiều múi giờ, xử lý thư bị trả về) là lý do sản phẩm kia tồn tại.
- **Mã nguồn mở:** xem tốc độ sửa lỗi bảo mật, số người đóng góp thường xuyên, giấy phép, và có ai trong đội đọc được code của nó không.

### 3.5 Khóa nhà cung cấp
Khóa không phải lúc nào cũng xấu; nó có giá, và bạn mua sự tiện lợi bằng giá đó. Ước lượng *chi phí rời đi* bằng tháng công, rồi so với xác suất phải rời. Bọc mọi thứ bằng lớp trừu tượng "phòng khi đổi cloud" thường tốn hơn chính việc đổi, vốn có thể không bao giờ xảy ra.

Nơi đáng bảo vệ là **dữ liệu**: xuất được toàn bộ, bằng định dạng mở, *đã thử thật một lần*. Trước khi ký, hỏi: tăng giá tối đa bao nhiêu khi gia hạn? Dữ liệu giữ bao lâu sau khi chấm dứt? Báo trước bao lâu nếu khai tử sản phẩm?

### 3.6 Cắt giảm
Thứ tự theo tiền trên công: (1) tắt thứ không ai dùng; (2) chỉnh kích thước về mức dùng thật; (3) cam kết dài hạn cho phần nền ổn định; (4) đổi kiến trúc. Nhiều đội bắt đầu từ (4) vì thú vị nhất.

Nhớ tính công cắt giảm: 10 ngày công để tiết kiệm 2 triệu mỗi tháng thì cần rất lâu mới hòa vốn.

## 4. Minh họa

### 4.1 Sai
> "Nên chuyển sang Kubernetes để tối ưu chi phí và dễ mở rộng."

### 4.2 Đúng
> **Đề nghị:** mua dịch vụ gửi email, 20 triệu/tháng, thử 3 tháng.
> **Vì sao:** tự vận hành đang tốn khoảng 0,4 người (đo từ ticket quý trước) và 2 sự cố.
> **Đổi lại:** 60 triệu cho giai đoạn thử, 12 ngày công tích hợp (ước lượng P85).
> **Sai thì sao:** nội dung và danh sách vẫn ở DB của ta; quay lại mất khoảng 5 ngày.
> **Kết luận đổi nếu:** lượng thư vượt 3 triệu/tháng (hiện 0,8), khi đó phí lên bậc mới.
> **Cần quyết:** trước 15/03.

### 4.3 Legacy corner
Hệ cũ "không tốn gì" vì phí đã trả từ lâu. Chi phí thật nằm ở: người duy nhất còn biết nó, thời gian mỗi thay đổi, máy chủ hết bảo hành, và thứ không làm được. Đưa được bốn con số đó thì cuộc nói chuyện về thay thế mới bắt đầu.

## 5. Quan sát & đo đạc

- Chi phí trên đơn vị theo tháng, tách theo đội hoặc sản phẩm (cần gắn tag đầy đủ, [AWS-09](../../../02-devops-and-cloud/aws-cloud/09-cost-awareness/README.md)).
- Phần trăm công của đội đi vào nuôi hệ và vào tính năng mới.
- **Nhìn lại sau 6 và 12 tháng:** con số trong đề xuất so với thực tế. Gần như không ai làm, và đó là cách duy nhất để lần sau ước lượng tốt hơn.

## 6. Trade-offs & khi nào KHÔNG dùng

| Quyết định | Mức phân tích |
| :--- | :--- |
| Dưới một tuần công, dễ đảo ngược | không cần; cứ làm |
| Vài chục triệu mỗi năm | bảng một trang, ba giả định chính |
| Trăm triệu trở lên hoặc hợp đồng nhiều năm | độ nhạy, tài chính và pháp chế cùng xem |
| Bắt buộc (luật, bảo mật) | không cần ROI; so cách *rẻ nhất để đạt* |

Có thứ quan trọng mà không quy ra tiền được chính xác: niềm tin của khách, sức khỏe của đội. Đừng bịa số. Viết chúng thành lời, đặt cạnh bảng số.

## 7. Cạm bẫy

1. **Số đẹp tới từng đồng dựa trên đoán** → mất tin khi bị hỏi → làm tròn, đưa khoảng, ghi nguồn.
2. **Tiếc công đã bỏ** → "đã làm 8 tháng rồi" → chỉ so chi phí và lợi ích từ hôm nay.
3. **Tiết kiệm 30% cloud, tăng 50% công vận hành** → chỉ nhìn một hóa đơn → tính cả người.
4. **Giá thử nghiệm hấp dẫn** → bậc giá sau tăng vọt theo số người dùng → tính ở quy mô 3 năm sau.
5. **ROI để hợp thức hóa điều đã muốn** → chỉ có một phương án → luôn có "không làm gì" và một phương án thật sự khác.

## 8. Liên hệ thực tế công việc

Chọn một công cụ nội bộ mà đội tự viết. Đếm ticket và giờ công cho nó trong 3 tháng. Quy ra tháng công mỗi năm, so với giá một sản phẩm tương đương. Chỉ dùng số liệu bạn được phép xem, và giữ nó trong công ty.

## 9. Self-check — Explain-back

1. Tổng chi phí sở hữu gồm những phần nào? Phần nào hay bị quên nhất?
2. Vì sao phải nhìn chi phí trên đơn vị thay vì tổng hóa đơn?
3. Phân tích độ nhạy là gì, và nó đổi cách bạn trình bày kết luận thế nào?
4. Khi nào nên tự làm một thứ đã có sẵn ngoài thị trường?
5. Trước khi ký với nhà cung cấp, cần biết gì về việc rời đi?

## 10. Cheatsheet 1 trang

- TCO = làm + nuôi + hạ tầng + phí + cơ hội + rời đi.
- Theo dõi chi phí mỗi đơn, mỗi khách.
- Đổi từng giả định; nói rõ cái nào làm đổi kết luận.
- Lõi thì làm, phụ trợ thì mua.
- Dữ liệu phải xuất được, đã thử.
- Tắt → chỉnh cỡ → cam kết → đổi kiến trúc.
- Nhìn lại sau 6 và 12 tháng.

## 11. Tài liệu tham khảo

- [FinOps Framework](https://www.finops.org/framework/): chi phí đơn vị, vai trò các bên.
- AWS Well-Architected: [Cost Optimization Pillar](https://docs.aws.amazon.com/wellarchitected/latest/cost-optimization-pillar/welcome.html).
- Simon Wardley: [Wardley Maps](https://medium.com/wardleymaps): lõi, phụ trợ, hàng phổ thông.
- Dan McKinley: [Choose Boring Technology](https://mcfunley.com/choose-boring-technology): chi phí nuôi công nghệ mới.
- Gregor Hohpe: [Don't get locked up into avoiding lock-in](https://martinfowler.com/articles/oss-lockin.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
