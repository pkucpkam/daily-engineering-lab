---
id: DIST-15
title: "Hợp đồng dữ liệu: Avro/Protobuf, Schema Registry, tiến hóa schema"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-08, DIST-10]
related_lessons: [DIST-09, DIST-11, ARCH-05, ARCH-13, CICD-10]
related_existing: []
last_updated: 2026-12-28
---

# DIST-15 · Hợp đồng dữ liệu: Avro/Protobuf, Schema Registry, tiến hóa schema

> **TL;DR** — Event đã phát ra là một **API công khai** mà bạn không biết hết ai đang dùng, và dữ liệu cũ vẫn nằm trong topic.
> - Luôn có lúc bản cũ và bản mới chạy cùng nhau. Schema phải chịu được điều đó.
> - **Backward** = code mới đọc được dữ liệu cũ → nâng **consumer** trước. **Forward** = code cũ đọc được dữ liệu mới → nâng **producer** trước. **Full** = cả hai, thứ tự nào cũng được.
> - An toàn: thêm trường *có default*, bỏ trường *có default*. Phá vỡ: đổi tên, đổi kiểu, đổi **ý nghĩa**.
> - Byte Avro không chứa tên trường. Đọc bằng sai schema có thể ra **số sai mà không có lỗi**. Lab: đơn 500.000đ đọc thành 2đ.
> - Schema Registry gắn **id schema vào từng tin** và chặn thay đổi phá vỡ từ lúc build, trước khi lên production.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-08](../08-kafka-architecture/README.md), [DIST-10](../10-delivery-semantics/README.md) |

**Phạm vi bắt buộc**
- vì sao event là API công khai
- JSON, Avro, Protobuf mã hóa khác nhau thế nào
- backward, forward, full, transitive
- Schema Registry: id trong tin, chính sách tương thích
- thứ tự nâng cấp producer/consumer
- thay đổi phá vỡ: topic mới, expand-contract

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Thêm một trường bắt buộc thì ai vỡ, producer hay consumer? → §3.3
- Vì sao đổi tên trường nguy hiểm hơn thêm trường? → §3.4
- Backward và forward: nâng cấp bên nào trước? → §3.3

