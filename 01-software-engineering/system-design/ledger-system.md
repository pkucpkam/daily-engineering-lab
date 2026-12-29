---
id: SD-09
title: "Sổ cái kế toán kép (ledger)"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [DB-11, DB-12, DB-17, ARCH-14, SEC-08]
related_existing: []
last_updated: 2026-12-29
---

# SD-09 · Sổ cái kế toán kép (ledger)

> **TL;DR** — Sổ cái không lưu "số dư". Nó lưu **mọi lần tiền di chuyển**, và số dư là hệ quả.
> - Bất biến duy nhất phải giữ bằng mọi giá: tổng mỗi bút toán bằng 0. Từ đó tổng cả hệ luôn bằng 0.
> - Không sửa, không xóa. Sai thì ghi thêm bút toán đảo.
> - Khó nhất là **tài khoản nóng**: một dòng mà mọi giao dịch đều muốn cập nhật.
> - Hai mốc thời gian khác nhau: lúc sự việc xảy ra và lúc ghi sổ. Trộn hai cái là không khóa sổ được.
> - Khác [SD-07](./payment-system.md): bài kia lo *lấy được tiền*, bài này lo *ghi lại cho đúng và chứng minh được*.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [DB-12](../database/12-row-locks-skip-locked/README.md), [ARCH-14](../backend-architecture/14-batch-reconciliation/README.md), [SEC-08](../security/08-audit-log-data-protection/README.md) |

**Phạm vi bắt buộc**
- bút toán kép, bất biến, đảo bút toán
- số dư, giữ tiền (hold), chống chi quá số dư
- tài khoản nóng
- khóa sổ, ngày giá trị, đối chiếu

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao không chỉ giữ một cột `balance`? → §1
- 1.000 giao dịch/giây cùng cộng vào một tài khoản thì làm thế nào? → §5.3
- Hai lệnh rút cùng lúc, mỗi lệnh đều đủ tiền nếu đứng riêng. Chặn ở đâu? → §5.2
- Phát hiện sai bút toán của tháng đã khóa sổ thì sửa thế nào? → §5.4

**Gói đầu ra**
- [x] Toàn bộ file này theo [system-design-template](templates/system-design-template.md)
- [x] Estimation có số, ≥ 1 sơ đồ Mermaid, mục trade-off

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Statement
Một ví điện tử giữ tiền của 5 triệu người. Cách ngây thơ là cột `wallet.balance` và `UPDATE wallet SET balance = balance - 100000`. Nó trả lời được "còn bao nhiêu" nhưng không trả lời được "**vì sao** là số này". Một bug cộng thừa 10.000 đ cho 3% người dùng trong hai tuần: không có cách nào tìm ra ai, bao nhiêu, từ lúc nào.

Cần một dịch vụ sổ cái dùng chung cho nạp, rút, chuyển, phí, khuyến mãi. Mọi đồng đều truy được từ đâu tới và đi đâu.

## 2. Requirements
**Chức năng:** ghi bút toán nhiều dòng nguyên tử; xem số dư hiện tại và tại một thời điểm; giữ tiền rồi thu hoặc nhả; sao kê; đảo bút toán; khóa sổ theo ngày.
**Phi chức năng:** không bao giờ lệch dù một đồng; ví người dùng không âm; ghi p99 dưới 100 ms; lưu 10 năm; làm lại một yêu cầu không ghi hai lần.
**Không làm:** quy đổi ngoại tệ tự động (mỗi tiền tệ là một bộ tài khoản riêng), báo cáo tài chính đầy đủ (hệ kế toán nhận dữ liệu từ đây).

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Bút toán | 6 triệu/ngày | 70/s, đỉnh ×15 ≈ 1.050/s |
| Dòng sổ | ~3 dòng mỗi bút toán | 18 triệu/ngày ≈ 210/s, đỉnh ≈ 3.150/s |
| Dung lượng | 18M × 200 B, cộng index ≈ ×2 | ~7 GB/ngày ≈ 2,6 TB/năm |
| Dòng chạm vào "Tài khoản đảm bảo tại ngân hàng" | 40% bút toán | đỉnh ≈ **420 lần/s trên một dòng** |
| Trần của một dòng nóng | giữ khóa ~5 ms mỗi transaction | ≈ **200 lần/s** |

