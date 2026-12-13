---
id: ARCH-04
title: "REST API design"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-03]
related_lessons: [ARCH-03, ARCH-05, ARCH-08, DB-05, PAT-18]
related_existing: []
last_updated: 2026-12-13
---

# ARCH-04 · REST API design

> **TL;DR** — Thiết kế REST là chọn đúng **tài nguyên** (danh từ, không phải động từ) và đúng **ngữ nghĩa HTTP** cho từng thao tác.
> - **Safe** (`GET`/`HEAD`) không đổi trạng thái. **Idempotent** (`GET`/`PUT`/`DELETE`) gửi N lần cũng có cùng *hiệu ứng* trên server như 1 lần. `POST` và `PATCH` không idempotent.
> - **PUT** thay toàn bộ biểu diễn ở một URI đã biết. **PATCH** sửa một phần (JSON Merge Patch: `null` = xóa). **POST** tạo trong collection (server chọn id) hoặc thực hiện một hành động.
> - Mạng làm mất response, nên client **sẽ** retry. API tạo đơn hàng chịu được retry nhờ **`Idempotency-Key`**: server lưu key + fingerprint của request + response; gửi lại cùng key thì **phát lại response cũ**; cùng key khác nội dung thì **422**; request trước còn đang chạy thì **409**. Lab: không có key, một lần retry tạo 2 đơn và **trừ tiền 2 lần**; có key thì 1 lần.
> - **Cursor (keyset) pagination** ổn định khi dữ liệu thay đổi và có chi phí không đổi. Lab: offset làm **trùng** một đơn khi có đơn mới chen vào; chi phí offset tăng từ 22µs (offset 0) lên 1.993µs (offset 190.000), cursor giữ 6–31µs.
> - HATEOAS: biết là đủ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-03](../03-transactional-pitfalls/README.md) |

**Phạm vi bắt buộc**
- resource modeling
- HTTP semantics, status codes
- idempotency key
- pagination
- filtering
- HATEOAS (biết là đủ)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- PUT vs PATCH vs POST khi nào? → §3.3
- Thiết kế API tạo đơn hàng chịu retry? → §3.4, lab test `withKey_…`, `concurrentDuplicate…`

**Ý tưởng lab / demo**
- API orders có idempotency key + cursor pagination

**Tài liệu gốc gợi ý**
- Spring Framework Reference
- Release It!
- Microsoft REST API Guidelines
- Resilience4j docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

App mobile gọi `POST /api/createOrder`. Mạng 4G chập chờn: request tới server, server tạo đơn và trừ tiền, nhưng **response bị mất**. App hiển thị "Lỗi mạng, thử lại?" — người dùng bấm thử lại. Kết quả: **2 đơn, trừ tiền 2 lần**, khiếu nại, hoàn tiền thủ công. Đội backend thêm "chống trùng bằng cách kiểm tra đơn giống nhau trong 5 phút" — giờ khách thật sự muốn mua 2 lần thì bị chặn.

Cùng API đó: màn hình lịch sử đơn dùng `?page=500&size=20`. Trang sâu mất 4 giây (DB đọc rồi bỏ 10.000 dòng), và khi có đơn mới, người dùng thấy một đơn xuất hiện **hai lần** ở hai trang liền nhau.

Và mọi lỗi đều trả **HTTP 200** với `{"success": false, "code": "E1023"}` — gateway, cache, retry, monitoring đều nghĩ mọi thứ ổn.

Ba vấn đề, một nguyên nhân: API không dùng đúng ngữ nghĩa mà HTTP đã định nghĩa sẵn cho chính những tình huống này.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: thư bảo đảm có số hiệu.** Bạn gửi một yêu cầu chuyển tiền qua bưu điện, kèm **số hiệu duy nhất** do bạn tự ghi (idempotency key). Ngân hàng giữ sổ: số hiệu nào đã xử lý, kết quả ra sao. Nếu thư hồi âm bị thất lạc và bạn gửi lại thư **cùng số hiệu**, ngân hàng không chuyển tiền lần nữa — chỉ gửi lại bản sao biên nhận cũ. Nếu bạn dùng lại số hiệu đó cho một yêu cầu **khác nội dung**, ngân hàng từ chối: số hiệu đã gắn với việc khác.

