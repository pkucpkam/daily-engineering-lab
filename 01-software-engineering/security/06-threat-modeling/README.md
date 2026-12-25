---
id: SEC-06
title: "Threat modeling (STRIDE)"
domain: 01-software-engineering/security
phase: Y3Q1
kind: lesson
status: draft
prerequisites: [SEC-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# SEC-06 · Threat modeling (STRIDE)

> **TL;DR** — Threat modeling là trả lời bốn câu *trước khi* viết mã: đang xây gì? điều gì có thể sai? làm gì với nó? đã làm đủ tốt chưa?
> - Vẽ **sơ đồ luồng dữ liệu**, kẻ **ranh giới tin cậy**. Lỗi tập trung ở chỗ mũi tên cắt ranh giới.
> - **STRIDE** là danh sách nhắc: Giả mạo, Sửa đổi, Chối bỏ, Lộ tin, Từ chối dịch vụ, Leo quyền.
> - Một giờ, một bảng trắng, 5 mối đe dọa quan trọng nhất. Không phải tài liệu 60 trang.
> - Chấp nhận rủi ro là câu trả lời hợp lệ, *nếu có người ký tên*.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q1 |
| **Chủ đề** | Application Security |
| **Tiên quyết** | [SEC-05](../05-secret-handling/README.md) |

**Phạm vi bắt buộc**
- data flow diagram
- STRIDE
- attack tree
- ưu tiên rủi ro
- đưa vào design doc

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Threat modeling làm ở giai đoạn nào? → §3.5
- STRIDE áp dụng cho API thanh toán ra sao? → §3.3

**Ý tưởng lab / demo**
- Threat model cho Project 1

**Tài liệu gốc gợi ý**
- OWASP Top 10
- OWASP Cheat Sheet Series
- RFC 6749, OIDC Core
- Threat Modeling (Shostack)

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
| 1 (45') | §1–§3.3 | E1, E2, E3 | vẽ DFD một tính năng trong 10 phút, có ranh giới |
| 2 (45') | §3.4–§6 | E4, E5 | xếp hạng được 10 mối đe dọa và bảo vệ thứ tự đó |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | một trang threat model cho Project 1, đã thành ticket |

**Hướng tiếp cận:** bắt đầu từ *tài sản* (tiền, dữ liệu khách, khả năng phục vụ), không từ danh sách lỗ hổng. "Kẻ xấu muốn gì ở đây?" dẫn tới câu hỏi tốt hơn "có SQL injection không?".

## 1. Vấn đề: tại sao phải biết cái này?

API hoàn tiền được viết đẹp, test đủ, quét bảo mật xanh. Không ai hỏi: "nhân viên hỗ trợ tự hoàn tiền cho chính mình thì sao?". Công cụ quét tìm lỗi *trong mã*. Đây là lỗi *trong thiết kế*: mã làm đúng điều được yêu cầu.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** xem nhà trước khi mua, bằng con mắt của kẻ trộm. Cửa chính ba lớp khóa, nhưng cửa sổ nhà bếp mở ra mái nhà hàng xóm. Bạn không cần biết bẻ khóa để thấy điều đó; bạn cần *đi một vòng quanh nhà*.

```mermaid
flowchart LR
    U(("Khách")) -->|"① HTTPS: đặt hàng, thẻ"| GW["API Gateway"]
    subgraph T1["Ranh giới: mạng nội bộ"]
        GW --> O["Orders"]
        O -->|② | D[("Orders DB")]
        O -->|③ event| K[["Kafka"]]
        K --> P["Payment"]
        A["Admin UI"] -->|④ hoàn tiền| P
    end
    P <-->|"⑤ API + webhook"| X(("Cổng thanh toán"))
    S(("Nhân viên")) -->|SSO| A
```
**Chỗ ẩn dụ không còn đúng:** nhà không tự mọc thêm cửa. Hệ thống thì mỗi sprint một cửa mới, nên việc này lặp lại theo từng thay đổi, không làm một lần.

## 3. Cơ chế bên trong

### 3.1 Sơ đồ luồng dữ liệu (DFD)
Bốn hình: **thực thể ngoài** (người, hệ khác), **tiến trình**, **kho dữ liệu**, **luồng**. Cộng một nét quan trọng nhất: **ranh giới tin cậy**, nơi mức tin tưởng thay đổi: internet → nội bộ; người dùng → admin; hệ của mình → đối tác; pod → node; tenant A → tenant B.

Vẽ vừa đủ: 5–12 hình. Quá chi tiết thì không ai nhìn. Ghi trên mũi tên *dữ liệu gì*, không chỉ "gọi API".

### 3.2 STRIDE
| | Mối đe dọa | Phá tính chất | Biện pháp điển hình |
| :---: | :--- | :--- | :--- |
| **S** | Spoofing: giả danh | xác thực | OIDC, mTLS, ký webhook |
| **T** | Tampering: sửa dữ liệu | toàn vẹn | TLS, chữ ký, ràng buộc DB, giá tính ở server |
| **R** | Repudiation: chối bỏ | không chối được | nhật ký kiểm toán không sửa được |
| **I** | Information disclosure | bí mật | mã hóa, phân quyền theo đối tượng, không log |
| **D** | Denial of service | sẵn sàng | rate limit, timeout, giới hạn kích thước |
| **E** | Elevation of privilege | phân quyền | kiểm quyền ở server, least privilege |

Không phải ô nào cũng áp cho mọi hình: kho dữ liệu chủ yếu T, I, D (và R khi nó là nhật ký); thực thể ngoài: S, R; tiến trình: cả sáu.

### 3.3 STRIDE áp dụng cho API thanh toán ra sao?
Đi theo từng mũi tên cắt ranh giới:

| Luồng | | Cụ thể | Biện pháp |
| :---: | :---: | :--- | :--- |
| ① | T | client gửi `price: 1` | server tự tính giá từ `productId`; bỏ qua giá của client |
| ① | T/D | bấm hai lần, mạng thử lại | idempotency key, `UNIQUE` |
| ① | I | xem đơn người khác: `/orders/8813` | kiểm chủ sở hữu trong câu truy vấn (IDOR) |
| ① | D | dò thẻ: 10.000 lần thử thẻ ăn cắp | giới hạn theo tài khoản/thiết bị/IP, CAPTCHA khi bất thường |
| ⑤ | **S** | gọi giả webhook "đã trả tiền" | kiểm chữ ký HMAC trên *body thô*, so sánh thời gian hằng, mốc thời gian chống phát lại |
| ⑤ | T | webhook thật nhưng số tiền khác | đối chiếu số tiền, tiền tệ, `orderId` với bản ghi của mình |
| ③ | S/T | pod lạ ghi `payment.completed` vào topic | ACL theo service, mTLS |
| ④ | **E/R** | nhân viên tự hoàn tiền cho mình | hai người duyệt trên ngưỡng; người tạo ≠ người duyệt; nhật ký; hạn mức ngày |
| ② | I | bản backup DB rò ra | mã hóa; *không lưu số thẻ*, chỉ token của cổng |

Dòng cuối là biện pháp mạnh nhất cả bảng: **thứ không có thì không mất được**.

### 3.4 Ưu tiên
Đừng tính điểm giả chính xác. Hai trục, ba mức:

| | Tác động thấp | vừa | cao |
| :--- | :---: | :---: | :---: |
| **Dễ xảy ra** | vừa | cao | 🔴 làm trước khi ra mắt |
| **Có thể** | thấp | vừa | cao |
| **Khó** | bỏ qua | thấp | vừa |

"Dễ" = làm được từ internet, không cần đăng nhập, có công cụ sẵn. Rồi mỗi mối đe dọa nhận *một* trong bốn: **giảm** (thêm biện pháp), **loại bỏ** (bỏ tính năng/dữ liệu), **chuyển** (cổng thanh toán giữ thẻ, bảo hiểm), **chấp nhận** (ghi lý do, tên người, ngày xem lại).

**Attack tree** cho mục tiêu quan trọng nhất: gốc là "rút được tiền", nhánh là các cách. Tìm nhánh *rẻ nhất cho kẻ tấn công*; thường là nhân viên bị lừa, không phải bẻ mã hóa.
```text
Lấy tiền qua hoàn tiền
├── chiếm tài khoản nhân viên        ← rẻ nhất: phishing + không có MFA
├── nhân viên gian lận               ← không có người duyệt thứ hai
├── gọi thẳng API hoàn tiền nội bộ   ← cần vào mạng; API không kiểm quyền?
└── giả webhook                      ← chữ ký có kiểm không?
```

### 3.5 Threat modeling làm ở giai đoạn nào?
**Khi thiết kế còn trên giấy, trước khi viết mã**: sửa một mũi tên mất 5 phút; sửa sau khi ra mắt mất vài tuần. Rồi làm lại, *nhỏ*, khi thay đổi chạm một trong các dấu hiệu:
- thêm hoặc dời một ranh giới tin cậy (API công khai mới, đối tác mới, webhook);
- loại dữ liệu nhạy cảm mới;
- đổi cách xác thực, phân quyền;
- thao tác liên quan tới tiền hoặc quản trị;
- cho AI/agent quyền dùng tool ([AI-08](../../ai-engineering/08-prompt-injection-guardrails/README.md)).

Không dấu hiệu nào → không cần buổi riêng. Hệ đã chạy chưa từng làm: vẫn đáng, bắt đầu từ luồng có tiền.

Cách nhúng vào quy trình: một mục **"Điều gì có thể sai?"** trong mẫu design doc, 5 dòng. Ai cũng điền được. Buổi 60 phút chỉ khi có dấu hiệu ở trên.

### 3.6 Buổi 60 phút
10' vẽ DFD (người viết mã vẽ, không phải người bảo mật) → 5' kẻ ranh giới → 25' STRIDE theo từng mũi tên cắt ranh giới, ghi hết, chưa tranh luận → 10' xếp hạng → 10' quyết định và *tạo ticket*. Mời: dev, một người vận hành, một người hiểu nghiệp vụ (họ biết nhân viên gian lận bằng cách nào).

## 4. Code minh họa

### 4.1 Sai
```java
@PostMapping("/webhooks/payment")
public void onPaid(@RequestBody PaymentEvent event) {
    orders.markPaid(event.orderId());          // ai gọi cũng được, số tiền bao nhiêu cũng được, bao nhiêu lần cũng được
}
```

### 4.2 Đúng: ba mối đe dọa, ba biện pháp nhìn thấy được
```java
@PostMapping("/webhooks/payment")
public ResponseEntity<Void> onPaid(@RequestBody byte[] rawBody,
                                   @RequestHeader("X-Timestamp") long timestamp,
                                   @RequestHeader("X-Signature") String signature) {
    if (Math.abs(clock.instant().getEpochSecond() - timestamp) > 300 || !signatures.matches(timestamp, rawBody, signature)) {
        audit.rejectedWebhook(timestamp);                                       // S: giả mạo, phát lại
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
    PaymentEvent event = parser.parse(rawBody);
    payments.confirm(event.eventId(), event.orderId(), event.amount());         // T: đối chiếu số tiền; trùng eventId thì bỏ qua
    return ResponseEntity.ok().build();
}
```
```java
public boolean matches(long timestamp, byte[] rawBody, String signature) {
    try {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        mac.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
        byte[] expected = mac.doFinal(rawBody);
        return MessageDigest.isEqual(expected, HexFormat.of().parseHex(signature));   // so sánh thời gian hằng
    } catch (GeneralSecurityException | IllegalArgumentException e) {
        return false;
    }
}
```
Định dạng chữ ký theo tài liệu của *từng* cổng thanh toán; ở trên là dạng phổ biến.

Bản ghi trong design doc:
```markdown
## Điều gì có thể sai?
| # | Mối đe dọa | Mức | Quyết định | Ticket |
| --- | --- | --- | --- | --- |
| 1 | Giả webhook "đã trả tiền" | cao | giảm: HMAC + đối chiếu số tiền | PAY-212 |
| 2 | Nhân viên tự hoàn tiền | cao | giảm: người duyệt thứ hai > 2 triệu | PAY-213 |
| 3 | Dò thẻ ăn cắp | vừa | giảm: giới hạn 5 lần/giờ/tài khoản | PAY-214 |
| 4 | Lộ tên hàng trong URL analytics | thấp | chấp nhận, Trưởng nhóm Thanh toán, xem lại 06/2027 | |
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Kiểm chữ ký trên body thô | giao hàng chỉ khi tiền thật | parse rồi serialize lại làm đổi byte, chữ ký sai |
| Người duyệt thứ hai theo ngưỡng | không cản 95% ca hoàn nhỏ | kiểm ở server, không ở giao diện |
| Ghi cả rủi ro được chấp nhận | người sau không phải đoán | có tên và ngày xem lại |

### 4.3 Legacy corner
Hệ 10 năm không ai vẽ được: bắt đầu từ thứ *có thật*: access log, danh sách cổng mở, tài khoản DB, job cron. Vẽ DFD từ đó; luồng nào không ai nhận là phát hiện đầu tiên. Chưa sửa được thì *bọc*: gateway trước, giám sát chặt, giới hạn mạng.

## 5. Quan sát & đo đạc
Mỗi mối đe dọa quan trọng nên có hai thứ: một **test** (gọi webhook không chữ ký → 401) và một **tín hiệu** (`webhook_rejected_total`). Đo: % thiết kế có dấu hiệu ở §3.5 được làm threat model; % ticket từ đó hoàn thành; số lỗi do pentest tìm mà threat model đã bỏ sót (để cải thiện danh sách nhắc).

## 6. Trade-offs & khi nào KHÔNG dùng
Đổi màu nút không cần STRIDE. Công cụ (Threat Dragon, Microsoft TMT, pytm) hữu ích khi có nhiều hệ; bắt đầu bằng bảng trắng.

STRIDE hướng hệ thống, yếu ở *lạm dụng nghiệp vụ* (mã giảm giá cộng dồn, tài khoản ảo) và quyền riêng tư (dùng LINDDUN). Vì vậy cần người nghiệp vụ trong phòng.

## 7. Cạm bẫy production
1. **Làm một lần rồi cất.**
2. **Danh sách 80 mối đe dọa, không cái nào thành ticket.**
3. **Tin mạng nội bộ:** "chỉ gọi từ trong". Kẻ tấn công cũng ở trong sau bước đầu tiên.
4. **Quên người trong:** nhân viên, nhà thầu, token CI.
5. **Chỉ người bảo mật làm** → không ai trong đội hiểu vì sao có biện pháp, rồi gỡ nó đi.
6. **Phân quyền ở giao diện:** ẩn nút không phải kiểm soát.

## 8. Liên hệ thực tế công việc
- Trong hệ của bạn, thao tác nào một *nhân viên* làm được một mình mà gây thiệt hại lớn nhất? Có ai biết nếu nó xảy ra không?

## 9. Self-check — Explain-back
1. Bốn câu hỏi?
2. Ranh giới tin cậy là gì, kể ba trong hệ của bạn?
3. Sáu chữ STRIDE, mỗi chữ một ví dụ thanh toán?
4. Bốn cách xử lý một rủi ro?
5. Khi nào phải làm lại?

## 10. Cheatsheet 1 trang
- DFD → ranh giới → STRIDE theo mũi tên → xếp hạng → ticket.
- Mạnh nhất: không thu thập, không lưu.
- Webhook: HMAC body thô + mốc giờ + đối chiếu + idempotent.
- Tiền/quản trị: hai người, hạn mức, nhật ký.
- Chấp nhận = tên + ngày xem lại.

## 11. Tài liệu tham khảo
- [Threat Modeling Manifesto](https://www.threatmodelingmanifesto.org/) · Adam Shostack, *Threat Modeling: Designing for Security*.
- OWASP: [Threat Modeling cheat sheet](https://cheatsheetseries.owasp.org/cheatsheets/Threat_Modeling_Cheat_Sheet.html) · [Threat Dragon](https://owasp.org/www-project-threat-dragon/) · Microsoft, [STRIDE](https://learn.microsoft.com/en-us/azure/security/develop/threat-modeling-tool-threats).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