Hai dòng cuối là toàn bộ câu chuyện: 3.150 lượt ghi/s là chuyện nhỏ với một PostgreSQL, nhưng **một dòng** không chịu được 420 lần cập nhật nối tiếp mỗi giây. Nút thắt là *tranh chấp*, không phải thông lượng. Con số 5 ms là giả định; đo trên hệ của bạn.

## 4. Architecture Design + API
```mermaid
flowchart LR
    W[Ví] & P[Thanh toán] & R[Khuyến mãi] -->|"POST /journals"| L[Ledger service]
    L --> D[("PostgreSQL:<br/>journal, entry, balance")]
    D -->|outbox| K[Kafka] --> A["Kế toán, báo cáo"]
    C["Job kiểm cân, khóa sổ"] --> D
    B["Sao kê ngân hàng"] --> C
```
```http
POST /v1/journals
{ "idempotencyKey": "topup-8812", "type": "TOP_UP", "effectiveDate": "2027-12-06",
  "entries": [ {"account": "bank:vcb:settlement", "amount":  500000, "currency": "VND"},
               {"account": "user:42:available",    "amount": -500000, "currency": "VND"} ] }
→ 201 { "journalId": "…" } · 409 cùng khóa khác nội dung · 422 không cân hoặc không đủ tiền

GET /v1/accounts/user:42:available/balance?at=2027-12-01T00:00:00+07:00
POST /v1/journals/{id}/reversal
```
**Quy ước dấu:** dương là nợ, âm là có. Ví người dùng là *nghĩa vụ phải trả* của công ty nên tăng ở bên có: nạp 500.000 thì dòng của ví mang −500.000. Quy ước này ngược trực giác và là nguồn lỗi lớn nhất cho người mới; giấu nó trong ledger service, API đọc trả số dư theo hướng người dùng hiểu.

```sql
CREATE TABLE journal (
  id uuid PRIMARY KEY, idempotency_key text NOT NULL UNIQUE, request_hash bytea NOT NULL,
  type text NOT NULL, reverses uuid UNIQUE REFERENCES journal(id),   -- mỗi bút toán chỉ đảo được một lần
  effective_date date NOT NULL, posted_at timestamptz NOT NULL DEFAULT now());

CREATE TABLE entry (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, journal_id uuid NOT NULL REFERENCES journal(id),
  account_id bigint NOT NULL REFERENCES account(id), amount bigint NOT NULL CHECK (amount <> 0));

CREATE TABLE balance (
  account_id bigint PRIMARY KEY REFERENCES account(id), amount bigint NOT NULL,
  minimum bigint, maximum bigint,        -- ví: maximum = 0, tức là không được "nợ ngược"
  CHECK (minimum IS NULL OR amount >= minimum), CHECK (maximum IS NULL OR amount <= maximum));

REVOKE UPDATE, DELETE ON journal, entry FROM ledger_app;
```

## 5. Deep Dive

### 5.1 Ghi một bút toán
Trong **một** transaction:
1. Chèn `journal`. Trùng `idempotency_key` thì đọc bút toán cũ, so `request_hash`, trả lại kết quả cũ hoặc 409.
2. Chèn các `entry`. Kiểm `sum(amount) = 0` *theo từng tiền tệ*, cả ở ứng dụng lẫn bằng constraint trigger kiểu `DEFERRABLE` ở DB.
3. Cập nhật `balance` của từng tài khoản, **theo thứ tự `account_id` tăng dần**: hai giao dịch A→B và B→A cùng lúc mà khóa ngược thứ tự là deadlock ([INC-03](../../03-production-troubleshooting/incident-labs/03-db-deadlock/README.md)).
4. Chèn outbox. Commit.

### 5.2 Chống chi quá số dư, và giữ tiền
Ví có 100.000. Hai lệnh rút 80.000 đến cùng lúc. "Đọc số dư, kiểm, rồi ghi" cho cả hai qua: mỗi lệnh đều thấy 100.000.

`UPDATE balance SET amount = amount + 80000 WHERE account_id = 42` khóa dòng; lệnh thứ hai chờ, rồi tính trên giá trị *mới* và vi phạm `CHECK (amount <= maximum)`. DB từ chối, không cần `SERIALIZABLE`. Điều này chạy được vì luật chỉ nằm trên **một dòng**. Luật trải nhiều dòng ("tổng ba ví của một người không âm") thì không, và rơi vào write skew ([DB-11](../database/11-write-skew-serializable/README.md)).

