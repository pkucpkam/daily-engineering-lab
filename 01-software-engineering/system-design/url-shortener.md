---
id: SD-02
title: "URL Shortener"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [ARCH-06]
related_existing: []
last_updated: 2026-12-25
---

# SD-02 · URL Shortener

> **TL;DR** — Bài toán *đọc nhiều hơn ghi* 100 lần, dữ liệu nhỏ và không đổi: rất hợp cache.
> - ID: bộ đếm cấp theo **khối** cho mỗi instance, rồi mã hóa base62. Không trùng, không cần hỏi nhau từng lần.
> - **302** để đếm được mọi lượt; **301** nhanh hơn nhưng trình duyệt nhớ, bạn mất số liệu và mất quyền đổi đích.
> - Đường redirect chỉ làm một việc; thống kê đi qua queue.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md) |

**Phạm vi bắt buộc**
- ID generation (base62, counter, hash)
- redirect 301 vs 302
- read-heavy caching
- analytics

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Sinh ID không trùng giữa nhiều instance? → §5.1
- 301 vs 302 ảnh hưởng analytics ra sao? → §5.2

**Ý tưởng lab / demo**
- Prototype bằng Spring Boot + Redis

**Tài liệu gốc gợi ý**
- System Design Interview (Alex Xu) vol 1-2
- DDIA
- ByteByteGo
- High Scalability blog

**Gói đầu ra**
- [x] Toàn bộ file này theo [system-design-template](templates/system-design-template.md)
- [x] Estimation có số, ≥ 1 sơ đồ Mermaid, mục trade-off
- [x] _(tùy chọn)_ prototype trong thư mục `<slug>-prototype/` nếu brief có ý tưởng

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Statement
`https://sho.rt/aZ3kP9` → trang đích dài 300 ký tự. Trông tầm thường, nhưng gặp đủ: sinh ID phân tán, cache, độ trễ thấp, thống kê, lạm dụng.

*Tự làm 45 phút theo [khung 7 bước](./framework-estimation.md) trước khi đọc tiếp.*

## 2. Requirements
**Chức năng:** tạo link ngắn; redirect; tùy chọn tên riêng và hạn dùng; thống kê lượt bấm theo ngày, quốc gia.
**Phi chức năng:** redirect p99 < 50 ms phía server; sẵn sàng 99,95% cho *redirect* (link in trên poster chết là không sửa được), 99,9% cho tạo; link không đoán được kế tiếp.
**Không làm:** tài khoản, thanh toán, xem trước trang.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Ghi | 10 triệu link/ngày | ~120 QPS, đỉnh 400 |
| Đọc | tỉ lệ 100:1 | ~12.000 QPS, đỉnh 35.000 |
| Dung lượng 5 năm | 10M × 1.825 × 500 B | ~9 TB |
| Số mã cần | 10M × 1.825 | 18 tỉ |
| Độ dài mã | 62⁶ = 57 tỉ; 62⁷ = 3.500 tỉ | **7 ký tự** |
| Cache | 20% link nóng trong ngày; ~60 triệu link được đọc × 20% × 500 B | ~6 GB |
| Sự kiện bấm | 1 tỉ/ngày × 100 B | 100 GB/ngày thô |

**Kết luận:** ghi rất nhẹ, một primary dư sức. Đọc 35.000 QPS thì cache là bắt buộc. Thứ *lớn nhất* lại là thống kê, không phải link.

7 ký tự chứ không phải 6: 18/57 tỉ = 32% không gian đã dùng, đoán bừa cũng trúng.

## 4. Architecture Design + API
```mermaid
flowchart LR
    U[Trình duyệt] --> E["CDN / Edge"]
    E --> R["Redirect service × N"]
    R --> L["Cache tại chỗ"] --> RD[(Redis)] --> DB[(PostgreSQL + replica)]
    R -.->|"sự kiện, bất đồng bộ"| K[Kafka] --> AG[Gom theo phút] --> CH[(Kho thống kê)]
    C[Người tạo] --> W[Create service] --> DB
    W --> ID["Cấp khối ID"]
```
```http
POST /v1/links   {"url": "...", "alias": null, "expiresAt": null}   Idempotency-Key: …
  201 {"code": "aZ3kP9x", "shortUrl": "https://sho.rt/aZ3kP9x"}
  409 alias đã có · 422 URL không hợp lệ hoặc bị cấm
GET /{code}      302 Location: …  ·  404  ·  410 đã hết hạn/bị gỡ
GET /v1/links/{code}/stats?from=&to=
```
```sql
CREATE TABLE link (code varchar(16) PRIMARY KEY, url text NOT NULL, owner_id bigint, created_at timestamptz NOT NULL, expires_at timestamptz, disabled boolean NOT NULL DEFAULT false);
```
Tách hai service vì yêu cầu sẵn sàng khác nhau: tạo link hỏng thì redirect vẫn phải sống.

## 5. Deep Dive

### 5.1 Sinh ID không trùng giữa nhiều instance
| Cách | Ưu | Nhược |
| :--- | :--- | :--- |
| Hash URL, lấy 7 ký tự | cùng URL ra cùng mã | va chạm → phải kiểm tra và thử lại; hai người dùng chung một thống kê |
| Ngẫu nhiên + `UNIQUE` | đơn giản, khó đoán | thử lại khi trùng (rất hiếm ở 18 tỉ / 3.500 tỉ = 0,5%) |
| **Bộ đếm theo khối** | không bao giờ trùng, không thử lại | đoán được mã kế tiếp nếu không xáo |
| Snowflake 64 bit | không cần điều phối | base62 ra 11 ký tự, dài |

