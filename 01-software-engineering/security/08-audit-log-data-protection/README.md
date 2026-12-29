---
id: SEC-08
title: "Audit log và bảo vệ dữ liệu cá nhân"
domain: 01-software-engineering/security
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [SEC-01, SEC-05]
related_lessons: [SEC-01, SEC-05, SEC-06, DB-16, DB-17, ARCH-16, DIST-13, OBS-05, SD-07]
related_existing: []
last_updated: 2026-12-29
---

# SEC-08 · Audit log và bảo vệ dữ liệu cá nhân

> **TL;DR** — Hai câu mà hệ nghiệp vụ nào cũng sẽ bị hỏi: *ai đã làm việc này?* và *dữ liệu của tôi đang ở đâu?*
> - Audit log khác log kỹ thuật: ghi **cùng transaction** với thay đổi, chỉ thêm, có ngữ cảnh *vì sao*.
> - Quyền "chỉ INSERT" chặn ứng dụng. Chuỗi HMAC giúp **phát hiện** người có quyền cao hơn sửa log. Không gì *ngăn* được quản trị viên trong cùng một DB.
> - Chuỗi mã không tự biết bị cắt đuôi. Phải cất mốc ở nơi khác.
> - Cách bảo vệ dữ liệu cá nhân tốt nhất là **không thu thập**. Kế đến là xóa đúng hạn. Mã hóa đứng thứ ba.
> - Xóa trong DB chưa phải là xóa: còn backup, log, cache, kho phân tích, đối tác.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Application Security |
| **Tiên quyết** | [SEC-01](../01-owasp-top10-backend/README.md), [SEC-05](../05-secret-handling/README.md) |

**Phạm vi bắt buộc**
- audit log: ghi gì, ghi ở đâu, ai được sửa
- phát hiện sửa đổi: chuỗi HMAC, mốc neo
- phân loại dữ liệu, thời hạn lưu
- mã hóa cấp trường, envelope encryption, tìm trên dữ liệu đã mã hóa
- xóa theo yêu cầu, crypto-shredding, dữ liệu thử nghiệm

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao không dùng luôn log ứng dụng làm audit log? → §3.1
- Quản trị viên DB sửa audit log thì làm sao biết? → §3.3
- Mã hóa số điện thoại rồi thì tìm khách theo số bằng cách nào? → §3.5
- Khách yêu cầu xóa dữ liệu, còn backup thì sao? → §3.6

