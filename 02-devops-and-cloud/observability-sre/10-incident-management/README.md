---
id: OBS-10
title: "Incident management & blameless post-mortem"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-09]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-10 · Incident management & blameless post-mortem

> **TL;DR** — Trong sự cố, thứ thiếu thường là *phối hợp*, không phải kỹ năng. Một người **chỉ huy** (IC), một người **làm**, một người **thông báo**.
> - Phục hồi trước, hiểu sau. Mỗi thay đổi nói to lên trước khi làm.
> - **Blameless**: giả định mọi người làm điều hợp lý với thông tin họ có lúc đó. Hỏi *hệ thống nào* khiến nó hợp lý.
> - Post-mortem không có hành động được hoàn thành thì là truyện kể.
> - Action item tốt: một chủ, một hạn, kiểm được, và *vẫn có tác dụng khi con người lại sơ suất*.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-09](../09-runbooks-oncall/README.md) |

**Phạm vi bắt buộc**
- vai trò (IC, comms, ops)
- severity
- timeline
- blameless culture
- action items có owner

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao blameless lại cho kết quả tốt hơn? → §3.4
- Action item tốt trông thế nào? → §3.6

**Ý tưởng lab / demo**
- Tổ chức game day + viết post-mortem theo template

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

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§3.3 | E1, E2, E3 | nói được IC làm gì và *không* làm gì |
| 2 (45') | §3.4–§6 | E4, E5 | viết lại một câu đổ lỗi thành câu về hệ thống |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | một post-mortem đầy đủ từ một sự cố giả |

**Hướng tiếp cận:** tập vai trò trên sự cố *nhỏ*. Nếu chỉ dùng quy trình cho sự cố lớn thì lần đầu bạn tập sẽ là lần tệ nhất.

## 1. Vấn đề: tại sao phải biết cái này?

Website chết. 11 người trong một cuộc gọi. Ba người cùng restart ba thứ. Một người rollback, người khác vừa deploy bản sửa đè lên. Giám đốc hỏi "bao giờ xong?" mỗi hai phút, và người duy nhất biết cách sửa phải trả lời. Hệ phục hồi lúc 11:40, không ai biết *vì hành động nào*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** phòng cấp cứu. Bác sĩ trưởng đứng ở chân giường, *không cầm dao*: nhìn toàn cảnh, ra quyết định. Một người làm thủ thuật. Một người nói chuyện với gia đình. Cầm máu trước, tìm bệnh sau.

```mermaid
flowchart TB
    IC["🧭 Incident Commander<br/>quyết định, giao việc, giữ nhịp"]
    OPS["🔧 Ops<br/>người DUY NHẤT thay đổi hệ thống"]
    COM["📣 Comms<br/>khách, sếp, trang trạng thái"]
    SC["📝 Scribe<br/>ghi mốc thời gian"]
    SME["chuyên gia được gọi vào"]
    IC --> OPS & COM & SC
    OPS --- SME
```
**Chỗ ẩn dụ không còn đúng:** ở bệnh viện vai trò theo chức danh. Ở đây thì không: kỹ sư trẻ có thể làm IC và giao việc cho trưởng phòng. IC là *vai*, không phải cấp bậc.

## 3. Cơ chế bên trong

### 3.1 Vai trò
**IC:** giữ bức tranh chung, hỏi "ai đang làm gì, xong lúc nào?", ra quyết định khi thiếu thông tin, *không tự gõ lệnh*. Bắt tay vào sửa là mất tầm nhìn; khi đó phải giao vai cho người khác, nói rõ: "An làm IC từ bây giờ".
**Ops:** thay đổi hệ thống, mỗi lần một thứ, nói trước khi làm.
**Comms:** cập nhật định kỳ kể cả khi không có gì mới, để không ai phải hỏi Ops.

Đội 3 người: IC kiêm comms, một ops, một điều tra. Một mình lúc 3 giờ sáng: nói to từng bước vào kênh chat cho chính mình; đó là mốc thời gian.

### 3.2 Mức độ
| | Nghĩa | Phản ứng |
| :--- | :--- | :--- |
| SEV1 | khách không dùng được chức năng chính; mất/lộ dữ liệu | mọi vai, cập nhật mỗi 30 phút, gọi bất kể giờ |
| SEV2 | hỏng một phần, có đường vòng | IC + ops, giờ thức |
| SEV3 | ảnh hưởng nhỏ | ticket |

Phân mức theo *ảnh hưởng*, trong 5 phút đầu. Không chắc thì chọn **cao hơn**; hạ xuống rẻ hơn nâng lên muộn.

### 3.3 Nhịp của một sự cố
1. **Tuyên bố:** "Đây là sự cố SEV1. Tôi làm IC. Kênh #inc-1225."
2. **Ổn định:** vừa đổi gì? Rollback, tắt flag, chuyển vùng. *Chưa cần biết vì sao.*
3. **Vòng lặp 10 phút:** tình trạng → giả thuyết → việc, chủ, hạn.
4. **Kết thúc:** đo thấy phục hồi *và* ổn định 30 phút. Tuyên bố hết.
5. **Trong 48 giờ:** viết post-mortem khi còn nhớ.

Lưu bằng chứng trước khi restart (thread dump, log): 10 giây, xem [CTR-18](../../containers-k8s/18-debugging-k8s/README.md).

Mẫu tin cập nhật: *"10:20: Khách không thanh toán được từ 09:58 (khoảng 60%). Đang rollback bản 3.2. Cập nhật tiếp lúc 10:50."* Ảnh hưởng, đang làm gì, *giờ cập nhật tới*. Không đoán nguyên nhân, không hứa giờ xong.

### 3.4 Vì sao blameless lại cho kết quả tốt hơn?
Không phải vì tử tế, mà vì **thông tin**. Nếu người gõ lệnh sai sợ bị phạt:
1. Họ giấu, hoặc kể thiếu → bạn sửa sai chỗ.
2. Người khác thấy suýt hỏng cũng không báo → mất tín hiệu sớm miễn phí.
3. Kết luận dừng ở "An bất cẩn" → hành động là "An cẩn thận hơn" → tháng sau Bình mắc đúng lỗi đó, vì cái nút vẫn ở chỗ cũ.

"Lỗi con người" là chỗ *bắt đầu* điều tra: vì sao hành động đó trông hợp lý lúc ấy? Dev và prod cùng màu dấu nhắc? Runbook sai? Không có bước xem trước?

Blameless ≠ không chịu trách nhiệm. Đội *chịu trách nhiệm sửa hệ thống*. Cố ý phá hoại hay liều lĩnh lặp lại là chuyện khác, không giải quyết ở post-mortem.

Cảnh giác **hindsight bias**: "đáng lẽ phải thấy" chỉ rõ ràng khi đã biết kết quả. Viết mốc thời gian theo điều *người ta biết lúc đó*.

### 3.5 Nội dung post-mortem
Tóm tắt 3 câu · Ảnh hưởng bằng số (bao nhiêu khách, bao lâu, bao nhiêu tiền/ngân sách lỗi) · Mốc thời gian · Các yếu tố góp phần · Điều gì đã giúp · *Chỗ may mắn* · Hành động.

Dùng "các yếu tố góp phần" thay cho "nguyên nhân gốc" số ít: sự cố lớn thường cần 3–4 thứ cùng thủng. "5 Whys" tiện nhưng đi theo *một* đường; ở mỗi chữ "vì sao", hỏi thêm "còn gì nữa?".

Đo bốn khoảng: bắt đầu → phát hiện → hiểu → giảm thiểu → khôi phục. Khoảng dài nhất là chỗ đáng đầu tư.

### 3.6 Action item tốt trông thế nào?
| ❌ | ✅ |
| :--- | :--- |
| "Cẩn thận hơn khi deploy" | "Pipeline chặn deploy prod khi migration có `DROP`. Chủ: Bình. Hạn: 15/01. Kiểm: PR mẫu bị đỏ" |
| "Cải thiện giám sát" | "Cảnh báo burn rate cho `/checkout`, thử bằng diễn tập" |
| "Đào tạo lại team" | "Bỏ quyền ghi DB prod của tài khoản cá nhân" |

Tiêu chuẩn: *một* chủ (người, không phải đội), hạn, tiêu chí xong kiểm được, vào *cùng backlog* với tính năng. Độ mạnh giảm dần: **loại bỏ khả năng** > **tự động chặn** > **phát hiện nhanh hơn** > **giảm thiểu nhanh hơn** > tài liệu > nhắc nhở.

Ba tới năm việc là đủ. Mười lăm việc nghĩa là không việc nào xong. Theo dõi % hoàn thành đúng hạn; dưới 70% thì họp post-mortem chỉ là nghi lễ.

## 4. Code minh họa

### 4.1 Sai
> **Nguyên nhân:** anh An chạy nhầm lệnh xóa trên production do bất cẩn. **Khắc phục:** đã nhắc nhở anh An.

### 4.2 Đúng
```markdown
# Post-mortem: Xóa nhầm bảng khách hàng trên production
**SEV1 · 2026-11-18 · 47 phút · Trạng thái: hành động 2/4 xong**

## Tóm tắt
Lệnh dọn dữ liệu thử chạy vào DB production, xóa 12.400 khách hàng. Đăng nhập lỗi với 31% người dùng
trong 47 phút. Khôi phục từ bản sao đọc bị trễ; không mất dữ liệu vĩnh viễn.

## Mốc thời gian (giờ VN)
- 14:02 Kỹ sư trực mở hai terminal, dev và prod, cùng dấu nhắc `postgres=#`
- 14:05 Chạy script dọn trong cửa sổ prod. Lúc đó tin rằng là dev: lệnh trước trong lịch sử là của dev
- 14:06 `DELETE 12400`. Kỹ sư nhận ra con số lớn bất thường, **báo ngay trong kênh** ← nhờ vậy cứu được
- 14:09 Tuyên bố SEV1. 14:11 dừng replay trên bản sao trễ 30 phút
- 14:49 Chép lại xong, tỉ lệ đăng nhập về 99,9%

## Yếu tố góp phần
1. Tài khoản cá nhân có quyền ghi trên prod
2. Hai môi trường không phân biệt được bằng mắt
3. Script không hỏi xác nhận, không giới hạn số dòng
4. Dữ liệu thử trên dev dọn bằng tay hằng tuần

## May mắn
Có bản sao trễ (dựng cho việc khác). Không có nó: khôi phục từ backup, ước ~5 giờ.

## Hành động
| Việc | Loại | Chủ | Hạn | Kiểm |
| --- | --- | --- | --- | --- |
| Bỏ quyền ghi prod của tài khoản cá nhân, thay bằng quyền tạm có duyệt | loại bỏ | Bình | 25/11 ✅ | thử `DELETE` → bị từ chối |
| Job dọn dev tự động | loại bỏ | An | 30/11 ✅ | |
| Dấu nhắc đỏ + tên môi trường | phát hiện | Chi | 05/12 | |
| Diễn tập khôi phục từ backup, đo thời gian thật | giảm thiểu | Dũng | 15/12 | báo cáo RTO |
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Vai trò thay cho tên người | người đọc nghĩ về hệ thống | không lặp lại chuyện "ai" |
| Ghi mục "may mắn" | lần sau có thể không may | lộ ra lưới an toàn chưa có thật |
| Có cột "Loại" | thấy ngay toàn là "nhắc nhở" | ép chọn biện pháp mạnh |

### 4.3 Legacy corner
Tổ chức còn văn hóa tìm người lỗi: đừng mở đầu bằng khẩu hiệu. Làm một post-mortem về lỗi *của chính bạn*, công khai, và để mọi người thấy kết quả là hệ thống tốt hơn. Với hệ cũ, "không ai biết vì sao nó chạy như vậy" là một yếu tố góp phần chính đáng.

## 5. Quan sát & đo đạc
MTTD, MTTR (dùng trung vị, vì vài sự cố dài làm lệch trung bình), số sự cố theo mức, % tái diễn (cùng yếu tố trong 6 tháng), % hành động xong đúng hạn. Đừng đặt mục tiêu "ít sự cố hơn": người ta sẽ ngừng khai báo.

## 6. Trade-offs & khi nào KHÔNG dùng
Đủ bốn vai cho một SEV3 là lãng phí. Post-mortem viết cho: mọi SEV1/2; sự cố ăn > 20% ngân sách lỗi; *suýt hỏng* đáng học. Còn lại: ba dòng trong ticket.

## 7. Cạm bẫy production
1. **IC tự gõ lệnh.**
2. **Hai thay đổi cùng lúc** → không biết cái nào có tác dụng.
3. **Tranh luận nguyên nhân** khi rollback có thể xong trong 2 phút.
4. **Sếp vào kênh và vô tình thành IC.** Quy ước trước: có người riêng trả lời sếp.
5. **Không tuyên bố kết thúc** → ai cũng tưởng người khác còn theo dõi.
6. **Post-mortem gửi email rồi quên.** Để một chỗ, tìm kiếm được, đọc lại cùng người mới.

## 8. Liên hệ thực tế công việc
- Sự cố gần nhất ở chỗ bạn: ai là IC? Nếu câu trả lời là "không rõ", đó là yếu tố góp phần đầu tiên.

## 9. Self-check — Explain-back
1. IC làm gì, và vì sao không nên tự sửa?
2. Vì sao rollback trước khi biết nguyên nhân?
3. Ba tác hại của đổ lỗi *đối với thông tin*?
4. Sắp độ mạnh của các loại action item?
5. Mục "may mắn" để làm gì?

## 10. Cheatsheet 1 trang
- Tuyên bố · IC · kênh riêng · mức theo ảnh hưởng.
- Ổn định → vòng 10 phút → tuyên bố hết.
- Tin: ảnh hưởng, đang làm, giờ cập nhật tới.
- Blameless: "vì sao lúc đó nó hợp lý?"
- Hành động: chủ, hạn, kiểm được; loại bỏ > nhắc nhở.

## 11. Tài liệu tham khảo
- Google *SRE Book*: [Managing incidents](https://sre.google/sre-book/managing-incidents/) · [Postmortem culture](https://sre.google/sre-book/postmortem-culture/) · [Example postmortem](https://sre.google/sre-book/example-postmortem/).
- John Allspaw, [Blameless postmortems](https://www.etsy.com/codeascraft/blameless-postmortems) · [PagerDuty incident response](https://response.pagerduty.com/) · [danluu/post-mortems](https://github.com/danluu/post-mortems).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-11](../11-chaos-engineering/README.md)