**Giữ tiền (hold):** đặt xe, chưa biết giá cuối. Mỗi người có hai tài khoản, `available` và `held`:

| Bước | Ví `available` | `held` | Doanh thu |
| :--- | ---: | ---: | ---: |
| Giữ 100.000 | giảm 100.000 | tăng 100.000 | |
| Thu 85.000 | | giảm 85.000 | tăng 85.000 |
| Nhả 15.000 | tăng 15.000 | giảm 15.000 | |

Giữ tiền cũng là bút toán, không phải một cờ trên ví. Hold phải có **hạn**: job nhả những cái quá hạn, nếu không tiền của khách kẹt vô thời hạn.

### 5.3 Tài khoản nóng
Mọi lần nạp đều chạm `bank:vcb:settlement`. Đỉnh 420 lần/s trên một dòng chịu được khoảng 200. Hàng đợi khóa dài ra, connection pool cạn, và *mọi* giao dịch chậm, kể cả giao dịch không liên quan.

Câu hỏi mở khóa: **tài khoản này có cần chặn âm ngay lập tức không?** Ví người dùng: có. Tài khoản nội bộ: thường không. Vậy tách hai nhóm:

| Cách | Làm gì | Đánh đổi |
| :--- | :--- | :--- |
| **Không cập nhật số dư khi ghi** (chọn, cho tài khoản nội bộ) | chỉ chèn `entry`; job cộng dồn vào `balance` mỗi vài giây | số dư nội bộ trễ vài giây |
| Chia N ngăn | `settlement#0…#15`, chọn ngẫu nhiên, đọc thì cộng lại | chặn âm khó; đọc tốn hơn |
| Gộp lô khi ghi | gom 50 bút toán vào một transaction | trễ thêm vài ms, một lỗi ảnh hưởng cả lô |

Cách đầu dựa vào một tính chất của sổ cái: `entry` chỉ *chèn* nên không tranh chấp, và nó đã là sự thật. `balance` chỉ là bản cộng sẵn.

Bẫy của job cộng dồn: đừng nhớ "đã cộng tới `entry.id` nào". Id được cấp *trước khi* commit, nên id 100 có thể commit sau 101; job đi qua 101 rồi thì 100 bị bỏ sót vĩnh viễn. Dùng hàng riêng (chèn dòng "chờ cộng", job xóa dòng khi đã cộng, trong cùng transaction).

Người nổi tiếng nhận 10.000 lượt tặng quà trong một phút là tài khoản nóng *của người dùng*. Chiều nhận tiền không cần kiểm âm, nên ghi có vào `user:x:pending` theo cách không cập nhật ngay, rồi gộp sang `available`.

### 5.4 Hai loại thời gian và khóa sổ
Giao dịch 23:59 ngày 30/11, hệ ghi được lúc 00:02 ngày 01/12:
- `effective_date` = 30/11: sự việc *thuộc về* ngày nào. Dùng cho báo cáo.
- `posted_at` = 01/12 00:02: ta *biết* lúc nào. Dùng để dựng lại "lúc đó hệ nghĩ gì".

**Khóa sổ** tháng 11 (ví dụ ngày 05/12): từ đó không nhận bút toán nào có `effective_date` trong tháng 11. Kiểm ngay trong transaction ghi sổ, có khóa với dòng "kỳ kế toán" (`FOR SHARE` khi ghi, `FOR UPDATE` khi khóa sổ), nếu không một bút toán đang chạy dở sẽ lọt vào sau khi đã khóa.

**Sai sót của tháng đã khóa:** không mở lại. Ghi bút toán điều chỉnh với `effective_date` ở kỳ hiện tại, tham chiếu bút toán gốc, có người duyệt. Báo cáo tháng 11 đã nộp thì giữ nguyên; kiểm toán thấy cả sai lẫn sửa.

**Số dư tại thời điểm T:** cộng từ đầu sẽ chậm dần. Chụp số dư cuối mỗi ngày: số dư(T) = ảnh chụp ngày trước + các dòng từ đó tới T. Ảnh chụp dựng lại được, nên sai thì xóa làm lại.

### 5.5 Kiểm liên tục
| Kiểm | Tần suất | Sai nghĩa là |
| :--- | :--- | :--- |
| Tổng mỗi `journal` = 0 | mỗi lần ghi | bug ở nơi gọi: từ chối |
| Tổng mọi `entry` = 0 theo tiền tệ | mỗi giờ | có đường ghi khác vào DB |
| `balance` = tổng `entry` | mỗi đêm, theo từng phần | bug ở cập nhật số dư |
| `settlement` = sao kê ngân hàng | mỗi ngày | tiền thật khác sổ: quan trọng nhất |

