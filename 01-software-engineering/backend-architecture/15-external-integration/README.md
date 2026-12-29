---
id: ARCH-15
title: "Tích hợp hệ thống ngoài: webhook, API đối tác, trao đổi file"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-04, ARCH-08]
related_lessons: [ARCH-04, ARCH-08, ARCH-09, ARCH-14, DIST-10, DIST-11, SEC-01, SEC-05, SD-07]
related_existing: []
last_updated: 2026-12-29
---

# ARCH-15 · Tích hợp hệ thống ngoài: webhook, API đối tác, trao đổi file

> **TL;DR** — Đối tác là một hệ phân tán mà bạn không sửa được và không xem log được.
> - Gọi ra ngoài có **ba** kết quả: được, bị từ chối, **không biết**. Timeout là "không biết".
> - Gửi lại bằng **cùng mã** thì an toàn. Tạo mã mới để gửi lại là cách chuyển tiền hai lần.
> - Webhook: kiểm chữ ký trên *byte thô*, cất, trả 200, xử lý sau. Nó sẽ tới trùng, trễ, sai thứ tự, hoặc không tới.
> - File: chỉ đọc khi biết chắc file đã đủ, và luôn có dòng tổng để đối chiếu.
> - Đối soát là lưới cuối cùng. Không có nó thì không ai biết ba điều trên có hoạt động không.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture |
| **Tiên quyết** | [ARCH-04](../04-rest-api-design/README.md), [ARCH-08](../08-timeout-retry-backoff/README.md) |

**Phạm vi bắt buộc**
- gọi API đối tác: mã giao dịch, timeout, trạng thái UNKNOWN
- nhận webhook: chữ ký, chống gửi lại, trùng, sai thứ tự
- gửi webhook cho người khác
- trao đổi file theo lô
- lớp chống lây (anti-corruption layer)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Timeout khi chuyển tiền: gửi lại hay không? → §3.1
- Vì sao kiểm chữ ký webhook sau khi parse JSON thường hỏng? → §3.2
- Làm sao biết file đối tác gửi đã đủ? → §3.4
- Vì sao không nên để tên trường của đối tác đi vào code nghiệp vụ? → §3.5

