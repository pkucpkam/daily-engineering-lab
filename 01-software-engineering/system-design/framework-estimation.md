---
id: SD-01
title: "Framework & Back-of-envelope estimation"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# SD-01 · Framework & Back-of-envelope estimation

> **TL;DR** — Bảy bước: yêu cầu → ước lượng → API → mô hình dữ liệu → kiến trúc → nút cổ chai → đánh đổi. Ước lượng không nhằm ra số *đúng*, mà để biết bài toán thuộc **cỡ nào**: một máy, mười máy, hay một nghìn.
> - 1 ngày ≈ 10⁵ giây. 1 triệu request/ngày ≈ 12 QPS.
> - Đỉnh ≈ 2–5 lần trung bình (flash sale: hàng trăm lần).
> - Mỗi con số phải dẫn tới một *quyết định*. Không thì đừng tính.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |

**Phạm vi bắt buộc**
- quy trình 7 bước: requirements → estimation → API → data model → high-level → bottleneck → trade-off
- bảng con số cần nhớ (latency numbers, QPS, storage)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- 100 triệu DAU, mỗi user 10 request/ngày thì QPS trung bình và đỉnh? → §3.2
- Lưu 5 năm ảnh thì cần bao nhiêu storage? → §3.3

**Ý tưởng lab / demo**
- Bảng tính estimation mẫu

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

> Đây là bài *phương pháp*. Cấu trúc 9 mục vẫn giữ, nhưng "hệ thống" được thiết kế chính là quy trình; mục 5 là một ví dụ chạy trọn vẹn. Các bài SD-02 → SD-07 dùng lại đúng khung này.

## 1. Problem Statement
Đề "thiết kế Instagram" cố ý mơ hồ. Người thiếu quy trình nhảy ngay vào vẽ Kafka và sharding, rồi phát hiện hệ thống chỉ có 40 QPS. Trong công việc thật cũng vậy: chọn kiến trúc trước khi biết cỡ bài toán là cách nhanh nhất để xây thứ quá lớn hoặc quá nhỏ.

**Cách học:** tuần đầu tập riêng ước lượng (mục 3) mỗi ngày 10 phút. Sau đó mỗi tuần một đề, bấm giờ 45 phút, *tự làm trước* rồi mới đọc bài trong thư mục này.

## 2. Requirements
Quy trình phải:
- làm được trong 45 phút;
- không bỏ sót yêu cầu phi chức năng (độ trễ, sẵn sàng, nhất quán, chi phí);
- cho ra quyết định có lý do, có số.

**Bảy bước và ngân sách thời gian**

| Bước | Phút | Kết quả | Câu tự hỏi |
| :--- | :---: | :--- | :--- |
| 1. Yêu cầu | 5 | 3–5 chức năng, 3 phi chức năng, *phần không làm* | Ai dùng, làm gì, cái gì sai thì đau nhất? |
| 2. Ước lượng | 5 | QPS đọc/ghi, dung lượng, băng thông | Một máy có đủ không? |
| 3. API | 5 | 3–5 endpoint | Có idempotency, phân trang không? |
| 4. Mô hình dữ liệu | 5 | bảng, khóa, truy vấn chính | Truy vấn nào chạy nhiều nhất? |
| 5. Kiến trúc | 10 | sơ đồ, đường đi của 2 request chính | Bỏ ô nào thì vẫn chạy? |
| 6. Nút cổ chai, lỗi | 10 | cái gì gãy đầu tiên, gãy thì sao | Tải ×10 thì sao? |
| 7. Đánh đổi | 5 | 2–3 lựa chọn đã bỏ và lý do | Khi nào quyết định này sai? |

## 3. Initial Thinking — ước lượng

### 3.1 Con số cần nhớ
| Độ trễ (cỡ độ lớn) | |
| :--- | ---: |
| Đọc RAM | 100 ns |
| Đọc SSD ngẫu nhiên | 100 µs |
| Một vòng mạng cùng AZ / khác AZ | 0,5 ms / 1–2 ms |
| Redis GET (gồm mạng) | ~1 ms |
| Query theo khóa chính (gồm mạng) | 1–5 ms |
| Đĩa quay, một lần seek | 5–10 ms |
| Việt Nam ↔ Singapore / Mỹ | 30–50 ms / 200+ ms |

| Năng lực một máy vừa phải (điểm bắt đầu, phải đo lại) | |
| :--- | ---: |
| App Java, request có 1–2 query | 1.000–5.000 QPS |
| PostgreSQL, đọc theo khóa / ghi | 10.000+ / vài nghìn QPS |
| Redis | ~100.000 lệnh/s |
| Kafka broker | hàng trăm MB/s |