Ba dòng đầu chứng minh sổ *tự nhất quán*. Chỉ dòng cuối chứng minh sổ *đúng với thế giới*. Một sổ cân hoàn hảo vẫn có thể ghi nhầm người.

## 6. Bottlenecks
1. Tài khoản nóng (§5.3), xuất hiện sớm nhất.
2. `entry` 2,6 TB/năm: partition theo tháng ([DB-17](../database/17-table-partitioning-archiving/README.md)). `idempotency_key` nằm ở `journal`; nếu cũng partition thì tách bảng khóa riêng.
3. Sao kê dài: index `(account_id, id)`, phân trang bằng cursor.
4. Vượt một máy: chia theo người dùng. Khi đó chuyển tiền giữa hai máy không còn là một transaction: đi qua tài khoản trung gian `in-transit` với hai bút toán, mỗi cái tự cân, và số dư của `in-transit` phải trở về 0.

## 7. Failure Handling
| Hỏng | Xử lý |
| :--- | :--- |
| Client timeout | gọi lại cùng khóa, nhận kết quả cũ |
| App chết giữa transaction | rollback, không có nửa bút toán |
| DB failover | nhân bản đồng bộ; mất một bút toán đã xác nhận là không chấp nhận được |
| Kiểm cân thất bại | **ngừng chi tiền ra** của phạm vi bị ảnh hưởng, vẫn nhận tiền vào; gọi người |
| Bug ghi sai 30.000 bút toán | viết script đảo từng cái, khóa `reversal-{id}`, chạy thử trên bản sao, có người duyệt |

## 8. Trade-offs
- **PostgreSQL một primary** thay vì kho phân tán: 3.150 lượt ghi/s nằm trong khả năng, và transaction thật đáng giá hơn mọi thứ khác ở đây. Có kho chuyên cho sổ cái như TigerBeetle, đáng xem khi vượt mức này nhiều lần.
- **Giữ `balance` cộng sẵn:** đọc nhanh và chặn âm được, đổi lại phải đối chiếu.
- **Số dư nội bộ trễ vài giây:** đổi lấy thông lượng. Không áp dụng cho ví người dùng.
- **Bất biến tuyệt đối:** sửa lỗi mất công hơn, đổi lại chứng minh được. Tên người không nằm trong sổ, chỉ có id, để còn xóa được dữ liệu cá nhân ([SEC-08](../security/08-audit-log-data-protection/README.md)).
- **Một dịch vụ sổ cái chung:** thêm một lời gọi mạng cho mọi nghiệp vụ, và nó thành điểm chết chung. Trong modular monolith, để nó là một module cùng DB là khởi đầu tốt hơn.

## 9. Final Summary
Ghi sự di chuyển, không ghi kết quả. Mỗi bút toán tự cân. Chỉ khóa số dư ở nơi *phải* chặn âm. Khóa sổ rồi thì chỉ thêm, không sửa. Đối chiếu với thế giới bên ngoài mỗi ngày.

**Tự kiểm tra:** (1) Viết bút toán: A chuyển cho B 200.000, phí 2.000 do A trả. (2) Job cộng dồn nhớ `max(entry.id)` đã xử lý. Dựng tình huống bỏ sót. (3) Mọi phép kiểm nội bộ đều xanh nhưng `settlement` thấp hơn sao kê 500.000. Hai giả thuyết?
<details><summary>Gợi ý</summary>

(1) `user:A:available` +202.000 (nợ, giảm nghĩa vụ với A); `user:B:available` −200.000; `revenue:fee` −2.000. Tổng 0.

(2) T1 lấy id 100 và chưa commit. T2 lấy id 101, commit. Job thấy 101, ghi nhớ 101. T1 commit. Dòng 100 không bao giờ được cộng. Kiểm "`balance` = tổng `entry`" bắt được, nhưng tới đêm.

(3) Khách chuyển khoản vào ngân hàng mà hệ không nhận ra (sai nội dung, mất webhook) nên chưa có bút toán. Hoặc một lần chi đã ghi sổ nhưng ngân hàng chưa trừ (lệch ngày cắt). Phân biệt bằng cách khớp từng dòng sao kê với từng bút toán, không so tổng.
</details>