```mermaid
sequenceDiagram
    participant App
    participant API as POST /orders
    participant Keys as Idempotency store
    participant Pay as Cổng thanh toán
    App->>API: POST /orders, Idempotency-Key: K, body B
    API->>Keys: begin(K, hash(B)) — atomic
    Keys-->>API: mới → IN_PROGRESS
    API->>Pay: charge (key K)
    API->>Keys: complete(K, 201, body, Location)
    API--xApp: 201 Created ✗ (response mất trên mạng)
    App->>API: retry: POST /orders, Idempotency-Key: K, body B
    API->>Keys: begin(K, hash(B))
    Keys-->>API: đã DONE, hash khớp
    API-->>App: 201 Created (phát lại) + Idempotent-Replayed: true
    Note over App,Pay: Cùng K + body khác → 422 · Cùng K khi lần đầu còn IN_PROGRESS → 409
```

**Chỗ ẩn dụ không còn đúng:** ngân hàng giữ sổ mãi mãi; server chỉ giữ key trong một khoảng (thường 24 giờ). Retry sau thời hạn đó là một yêu cầu mới. Và sổ của server phải được ghi **nguyên tử cùng** dữ liệu nghiệp vụ — nếu không, có khoảng hở giữa "đã trừ tiền" và "đã ghi sổ".

---

## 3. Cơ chế bên trong

### 3.1 Resource modeling

| Nguyên tắc | Ví dụ tốt | Tránh |
| :--- | :--- | :--- |
| Danh từ số nhiều cho collection, id cho item | `GET /orders`, `GET /orders/ord_123` | `GET /getOrders`, `POST /createOrder` |
| Quan hệ sở hữu rõ ràng → sub-resource, tối đa 2 cấp | `GET /customers/c-1/orders` | `/customers/c-1/orders/o-9/items/i-3/discounts` |
| Hành động / chuyển trạng thái → sub-resource danh từ hoá | `POST /orders/ord_123/cancellation`, `POST /payments/p-1/refunds` | `POST /orders/ord_123/cancel` (chấp nhận được), `PUT /orders/ord_123 {status: CANCELLED}` (mất kiểm soát quy tắc) |
| Id **không đoán được**, ổn định | `ord_8f3k2…` (ULID/UUID) | id tuần tự lộ số lượng đơn, dễ dò (IDOR) |
| Tài nguyên ≠ bảng DB | `GET /orders/ord_123` trả đơn + dòng + trạng thái thanh toán | lộ nguyên cấu trúc bảng, `customer_fk_id` |
| Thao tác dài → tài nguyên "job" | `POST /reports` → `202 Accepted` + `Location: /reports/jobs/j-7` | giữ request 3 phút |

### 3.2 Ngữ nghĩa HTTP và status code

Theo RFC 9110:

| Method | Safe | Idempotent | Dùng cho |
| :--- | :---: | :---: | :--- |
| `GET`, `HEAD` | ✅ | ✅ | đọc |
| `PUT` | ❌ | ✅ | thay thế toàn bộ ở URI đã biết (tạo nếu chưa có) |
| `DELETE` | ❌ | ✅ | xóa (lần 2 có thể trả 404 — *hiệu ứng* vẫn như nhau) |
| `POST` | ❌ | ❌ | tạo trong collection, hành động |
| `PATCH` | ❌ | ❌ (có thể thiết kế idempotent) | sửa một phần |

**Idempotent nói về hiệu ứng trên server, không phải response giống hệt.** `DELETE` lần 2 trả 404 vẫn idempotent. Ý nghĩa thực tế: hạ tầng (client HTTP, proxy, service mesh) **được phép tự retry** method idempotent; với `POST` thì không — đó là lý do cần idempotency key.