| Quy đổi | |
| :--- | :--- |
| 1 ngày | 86.400 s ≈ 10⁵ s |
| 1 triệu/ngày | ≈ 12/s |
| 1 tháng / 1 năm | ≈ 2,6 × 10⁶ s / 3,15 × 10⁷ s |
| 1 KB × 1 triệu | 1 GB |
| 1 byte/s trong 1 ngày | 86 KB |

### 3.2 100 triệu DAU, mỗi người 10 request/ngày: QPS?
`100M × 10 = 10⁹ request/ngày`. `10⁹ / 86.400 ≈ 11.600 QPS` trung bình.
Đỉnh: hoạt động dồn vào khoảng 8 giờ thức, cộng giờ cao điểm → hệ số 2–5. Lấy 3: **≈ 35.000 QPS**.
Quyết định rút ra: khoảng 35.000 / 2.000 = 18 instance app, cộng dư 50% cho mất một AZ → 27. Một DB không phục vụ hết phần đọc → cần cache hoặc replica. Nếu 95% là đọc và cache trúng 90%: DB chịu `35.000 × 0,95 × 0,1 + 35.000 × 0,05 ≈ 5.100 QPS`. Một PostgreSQL mạnh cộng replica còn gánh được; *chưa cần sharding*.

### 3.3 Lưu 5 năm ảnh cần bao nhiêu storage?
Giả định: 100 triệu DAU, 10% đăng 1 ảnh/ngày, ảnh 500 KB sau nén, cộng 3 kích thước thu nhỏ tổng 150 KB.
- Mỗi ngày: `10M × 650 KB = 6,5 TB`.
- 5 năm: `6,5 × 1.825 ≈ 11.900 TB ≈ 12 PB`.
- Lưu trữ đối tượng đã tự nhân bản; tự làm thì ×3 = 36 PB.
- Băng thông ghi: `6,5 TB / 86.400 ≈ 75 MB/s`. Băng thông đọc (mỗi người xem 50 ảnh × 100 KB): `100M × 5 MB = 500 TB/ngày ≈ 5,8 GB/s` trung bình → **bắt buộc CDN**.

Quyết định: ảnh vào object storage, không vào DB; DB chỉ giữ metadata (`10M × 1 KB = 10 GB/ngày`, 18 TB sau 5 năm: chỗ này mới là lúc nghĩ tới phân mảnh). Ảnh cũ chuyển lớp lưu trữ lạnh.

### 3.4 Bảng tính mẫu
| Đại lượng | Công thức | Giả định | Kết quả | Quyết định |
| :--- | :--- | :--- | ---: | :--- |
| QPS đọc trung bình | DAU × đọc/người ÷ 86.400 | | | |
| QPS ghi trung bình | DAU × ghi/người ÷ 86.400 | | | |
| QPS đỉnh | trung bình × hệ số | 3 | | số instance |
| Dung lượng 5 năm | ghi/ngày × kích thước × 1.825 | | | loại kho, phân mảnh? |
| Băng thông ra | đọc/ngày × kích thước ÷ 86.400 | | | CDN? |
| Bộ nhớ cache | 20% dữ liệu nóng một ngày | 80/20 | | số node |
| Connection đồng thời | QPS × độ trễ | định luật Little | | cỡ pool |

**Little's law** nối QPS với tài nguyên: 2.000 QPS × 0,05 s = 100 request đang xử lý cùng lúc ([PERF-03](../performance/03-littles-law-queueing/README.md)).

## 4. Architecture Design + API

### 4.1 Bắt đầu nhỏ nhất
```mermaid
flowchart LR
    C[Client] --> CDN
    C --> LB[Load balancer]
    LB --> A["App × N (stateless)"]
    A --> R[(Redis)]
    A --> P[(PostgreSQL primary)]
    P --> S[(Replica)]
    A --> Q[Kafka] --> W[Worker]
    A --> O[(Object storage)]
    CDN --> O
```
Đây là *khung* mà hầu hết bài bắt đầu từ đó. Mỗi ô phải kiếm được chỗ đứng bằng một con số ở mục 3. Bài 40 QPS thì chỉ cần LB, App, PostgreSQL.

### 4.2 API
Viết 3–5 endpoint với đủ: phương thức, tham số, mã lỗi quan trọng, phân trang, `Idempotency-Key` cho lệnh ghi có tiền ([ARCH-04](../backend-architecture/04-rest-api-design/README.md)).
```http
POST /v1/photos            → 202 {photoId, uploadUrl}
GET  /v1/feed?cursor=…     → 200 {items, nextCursor}
```

