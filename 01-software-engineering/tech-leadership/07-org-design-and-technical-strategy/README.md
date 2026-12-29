---
id: LEAD-07
title: "Tổ chức, Conway và chiến lược kỹ thuật"
domain: 01-software-engineering/tech-leadership
phase: Y3Q2
kind: lesson
status: draft
prerequisites: [ARCH-11, LEAD-01, LEAD-03]
related_lessons: [ARCH-11, ARCH-13, LEAD-01, LEAD-03, LEAD-05, LEAD-06, OBS-09]
related_existing: []
last_updated: 2026-12-29
---

# LEAD-07 · Tổ chức, Conway và chiến lược kỹ thuật

> **TL;DR** — Sơ đồ hệ thống sẽ giống sơ đồ tổ chức, dù bạn có muốn hay không.
> - Muốn đổi kiến trúc bền vững thì phải đổi cả ranh giới đội.
> - Giới hạn thật của một đội là **sức chứa nhận thức**: số thứ họ hiểu đủ để sửa lúc 2 giờ sáng.
> - Mỗi hệ thống có đúng một đội chủ. "Của chung" nghĩa là không của ai.
> - Chiến lược = chẩn đoán + nguyên tắc + hành động ăn khớp. Danh sách mong muốn không phải chiến lược.
> - Chiến lược tốt nói rõ điều ta sẽ **không** làm.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | Technical Leadership & Kiến trúc |
| **Tiên quyết** | [ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md), [LEAD-01](../01-architecture-from-quality-attributes/README.md), [LEAD-03](../03-technical-consensus/README.md) |

**Phạm vi bắt buộc**
- luật Conway, sức chứa nhận thức
- bốn kiểu đội, ba cách phối hợp, quyền sở hữu
- viết chiến lược kỹ thuật
- biết chiến lược có chạy hay không

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao tách microservices mà mọi thay đổi vẫn cần bốn đội họp? → §3.1
- Một đội nuôi được bao nhiêu service? → §3.2
- Service không ai nhận: xử lý thế nào? → §3.4
- Chiến lược kỹ thuật khác danh sách dự án ở đâu? → §3.5