**Ý tưởng lab / demo**
- Chuỗi HMAC: sửa một dòng, xóa giữa, cắt đuôi, giả cả chuỗi; mỗi khách một khóa và xóa khóa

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
| 1 (60') | §1–§3.2 | E1–E3 | viết được một dòng audit mà người ngoài đội đọc hiểu |
| 2 (75') | §3.3–§3.5 | E4, E5; chạy [lab/](./lab/README.md) | nói được chuỗi HMAC bắt được gì, bỏ sót gì |
| 3 (90') | §3.6–§8 | E6–E8 | vẽ được bản đồ mọi nơi chứa số điện thoại của một khách |

**Hướng tiếp cận:** đứng ở vị trí người điều tra, một năm sau. Trước mặt là một khoản vay bị đổi hạn mức sai. Bạn cần những cột nào để kết luận *ai, lúc nào, từ đâu, theo yêu cầu nào, giá trị trước và sau*? Thiết kế ngược từ đó.

> Phần liên quan tới luật trong bài chỉ để bạn biết cần hỏi gì. Quyết định pháp lý thuộc về bộ phận pháp chế.

## 1. Vấn đề: tại sao phải biết cái này?

Hạn mức của một tài khoản tăng từ 50 triệu lên 500 triệu lúc 22:14. Bảng `account` chỉ có `updated_by = 'system'` và `updated_at` của lần sửa *cuối*, tức là lần sửa sau đó. Log ứng dụng của ngày ấy đã bị xóa sau 30 ngày. Không ai kết luận được gì.

Chuyện thứ hai: một khách yêu cầu xóa dữ liệu của họ. Đội xóa dòng trong bảng `customer`. Ba tuần sau, khách nhận email quảng cáo: danh sách nằm trong hệ marketing. Tháng sau, DB được khôi phục từ backup và khách "sống lại".

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** sổ quỹ đóng dấu giáp lai. Mỗi trang có dấu đóng vắt qua trang trước. Xé một trang hay thay một trang thì dấu không khớp.

```mermaid
flowchart LR
    A["#1 · mac₁"] --> B["#2 · mac₂ = HMAC(khóa, nội dung₂ + mac₁)"] --> C["#3 · mac₃ = HMAC(khóa, nội dung₃ + mac₂)"]
    C -. "mỗi giờ" .-> N["Mốc neo: mac₃, số dòng<br/>cất ở nơi khác, không sửa được"]
```

**Chỗ ẩn dụ không còn đúng:** xé những trang **cuối** của sổ thì các trang còn lại vẫn khớp hoàn hảo. Vì vậy cần mốc neo ở ngoài: "tính tới 22:00, sổ có 14.208 dòng, dấu cuối là …".

## 3. Cơ chế bên trong

### 3.1 Vì sao log ứng dụng không phải audit log?

| | Log ứng dụng | Audit log |
| :--- | :--- | :--- |
| Trả lời | hệ đang làm gì, vì sao lỗi | ai đã đổi gì, theo thẩm quyền nào |
| Mất vài dòng | chấp nhận được | **không** |
| Ghi | bất đồng bộ, có thể lấy mẫu | cùng transaction với thay đổi |
| Người đọc | lập trình viên | kiểm toán, pháp chế, chăm sóc khách |
| Thời hạn | 14–30 ngày | nhiều năm, theo quy định |
| Sửa, xóa | không ai để ý | phải phát hiện được |

Ghi vào log rồi transaction rollback: log nói đã đổi, thực tế không. Ngược lại, đổi xong mà tiến trình chết trước khi log được đẩy đi: có thay đổi không dấu vết. Chỉ **cùng transaction** mới loại được cả hai.

Ngoại lệ quan trọng: *lần bị từ chối* cũng phải ghi (đăng nhập sai, truy cập trái quyền), và nó phải sống sót khi transaction chính rollback. Ghi nó ở transaction riêng (`REQUIRES_NEW`, [ARCH-03](../../backend-architecture/03-transactional-pitfalls/README.md)).

### 3.2 Một dòng audit tốt

| Cột | Ví dụ | Vì sao |
| :--- | :--- | :--- |
| `occurred_at` | `2027-01-31T22:14:03.120+07` | giờ của server, không phải của client |
| `actor_id`, `actor_type` | `u-1841`, `STAFF` | người thật, không phải `system` hay user DB dùng chung |
| `on_behalf_of` | `c-2207` | nhân viên thao tác hộ khách |
| `action` | `ACCOUNT_LIMIT_CHANGED` | động từ nghiệp vụ, danh sách cố định |
| `target_type`, `target_id` | `ACCOUNT`, `a-77` | tìm theo đối tượng |
| `before`, `after` | `{"limit": 50000000}` → `{"limit": 500000000}` | **chỉ trường đổi**; che trường nhạy cảm |
| `reason`, `approval_id` | `REQ-5521` | câu hỏi đầu tiên của kiểm toán |
| `request_id`, `source_ip` | | nối với log kỹ thuật |

Job tự động: `actor_type = JOB`, kèm tên job, *và* người đã cấu hình hay bấm chạy nó.

**Ghi ở đâu trong code?** Ở tầng nghiệp vụ, nơi biết *ý nghĩa* ("duyệt vay"). Trigger DB hoặc CDC bắt được mọi thay đổi, kể cả SQL chạy tay, nhưng chỉ biết "cột `limit` đổi" mà không biết ai và vì sao. Hệ quan trọng dùng cả hai: tầng nghiệp vụ để có ngữ cảnh, tầng DB (như extension **pgAudit**) để bắt đường tắt. So hai nguồn với nhau sẽ lộ ra thay đổi không đi qua ứng dụng.

**Audit cả việc đọc** với dữ liệu nhạy cảm: nhân viên tra cứu hồ sơ người quen là vi phạm phổ biến, và không để lại thay đổi nào.

### 3.3 Chống sửa: ba nấc

1. **Quyền.** User của ứng dụng chỉ có `INSERT` và `SELECT` trên bảng audit; bảng thuộc user khác. Chặn được bug và SQL injection qua ứng dụng.
2. **Phát hiện.** Mỗi dòng mang `HMAC(khóa, nội dung + mã dòng trước)`. Khóa nằm ngoài DB (KMS, hoặc dịch vụ ghi riêng). Quản trị viên DB sửa được dữ liệu nhưng không tính lại được mã.
3. **Nơi khác.** Đẩy bản sao sang hệ mà quản trị viên DB không có quyền: S3 Object Lock, SIEM, tài khoản cloud riêng.

Dùng **hash thường** (SHA-256 không khóa) thì người sửa chỉ việc tính lại cả chuỗi từ chỗ đó về sau. HMAC đòi khóa.

Lab thử năm tình huống:

| Tình huống | Chuỗi phát hiện? |
| :--- | :--- |
| Sửa người thực hiện ở dòng 3 | ✅ hỏng từ dòng 3 |
| Xóa dòng 3 | ✅ hỏng từ dòng 3 |
| Viết lại cả chuỗi bằng khóa khác | ✅ hỏng từ dòng 1 |
| **Xóa dòng cuối** | ❌ chuỗi vẫn hợp lệ |
| Xóa dòng cuối, có mốc neo bên ngoài | ✅ mã đã neo không còn trong chuỗi |

Một chi tiết dễ sai: khi nối các trường để tính mã phải ghi **độ dài** của từng trường. Nếu không, (`"ab"`, `"c"`) và (`"a"`, `"bc"`) cho cùng một mã, tức là sửa được mà không lộ.

**Giá phải trả:** chuỗi bắt mọi lần ghi xếp hàng sau dòng trước. Ở 5.000 dòng/giây điều này thành nút thắt. Cách thường dùng: ghi bình thường trong transaction, rồi một tiến trình riêng đọc theo thứ tự và *niêm phong từng lô* mỗi vài giây. Khoảng chưa niêm phong là khoảng rủi ro, phải biết nó dài bao nhiêu. Hoặc mỗi tài khoản một chuỗi.

### 3.4 Dữ liệu cá nhân: phân loại trước khi mã hóa

Dữ liệu cá nhân là mọi thứ gắn được với một người: không chỉ tên và số điện thoại mà cả vị trí, địa chỉ IP, lịch sử mua hàng gắn với id. Ở Việt Nam có Luật Bảo vệ dữ liệu cá nhân (số 91/2025/QH15, hiệu lực từ 01/01/2026) và trước đó là Nghị định 13/2023; phục vụ người dùng châu Âu thì có GDPR.

Với *mỗi trường*, trả lời năm câu trong một bảng: mục đích, ai cần xem, giữ bao lâu, nằm ở những đâu, xóa thế nào. Trường không trả lời được câu đầu thì **ngừng thu thập**: dữ liệu không có thì không lộ được.

Các biện pháp, từ mạnh tới yếu:

| Biện pháp | Ví dụ | Còn dùng được để |
| :--- | :--- | :--- |
| Không thu thập | bỏ ô "ngày sinh", chỉ hỏi "đủ 18 tuổi?" | — |
| Tổng hợp | đếm theo tỉnh | báo cáo |
| Token hóa | thay số thẻ bằng token của kho riêng | xử lý, đối chiếu |
| Mã hóa cấp trường | AES-GCM cột `phone` | hiển thị khi có quyền |
| Che khi hiển thị | `09•• ••• 001` | xác nhận với khách |

"Ẩn danh hóa" bằng cách băm số điện thoại là **không ẩn danh**: chỉ có khoảng 10⁹ số di động, băm hết trong vài phút để dò ngược.

### 3.5 Mã hóa cấp trường và tìm kiếm

Mã hóa ổ đĩa (hoặc RDS encryption) chỉ chống mất ổ cứng. Ai truy vấn được DB vẫn thấy hết. Muốn DB lộ mà dữ liệu vẫn kín thì ứng dụng phải mã hóa *trước khi* ghi.

**Envelope encryption:** mỗi khách (hoặc mỗi nhóm) có một khóa dữ liệu (DEK). DEK được mã hóa bằng khóa chủ (KEK) nằm trong KMS và không bao giờ rời đó. Xoay KEK chỉ cần bọc lại các DEK, không phải mã hóa lại 100 triệu dòng.

AES-GCM có hai điều phải nhớ:
- **Nonce không bao giờ lặp** với cùng một khóa. Lặp là lộ. Dùng 12 byte ngẫu nhiên mỗi lần.
- **AAD:** đưa mã khách vào phần dữ liệu được xác thực. Lab cho thấy chép bản mã của khách 1 sang dòng của khách 2 thì giải mã lỗi. Không có AAD (và nếu dùng chung khóa), kẻ có quyền ghi DB tráo được dữ liệu giữa hai người.

**Tìm theo số điện thoại thế nào?** Cùng một số mã hóa hai lần ra hai kết quả khác nhau (vì nonce), nên không so bằng được. Thêm cột `phone_lookup = HMAC(khóa tìm kiếm, số đã chuẩn hóa)`, đánh index, tìm bằng so khớp. Giá phải trả: lộ việc hai dòng *có cùng số*, và chỉ tìm được khớp hoàn toàn. Chuẩn hóa (`+84` hay `0`) trước khi băm, nếu không cùng một số ra hai mã. Khóa tìm kiếm phải khác khóa mã hóa.

### 3.6 Xóa: khó hơn thêm

Bản đồ của một số điện thoại thường gồm: bảng chính, bảng lịch sử, audit log, log ứng dụng, cache, index tìm kiếm, kho phân tích, file xuất Excel trên máy nhân viên, hệ email, message trong Kafka, và **mọi backup** trong thời hạn giữ.

Backup không sửa được từng dòng. Có hai cách đã được chấp nhận rộng rãi:

1. **Danh sách xóa:** giữ id đã xóa (không giữ dữ liệu) ở nơi *ngoài* DB; sau mỗi lần khôi phục, chạy lại danh sách đó. Backup tự hết hạn sau ví dụ 35 ngày.
2. **Crypto-shredding:** mỗi khách một DEK. Xóa DEK thì mọi bản mã của khách, *ở mọi nơi kể cả backup*, thành rác. Lab: sau `forget(1)`, bản mã trong "backup cũ" không đọc được, khách 2 không ảnh hưởng. Điều kiện: kho DEK phải có thời hạn backup rất ngắn, nếu không khôi phục nó là khóa sống lại.

**Có thứ không được xóa.** Chứng từ kế toán, giao dịch, audit log phải giữ theo luật khác. Cách dung hòa: giữ giao dịch, thay thông tin nhận dạng bằng mã. Vì vậy **audit log chứa id, không chứa tên hay số điện thoại**. Hai yêu cầu "không được sửa" và "phải xóa được" chỉ cùng sống nếu dữ liệu cá nhân nằm ngoài log.

### 3.7 Dữ liệu cho dev và test
Chép production về staging là đường rò phổ biến nhất: quyền lỏng, nhiều người vào, không ai theo dõi. Sinh dữ liệu giả; nếu buộc phải chép thì che *trước khi rời production*, và chạy câu kiểm tra đếm số điện thoại thật còn sót.

## 4. Code minh họa

### 4.1 Sai
```java
account.setLimit(newLimit);
repository.save(account);
log.info("user {} changed limit, customer phone {}", user, phone);   // mất khi rollback, và lộ số điện thoại
```

### 4.2 Đúng
```java
@Transactional
public void changeLimit(AccountId id, Money newLimit, Approval approval) {
    Account account = accounts.lock(id);
    Money oldLimit = account.changeLimit(newLimit);
    audit.record(AuditEvent.of("ACCOUNT_LIMIT_CHANGED", currentActor(), id)
            .change("limit", oldLimit, newLimit).approvedBy(approval.id()));   // cùng transaction
}
```
```sql
CREATE TABLE audit_event ( … );                -- chủ sở hữu: audit_owner
GRANT INSERT, SELECT ON audit_event TO app_user;
```
Phần chuỗi mã và mã hóa chạy được: [AuditLog.java](./lab/src/main/java/lab/security/audit/AuditLog.java), [CustomerVault.java](./lab/src/main/java/lab/security/audit/CustomerVault.java). Đoạn service trên là minh họa, chưa chạy.

### 4.3 Legacy corner
Java 7 có `HmacSHA256`; AES-GCM có trong JCE từ Java 7 nhưng nhà cung cấp mặc định hỗ trợ đầy đủ từ Java 8. Khóa 256 bit cần file "unlimited strength" trên các bản cũ. Hệ JDBC thuần, nhiều nơi cùng `UPDATE`: bắt đầu bằng trigger ghi `before/after`, và truyền người dùng thật qua biến phiên (Oracle: `DBMS_SESSION.SET_IDENTIFIER`; PostgreSQL: `set_config(…, true)`), vì user kết nối luôn là một user chung.

## 5. Quan sát & đo đạc

- Job kiểm chuỗi mỗi đêm và cảnh báo khi hỏng. Chuỗi không ai kiểm thì không có giá trị.
- Độ trễ từ lúc ghi tới lúc niêm phong/đẩy sang nơi khác.
- Số thay đổi do DB ghi nhận mà không có dòng audit nghiệp vụ tương ứng: phải bằng 0.
- Cảnh báo hành vi: một nhân viên xem hơn N hồ sơ/giờ, truy cập ngoài giờ, xuất dữ liệu lớn.
- Số yêu cầu xóa đang mở và tuổi của cái cũ nhất.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Bảng audit + quyền INSERT | đơn giản | quản trị viên sửa được | phần lớn hệ nội bộ |
| Thêm chuỗi HMAC + mốc neo | phát hiện sửa | xếp hàng khi ghi, quản lý khóa | tài chính, y tế |
| Đẩy ra kho bất biến | chống cả quản trị viên | thêm hệ, trễ | có yêu cầu tuân thủ |
| Event sourcing ([DIST-13](../../distributed-systems/13-cqrs-event-sourcing/README.md)) | lịch sử là dữ liệu gốc | đổi cả cách xây hệ | không chọn *chỉ vì* cần audit |
| Mã hóa cấp trường | DB lộ vẫn kín | mất tìm kiếm mờ, sắp xếp, join | trường thật nhạy cảm, không phải mọi trường |

Đừng mã hóa mọi cột. Mỗi cột mã hóa là một cột không sắp xếp, không tìm gần đúng, không thống kê được. Không cần blockchain: chuỗi HMAC và một mốc neo cho cùng tính chất khi đã có một bên chịu trách nhiệm.

## 7. Cạm bẫy production

1. **`updated_by = 'system'` ở mọi dòng** → job và API dùng chung user, không truyền người thật → bắt buộc có actor, thiếu thì từ chối.
2. **Audit log trở thành kho dữ liệu cá nhân lớn nhất** → ghi nguyên object `before/after` → chỉ trường đổi, danh sách trường được phép.
3. **Khôi phục backup, khách đã xóa sống lại** → không có danh sách xóa ngoài DB → chạy lại sau mỗi lần khôi phục.
4. **Mất khóa mã hóa = mất dữ liệu** → khóa chỉ nằm một chỗ → sao lưu khóa riêng, diễn tập; đây là mặt kia của crypto-shredding.
5. **Tìm theo số điện thoại thỉnh thoảng không ra** → `+84900…` và `0900…` băm khác nhau → chuẩn hóa một nơi, trước khi băm.

## 8. Liên hệ thực tế công việc

Chọn một bản ghi quan trọng bất kỳ và thử trả lời trong 15 phút: ai đổi nó lần gần nhất, giá trị trước đó là gì, theo yêu cầu nào? Không trả lời được thì bạn đã có đề bài. Sau đó `grep` log ứng dụng của một ngày tìm chuỗi 10 chữ số bắt đầu bằng `0`: kết quả thường gây bất ngờ. Làm việc này trên máy công ty, đừng chép log ra ngoài.

## 9. Self-check — Explain-back

1. Vì sao audit log phải ghi cùng transaction với thay đổi? Trường hợp nào ngược lại?
2. Chuỗi HMAC phát hiện được gì, không phát hiện được gì? Vì sao hash không khóa là chưa đủ?
3. Số điện thoại đã mã hóa AES-GCM. Làm sao tìm khách theo số, và cách đó để lộ điều gì?
4. Crypto-shredding là gì, giải quyết vấn đề nào của việc xóa, cần điều kiện gì?
5. "Audit log không được sửa" và "khách có quyền xóa dữ liệu" mâu thuẫn. Thiết kế thế nào để cả hai cùng đúng?

## 10. Cheatsheet 1 trang

- Dòng audit: ai, hộ ai, làm gì, trên gì, trước/sau, vì sao, lúc nào, từ đâu.
- Cùng transaction. Riêng lần bị từ chối thì transaction riêng.
- INSERT-only → HMAC nối chuỗi → mốc neo ở nơi khác → kiểm hằng đêm.
- Không thu thập > xóa đúng hạn > token hóa > mã hóa > che.
- AES-GCM: nonce ngẫu nhiên, AAD = mã khách. Tìm kiếm: cột HMAC.
- Xóa = mọi bản sao + danh sách xóa ngoài DB, hoặc xóa khóa.
- Log chứa id, không chứa danh tính.

## 11. Tài liệu tham khảo

- OWASP: [Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html), [Cryptographic Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html).
- NIST [SP 800-92](https://csrc.nist.gov/pubs/sp/800/92/final) (quản lý log), [SP 800-38D](https://csrc.nist.gov/pubs/sp/800/38/d/final) (GCM, yêu cầu về nonce).
- AWS KMS: [Envelope encryption](https://docs.aws.amazon.com/kms/latest/developerguide/kms-cryptography.html).
- [pgAudit](https://github.com/pgaudit/pgaudit).
- GDPR [Điều 5](https://gdpr-info.eu/art-5-gdpr/) và [Điều 17](https://gdpr-info.eu/art-17-gdpr/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