**Bộ đếm theo khối:** mỗi instance xin 10.000 số bằng `UPDATE id_block SET next = next + 10000 RETURNING next`, rồi cấp trong RAM. Instance chết thì bỏ phí phần còn lại: không sao. DB cấp ID chết 1 phút: instance vẫn còn số trong tay.

**Chống đoán:** xáo số bằng một phép song ánh trước khi đổi base62, để không lộ "hôm nay tạo bao nhiêu link" và không duyệt tuần tự được:
```java
static final long SPACE = 3_521_614_606_208L;            // 62^7
static final long MULTIPLIER = 1_580_030_173_237L;       // nguyên tố cùng nhau với SPACE (lẻ, không chia hết cho 31)

static String codeFor(long id) {
    BigInteger mixed = BigInteger.valueOf(id).multiply(BigInteger.valueOf(MULTIPLIER)).mod(BigInteger.valueOf(SPACE));
    return base62(mixed.longValue(), 7);                 // id khác nhau → mã khác nhau, vì phép nhân này khả nghịch
}
```
Đây là *che*, không phải bảo mật: ai biết hằng số là đảo được. Nội dung riêng tư cần kiểm tra quyền, không dựa vào mã khó đoán.

Chọn: khối + xáo. Với tải 400 QPS, "ngẫu nhiên + UNIQUE" cũng hoàn toàn ổn, và ít thứ phải giải thích hơn.

### 5.2 301 hay 302 ảnh hưởng thống kê ra sao?
- **301 Moved Permanently:** trình duyệt được phép nhớ và các lần sau *đi thẳng*, không qua ta. Nhẹ tải, nhưng: mất lượt bấm lặp lại; đổi đích hoặc gỡ link độc hại *không có tác dụng* với người đã bấm.
- **302 Found** (thêm `Cache-Control: private, no-store` cho chắc): mọi lượt đều qua ta.

Chọn 302: thống kê và khả năng gỡ link là sản phẩm. 307/308 là bản giữ nguyên phương thức HTTP; ở đây chỉ có GET nên không cần.

### 5.3 Cache
Cache-aside hai tầng ([ARCH-06](../backend-architecture/06-redis-caching-strategies/README.md)). Link gần như bất biến nên TTL dài (24 giờ) + xóa khi gỡ. **Cache cả kết quả không tồn tại** (TTL 1 phút): bot quét mã bừa sẽ dội thẳng vào DB. Link lan truyền (một mã 20.000 QPS) → tầng tại chỗ TTL 5 giây hấp thụ.

### 5.4 Thống kê
Redirect gửi sự kiện vào bộ đệm Kafka producer rồi trả lời ngay; Kafka chết thì **bỏ sự kiện**, không giữ chân người dùng. Gom theo (mã, phút, quốc gia) trước khi ghi: 1 tỉ dòng còn khoảng vài chục triệu. Lọc bot theo User-Agent, và chấp nhận con số là gần đúng.

## 6. Bottlenecks
1. **Redis chết** → 35.000 QPS vào DB. Giữ tầng tại chỗ, replica đọc, giới hạn đồng thời.
2. **Thống kê** lớn nhanh nhất → gom sớm, giữ thô 30 ngày.
3. **Tải ×10:** đẩy redirect ra edge (KV của CDN), DB chỉ còn là nguồn.
4. **9 TB:** partition theo `hash(code)`, vì chỉ tra theo mã.

## 7. Failure Handling
| Hỏng | Người dùng thấy | Xử lý |
| :--- | :--- | :--- |
| Primary DB | redirect bình thường; tạo link lỗi | replica + cache phục vụ đọc |
| Kafka | không gì | mất số liệu, đếm số đã bỏ |
| Cấp khối ID | không gì trong vài giờ | xin khối mới khi còn 20% |
| Link tới trang lừa đảo | cảnh báo | quét URL khi tạo và định kỳ (Safe Browsing), `disabled` + xóa cache |
| Tạo trùng do retry | một link | Idempotency-Key |

Chống lạm dụng: giới hạn tạo theo IP/tài khoản, chặn link trỏ về chính mình (vòng lặp), chỉ cho `http/https`.

## 8. Trade-offs
- 302 thay 301: thêm tải, đổi lấy số liệu và quyền kiểm soát. *Đảo lại* nếu không cần thống kê.
- Bộ đếm thay ngẫu nhiên: không thử lại, thêm một thành phần.
- PostgreSQL thay KV store: đủ sức, đội đã biết; đổi khi vượt vài chục TB.
- Mất vài lượt bấm khi Kafka chết: chấp nhận, vì redirect quan trọng hơn.

## 9. Final Summary
Đọc nhiều, dữ liệu bất biến → cache nhiều tầng. ID bằng khối đếm + xáo + base62, 7 ký tự. 302. Thống kê bất đồng bộ và được phép mất.

**Prototype (tự làm, khoảng 3 giờ):** Spring Boot + Redis + PostgreSQL. Tiêu chí xong: 2 instance tạo 100.000 link song song, 0 trùng; k6 với phân bố Zipf cho hit-rate > 90%; tắt Redis mà redirect vẫn chạy.

**Câu hỏi mở rộng:** (1) Cho đổi đích của link: phần cache phải sửa gì? (2) Ước lượng lại nếu tỉ lệ đọc/ghi là 1:1. (3) Kiểm tra `MULTIPLIER` có thật sự nguyên tố cùng nhau với 62⁷ bằng `BigInteger.gcd`, và viết hàm đảo ngược.