Status code tối thiểu cần dùng đúng:

| Code | Khi nào |
| :--- | :--- |
| `200 OK` | thành công, có body |
| `201 Created` + `Location` | tạo mới |
| `202 Accepted` + `Location` tới job | nhận việc, xử lý bất đồng bộ |
| `204 No Content` | thành công, không body |
| `304 Not Modified` | `If-None-Match` khớp ETag |
| `400 Bad Request` | cú pháp/validation |
| `401` / `403` | chưa xác thực / xác thực rồi nhưng không có quyền |
| `404 Not Found` | không có (hoặc không được phép biết là có) |
| `409 Conflict` | xung đột trạng thái (đơn đã giao không hủy được; request trùng đang xử lý) |
| `412 Precondition Failed` | `If-Match` không khớp — optimistic locking |
| `415` / `422` | media type không hỗ trợ / hiểu được nhưng vi phạm quy tắc nghiệp vụ |
| `429 Too Many Requests` + `Retry-After` | rate limit |
| `500` / `502` / `503` + `Retry-After` / `504` | lỗi server / upstream lỗi / quá tải tạm thời / upstream timeout |

Phân biệt **4xx = client sửa request** (retry nguyên xi vô ích) và **5xx = server/tạm thời** (retry có thể thành công). Trả `200` cho lỗi phá vỡ mọi công cụ dựa vào status code: retry, circuit breaker, metric tỉ lệ lỗi, cache. Định dạng body lỗi: RFC 9457 Problem Details — [ARCH-05](../05-error-model-versioning/README.md).

### 3.3 PUT vs PATCH vs POST — khi nào?

| | PUT | PATCH | POST |
| :--- | :--- | :--- | :--- |
| Ngữ nghĩa | "trạng thái của tài nguyên tại URI này **là** biểu diễn này" | "áp **thay đổi** này lên tài nguyên" | "xử lý dữ liệu này theo ngữ nghĩa của tài nguyên đích" |
| Ai chọn URI/id | client | — (đã có) | server |
| Idempotent | ✅ | không bắt buộc | ❌ |
| Body | biểu diễn **đầy đủ** | tài liệu patch | tùy |
| Trường không gửi | **bị đặt về mặc định/null** | giữ nguyên | — |

Chọn:
- **POST** để tạo khi server sinh id (`POST /orders`), và cho mọi *hành động* không phải CRUD (`POST /orders/{id}/cancellation`).
- **PUT** khi client biết URI và gửi toàn bộ: cấu hình (`PUT /stores/s-1/opening-hours`), upsert theo khóa tự nhiên (`PUT /products/{sku}`), tạo với id do client sinh. Gửi lại bao nhiêu lần cũng ra cùng trạng thái — retry an toàn.
- **PATCH** để sửa vài trường. Hai định dạng chuẩn:
  - **JSON Merge Patch** (RFC 7396, `application/merge-patch+json`): gửi object chứa các trường cần đổi; `null` = xóa trường. Đơn giản. Không đặt được giá trị `null` thật, không sửa được *một phần tử* trong mảng (mảng bị thay cả).
  - **JSON Patch** (RFC 6902, `application/json-patch+json`): danh sách thao tác `add`/`remove`/`replace`/`move`/`copy`/`test`. Biểu đạt mạnh (sửa phần tử mảng, `test` làm điều kiện), phức tạp hơn.
- Đừng dùng PUT cho sửa một phần: client cũ không biết trường mới → gửi thiếu → **xóa mất** dữ liệu.
- Đừng cho PATCH sửa *trạng thái* (`status: SHIPPED`) — chuyển trạng thái có quy tắc, nên là hành động riêng.

Lab chỉ cho PATCH trường `note` (`amount` → 400) và hủy đơn qua `POST /orders/{id}/cancellation` — idempotent về kết quả (hủy 2 lần đều trả `CANCELLED`).

### 3.4 Thiết kế API tạo đơn hàng chịu retry

