---
id: LEAD-05
title: "Nợ kỹ thuật và di trú hệ thống lớn"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [CQ-05, CICD-10, LEAD-02]
related_lessons: [CQ-03, CQ-04, CQ-05, CICD-10, JVM-11, PAT-19, DIST-11, LEAD-01, LEAD-02, LEAD-06]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-05 · Nợ kỹ thuật và di trú hệ thống lớn

> **TL;DR** — Nợ kỹ thuật chỉ đáng trả khi bạn *đang trả lãi*. Lãi nằm ở chỗ code vừa rối vừa hay sửa.
> - Tìm bằng dữ liệu: git log chỉ ra vài phần trăm file gây phần lớn công sức.
> - Nói về nợ bằng thời gian và tiền, không bằng "code xấu".
> - Viết lại từ đầu gần như luôn thua. Thay từng phần, hệ cũ và mới cùng chạy.
> - Di trú có năm pha; pha cuối, **xóa hệ cũ**, là pha hay bị bỏ và là pha mang lại lợi ích.
> - Di trú 80% rồi dừng tệ hơn không bắt đầu: bạn nuôi hai hệ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [CQ-05](../../code-quality/05-seams-strangler/README.md), [CICD-10](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md), [LEAD-02](../02-estimation-and-risk/README.md) |

**Phạm vi bắt buộc**
- nợ kỹ thuật: loại, lãi, cách ưu tiên
- phân tích hotspot
- viết lại và thay dần
- năm pha di trú, đối chiếu song song, đường lùi

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- 400 file xấu: sửa file nào trước? → §3.2
- Thuyết phục kinh doanh dành thời gian trả nợ bằng cách nào? → §3.3
- Vì sao dự án viết lại hay thất bại? → §3.4
- Làm sao biết hệ mới đúng trước khi chuyển hẳn? → §3.6