**Ý tưởng lab / demo**
- Từ bảng thay đổi của 6 tuần, đo mức phụ thuộc giữa các đội và vẽ lại ranh giới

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
| 1 (75') | §1–§3.4 | E1–E3 | vẽ được bản đồ đội–hệ thống của công ty |
| 2 (75') | — | [lab/](./lab/README.md) | đề xuất ranh giới có số chống lưng |
| 3 (120') | §3.5–§8 | E6–E8 | viết được chiến lược hai trang |

**Hướng tiếp cận:** lấy 20 thay đổi gần nhất, hỏi mỗi cái cần mấy đội. Con số trung bình nói về kiến trúc của bạn thật hơn mọi sơ đồ.

## 1. Vấn đề: tại sao phải biết cái này?

Công ty tách monolith thành 30 service. Một năm sau, thêm một trường vào đơn hàng cần bốn đội, ba cuộc họp, năm tuần. Kỹ thuật thì đã tách, công việc thì chưa. Mỗi service thuộc một *tầng* (đội API, đội nghiệp vụ, đội DB), nên tính năng nào cũng cắt ngang mọi đội.

Ở mức staff trở lên, nhiều vấn đề trông như kỹ thuật thật ra là vấn đề về ranh giới giữa người với người.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đường mòn trong công viên. Bạn vẽ lối đi đẹp, nhưng người ta đi chỗ ngắn nhất. Tổ chức là địa hình; kiến trúc là lối mòn hình thành trên đó.

```mermaid
flowchart TB
    subgraph A["Chia theo tầng: mỗi tính năng qua 3 đội"]
        A1["Đội UI"] --- A2["Đội nghiệp vụ"] --- A3["Đội DB"]
    end
    subgraph B["Chia theo dòng giá trị: mỗi tính năng ở 1 đội"]
        B1["Đội Đặt hàng<br/>UI + nghiệp vụ + dữ liệu"]
        B2["Đội Thanh toán<br/>UI + nghiệp vụ + dữ liệu"]
        B3["Đội Nền tảng: cung cấp tự phục vụ"]
        B3 -.-> B1 & B2
    end
```

**Chỗ ẩn dụ không còn đúng:** địa hình không đổi được, tổ chức thì có. Nhưng mỗi lần đổi, mọi người mất vài tháng để tìm lại nhịp. Đừng đổi mỗi quý.

## 3. Cơ chế bên trong

### 3.1 Luật Conway
Melvin Conway, 1968: tổ chức thiết kế ra hệ thống thì hệ thống đó sao chép cấu trúc giao tiếp của tổ chức. Cơ chế rất đời thường: nói chuyện với người cùng đội thì dễ, nên ranh giới *trong* đội mờ đi; nói chuyện với đội khác thì tốn, nên ranh giới *giữa* đội cứng lại thành API, dù chỗ đó có phải ranh giới nghiệp vụ hay không.

Hệ quả dùng được: thiết kế đội theo kiến trúc bạn muốn, gọi là *đảo ngược Conway*. Tách service mà giữ nguyên đội chia theo tầng thì được một hệ phân tán với mọi chi phí và không lợi ích nào ([ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md)).

### 3.2 Sức chứa nhận thức
Một đội 5–9 người chỉ hiểu sâu được một lượng nhất định. Vượt qua thì họ còn *chạy* được hệ thống nhưng không còn *cải tiến* được. Dấu hiệu: ngại đụng vào service nào đó; chỉ một người trả lời được; việc trực toàn là làm theo runbook mà không hiểu.

Không có con số chung cho "bao nhiêu service". Hỏi đội từng cái: *"Nếu nó hỏng lúc 2 giờ sáng, bao nhiêu người trong đội xử lý được?"* Dưới 2 là rủi ro. Cách giảm tải: trả hệ về đúng đội, gộp service quá nhỏ, dùng nền tảng chung, hoặc khai tử.

### 3.3 Bốn kiểu đội, ba cách phối hợp
| Kiểu đội (Team Topologies) | Việc |
| :--- | :--- |
| **Theo dòng giá trị** | giao tính năng cho một nhóm khách, từ đầu tới cuối; đa số đội nên là loại này |
| Nền tảng | làm cho các đội trên đi nhanh hơn bằng thứ *tự phục vụ* |
| Hỗ trợ | dạy một kỹ năng trong vài tuần rồi rút |
| Hệ phức tạp | phần cần chuyên môn sâu, như bộ tính giá hay nén video |

Phối hợp: **làm chung** (tốn, dùng ngắn hạn để tìm ranh giới), **dùng như dịch vụ** (mặc định), **hỗ trợ**. Đội nền tảng mà mọi yêu cầu phải mở ticket và chờ là đội *cản trở* có tên đẹp. Phép thử: đội khác dùng được mà không cần nói chuyện với bạn không?

### 3.4 Quyền sở hữu
Mỗi service, topic, bảng, job có **một** đội chủ, ghi ở chỗ tra được bằng máy (danh mục service). Chủ nghĩa là: quyết thiết kế, trực, trả tiền, và khai tử.

Service mồ côi có ba lối ra, chọn một và ghi hạn: *nhận* (kèm thời gian học thật), *chuyển* sang thứ khác, hoặc *tắt*. "Tạm thời mọi người cùng để ý" là lối thứ tư, và là lối dẫn tới sự cố.

Đội khác cần sửa code của bạn mà bạn bận thì cho họ gửi PR: họ viết, đội chủ duyệt và nuôi. Cách này chỉ chạy khi đội chủ review nhanh.

### 3.5 Chiến lược kỹ thuật
Theo Richard Rumelt, lõi của chiến lược có ba phần:

1. **Chẩn đoán:** điều gì đang thật sự cản ta? Một hai câu, có số. Đây là phần khó nhất và hay bị nhảy qua.
2. **Nguyên tắc dẫn đường:** cách ta chọn để vượt qua, đủ rõ để *loại bỏ* phương án.
3. **Hành động ăn khớp:** vài việc bổ trợ nhau, có người và thời điểm.

| Không phải chiến lược | Vì sao |
| :--- | :--- |
| "Trở thành tổ chức kỹ thuật hàng đầu" | mong muốn |
| "Dùng microservices, Kafka, AI" | công cụ, không có chẩn đoán |
| 14 sáng kiến ưu tiên cao | không có lựa chọn |
| "Chất lượng là trên hết" | không ai phản đối được, nên không loại được gì |

Phép thử của một nguyên tắc: **người hợp lý có thể chọn ngược lại không?** "Ta chấp nhận trễ dữ liệu báo cáo tới 1 giờ để giữ một DB duy nhất" là nguyên tắc: có công ty chọn ngược lại và họ cũng đúng.

Cách viết: đọc 5 design doc gần nhất, tìm quyết định bị cãi lại nhiều lần. Chiến lược là câu trả lời viết một lần cho những cuộc cãi đó. Viết từ dưới lên như vậy thì người ta nhận ra vấn đề của mình trong đó.

### 3.6 Tầm nhìn, chiến lược, lộ trình
Tầm nhìn: 2–3 năm nữa trông thế nào. Chiến lược: chọn đường nào để tới, và bỏ đường nào. Lộ trình: quý này làm gì. Thiếu chiến lược thì lộ trình chỉ là danh sách những người xin to tiếng nhất.

### 3.7 Biết nó có chạy không
Sau 3 tháng, hỏi năm kỹ sư bất kỳ: "Đang phân vân A hay B, chiến lược bảo chọn gì?" Trả lời giống nhau là chạy. Và đếm: có dự án nào bị *từ chối* vì chiến lược chưa? Không có cái nào thì nó là tài liệu trang trí.

## 4. Minh họa

### 4.1 Sai
> **Chiến lược 2028:** cloud-native, tự động hóa 100%, zero downtime, áp dụng AI, nâng cao văn hóa kỹ thuật.

### 4.2 Đúng
> **Chẩn đoán.** Thay đổi trung vị mất 19 ngày, trong đó 13 ngày là chờ đội khác. Ta không thiếu người viết code; ta thiếu khả năng thay đổi độc lập.
> **Nguyên tắc.** (1) Một tính năng thuộc về một đội; chấp nhận vài đoạn code trùng nhau. (2) Đội nền tảng chỉ làm thứ tự phục vụ; không nhận ticket triển khai hộ. (3) Không thêm công nghệ lưu trữ mới trong năm 2028.
> **Hành động.** Q1: gộp đội API và đội nghiệp vụ thành hai đội Đặt hàng, Thanh toán. Q2: template service tự phục vụ. Q3: khai tử 6 service mồ côi.
> **Không làm.** Kubernetes nhiều cụm, viết lại hệ giá.
> **Đo.** Trung vị 19 → 8 ngày, phần chờ 13 → 3.

### 4.3 Legacy corner
Hệ cũ thường gắn với *một người* hơn là một đội. Đó là sức chứa nhận thức ở dạng nguy hiểm nhất. Trước khi nói chuyện công nghệ, dành một quý để người thứ hai xử lý được sự cố của nó, và ghi công người đang giữ: họ đã gánh nó một mình nhiều năm.

## 5. Quan sát & đo đạc

- Tỉ lệ thay đổi cần từ hai đội trở lên. Mục tiêu tùy nơi; quan trọng là *hướng đi*.
- Thời gian chờ so với thời gian làm trong mỗi thay đổi.
- Bốn chỉ số DORA: tần suất deploy, thời gian đưa thay đổi lên, tỉ lệ thay đổi lỗi, thời gian phục hồi. Dùng cho đội tự soi, không để xếp hạng đội.
- Số hệ thống không có chủ, hoặc chỉ một người biết.

## 6. Trade-offs & khi nào KHÔNG dùng

| Chọn | Được gì | Mất gì |
| :--- | :--- | :--- |
| Đội theo dòng giá trị | nhanh, trọn trách nhiệm | trùng lặp, chuẩn dễ lệch |
| Đội theo chuyên môn | sâu, nhất quán | chờ nhau |
| Nền tảng sớm | chuẩn từ đầu | dưới khoảng 4–5 đội thì chưa đủ người dùng để bù công |
| Chiến lược viết ra | nhiều quyết định nhanh hơn | tốn vài tuần; công ty 6 người ngồi cùng bàn thì chưa cần |

Vai trò của bạn: đưa dữ liệu và đề xuất. Đổi tổ chức ảnh hưởng đời sống người thật, nên quyết định thuộc về người quản lý chịu trách nhiệm, và những người bị ảnh hưởng phải được nghe trước.

## 7. Cạm bẫy

1. **Đổi tổ chức mà không đổi quyền sở hữu code** → đội mới, hệ cũ của ba đội → chuyển code, trực và ngân sách cùng lúc.
2. **Nền tảng không ai dùng** → xây theo tưởng tượng → bắt đầu bằng một đội khách thật; coi đó là sản phẩm.
3. **Chiến lược viết trong phòng kín** → đúng mà không ai theo → [LEAD-03](../03-technical-consensus/README.md).
4. **Mỗi đội một bộ công nghệ** → không ai chuyển đội, không ai trực hộ → nguyên tắc về số công nghệ được phép.

## 8. Liên hệ thực tế công việc

Vẽ bảng: hàng là hệ thống, cột là đội chủ, số người xử lý được lúc 2 giờ sáng, lần sửa gần nhất. Ô trống là phát hiện. Đưa cho trưởng nhóm của bạn trước khi đưa cho ai khác.

## 9. Self-check — Explain-back

1. Luật Conway nói gì, và vì sao tách service theo tầng không làm đội nhanh hơn?
2. Sức chứa nhận thức là gì? Dùng câu hỏi nào để nhận ra đội đang quá tải?
3. Phân biệt đội nền tảng tốt với đội nền tảng thành nút thắt.
4. Ba phần của một chiến lược là gì? Phép thử nào cho biết một nguyên tắc có giá trị?
5. Một service không ai nhận. Có những lối ra nào?

## 10. Cheatsheet 1 trang

- Hệ thống sao chép tổ chức. Đổi cả hai, hoặc đừng đổi.
- Đội theo dòng giá trị là mặc định. Nền tảng = tự phục vụ.
- Mỗi hệ một chủ. Mồ côi: nhận, chuyển, tắt.
- Chiến lược: chẩn đoán → nguyên tắc → hành động → không làm gì.
- Nguyên tắc tốt: người hợp lý có thể chọn ngược lại.
- Chưa từ chối gì nhờ chiến lược thì chưa có chiến lược.

## 11. Tài liệu tham khảo

- Melvin Conway: [How Do Committees Invent?](https://www.melconway.com/Home/Committees_Paper.html) (1968).
- *Team Topologies* (Skelton, Pais) và [teamtopologies.com](https://teamtopologies.com/key-concepts).
- *Good Strategy Bad Strategy* (Rumelt).
- Will Larson: [Writing engineering strategy](https://lethain.com/eng-strategies/).
- [DORA](https://dora.dev/guides/dora-metrics-four-keys/): bốn chỉ số.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