**Vì sao không tránh được retry:** timeout ở client/LB/gateway, mất kết nối mobile, pod bị kill giữa chừng — client không biết request **đã** được xử lý hay chưa. Cách duy nhất để retry an toàn là server **nhận ra** request lặp lại.

**Giao thức `Idempotency-Key`** (theo bản thảo IETF *The Idempotency-Key HTTP Header Field* và thực hành của Stripe):

1. **Client** sinh một key (UUID v4/ULID) **cho mỗi thao tác logic** — một lần bấm "Đặt hàng" — và dùng lại đúng key đó cho mọi lần retry. Sinh key mới trong vòng lặp retry = vô dụng.
2. **Server** lưu `(key, phạm vi client/user, fingerprint của request, trạng thái, response)`:
   - `begin` **nguyên tử** (unique constraint trong DB, `putIfAbsent`, `SET NX` của Redis) → chỉ một request giành được quyền xử lý.
   - Key mới → `IN_PROGRESS` → xử lý → lưu response (`DONE`) → trả về.
   - Key đã `DONE`, fingerprint khớp → **phát lại** status + body + header (`Location`) cũ, không xử lý lại.
   - Key đã `DONE`, fingerprint **khác** → **422** (client dùng lại key sai).
   - Key đang `IN_PROGRESS` → **409** (hoặc chờ có giới hạn), client retry sau.
   - Lỗi hệ thống giữa chừng (trước khi có side effect) → xóa key để retry được; sau side effect → phải lưu trạng thái để không làm lại.
3. **Giữ key ~24 giờ** (đủ dài cho mọi chiến lược retry), sau đó xóa.
4. **Truyền tiếp xuống downstream:** gọi cổng thanh toán với cùng key (hoặc key dẫn xuất) để chính cổng thanh toán cũng không trừ tiền 2 lần nếu *server của bạn* phải retry.
5. **Nguyên tử với dữ liệu nghiệp vụ:** lưu bản ghi idempotency **trong cùng transaction** với đơn hàng (bảng `idempotency_keys` cùng DB). Nếu lưu ở Redis riêng, có khoảng hở: đơn đã commit nhưng ghi key thất bại → retry tạo đơn mới.

Thay thế/bổ sung: **id do client sinh + PUT** (`PUT /orders/{client-generated-id}`) — idempotent tự nhiên; **unique constraint nghiệp vụ** (một giỏ hàng chỉ thành một đơn: `UNIQUE(cart_id)`).

Lab:
- không key, gửi 2 lần → 2 đơn, `charges = 2`;
- có key → cùng `id`, `Idempotent-Replayed: true`, `charges = 1`;
- cùng key khác `amount` → 422 `application/problem+json`;
- 2 request đồng thời cùng key, cổng thanh toán 300ms → một `201`, một `409`.

Phía consumer message, cùng ý tưởng là **idempotent consumer** ([PAT-18](../../patterns/idempotent-consumer.md)).

### 3.5 Pagination

| | Offset (`?offset=40&limit=20` / `?page=3`) | Cursor / keyset (`?limit=20&cursor=…`) |
| :--- | :--- | :--- |
| SQL | `ORDER BY created_at DESC, id DESC LIMIT 20 OFFSET 40` | `WHERE (created_at, id) < (:c, :id) ORDER BY created_at DESC, id DESC LIMIT 20` |
| Chi phí | **O(offset + limit)** — DB đọc rồi bỏ `offset` dòng | **O(log n + limit)** với index `(created_at, id)` ([DB-05](../../database/05-composite-covering-index/README.md)) |
| Dữ liệu thay đổi khi đang lật trang | **trùng** (có dòng mới chen trước) hoặc **sót** (có dòng bị xóa) | ổn định — vị trí neo theo giá trị, không theo số thứ tự |
| Nhảy tới trang bất kỳ, tổng số trang | được | không (chỉ "trang sau") |
| Hợp với | bảng nhỏ, admin UI cần "trang 7/12" | feed, lịch sử, API công khai, export, đồng bộ dữ liệu |