**Ý tưởng lab / demo**
- Đối tác giả lập chuyển tiền xong rồi mới trả lời chậm; webhook bị gửi trùng, gửi lại, sửa mã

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
| 1 (60') | §1–§3.1 | E1, E2 | nói được phải làm gì sau một timeout, theo từng loại lời gọi |
| 2 (75') | §3.2–§3.4 | E3–E5; chạy [lab/](./lab/README.md) | viết được bộ kiểm chữ ký từ đầu |
| 3 (90') | §3.5–§8 | E6–E8 | viết được bảng câu hỏi gửi đối tác trước khi tích hợp |

**Hướng tiếp cận:** đọc tài liệu của đối tác và gạch dưới những gì nó *không* nói. Gửi trùng thì sao? Hỏi lại trạng thái bằng gì? Bao lâu thì bỏ cuộc? Phần lớn sự cố tích hợp nằm trong khoảng trống đó.

## 1. Vấn đề: tại sao phải biết cái này?

Hệ của bạn gọi ngân hàng chuyển 500.000 đ. Sau 30 giây: timeout. Code bắt exception, ghi `FAILED`, người dùng bấm lại. Ngân hàng đã chuyển cả hai lần; lần đầu chỉ là *trả lời chậm*.

Bên trong hệ của mình, bạn có transaction, log, và quyền sửa cả hai đầu. Ra ngoài ranh giới thì không còn gì trong số đó. Thứ duy nhất còn lại là **giao kèo**: mã giao dịch, chữ ký, quy tắc gửi lại, và đối soát.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** gửi thư bảo đảm. Không nhận được giấy báo không có nghĩa là thư chưa tới. Bạn hỏi bưu điện bằng **số vận đơn**. Nếu không giữ số vận đơn, bạn chỉ còn cách gửi một lá nữa và hy vọng.

```mermaid
stateDiagram-v2
    [*] --> CREATED: lưu mã và ý định TRƯỚC khi gọi
    CREATED --> SENT: gọi đối tác
    SENT --> DONE: trả lời thành công
    SENT --> REJECTED: từ chối rõ ràng
    SENT --> UNKNOWN: timeout, đứt mạng, 5xx
    UNKNOWN --> DONE: hỏi lại bằng cùng mã
    UNKNOWN --> SENT: đối tác xác nhận chưa có → gửi lại, cùng mã
    UNKNOWN --> MANUAL: quá hạn → người xử lý
```

**Chỗ ẩn dụ không còn đúng:** bưu điện không giao một lá thư hai lần. API đối tác thì có, nếu bạn gọi hai lần mà họ không nhận ra đó là cùng một yêu cầu.

## 3. Cơ chế bên trong

### 3.1 Gọi ra: ba kết quả

| Nhận được | Nghĩa là | Làm gì |
| :--- | :--- | :--- |
| 2xx | xong | ghi `DONE` |
| 4xx (trừ 408, 429) | họ đã hiểu và từ chối | ghi `REJECTED`, **không** gửi lại y như cũ |
| 429, 503 kèm `Retry-After` | quá tải | chờ đúng thời gian đó, cùng mã |
| Lỗi *trước khi* gửi được byte nào (không phân giải được DNS, bị từ chối kết nối) | chắc chắn chưa làm | gửi lại được |
| Timeout khi đọc, đứt giữa chừng, 500, 502, 504 | **không biết** | hỏi trạng thái bằng cùng mã |

Trả lời câu "gửi lại hay không": tùy đối tác có coi mã giao dịch là khóa lũy đẳng không.

- **Có:** gửi lại cùng mã là an toàn. Lab: gọi hai lần cùng `T-1`, tiền đi **một** lần; đổi thành `T-2`, tiền đi **hai** lần.
- **Không, nhưng có API hỏi trạng thái:** hỏi trước. "Không tìm thấy" *ngay sau* timeout chưa chắc là chưa có: yêu cầu có thể còn nằm trong hàng đợi của họ. Chờ một khoảng mà đối tác cam kết rồi mới kết luận.
- **Không có cả hai:** không được tự động gửi lại. Đưa vào hàng chờ người xử lý và chờ file đối soát. Đây là lý do để hỏi trước khi ký hợp đồng.

**Thứ tự bắt buộc:** lưu `CREATED` kèm mã, *commit*, rồi mới gọi. Nếu gọi trước và tiến trình chết, bạn có một giao dịch ngoài đời mà không có dấu vết trong hệ. Và đừng gọi ra ngoài khi đang giữ transaction DB: đối tác chậm 30 giây nghĩa là connection bị giữ 30 giây ([INC-02](../../../03-production-troubleshooting/incident-labs/02-db-pool-exhaustion/README.md)).

### 3.2 Nhận webhook: chữ ký

Endpoint webhook là endpoint *công khai*, ai cũng gọi được. Thứ chứng minh người gửi là chữ ký: `HMAC-SHA256(secret, id + "." + timestamp + "." + body)`.

Bốn điều phải đúng cùng lúc, mỗi điều có một test trong lab:

1. **Ký trên byte thô.** Framework parse JSON thành object rồi bạn ghi lại thành chuỗi: thứ tự trường, dấu cách, cách viết số có thể đổi. Trong lab chỉ mất *một dấu cách* là `BAD_SIGNATURE`. Phải đọc body dạng `byte[]`, kiểm xong mới parse.
2. **Chữ ký bao trùm cả thời gian và mã sự kiện.** Không ký `timestamp` thì kẻ gian bắt được một request cũ, sửa thời gian và gửi lại. Không ký `id` thì họ đổi mã để qua bước chống trùng.
3. **Từ chối request quá cũ**, thường 5 phút. Vì vậy đồng hồ hai bên phải đúng.
4. **So sánh bằng hàm thời gian không đổi** (`MessageDigest.isEqual`), không dùng `equals`: `equals` dừng ở byte sai đầu tiên, thời gian trả lời để lộ dần chữ ký đúng.

**Xoay khóa:** trong giai đoạn chuyển, chấp nhận *hai* secret. Header chữ ký nên có phiên bản (`v1=…`) để sau này đổi thuật toán.

### 3.3 Nhận webhook: trùng, trễ, sai thứ tự, mất

```mermaid
sequenceDiagram
    participant P as Đối tác
    participant W as Webhook endpoint
    participant D as DB (webhook_inbox)
    participant J as Worker
    P->>W: POST evt-1
    W->>W: kiểm chữ ký trên byte thô
    W->>D: INSERT (partner, event_id) UNIQUE, body thô
    W-->>P: 200 (dưới 1 giây)
    P->>W: POST evt-1 lần nữa
    W->>D: trùng khóa → bỏ qua
    W-->>P: 200 (không phải 409)
    J->>D: lấy từng dòng, xử lý, đánh dấu xong
```

- **Trả 200 sớm.** Đối tác thường chờ 5–10 giây. Xử lý xong mới trả lời thì chậm một chút là họ gửi lại, tải tăng gấp đôi đúng lúc bạn đang chậm.
- **Trùng cũng trả 200.** Trả lỗi thì họ gửi mãi.
- **Chỉ trả 200 khi đã commit vào DB.** Trả trước khi lưu mà tiến trình chết là mất sự kiện, và đối tác tin là bạn đã có.
- **Sai thứ tự:** `payment.refunded` có thể tới trước `payment.succeeded`. Đừng tin thứ tự tới. Chuyển trạng thái có điều kiện, hoặc coi webhook chỉ là *lời nhắc* và gọi API đối tác để lấy trạng thái hiện tại.
- **Không tới:** luôn có job quét các giao dịch còn `SENT`/`UNKNOWN` quá N phút để tự hỏi. Webhook làm mọi thứ *nhanh hơn*; hệ phải đúng cả khi không có nó.

### 3.4 Trao đổi file theo lô

File qua SFTP trông cũ kỹ nhưng vẫn là cách phổ biến với ngân hàng và hệ kế toán. Câu hỏi khó nhất: *file đã đủ chưa?* Người đọc thấy file ngay khi người ghi mới ghi được một nửa.

Cách làm đúng, theo thứ tự ưu tiên:

1. Người gửi ghi vào `payments_20270802.csv.part`, xong mới **đổi tên**. Đổi tên trong cùng thư mục là nguyên tử trên hầu hết hệ thống file.
2. Hoặc gửi kèm file báo hiệu: `….csv.done`, chứa số dòng và checksum, gửi *sau cùng*.
3. "Chờ kích thước không đổi trong 1 phút" là cách tệ nhất: mạng đứt 2 phút là bạn đọc file thiếu.

Trong nội dung:
- Dòng cuối ghi **số dòng và tổng tiền**. Lệch là từ chối cả file, không nhận một phần.
- Tên file mang ngày nghiệp vụ và số thứ tự. Lưu tên + checksum đã xử lý, để file gửi lại không bị tính hai lần. Cùng tên mà khác checksum là *bản sửa*: cần người quyết định.
- Thống nhất: encoding, dấu phân cách, dấu thập phân, múi giờ, cách viết giá trị trống. Ghi vào tài liệu kèm một file mẫu.
- Dữ liệu có ký tự `=`, `+`, `-`, `@` ở đầu ô: nếu có người mở bằng Excel thì đó là CSV injection.

Xử lý từng dòng, chạy lại an toàn: [ARCH-14](../14-batch-reconciliation/README.md).

### 3.5 Lớp chống lây

Đối tác gọi trạng thái là `"00"`, `"05"`, `"99"`; số tiền là chuỗi `"000000500000"`; ngày là `ddMMyyyy`. Nếu những thứ đó đi vào code nghiệp vụ thì ngày đổi đối tác bạn sửa cả hệ.

Đặt một **adapter** cho mỗi đối tác: bên ngoài nói ngôn ngữ của họ, bên trong nói ngôn ngữ của bạn (`TransferResult.DONE`). Adapter là nơi duy nhất biết `"99"` nghĩa là gì. Đây là *anti-corruption layer* trong DDD ([ARCH-13](../13-ddd-tactical-essentials/README.md)).

Hai quy tắc cho adapter:
- **Mã lạ → UNKNOWN, không bao giờ → DONE hay REJECTED.** Đối tác sẽ thêm mã mới mà không báo.
- **Lưu nguyên văn** request và response (đã che dữ liệu nhạy cảm) kèm mã giao dịch. Khi tranh cãi, đó là bằng chứng.

### 3.6 Khi bạn là bên gửi webhook

Mọi điều ở trên đảo chiều: gửi từ outbox ([DIST-11](../../distributed-systems/11-outbox-pattern/README.md)), ký, thử lại với backoff tới ví dụ 24 giờ, có trang cho khách xem và gửi lại. Thêm hai rủi ro riêng:

- **SSRF:** URL do khách nhập có thể trỏ vào `http://169.254.169.254/` hoặc máy nội bộ. Chặn địa chỉ riêng *sau khi* phân giải DNS, không theo redirect, gửi từ mạng tách biệt.
- **Một khách chậm làm nghẽn mọi khách:** hàng đợi và giới hạn đồng thời riêng cho từng khách; tự tắt endpoint lỗi liên tục nhiều ngày và báo họ.

## 4. Code minh họa

### 4.1 Sai
```java
@PostMapping("/webhook")
void receive(@RequestBody PaymentEvent event, @RequestHeader("X-Signature") String signature) {
    if (!sign(objectMapper.writeValueAsString(event)).equals(signature)) throw new ForbiddenException(); // byte đã đổi
    orderService.markPaid(event.orderId());     // chậm → đối tác gửi lại → chạy hai lần
}
```

### 4.2 Đúng
```java
@PostMapping("/webhook")
ResponseEntity<Void> receive(@RequestBody byte[] rawBody,
        @RequestHeader("X-Event-Id") String eventId, @RequestHeader("X-Timestamp") long timestamp,
        @RequestHeader("X-Signature") String signature) {
    return switch (receiver.receive(eventId, timestamp, signature, rawBody)) {
        case ACCEPTED, DUPLICATE -> ResponseEntity.ok().build();
        case BAD_SIGNATURE, TOO_OLD -> ResponseEntity.status(401).build();
    };
}
```
Bản đầy đủ, chạy được: [WebhookReceiver.java](./lab/src/main/java/lab/arch/integration/WebhookReceiver.java) và [PartnerClient.java](./lab/src/main/java/lab/arch/integration/PartnerClient.java). Đoạn controller trên chưa chạy kiểm chứng.

### 4.3 Legacy corner
Java 7 có đủ `Mac` và `MessageDigest.isEqual`. Trong servlet, đọc `request.getInputStream()` thành `byte[]` **trước** khi gọi `getParameter()` hay để filter nào parse; luồng chỉ đọc được một lần. `HttpURLConnection` mặc định timeout là 0, tức *chờ mãi*: luôn đặt cả `setConnectTimeout` và `setReadTimeout`. Nó còn có thể **tự gửi lại** `POST` khi kết nối keep-alive bị đứt; tắt bằng `-Dsun.net.http.retryPost=false`.

## 5. Quan sát & đo đạc

- Theo từng đối tác: tỉ lệ thành công, p99, số `UNKNOWN` đang mở và **tuổi của cái cũ nhất**.
- Webhook: độ trễ từ lúc sự kiện xảy ra tới lúc nhận, số trùng, số sai chữ ký (tăng đột ngột: xoay khóa lỗi, hoặc bị dò).
- "Đã N giờ không nhận webhook nào từ đối tác X": im lặng cũng là sự cố.
- File: tới lúc mấy giờ so với hẹn, số dòng, số dòng bị từ chối.
- Tổng lệch chưa giải quyết của đối soát, tính bằng tiền.

## 6. Trade-offs & khi nào KHÔNG dùng

| Cách | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Gọi đồng bộ | người dùng biết ngay | độ sẵn sàng của bạn phụ thuộc họ | cần kết quả tức thì, có timeout ngắn |
| Gọi qua hàng đợi | đối tác chết vẫn nhận đơn | trạng thái "đang xử lý" phải hiện cho người dùng | chuyển tiền, gửi thông báo |
| Webhook | gần thời gian thực | phải có endpoint công khai | đối tác hỗ trợ, có thêm job quét |
| Hỏi định kỳ (polling) | đơn giản, không cần mở cổng vào | trễ, tốn lời gọi | số lượng nhỏ, mạng nội bộ đóng |
| File theo lô | khối lượng lớn, dễ đối soát | trễ nhiều giờ | kế toán, đối soát, hệ cũ |

## 7. Cạm bẫy production

1. **Trừ tiền hai lần** → timeout bị ghi là thất bại, lần sau sinh mã mới → trạng thái UNKNOWN, giữ nguyên mã.
2. **Mọi webhook bị từ chối sau một lần nâng cấp** → thêm thư viện log đọc hết body, hoặc đổi cấu hình JSON → kiểm trên byte thô, có test với *payload mẫu thật và chữ ký thật*.
3. **Đọc file một nửa, báo cáo thiếu tiền** → không có dòng tổng → đổi tên nguyên tử và dòng tổng.
4. **Đối tác thêm mã trạng thái mới, hệ coi là thành công** → nhánh `else` mặc định → mã lạ là UNKNOWN và có cảnh báo.
5. **Chứng chỉ của đối tác hết hạn hoặc đổi CA** → mọi lời gọi hỏng lúc nửa đêm → theo dõi hạn của cả chứng chỉ *họ* ([INC-21](../../../03-production-troubleshooting/incident-labs/21-expired-certificate/README.md)).

## 8. Liên hệ thực tế công việc

Mười câu gửi đối tác trước khi viết dòng code đầu tiên: (1) Mã giao dịch do ai sinh, có chống trùng không, nhớ bao lâu? (2) API hỏi trạng thái? (3) Bao lâu sau thì "không tìm thấy" là chắc chắn? (4) Danh sách mã lỗi, mã nào gửi lại được? (5) Giới hạn tần suất? (6) Webhook gửi lại mấy lần, trong bao lâu? (7) Ký thế nào, xoay khóa ra sao? (8) File đối soát lúc mấy giờ, cắt ngày theo múi giờ nào? (9) Môi trường thử có giả lập được lỗi không? (10) Gọi ai lúc 2 giờ sáng?

## 9. Self-check — Explain-back

1. Vì sao timeout không phải là thất bại? Viết các bước sau một timeout chuyển tiền.
2. Vì sao phải kiểm chữ ký trên byte thô, và vì sao phải ký cả timestamp lẫn mã sự kiện?
3. Webhook trùng thì trả mã gì, vì sao? Lúc nào mới được trả 200?
4. Làm sao biết một file đối tác gửi đã đủ và chưa bị xử lý trước đó?
5. Lớp chống lây giải quyết vấn đề gì? Mã trạng thái lạ nên thành gì?

## 10. Cheatsheet 1 trang

- Lưu ý định + mã → commit → gọi. Không gọi khi đang giữ transaction.
- Ba kết quả: DONE, REJECTED, UNKNOWN. UNKNOWN → hỏi lại, cùng mã.
- Webhook: byte thô → chữ ký → thời gian → chống trùng → commit → 200.
- Có webhook vẫn phải có job quét. Có job quét vẫn phải có đối soát.
- File: đổi tên nguyên tử, dòng tổng, nhớ checksum.
- Mã lạ → UNKNOWN. Lưu nguyên văn để làm bằng chứng.

## 11. Tài liệu tham khảo

- [Standard Webhooks](https://www.standardwebhooks.com/): quy ước chữ ký, thời gian, mã sự kiện.
- Stripe Docs: [Webhooks](https://docs.stripe.com/webhooks) và [Idempotent requests](https://docs.stripe.com/api/idempotent_requests).
- OWASP: [Server-Side Request Forgery Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Server_Side_Request_Forgery_Prevention_Cheat_Sheet.html), [CSV Injection](https://owasp.org/www-community/attacks/CSV_Injection).
- *Domain-Driven Design* (Evans), phần Anticorruption Layer. *Release It!* (Nygard), phần Integration Points.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