## 5. Deep Dive — chạy thử khung: dịch vụ rút ngắn mã giảm giá
**Đề:** phát và kiểm tra mã giảm giá cho một sàn thương mại.
1. **Yêu cầu:** tạo lô mã; kiểm tra hợp lệ; dùng mã đúng một lần. Không làm: gợi ý mã. Đau nhất: một mã dùng hai lần.
2. **Ước lượng:** 5 triệu đơn/ngày, 40% nhập mã = 2 triệu/ngày ≈ 23 QPS, đỉnh sale ×20 ≈ 460 QPS. 50 triệu mã × 200 B = 10 GB. → **một PostgreSQL là thừa**. Không Redis, không Kafka.
3. **API:** `POST /campaigns/{id}/codes`, `GET /codes/{code}`, `POST /codes/{code}/redemptions` kèm orderId.
4. **Dữ liệu:** `code(code PK, campaign_id, expires_at, redeemed_by_order UNIQUE NULL)`.
5. **Đường đi:** `UPDATE code SET redeemed_by_order = :order WHERE code = :c AND redeemed_by_order IS NULL AND expires_at > now()`; 1 dòng = thành công.
6. **Gãy ở đâu:** mã dùng chung cho mọi người ("SALE50", 100.000 lượt) → tranh chấp một dòng → tách bộ đếm thành 20 dòng.
7. **Đánh đổi:** bỏ Redis vì tính đúng nằm ở DB và tải nhỏ. Sai khi lên 20.000 QPS.

Điều đáng học: bước 2 đã *loại bỏ* ba thành phần mà trực giác muốn vẽ.

## 6. Bottlenecks
Của *thiết kế*, theo thứ tự thường gãy: DB ghi → một khóa/dòng nóng → connection pool → downstream bên thứ ba → băng thông.

Của *quy trình*:
- Dành 20 phút cho API, không còn giờ cho nút cổ chai.
- Tính tới 4 chữ số có nghĩa. Làm tròn mạnh: 86.400 → 10⁵.
- Tính xong không dùng.

## 7. Failure Handling
Hỏi cho *từng mũi tên* trong sơ đồ: chậm thì sao, chết thì sao, trả lời trùng thì sao? Công cụ: timeout, retry có backoff, idempotency, circuit breaker, queue, đường lui ([ARCH-08](../backend-architecture/08-timeout-retry-backoff/README.md), [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md)).

Khi *ước lượng* sai: nói giả định ra thành lời, và chỉ ra con số nào nếu sai 10 lần sẽ đổi thiết kế. Đó là con số phải đi hỏi trước.

## 8. Trade-offs
| Chọn | Được | Mất |
| :--- | :--- | :--- |
| Ước lượng 5 phút | biết cỡ bài toán | sai số 2–5 lần, chấp nhận được |
| Bắt đầu đơn giản, mở rộng ở bước 6 | mỗi thành phần có lý do | phải nói rõ là *có chủ đích* |
| Quy trình cố định | không bỏ sót | cứng; đề về thuật toán (rate limiter) cần dồn giờ vào mục 5 |

Khi nào *không* dùng khung này: sửa một module nhỏ; khi đó một [ADR](../../docs/templates/adr-template.md) một trang tốt hơn.

## 9. Final Summary
- Bảy bước, có bấm giờ. Yêu cầu và ước lượng trước khi vẽ.
- 10⁵ giây mỗi ngày; đỉnh ×3; mỗi số dẫn tới một quyết định.
- Vẽ hệ nhỏ nhất đáp ứng được, rồi tìm chỗ gãy.
- Kết thúc bằng "quyết định này sai khi…".

**Tự kiểm tra:** 20 triệu DAU, mỗi người gửi 40 tin nhắn/ngày, 100 byte mỗi tin. QPS ghi trung bình và đỉnh? Dung lượng 1 năm (nhân bản 3)?
<details><summary>Đáp án</summary>

800 triệu/ngày ≈ 9.300 QPS, đỉnh ~28.000. 80 GB/ngày thô → 29 TB/năm → ×3 ≈ 88 TB; cộng metadata và index có thể gấp 2–3. Quyết định: ghi 28.000 QPS vượt một PostgreSQL → phân mảnh theo cuộc trò chuyện hoặc kho kiểu log/Cassandra.
</details>

**Đọc thêm:** *System Design Interview* (Alex Xu), chương 2–3 · [Latency numbers](https://gist.github.com/jboner/2841832) · Google SRE Workbook, [Non-abstract Large System Design](https://sre.google/workbook/non-abstract-design/).