**Ý tưởng lab / demo**
- Ghi bằng schema này, đọc bằng schema kia; một Schema Registry thu nhỏ từ chối thay đổi phá vỡ

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | E1, E2, E3 | với một thay đổi bất kỳ, nói được ai vỡ và nâng bên nào trước |
| 2 (75') | §3.4–§4 | [lab/](./lab/README.md), E4, E5 | giải thích được vì sao "đọc nhầm mà không lỗi" |
| 3 | §5–§8 | E6–E8 | viết được kế hoạch cho một thay đổi phá vỡ, không dừng hệ thống |

**Hướng tiếp cận:** với mỗi thay đổi, vẽ bảng 2×2: *producer cũ/mới* × *consumer cũ/mới*. Cả bốn ô đều sẽ xảy ra trong lúc triển khai. Thêm ô thứ năm: *consumer mới đọc lại topic từ đầu*.

## 1. Vấn đề: tại sao phải biết cái này?

Đội đơn hàng đổi `amount` thành `totalAmount` cho rõ nghĩa. Test của họ xanh. Lên production 14:00.

- Đội kho: exception ở tin đầu tiên. Tin không qua được, consumer đọc lại mãi, lag tăng ([DIST-10](../10-delivery-semantics/README.md)).
- Đội báo cáo dùng JSON, thư viện bỏ qua trường lạ và để `amount` bằng 0. **Không lỗi nào.** Ba ngày sau giám đốc hỏi vì sao doanh thu giảm.
- 15:00 rollback. Nhưng các tin phát trong một giờ đó *vẫn nằm trong topic*, giữ 7 ngày. Bản cũ giờ cũng không đọc được chúng.

API REST đổi sai thì rollback là xong. Event đổi sai thì **dữ liệu sai còn ở lại**.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** topic là một **kho thư đã gửi**. Bạn đổi mẫu thư hôm nay, nhưng người nhận vẫn còn thư mẫu cũ trong hộp, và có người mở lại thư từ năm ngoái.

```mermaid
sequenceDiagram
    participant P as Producer (schema v2)
    participant R as Schema Registry
    participant K as Kafka
    participant C as Consumer (chỉ biết v1)
    P->>R: đăng ký v2
    R->>R: so với v1 theo chính sách
    R-->>P: id = 42 (hoặc từ chối)
    P->>K: [0][42][dữ liệu Avro]
    K->>C: tin
    C->>R: schema 42 là gì? (lần đầu, sau đó cache)
    R-->>C: v2
    C->>C: giải mã bằng v2, chiếu sang v1
```

**Chỗ ẩn dụ không còn đúng:** người đọc thư đoán được mẫu lạ. Máy đọc Avro mà đoán sai thì vẫn "đọc được", chỉ là ra số khác.

## 3. Cơ chế bên trong

### 3.1 Ba cách mã hóa

| | JSON | Avro | Protobuf |
| :--- | :--- | :--- | :--- |
| Trong byte có gì | tên trường + giá trị | **chỉ giá trị**, theo thứ tự schema | **số hiệu** trường + giá trị |
| Khớp trường theo | tên | tên, qua cặp schema ghi/đọc | số hiệu |
| Đọc cần schema? | không | **bắt buộc có schema lúc ghi** | cần schema đọc; trường lạ bỏ qua được |
| Đổi tên trường | vỡ | vỡ (có `aliases` cứu một chiều) | **không sao** với bản nhị phân |
| Trường vắng | tùy code | lấy `default` của schema đọc | giá trị mặc định của kiểu (0, "", false) |
| Hợp với | biên ngoài, debug | Kafka, kho dữ liệu | gRPC, đa ngôn ngữ |

Lab: `{"orderId":"DH-1001","amount":250000}` là 37 byte JSON, 11 byte Avro. Kích thước là lợi ích phụ. Lợi ích chính là **có schema để máy kiểm tra**. JSON cũng có được điều đó với JSON Schema.

### 3.2 Avro: schema ghi và schema đọc

Avro giải mã với *hai* schema. Nó đọc byte theo **writer schema**, rồi chiếu sang **reader schema** theo tên:

- trường có ở writer, không có ở reader → đọc rồi bỏ;
- trường có ở reader, không có ở writer → lấy `default`; **không có default thì lỗi**;
- kiểu khác nhau → chỉ chấp nhận vài phép nới (`int`→`long`, `float`→`double`, …).

Vậy nếu người đọc dùng *sai* writer schema? Không có gì trong byte để phát hiện. Lab: tin ghi `(orderId, quantity=2, amount=500000)`, đọc như `(orderId, amount)`, ra `amount = 2`. Không exception. Vì thế **mỗi tin phải mang theo danh tính schema của nó** (§3.5).

### 3.3 Backward, forward, và nâng cấp bên nào trước

| | Nghĩa | Được làm | Nâng trước |
| :--- | :--- | :--- | :--- |
| **BACKWARD** | schema *mới* đọc được dữ liệu *cũ* | thêm trường có default; bỏ trường | consumer |
| **FORWARD** | schema *cũ* đọc được dữ liệu *mới* | thêm trường; bỏ trường có default | producer |
| **FULL** | cả hai | chỉ thêm/bỏ trường **có default** | tùy ý |
| `*_TRANSITIVE` | so với **mọi** phiên bản, không chỉ bản liền trước | như trên | |

**Thêm trường bắt buộc thì ai vỡ?** `channel` không có default. Consumer mới gặp tin cũ: không có giá trị, không có default → **consumer mới vỡ** (lab: `AvroTypeException`). Consumer cũ gặp tin mới: bỏ qua trường lạ, ổn. Tức là FORWARD được, BACKWARD không.

**Vì sao cần transitive?** Từng cặp liền nhau đều ổn chưa chắc v3 đọc được v1. Lab `TransitiveSolutionTest`: v2 thêm `channel` có default, v3 bỏ default "vì ai cũng có rồi". BACKWARD nhận v3. Rồi một service mới đọc lại topic từ đầu, gặp tin v1 và chết. Topic giữ lâu, topic compact, hoặc có đọc lại: dùng `FULL_TRANSITIVE`.

Mặc định của Confluent Schema Registry là `BACKWARD`.

### 3.4 Thay đổi nào phá vỡ?

| Thay đổi | Avro | Ghi chú |
| :--- | :---: | :--- |
| Thêm trường có default | ✅ | cách làm mặc định |
| Bỏ trường có default | ✅ | kiểm tra không ai còn dùng |
| Thêm trường không default | ❌ backward | |
| Đổi tên | ❌ cả hai chiều | với máy, đó là *xóa một trường và thêm một trường khác* |
| Đổi kiểu `long`→`string` | ❌ | |
| Thêm giá trị enum | ⚠️ | người đọc cũ lỗi, trừ khi enum của họ có `default` |
| **Đổi ý nghĩa** (`amount` từ chưa thuế thành có thuế) | máy nói ✅ | **nguy hiểm nhất**: không công cụ nào phát hiện |

`aliases` giúp *reader mới* hiểu tên cũ. Consumer cũ vẫn vỡ với tin mới (lab chứng minh cả hai chiều).

**Protobuf** có luật riêng: không bao giờ đổi hoặc dùng lại **số hiệu** trường. Bỏ trường thì ghi `reserved 3;`. Dùng lại số 3 cho trường khác cùng dạng mã hóa: người đọc cũ nhận giá trị mới vào trường cũ, im lặng như ví dụ 2đ ở trên. Bản proto3 không phân biệt "bằng 0" với "không gửi" trừ khi đánh dấu `optional`.

### 3.5 Schema Registry làm gì?

1. **Lưu** schema theo *subject* (mặc định `<topic>-value`), cấp id toàn cục.
2. **Kiểm tra** tương thích khi đăng ký. Không đạt thì từ chối.
3. **Cho consumer tra** schema theo id. Tin có dạng `[0][id 4 byte][dữ liệu]`; `MiniRegistry` trong lab làm đúng khung này.

Consumer chỉ hỏi registry *lần đầu gặp id*, sau đó dùng cache. Registry chết thì hệ đang chạy vẫn chạy; app mới khởi động hoặc gặp id mới thì không.

**Hai cấu hình quan trọng:** production đặt `auto.register.schemas=false`, để schema chỉ vào registry qua CI chứ không phải do một bản build thử. Và chạy kiểm tra tương thích **trên pull request**.

Tin không đúng khung (ai đó gửi JSON thô bằng tay) là *poison pill*: giải mã lỗi trước khi code của bạn chạy. Dùng `ErrorHandlingDeserializer` của Spring Kafka để đưa vào DLQ thay vì lặp vô hạn.

### 3.6 Khi buộc phải phá vỡ

**Expand–contract** (giống [CICD-10](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md) với DB):
1. Thêm `totalAmount` có default. Producer ghi **cả hai** trường.
2. Từng consumer chuyển sang đọc `totalAmount`.
3. Xác nhận không ai còn đọc `amount`, **và** tin cũ chỉ có `amount` đã hết hạn giữ hoặc không ai đọc lại.
4. Bỏ `amount`.

**Topic mới** (`orders.v2`) khi đổi cấu trúc lớn, đổi khóa phân vùng hoặc đổi ý nghĩa. Producer ghi cả hai (qua outbox), hoặc một job chuyển đổi v1 → v2. Phải tính: thứ tự giữa hai topic, tin trùng lúc chuyển, và *ngày khai tử* của v1.

Chọn cách 1 khi có thể. Bước khó nhất ở cả hai cách không phải kỹ thuật, mà là **biết hết ai đang đọc**: liệt kê consumer group, và có người chịu trách nhiệm cho mỗi topic.

### 3.7 Thiết kế event ngay từ đầu

- **Vỏ chung:** `eventId` (để khử trùng), `eventType`, `occurredAt`, `traceId`.
- Tiền: `long` theo đơn vị nhỏ nhất và mã tiền tệ. Thời gian: UTC, dùng `timestamp-millis`. Đặt đơn vị vào tên: `amountVnd`, `durationMs`.
- **Chỉ gửi cái cần.** Không dump entity ([ARCH-13 §3.6](../../backend-architecture/13-ddd-tactical-essentials/README.md)). Mỗi trường gửi ra là một lời hứa.
- Dữ liệu cá nhân trong topic bất biến rất khó xóa. Gửi id và để bên cần tự hỏi, hoặc mã hóa theo khóa từng người.

## 4. Code minh họa

```json
{"type":"record","name":"OrderPlaced","namespace":"shop.events","fields":[
  {"name":"orderId","type":"string"},
  {"name":"amount","type":"long"},
  {"name":"coupon","type":["null","string"],"default":null}
]}
```
Hai chi tiết hay sai: trường tùy chọn là *union* với `"null"` **đứng đầu** khi default là `null`; và "cho phép null" không đồng nghĩa "có default". Thiếu `"default": null` thì vẫn là trường bắt buộc.

Chặn từ CI, không cần registry thật:
```java
@Test
void schemaMoiTuongThichVoiMoiBanDaPhatHanh() {
    for (Schema released : releasedVersions()) {          // các file .avsc đã phát hành, lưu trong git
        assertThat(MiniRegistry.canRead(current, released)).isTrue();
        assertThat(MiniRegistry.canRead(released, current)).isTrue();
    }
}
```

### 4.1 Legacy corner

- File phẳng độ rộng cố định và Avro trần giống nhau: không có tên trường, sai một cột là lệch hết mà không báo. Bài học y nguyên: thêm **số phiên bản ở dòng đầu**.
- XML + XSD là hợp đồng dữ liệu của thế hệ trước. `minOccurs="0"` tương đương trường tùy chọn.
- Java serialization qua JMS: đổi class là vỡ (`InvalidClassException`), và còn là lỗ hổng bảo mật. Thay bằng JSON có schema.

## 5. Quan sát & đo đạc

- **Lỗi giải mã** theo topic và consumer group: phải bằng 0. Đây là alert, không phải dashboard.
- Tốc độ vào **DLQ** ngay sau mỗi lần deploy producer.
- Tỷ lệ trường rỗng hoặc bằng 0 theo thời gian: cách duy nhất bắt được kiểu hỏng im lặng ở §1.
- `kafka-consumer-groups.sh --list`: ai đang đọc?
- Với registry: `GET /subjects/orders-value/versions`, `POST /compatibility/subjects/orders-value/versions/latest`.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| JSON tự do | nhanh, đọc được bằng mắt | hỏng im lặng | thử nghiệm, một đội cả hai đầu |
| JSON + JSON Schema + test CI | có hợp đồng, vẫn đọc được | tin to; luật tương thích rắc rối hơn | đội nhỏ, vài topic |
| Avro + Registry | gọn, luật tiến hóa rõ | thêm một hệ phải vận hành | nhiều đội, đẩy vào kho dữ liệu |
| Protobuf | hợp gRPC, đổi tên thoải mái | phải quản số hiệu | đã dùng gRPC, đa ngôn ngữ |

Một ứng dụng, một đội, vài topic: chưa cần registry. Giữ file schema trong git và test tương thích trong CI là đã có 80% lợi ích.

## 7. Cạm bẫy production

1. **Đổi ý nghĩa, giữ tên** — số liệu sai, không lỗi → công cụ chỉ so cấu trúc → trường mới tên mới, ghi định nghĩa vào `doc`.
2. **`default` hợp lệ về máy, sai về nghiệp vụ** — `currency` default `"VND"` cho tin cũ vốn là USD → default che dữ liệu thiếu → dùng `null` và xử lý tường minh.
3. **Producer tự đăng ký schema** — bản build thử đẩy schema lạ vào production → `auto.register.schemas` mặc định là `true` → tắt.
4. **BACKWARD không transitive, topic đọc lại từ đầu** — service mới chết ở tin cũ → chỉ so với bản liền trước → `FULL_TRANSITIVE`.
5. **Rollback producer mà quên tin đã phát** — bản cũ gặp tin mới → chưa kiểm tra chiều forward → kiểm tra cả hai chiều trước khi phát hành.
6. **Dùng lại số hiệu Protobuf** — giá trị rơi vào trường khác → không `reserved` → lint bằng `buf breaking`.

## 8. Liên hệ thực tế công việc

Tuần này: chọn một điểm trao đổi dữ liệu giữa hai hệ (topic, file, bảng trung gian). Viết một trang: các trường, đơn vị, trường nào có thể trống, ai đọc. Đưa cho *bên đọc* xác nhận. Chỗ hai bên hiểu khác nhau chính là sự cố tiếp theo.

## 9. Self-check — Explain-back

1. Vì sao rollback producer không đưa hệ về trạng thái cũ?
2. Định nghĩa backward và forward bằng lời của bạn, và thứ tự nâng cấp tương ứng.
3. Vì sao đọc Avro bằng sai schema có thể không báo lỗi?
4. Tin Kafka mang gì để consumer biết schema? Registry chết thì sao?
5. Trình bày các bước đổi tên một trường mà không dừng hệ thống.

## 10. Cheatsheet 1 trang

- Thêm: có default. Bỏ: có default. Đổi tên/kiểu/nghĩa: trường mới.
- Backward → consumer trước. Forward → producer trước. Full → tùy.
- Đọc lại từ đầu → transitive.
- Tin = magic + schema id + dữ liệu.
- Production: tắt tự đăng ký, kiểm tra tương thích ở PR, alert lỗi giải mã.
- Protobuf: không đổi, không dùng lại số hiệu; `reserved`.

## 11. Tài liệu tham khảo

- [Apache Avro Specification](https://avro.apache.org/docs/1.12.0/specification/) — mục Schema Resolution, nguồn của §3.2.
- [Confluent — Schema Evolution and Compatibility](https://docs.confluent.io/platform/current/schema-registry/fundamentals/schema-evolution.html) — bảng tương thích và thứ tự nâng cấp.
- [Protocol Buffers — Updating A Message Type](https://protobuf.dev/programming-guides/proto3/#updating).
- Martin Kleppmann — *Designing Data-Intensive Applications*, chương 4 *Encoding and Evolution*.
- [Buf — Breaking change detection](https://buf.build/docs/breaking/overview/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