Chi tiết cursor:
- **Thứ tự sắp xếp phải là thứ tự toàn phần** — thêm `id` làm tie-breaker, nếu không các dòng cùng `created_at` có thể bị sót/trùng ở ranh giới trang.
- Cursor là **opaque** với client (base64 của `created_at|id`, có thể ký/mã hóa) → server tự do đổi cách cài đặt. Trả `nextCursor: null` khi hết.
- Luôn có **giới hạn trên** cho `limit` (lab: 100) — endpoint list không giới hạn là cách dễ nhất để tự DoS.
- `COUNT(*)` tổng trên bảng lớn tốn kém — chỉ trả khi thực sự cần, hoặc trả ước lượng.

Lab (`PaginationDemo`, 5 đơn, trang 2 phần tử, có 1 đơn mới chen vào giữa): offset trang 2 = `[ord_000004, ord_000003]` → `ord_000004` **trùng**; cursor trang 2 = `[ord_000003, ord_000002]`. Với 200.000 đơn: offset tốn 22µs ở offset 0, 310µs ở 10.000, **1.993µs ở 190.000**; cursor 6–31µs ở mọi vị trí.

### 3.6 Filtering, sorting, field selection

- **Lọc bằng query param có tên rõ ràng**: `GET /orders?status=PAID&createdFrom=2026-12-01&customerId=c-1`. Tránh tự chế ngôn ngữ truy vấn (`?q=status eq 'PAID' and …`) trừ khi thật sự cần (OData, RSQL) — mỗi toán tử là một bề mặt tấn công và một query không có index.
- **Whitelist** trường được lọc/sắp xếp, chỉ những trường có index. `?sort=-createdAt,id` (dấu `-` = giảm dần).
- **Lọc kết hợp với cursor:** cursor phải gắn với bộ lọc + sắp xếp đã tạo ra nó (đổi bộ lọc → cursor cũ vô hiệu, trả 400).
- **Field selection** (`?fields=id,status`) giảm payload cho mobile — cân nhắc chi phí cache và độ phức tạp.
- Giá trị thời gian theo **ISO 8601 có timezone** (`2026-12-01T00:00:00Z`), tiền là số nguyên đơn vị nhỏ nhất + mã tiền tệ.

### 3.7 HATEOAS (biết là đủ)

*Hypermedia As The Engine Of Application State*: response chứa **link** tới các hành động hợp lệ tiếp theo, client đi theo link thay vì tự ghép URL:

```json
{ "id": "ord_123", "status": "PLACED",
  "_links": { "self": { "href": "/orders/ord_123" },
              "cancellation": { "href": "/orders/ord_123/cancellation", "method": "POST" } } }
```

Mô hình Richardson: level 0 (một endpoint, RPC qua HTTP) → 1 (tài nguyên) → 2 (HTTP method + status code) → 3 (hypermedia). Phần lớn API thực tế dừng ở **level 2** — đủ tốt. HATEOAS hữu ích khi nhiều client phải theo một workflow có trạng thái thay đổi (chỉ hiển thị nút "Hủy" khi có link `cancellation`). Spring HATEOAS hỗ trợ HAL.

### 3.8 Concurrency control: ETag và `If-Match`

Hai người cùng sửa một đơn: cả hai `GET` (version 3), cả hai `PATCH` → người sau ghi đè người trước (**lost update**). Giải pháp HTTP: response có `ETag: "3"`; client gửi `If-Match: "3"` khi sửa; server so với version hiện tại → không khớp thì **412 Precondition Failed**. Có thể bắt buộc bằng **428 Precondition Required**. Phía DB: cột `version` + `UPDATE … WHERE id = ? AND version = ?` (optimistic locking, `@Version` của JPA).

---

## 4. Code minh họa

### 4.1 Sai