**Ý tưởng lab / demo**
- Chương trình đọc git log, xếp hạng file theo số lần sửa nhân số dòng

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
| 1 (75') | §1–§3.3 | [lab/](./lab/README.md) trên repo công ty | có danh sách 5 điểm nóng kèm số |
| 2 (75') | §3.4–§3.6 | E1–E4, E6 | vẽ được năm pha và đường lùi mỗi pha |
| 3 (90') | §4–§8 | E7, E8 | viết được đề xuất một trang |

**Hướng tiếp cận:** [CQ-05](../../code-quality/05-seams-strangler/README.md) dạy cách tách *một* phần. Bài này ở tầng trên: chọn phần nào, bao giờ, làm sao để 12 đội cùng đi tới cuối.

## 1. Vấn đề: tại sao phải biết cái này?

"Xin một quý để dọn nợ kỹ thuật." Bị từ chối, vì câu đó nghĩa là *ba tháng không có gì mới và không biết đổi lại được gì*. Hoặc được duyệt: đội viết lại toàn bộ, 14 tháng sau hệ mới có 70% tính năng, hệ cũ vẫn chạy, và mỗi yêu cầu mới phải làm hai lần.

Cả hai thất bại có chung gốc: không ai đo nợ nằm ở đâu và tốn bao nhiêu.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nợ thật. Vay để mua nhà sớm là hợp lý. Vấn đề là **lãi**: thời gian thêm mỗi lần đụng vào chỗ đó. Code xấu không ai đụng là khoản nợ lãi suất 0%: cứ để đấy.

```mermaid
quadrantChart
    title Trả nợ ở đâu
    x-axis "Ít khi sửa" --> "Sửa liên tục"
    y-axis "Đơn giản" --> "Rối"
    quadrant-1 "Trả ngay"
    quadrant-2 "Rào lại, đừng đụng"
    quadrant-3 "Kệ"
    quadrant-4 "Giữ cho sạch"
```

**Chỗ ẩn dụ không còn đúng:** ngân hàng gửi sao kê hằng tháng. Nợ kỹ thuật thì không ai gửi; bạn phải tự làm bản sao kê.

## 3. Cơ chế bên trong

### 3.1 Bốn loại
| Loại | Ví dụ | Cách xử lý |
| :--- | :--- | :--- |
| Vay có chủ ý | "ra mắt trước Tết, chưa làm phân trang" | ghi ticket *cùng ngày*, kèm điều kiện phải trả |
| Do cẩu thả | chép dán, không test | sửa thói quen, không chỉ sửa code |
| Do học ra sau | giờ mới hiểu ranh giới đúng | bình thường, trả khi đụng tới |
| Do thời gian | framework hết hỗ trợ, JDK 8 | có hạn chót từ bên ngoài: lên lịch như tính năng |

### 3.2 Tìm lãi: hotspot
Code hay bị sửa *và* phức tạp là nơi trả lãi mỗi tuần. Lịch sử git có sẵn cả hai dữ liệu: số lần sửa, và số dòng (một thước đo thô nhưng đủ dùng cho độ phức tạp).

Lab chạy trên chính repo này, file `.md`: `CURRICULUM.md` đứng đầu với 9 lần sửa × 747 dòng = 6.723 điểm, gấp ba file thứ nhì. Đúng với thực tế: thêm một bài học là phải sửa nó ở nhiều chỗ, và sai số đếm thường xảy ra ở đó. Với file `.java` thì kết quả *phẳng*: 573 file, 10% file hay sửa nhất chỉ chiếm 11% số lần sửa, vì phần lớn chỉ được viết một lần. Không có điểm nóng cũng là một câu trả lời: đừng refactor ở đó.

Trong hệ đã chạy nhiều năm, phân bố thường lệch hơn nhiều. Bổ sung hai góc nhìn: file nào hay bị sửa *cùng nhau* (ranh giới đặt sai), và file nào xuất hiện nhiều nhất trong các commit sửa bug.

### 3.3 Nói về nợ
> ❌ "Module giá rất tệ, cần refactor."
> ✅ "Sáu tháng qua, 11 trong 19 thay đổi về giá mất trên 5 ngày, trong khi thay đổi tương tự ở đơn hàng mất 2 ngày. Bốn trong bảy sự cố cũng ở đó. Dành 15 ngày để tách phần khuyến mãi. Nếu đúng, từ quý sau mỗi thay đổi giảm khoảng 2 ngày, hòa vốn sau 8 thay đổi, tức khoảng 4 tháng."

Ba cách lấy thời gian, từ dễ tới khó:
1. **Gộp vào việc đang làm:** sắp đụng vào chỗ đó thì dọn trước, tính trong ước lượng. Không cần xin phép; phần lớn nợ nên trả kiểu này.
2. **Phần cố định:** 15–20% công suất mỗi vòng, đội tự chọn theo danh sách hotspot.
3. **Dự án riêng:** chỉ khi quá lớn để gộp, có số như trên, có ngày dừng.

### 3.4 Viết lại từ đầu
Hấp dẫn vì code cũ khó đọc, code mới dễ viết. Thất bại vì:
- Hệ cũ chứa hàng trăm quyết định không có trong tài liệu. Mỗi `if` kỳ lạ là một bug đã từng xảy ra.
- Trong 12 tháng đó hệ cũ vẫn thay đổi. Bạn đuổi theo một mục tiêu đang chạy.
- Không giao được gì cho tới cuối, nên không ai biết là đang sai. Tới lúc hết kiên nhẫn thì dừng ở 70%.

Viết lại chỉ hợp lý khi phần đó *nhỏ* (vài tuần), hành vi được mô tả rõ, hoặc nền tảng cũ thật sự không chạy tiếp được.

### 3.5 Năm pha di trú
Dùng cho mọi thứ: đổi DB, tách service, nâng framework cho 40 service.

| Pha | Làm | Xong khi | Đường lùi |
| :--- | :--- | :--- | :--- |
| 1. Giảm rủi ro | thử với trường hợp **khó nhất**, không phải dễ nhất | biết nó làm được | bỏ, mất ít |
| 2. Mở đường | công cụ, tài liệu, thư viện, script | một đội lạ tự làm được trong một ngày | — |
| 3. Di trú hàng loạt | đội trung tâm làm sẵn PR; từng phần nhỏ, theo dõi % | còn lại vài phần trăm khó | chuyển từng phần ngược lại |
| 4. Chặn phát sinh | build từ chối cách cũ | số chỗ dùng cách cũ chỉ giảm | — |
| 5. **Xóa** | tắt, chờ, rồi xóa hệ cũ, dữ liệu, tài liệu | không còn hóa đơn, không còn ai trực | bản lưu trữ |

Pha 4 nên làm *sớm*, ngay khi pha 2 xong: vừa di trú vừa để người khác thêm chỗ dùng mới là tát nước vào thuyền thủng. Phần 5% cuối thường tốn bằng 50% đầu, và không ai được khen vì nó. Lên kế hoạch và ghi tên người làm từ đầu.

Người được nhờ di trú nghĩ: "tôi được gì?". Nếu câu trả lời là "không gì cả", thì đội trung tâm phải *làm hộ*, đừng gửi email nhắc.

### 3.6 Chứng minh hệ mới đúng
1. **Chạy bóng:** gửi bản sao request thật sang hệ mới, vứt kết quả, chỉ xem lỗi và độ trễ. Không được để nó gửi email hay trừ tiền thật.
2. **So kết quả:** cả hai cùng tính, trả bản cũ cho người dùng, ghi mọi khác biệt. Mỗi khác biệt là một trong ba: bug mới, bug *cũ* mà người dùng đã quen, hoặc khác biệt vô hại phải chuẩn hóa (thứ tự, làm tròn).
3. **Chuyển dần:** 1% → 10% → 50% → 100%, theo khách hàng để một người không thấy hai hệ.
4. **Đồng bộ ngược:** ghi ở hệ mới vẫn chép về hệ cũ trong vài tuần. Không có bước này thì "quay lại" nghĩa là mất dữ liệu mới.

Ghi rõ **điểm không quay lại được**: lúc ngừng đồng bộ ngược. Trước điểm đó cần một buổi quyết định có tên người.

## 4. Minh họa

### 4.1 Sai
> "Quý 1–4: xây hệ mới. 31/12: chuyển."

### 4.2 Đúng
> "Tháng 1: chuyển phần khó nhất (giá theo hợp đồng) cho 1 khách, chạy bóng. Dừng nếu quá 2% kết quả không giải thích được. Tháng 2–3: tính giá đơn lẻ, 100% lưu lượng, *tắt đoạn cũ*. Từ đó mỗi tháng một loại giá. Dừng ở tháng nào thì phần đã làm vẫn có giá trị."

Phép thử của một kế hoạch tốt: nếu bị cắt ngân sách ở giữa, bạn có còn lại thứ gì hữu ích không?

### 4.3 Legacy corner
Hệ Java 7/JBoss: di trú framework hiếm khi đứng riêng, vì không ai thấy lợi ích. Gắn nó với hạn chót có thật (hết hỗ trợ, yêu cầu kiểm toán) và với một điểm nóng đang đau. Trình tự kỹ thuật ở [JVM-11](../../java-jvm/11-legacy-upgrade/README.md).

## 5. Quan sát & đo đạc

- Thời gian hoàn thành trung vị của thay đổi, theo module, trước và sau. Đây là bằng chứng nợ đã được trả.
- Biểu đồ số chỗ còn dùng cách cũ theo tuần. Đường nằm ngang hai tuần là di trú đang chết.
- Số khác biệt chưa giải thích khi chạy so sánh. Về 0 và *giữ* 0 trong một chu kỳ nghiệp vụ đầy đủ (gồm cuối tháng).
- Chi phí nuôi song song mỗi tháng: lý do để làm nốt pha 5.

## 6. Trade-offs & khi nào KHÔNG dùng

| Chọn | Khi |
| :--- | :--- |
| Để yên | ít sửa, chạy ổn, không có rủi ro bảo mật |
| Dọn khi đụng tới | mặc định |
| Thay dần | lớn, đang chạy, phải giữ dịch vụ |
| Viết lại | nhỏ, rõ hành vi |
| Khai tử | gần như không ai dùng: kiểm log trước; cách rẻ nhất và hay bị quên nhất |

## 7. Cạm bẫy

1. **Kẹt ở 80%** → người làm được chuyển sang dự án mới → pha 5 nằm trong định nghĩa "xong", có tên người.
2. **Chọn phần dễ trước để có thành tích** → phần khó lộ ra ở tháng thứ 10 → pha 1 làm phần khó nhất.
3. **Dọn code không ai đụng** → 3 tuần, không ai thấy khác → bắt đầu từ hotspot.
4. **Hệ mới "sửa luôn" bug cũ** → so sánh lệch khắp nơi, không biết lệch nào là lỗi → giữ nguyên hành vi trước, đổi sau, tách bạch.
5. **Chạy bóng gửi email thật** → 40.000 khách nhận hai lần → chặn mọi tác dụng ra ngoài ở tầng mạng, không chỉ ở code.

## 8. Liên hệ thực tế công việc

Chạy lab trên repo công ty (chỉ đọc git log, không gửi gì ra ngoài). Đưa danh sách 5 file cho đội và hỏi: "Có đúng đây là những chỗ mọi người ngại sửa nhất không?" Họ gật ngay thì bạn vừa có số liệu cho điều ai cũng biết mà chưa ai chứng minh.

## 9. Self-check — Explain-back

1. Vì sao code xấu mà không ai sửa thì không cần trả nợ? Tìm chỗ đáng trả bằng cách nào?
2. Viết một câu xin thời gian trả nợ mà người quản lý sản phẩm hiểu và quyết được.
3. Ba lý do dự án viết lại từ đầu hay thất bại?
4. Năm pha của một cuộc di trú là gì? Vì sao pha cuối hay bị bỏ và hậu quả là gì?
5. Làm sao chứng minh hệ mới cho kết quả đúng trước khi chuyển hẳn, mà vẫn giữ đường lùi?

## 10. Cheatsheet 1 trang

- Hotspot = số lần sửa × độ phức tạp.
- Nợ nói bằng ngày công, sự cố, điểm hòa vốn.
- Khó nhất trước → mở đường → hàng loạt → chặn phát sinh → xóa.
- Chạy bóng → so sánh → chuyển dần → đồng bộ ngược → điểm không quay lại.
- Dừng giữa chừng vẫn phải còn giá trị.
- Giữ nguyên hành vi trước, cải tiến sau.

## 11. Tài liệu tham khảo

- *Your Code as a Crime Scene* (Adam Tornhill): hotspot từ lịch sử git.
- Will Larson: [Migrations: the sole scalable fix to tech debt](https://lethain.com/migrations/).
- Martin Fowler: [Technical Debt Quadrant](https://martinfowler.com/bliki/TechnicalDebtQuadrant.html), [Strangler Fig](https://martinfowler.com/bliki/StranglerFigApplication.html).
- Joel Spolsky: [Things You Should Never Do](https://www.joelonsoftware.com/2000/04/06/things-you-should-never-do-part-i/).
- GitHub: [Scientist](https://github.com/github/scientist), so sánh hai đường code.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