```java
@PostMapping("/api/createOrder")                         // ❌ động từ trong URL
public Map<String, Object> create(@RequestBody Map<String, Object> req) {
    try {
        Order o = service.create(req);                   // ❌ không idempotency → retry = đơn trùng
        return Map.of("success", true, "data", o);       // ❌ 200 + cờ success, không có Location
    } catch (Exception e) {
        return Map.of("success", false, "code", "E1023"); // ❌ lỗi nhưng vẫn 200
    }
}
@GetMapping("/api/orders")
public List<Order> list(@RequestParam int page) {        // ❌ offset, không giới hạn size
    return repo.findAll(PageRequest.of(page, 20)).getContent();
}
```

### 4.2 Đúng (rút gọn từ lab)

```java
@PostMapping("/orders")
public ResponseEntity<?> create(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                @Valid @RequestBody CreateOrderRequest req) {
    String hash = hash(req);
    IdempotencyStore.Entry existing = idempotency.begin(key, hash);       // putIfAbsent — atomic
    if (existing != null) {
        if (!existing.requestHash().equals(hash)) return problem(UNPROCESSABLE_ENTITY, "...");
        if (existing.state() == IN_PROGRESS)      return problem(CONFLICT, "...");
        return ResponseEntity.status(existing.status()).header("Idempotent-Replayed", "true")
                .location(URI.create(existing.location())).body(existing.body());
    }
    Order o = placeOrder(req);
    idempotency.complete(key, hash, 201, o, "/orders/" + o.id());
    return ResponseEntity.created(URI.create("/orders/" + o.id())).body(o);
}

@GetMapping("/orders")
public Page list(@RequestParam(defaultValue = "20") int limit, @RequestParam(required = false) String cursor) {
    int n = Math.min(Math.max(limit, 1), 100);
    ...                                                                    // decode cursor → (createdAt, id)
    List<Order> items = store.pageAfter(after, afterId, n);
    return new Page(items, items.size() < n ? null : encodeCursor(items.get(items.size() - 1)));
}
```

### 4.3 Legacy corner (Java 7 / JBoss)

- JBoss AS 7 / EAP 6 có **RESTEasy** (JAX-RS 1.1): `@Path("/orders") @POST @Consumes("application/json")`, trả `Response.created(uri).entity(o).build()`. Nguyên tắc trong bài áp dụng y hệt; không cần Spring.
- Nhiều hệ thống cũ là **SOAP** (JAX-WS) hoặc RPC-over-HTTP (`/api/createOrder`, mọi thứ là `POST` trả `200`). Khi không đổi được hợp đồng cũ: đặt một **façade REST** mới phía trước (strangler — [CQ-05](../../code-quality/05-seams-strangler/README.md)), và thêm idempotency ở façade (header `Idempotency-Key` → bảng key trong DB của façade).
- SOAP có cơ chế tương tự idempotency key: `WS-Addressing MessageID` — kiểm tra xem hệ thống cũ có lưu và chống trùng theo `MessageID` không.
- Không có `ProblemDetail` (Spring 6): trả JSON lỗi tự định nghĩa nhưng **vẫn đúng status code**.

---

## 5. Quan sát & đo đạc

Output lab (chi tiết [lab/README.md](./lab/README.md)):

```text
mvn -B verify → Tests run: 8 (OrdersApiTest) + lời giải

== 5 đơn, trang 2 phần tử, mới nhất trước; giữa trang 1 và 2 có 1 đơn mới
offset : trang1=[ord_000005, ord_000004]  trang2=[ord_000004, ord_000003]  ← 1 phần tử bị TRÙNG
cursor : trang1=[ord_000005, ord_000004]  trang2=[ord_000003, ord_000002]  ← không trùng

== Chi phí offset (limit 20), 200.000 đơn
offset=      0   offset:     22 µs/trang   cursor:   14 µs/trang
offset= 10,000   offset:    310 µs/trang   cursor:    7 µs/trang
offset=190,000   offset:  1,993 µs/trang   cursor:    6 µs/trang
```

(Đo thô in-memory, không warmup — xem xu hướng, không xem số tuyệt đối. Trên PostgreSQL, `EXPLAIN ANALYZE` của `OFFSET 190000` cho thấy cùng dạng: số dòng bị đọc rồi bỏ tăng tuyến tính.)

| Câu hỏi vận hành | Metric / cách xem |
| :--- | :--- |
| Client có retry nhiều không? | tỉ lệ response có `Idempotent-Replayed: true`; số 409 do trùng đang xử lý |
| Có ai dùng key sai cách? | số 422 "key reused with different payload" theo client |
| Trang sâu có chậm? | latency `GET /orders` theo khoảng `offset`; `pg_stat_statements` cho query có `OFFSET` lớn |
| Lỗi thật hay lỗi client? | tỉ lệ 4xx vs 5xx theo endpoint (chỉ có ý nghĩa khi status code đúng) |

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Idempotency-Key | retry an toàn cho POST | lưu trữ key, xử lý IN_PROGRESS, TTL | mọi POST có side effect tiền/hàng/thông báo |
| Client-generated id + PUT | idempotent tự nhiên, không cần bảng key | client phải sinh id tốt; lộ quyền chọn id | tạo tài nguyên đơn giản, đồng bộ offline-first |
| Offset pagination | đơn giản, nhảy trang, tổng trang | chậm ở trang sâu, trùng/sót khi dữ liệu đổi | bảng nhỏ, admin UI |
| Cursor pagination | nhanh, ổn định | không nhảy trang, không tổng | feed, API công khai, export |
| JSON Merge Patch | đơn giản | không đặt `null` thật, không sửa phần tử mảng | sửa vài trường phẳng |
| JSON Patch | biểu đạt mạnh, có `test` | phức tạp cho client | tài liệu lồng nhau, mảng |
| HATEOAS | client theo workflow do server điều khiển | payload lớn hơn, ít client tận dụng | workflow có trạng thái, nhiều client |

**Không phải mọi thứ đều phải REST thuần.** Tìm kiếm phức tạp có thể là `POST /orders/search` (body là truy vấn — URL quá dài, cần ẩn tham số khỏi log); RPC nội bộ hiệu năng cao có thể dùng gRPC. Quan trọng là nhất quán và đúng ngữ nghĩa HTTP ở những chỗ hạ tầng dựa vào (status code, idempotency, cache).

---

## 7. Cạm bẫy production

1. **POST không idempotency, client/gateway retry** — đơn trùng, trừ tiền 2 lần → `Idempotency-Key` bắt buộc cho POST có side effect; truyền key xuống cổng thanh toán.
2. **Key sinh trong vòng lặp retry** — mỗi lần thử một key mới, idempotency vô dụng → sinh key một lần cho mỗi thao tác người dùng, lưu cùng trạng thái màn hình.
3. **Lỗi trả 200** — retry/circuit breaker/metric mù → đúng status code + Problem Details ([ARCH-05](../05-error-model-versioning/README.md)).
4. **Offset ở bảng lớn + endpoint list không giới hạn** — trang sâu nhiều giây, `?size=100000` làm sập DB → cursor, `limit` tối đa.
5. **PUT cho sửa một phần** — client cũ gửi thiếu trường mới → dữ liệu bị xóa → PATCH (merge patch) hoặc PUT với kiểm tra phiên bản.
6. **Id tuần tự + kiểm tra quyền thiếu** — `GET /orders/1001`, `1002`… đọc được đơn người khác (IDOR, OWASP API1) → id không đoán được **và** luôn kiểm tra quyền sở hữu.
7. **Lost update** khi hai người cùng sửa → ETag/`If-Match` → 412.

---

## 8. Liên hệ thực tế công việc

- Liệt kê mọi endpoint `POST` có side effect (tạo đơn, thanh toán, gửi SMS/email). Endpoint nào chịu được retry? Client (mobile/web/đối tác) có retry tự động không, ở tầng nào (OkHttp, Axios interceptor, API gateway)?
- Tìm endpoint list dùng `Pageable`/`OFFSET` trên bảng > 1 triệu dòng; đo latency ở trang sâu.
- Kiểm tra API có trả 200 cho lỗi không — dashboard tỉ lệ lỗi có đang đánh giá thấp sự thật?
- Với API đối tác (cổng thanh toán, SMS): họ có hỗ trợ idempotency key không? Nếu có, bạn có đang gửi không?

---

## 9. Self-check — Explain-back

1. Safe và idempotent khác nhau thế nào? Vì sao `DELETE` trả 404 ở lần 2 vẫn là idempotent? Vì sao điều này quan trọng với retry?
2. PUT vs PATCH vs POST: cho ví dụ đúng cho mỗi cái và một ví dụ dùng sai PUT.
3. Mô tả giao thức Idempotency-Key đầy đủ: client làm gì, server lưu gì, 4 nhánh xử lý, giữ bao lâu, lưu ở đâu.
4. Vì sao offset pagination bị trùng/sót khi dữ liệu thay đổi và chậm ở trang sâu? Cursor tránh cả hai thế nào, cái giá là gì?
5. Một endpoint `GET /orders?status=` trả 200 kèm `{"success": false}` khi DB lỗi. Liệt kê 3 hệ quả vận hành.

---

## 10. Cheatsheet 1 trang

- Tài nguyên = danh từ số nhiều; hành động = sub-resource (`/orders/{id}/cancellation`); id không đoán được; ≤ 2 cấp lồng.
- Safe: GET/HEAD. Idempotent: GET/HEAD/PUT/DELETE. Không: POST, PATCH. Idempotent = cùng **hiệu ứng**, không phải cùng response.
- 201 + Location · 202 + Location job · 204 · 304 · 400 · 401/403 · 404 · 409 · 412 · 415 · 422 · 429 + Retry-After · 500/502/503/504. 4xx: client sửa; 5xx: có thể retry. Không bao giờ 200 cho lỗi.
- PUT = thay toàn bộ ở URI biết trước; PATCH = merge patch (`null` = xóa) / JSON Patch; POST = tạo (server chọn id) / hành động.
- **Idempotency-Key:** client sinh 1 key/thao tác; server `begin` atomic → mới: xử lý + lưu response; DONE + cùng hash: phát lại; khác hash: 422; IN_PROGRESS: 409; giữ ~24h; cùng transaction với dữ liệu; truyền xuống downstream.
- Cursor: `WHERE (created_at, id) < (:c, :id) ORDER BY created_at DESC, id DESC LIMIT n`; cursor opaque; `limit` tối đa; tie-breaker id.
- Lọc: query param tên rõ, whitelist, có index. Thời gian ISO 8601 + timezone, tiền là số nguyên.
- Lost update: ETag + `If-Match` → 412.
- HATEOAS = link trong response; Richardson level 2 là đủ cho hầu hết API.

---

## 11. Tài liệu tham khảo

- [RFC 9110 — HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110) §9.2 (safe, idempotent methods), §15 (status codes), §13 (conditional requests).
- [RFC 5789 — PATCH Method](https://www.rfc-editor.org/rfc/rfc5789), [RFC 7396 — JSON Merge Patch](https://www.rfc-editor.org/rfc/rfc7396), [RFC 6902 — JSON Patch](https://www.rfc-editor.org/rfc/rfc6902).
- [IETF draft — The Idempotency-Key HTTP Header Field](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/).
- [Stripe API — Idempotent requests](https://docs.stripe.com/api/idempotent_requests) và Brandur Leach — [Implementing Stripe-like Idempotency Keys in Postgres](https://brandur.org/idempotency-keys).
- [Microsoft REST API Guidelines](https://github.com/microsoft/api-guidelines) (Azure: collections, pagination với `nextLink`, conditional requests, long-running operations).
- Markus Winand — [We need tool support for keyset pagination / "No Offset"](https://use-the-index-luke.com/no-offset).
- Martin Fowler — [Richardson Maturity Model](https://martinfowler.com/articles/richardsonMaturityModel.html).
- [OWASP API Security Top 10 (2023) — API1 Broken Object Level Authorization](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
