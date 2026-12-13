# ARCH-04 · Đáp án — REST API design

> Chỉ mở sau khi đã tự làm [exercises.md](./exercises.md). Mỗi đáp án nằm trong `<details>`.

---

## Level 1

### E1. Sửa thiết kế URL

<details>
<summary>Đáp án</summary>

| Cũ | Mới | Thành công |
| :--- | :--- | :--- |
| `POST /api/getBookings` | `GET /bookings?courtId=&date=&limit=&cursor=` | 200 |
| `POST /api/createBooking` | `POST /bookings` + `Idempotency-Key` | 201 + `Location: /bookings/{id}` |
| `POST /api/updateBookingTime` | `PATCH /bookings/{id}` (`application/merge-patch+json`, `{"startAt": "…"}`) + `If-Match` | 200 (hoặc 409 nếu sân đã bị đặt) |
| `GET /api/deleteBooking?id=42` | `DELETE /bookings/42` | 204 |
| `POST /api/booking/42/doCancel` | `POST /bookings/42/cancellation` | 200 (hoặc 201 nếu cancellation là tài nguyên có id) |
| `GET /api/customers/7/bookings/42/payments/3/refund` | `POST /payments/3/refunds` + `Idempotency-Key` | 201 / 202 nếu xử lý bất đồng bộ |

**Nguy hiểm nhất:** hai endpoint `GET` thay đổi trạng thái — `GET …/deleteBooking?id=42` và `GET …/refund`. GET được coi là **safe**, nên crawler, link preview (Slack/Zalo hiển thị trước nội dung URL), prefetch của trình duyệt, antivirus quét link trong email, và **retry tự động của proxy** đều có thể gọi chúng mà không hỏi ai. Một link hoàn tiền dán vào chat → bot preview gọi → hoàn tiền thật. `refund` còn tệ hơn vì là thao tác tiền và lồng 4 cấp.

`cancellation` là "sub-resource hành động" chấp nhận được: hủy có quy tắc nghiệp vụ (không hủy đơn đã đá xong), nên không nên là `PATCH {status}`.

</details>

### E2. Status code

<details>
<summary>Đáp án</summary>

| # | Code | Header / ghi chú |
| :--- | :--- | :--- |
| 1 | **201 Created** | `Location: /orders/{id}` |
| 2 | **400 Bad Request** | Problem Details mô tả lỗi parse |
| 3 | **400** (hoặc 422) | validation trường; liệt kê `errors[]` theo trường ([ARCH-05](../05-error-model-versioning/README.md)) |
| 4 | **422 Unprocessable Content** (hoặc 409) | dữ liệu đúng định dạng nhưng vi phạm quy tắc nghiệp vụ |
| 5 | **401 Unauthorized** | `WWW-Authenticate: Bearer error="invalid_token"` |
| 6 | **404** (ưu tiên) hoặc 403 | 403 xác nhận đơn **tồn tại** → lộ thông tin (dò id). Với tài nguyên của người khác, 404 an toàn hơn. 403 hợp lý khi việc tài nguyên tồn tại không phải bí mật (vd. trang admin) |
| 7 | **409 Conflict** | trạng thái hiện tại không cho phép chuyển đổi |
| 8 | **429 Too Many Requests** | `Retry-After: 30`, thường kèm `RateLimit-*` |
| 9 | **503 Service Unavailable** | `Retry-After: 30` |
| 10 | **202 Accepted** | `Location: /reports/jobs/{id}`; job xong → `GET` job trả 200 + link tới kết quả (hoặc 303 See Other) |
| 11 | **412 Precondition Failed** | client phải `GET` lại, merge, gửi lại với ETag mới |

</details>

### E3. PUT, PATCH hay POST?

<details>
<summary>Đáp án</summary>

| # | Method + URL | Body | Idempotent |
| :--- | :--- | :--- | :---: |
| 1 | `PUT /stores/{id}/opening-hours` | đủ 7 ngày | ✅ |
| 2 | `PATCH /customers/{id}` | merge patch `{"phone":"…"}` (nếu đổi SĐT cần OTP → `POST /customers/{id}/phone-change-requests`) | ✅ trong trường hợp này (đặt giá trị cố định) |
| 3 | `POST /invoices` + `Idempotency-Key` | dữ liệu hóa đơn | ❌ (nhờ key mà retry an toàn) |
| 4 | `PUT /devices/dev-17` | cấu hình đầy đủ | ✅ — client biết id, upsert |
| 5 | `POST /leave-requests/{id}/approval` | (tùy) lý do, người duyệt lấy từ token | ✅ về kết quả nếu thiết kế duyệt-lần-2 trả lại kết quả cũ |
| 6 | `POST /products/{id}/tags` body `{"tag":"sale"}` **hoặc** JSON Patch `[{"op":"add","path":"/tags/-","value":"sale"}]` | | POST ❌ / JSON Patch `add` vào cuối mảng ❌ |

(6): JSON Merge Patch **thay cả mảng** — muốn thêm 1 tag phải gửi đủ 31 tag; hai người thêm tag đồng thời → người sau làm mất tag của người trước (lost update). Hoặc dùng JSON Patch, hoặc biến tag thành sub-collection (`PUT /products/{id}/tags/sale` — idempotent, hay hơn cả).

</details>

### E4. Kịch bản retry

<details>
<summary>Đáp án</summary>

| Thời điểm | Trạng thái key K | Server trả |
| :--- | :--- | :--- |
| t=0 | mới → `IN_PROGRESS`, bắt đầu xử lý (xong ở t=400) | client không nhận được (timeout ở t=300) |
| t=300 | `IN_PROGRESS` | **409 Conflict** — "đang xử lý, thử lại sau" (có thể kèm `Retry-After: 1`) |
| t=400 | → `DONE`, lưu 201 + body | (response cho request đầu — client đã bỏ) |
| t=900 | `DONE`, hash khớp | **201** phát lại, cùng `id`, `Idempotent-Replayed: true` |

- Retry t=900 **đổi `amount`** → hash khác → **422**. Đó là bug client: một thao tác logic = một nội dung.
- Client sinh **key mới** mỗi lần retry → server thấy 3 request khác nhau → tạo tới **3 đơn**, trừ tiền 3 lần (giống không có key). Lab test `withoutKey_…`: `charges = 2` sau 1 lần retry.
- Lựa chọn khác cho t=300: server **chờ** (có giới hạn, vd. ≤ 2s) request đầu xong rồi trả kết quả — trải nghiệm tốt hơn nhưng giữ thread/connection; 409 đơn giản, an toàn hơn.

Lab test `concurrentDuplicateWhileTheFirstIsInFlightGets409` tái hiện đúng t=300: cổng thanh toán 300ms, request thứ hai tới sau 50ms → kết quả đã sắp xếp `[201, 409]`.

</details>

---

## Level 2

### E5. Chạy lab

<details>
<summary>Đáp án</summary>

1. `mvn -B verify` → `OrdersApiTest` 8 test + `ETagSolutionTest` 1 test, đều xanh.

   | Kịch bản | Số đơn | `charges` |
   | :--- | ---: | ---: |
   | không key, gửi + retry | 2 | 2 |
   | có key, gửi + retry | 1 | 1 |

2. `PaginationDemo`:
   ```text
   offset : trang1=[ord_000005, ord_000004]  trang2=[ord_000004, ord_000003]  ← 1 phần tử bị TRÙNG
   cursor : trang1=[ord_000005, ord_000004]  trang2=[ord_000003, ord_000002]  ← không trùng
   ```
   Thứ tự mới nhất trước: trước khi có đơn mới, vị trí 0..4 = `5,4,3,2,1`. Trang 1 (offset 0) lấy vị trí 0–1 = `5,4`. Đơn `ord_000006` chen lên vị trí 0 → mọi đơn bị đẩy xuống 1: `6,5,4,3,2,1`. Trang 2 (offset 2) lấy vị trí 2–3 = `4,3` → `ord_000004` xuất hiện lần nữa. Nếu là **xóa** thay vì thêm, mọi thứ bị kéo lên 1 → một đơn bị **sót**. Cursor neo vào `(createdAt, id)` của `ord_000004` → "các đơn cũ hơn `ord_000004`" = `3,2`, không phụ thuộc vào những gì xảy ra ở đầu danh sách. (`ord_000006` không có trong cả hai lần lật — client thấy nó khi tải lại từ đầu.)

3. `curl` (output thật từ lab):
   ```text
   ## 1 lần đầu   → HTTP/1.1 201, Location: /orders/ord_000001
   ## 2 gửi lại   → HTTP/1.1 201, Idempotent-Replayed: true, Location: /orders/ord_000001 (body giống hệt)
   ## 3 đổi body  → HTTP/1.1 422, Content-Type: application/problem+json
                    {"type":"about:blank","title":"Unprocessable Entity","status":422,
                     "detail":"Idempotency-Key đã được dùng với nội dung request khác","instance":"/orders"}
   ```

</details>

### E6. Cursor pagination có bộ lọc

<details>
<summary>Đáp án</summary>

Cursor mang theo bộ lọc tạo ra nó; server so khớp:

```java
record Cursor(long createdAtMs, String id, String status) {
    String encode() {
        return B64.encodeToString((createdAtMs + "|" + id + "|" + (status == null ? "" : status)).getBytes(UTF_8));
    }
    static Cursor decode(String s) {
        String[] p = new String(Base64.getUrlDecoder().decode(s), UTF_8).split("\\|", -1);
        return new Cursor(Long.parseLong(p[0]), p[1], p[2].isEmpty() ? null : p[2]);
    }
}

@GetMapping("/orders")
public ResponseEntity<?> list(@RequestParam(defaultValue = "20") int limit,
                              @RequestParam(required = false) String cursor,
                              @RequestParam(required = false) String status) {
    Cursor c = cursor == null ? null : Cursor.decode(cursor);
    if (c != null && !Objects.equals(c.status(), status)) {
        return problem(HttpStatus.BAD_REQUEST, "Cursor không khớp bộ lọc hiện tại — bắt đầu lại từ trang đầu");
    }
    ...
}
```

Production nên **ký** cursor (HMAC) để client không sửa được, và gói cả `sort` vào.

SQL PostgreSQL (row-value comparison — một điều kiện, index dùng được trọn vẹn):

```sql
SELECT id, customer_id, amount, status, created_at
FROM orders
WHERE status = :status
  AND (created_at, id) < (:cursor_created_at, :cursor_id)
ORDER BY created_at DESC, id DESC
LIMIT :limit;

CREATE INDEX orders_status_created_id ON orders (status, created_at DESC, id DESC);
```

Index: cột **bằng** (`status`) trước, rồi đúng thứ tự sắp xếp `(created_at DESC, id DESC)` → planner nhảy thẳng tới vị trí cursor trong phân vùng `status`, đọc tuần tự `limit` dòng, **không sort**. Đặt `created_at` trước `status` thì phải lọc qua mọi status. Viết `created_at < :c OR (created_at = :c AND id < :id)` cũng đúng nhưng một số planner dùng index kém hơn. Xem [DB-05](../../database/05-composite-covering-index/README.md).

Test: tạo 3 PLACED + 2 CANCELLED; `?status=PLACED&limit=2` → 2 đơn + cursor; dùng cursor đó với `status=PLACED` → 1 đơn, `nextCursor` null; dùng với `status=CANCELLED` → 400.

</details>

### E7. Chống lost update bằng ETag

<details>
<summary>Đáp án</summary>

Code đầy đủ: [`lab/solutions/.../ETagSolutionTest.java`](./lab/solutions/lab/architecture/restapi/solutions/ETagSolutionTest.java) — chạy trong `mvn verify`, xanh.

Điểm chính:

```java
if (ifMatch == null) return 428 PRECONDITION_REQUIRED;          // bắt buộc client khai báo phiên bản đã đọc
db.compute(id, (k, cur) -> {                                     // so version + ghi là MỘT thao tác nguyên tử
    if (!etag(cur).equals(ifMatch)) return cur;                  // không khớp → không đổi
    return result[0] = new Note(k, body.get("note"), cur.version() + 1);
});
if (result[0] == null) return 412 PRECONDITION_FAILED;
return 200 + ETag mới;
```

Dòng thời gian trong test: A và B cùng `GET` → `ETag: "1"`. PATCH không `If-Match` → 428. A PATCH với `"1"` → 200, `ETag: "2"`. B PATCH với `"1"` → **412**. `GET` cuối → `note` vẫn là của A.

**Bẫy:** đọc version, so sánh, rồi mới ghi bằng hai bước riêng → hai request vẫn chen giữa nhau (check-then-act). Trong DB: `UPDATE orders SET note = ?, version = version + 1 WHERE id = ? AND version = ?` rồi kiểm tra `rowsAffected == 1`; JPA `@Version` làm đúng việc này và ném `OptimisticLockException` → map sang 412.

ETag yếu `W/"…"` dùng cho cache; `If-Match` cần so sánh **mạnh** — dùng ETag mạnh cho tài nguyên sửa được.

</details>

---

## Level 3

### E8. Thiết kế API thanh toán chịu lỗi mạng

<details>
<summary>Đáp án</summary>

**1. Endpoint cho app**

```
POST /checkouts
  Idempotency-Key: <UUID app sinh khi người dùng bấm "Thanh toán", lưu cùng màn hình>
  { "cartId": "...", "paymentMethodId": "..." }

→ 201 Created   Location: /checkouts/ck_1   { "status": "SUCCEEDED", "orderId": "ord_9" }
→ 201 Created   { "status": "DECLINED", "reason": "insufficient_funds" }   (checkout đã được tạo; kết quả là từ chối)
→ 202 Accepted  Location: /checkouts/ck_1   { "status": "PENDING" }         (đối tác chưa trả lời kịp)
→ 409 Conflict  application/problem+json, Retry-After: 2                    (cùng key đang xử lý)
→ 422           cùng key, body khác
→ 400 / 401 / 404 cart

GET /checkouts/ck_1   → { "status": "PENDING" | "SUCCEEDED" | "DECLINED" | "FAILED" }
```

Thẻ bị từ chối **không phải lỗi HTTP** của request "tạo checkout" — checkout đã được tạo với kết quả `DECLINED` (cũng có thể chọn 402/422; điều quan trọng là phát lại được và không retry ở tầng hạ tầng). Phản hồi **phải chạy xong trong < 10s** (timeout gateway): `checkout-service` đặt timeout gọi đối tác ~5s, quá thì trả 202 PENDING thay vì để gateway cắt ở 10s.

**2. Dòng thời gian khi gateway retry**

Nếu (do cấu hình sai) `checkout-service` trả 504 sau 10s trong khi đối tác **đã** trừ tiền:

| t | Sự kiện |
| :--- | :--- |
| 0 | app → gateway → service: key K, service `INSERT idempotency_keys (K, IN_PROGRESS)` + `INSERT checkouts (ck_1, PENDING)` → commit |
| 0.1 | service gọi đối tác với `Idempotency-Key: ck_1` |
| 9 | đối tác trừ tiền thành công, response chậm |
| 10 | gateway timeout → 504; **gateway tự retry** (cùng header K vì gateway chuyển nguyên request) |
| 10.1 | service: K đang `IN_PROGRESS` → 409 (hoặc K đã `DONE` → phát lại). **Không gọi đối tác lần 2** |
| 11 | lần gọi đầu nhận kết quả → `checkouts.status = SUCCEEDED`, `idempotency_keys` DONE |
| — | app nhận 409/504 → hiển thị "đang xử lý" → `GET /checkouts/ck_1` (hoặc POST lại cùng K) → thấy SUCCEEDED |

Kể cả khi service mất trạng thái và gọi đối tác lần 2, đối tác thấy cùng `Idempotency-Key: ck_1` → trả lại kết quả cũ, **không trừ lần 2**. Hai lớp bảo vệ độc lập. Tốt hơn nữa: tắt retry của gateway cho `POST` không có `Idempotency-Key`, hoặc chỉ retry khi lỗi kết nối (request chắc chắn chưa tới upstream).

**3. Key và nơi lưu**

- App → service: key K do app sinh.
- Service → đối tác: **id checkout `ck_1`** (hoặc key dẫn xuất `hash(K)`), sinh **trước** khi gọi và đã commit trong DB. Không dùng K trực tiếp nếu một checkout có thể cần nhiều lần gọi đối tác (authorize, capture) — mỗi thao tác một key: `ck_1:authorize`, `ck_1:capture`.
- `idempotency_keys` và `checkouts` cùng PostgreSQL, ghi trong **cùng transaction** ở bước bắt đầu. Gọi đối tác **ngoài** transaction ([ARCH-03](../03-transactional-pitfalls/README.md)): trạng thái PENDING → gọi → transaction thứ hai cập nhật kết quả + response lưu cho key.

**4. Khi đối tác timeout**

- Service không biết tiền đã trừ hay chưa → **không** đánh dấu FAILED, **không** gọi lại với key mới. Giữ `PENDING`, trả **202** + `Location`.
- App hiển thị "Đang xác nhận thanh toán", poll `GET /checkouts/ck_1` (backoff 1s, 2s, 4s… tối đa ~1 phút) hoặc chờ push notification.
- Hệ thống: job **reconciler** quét checkout `PENDING` quá 30s → gọi API truy vấn trạng thái của đối tác theo `ck_1` (hoặc retry gọi charge với **cùng** key — an toàn vì đối tác idempotent) → cập nhật SUCCEEDED/DECLINED. Thêm **webhook** từ đối tác nếu có (xử lý idempotent — [PAT-18](../../patterns/idempotent-consumer.md)).
- **Đối soát cuối ngày:** so file giao dịch của đối tác với bảng `checkouts`: thành công ở đối tác nhưng không phải SUCCEEDED ở ta → cập nhật + tạo đơn hoặc hoàn tiền; ngược lại → điều tra.

**Không có điểm nào trừ tiền 2 lần:** retry của app/gateway bị chặn ở K; retry của service/reconciler bị chặn ở key gửi đối tác; trạng thái PENDING ngăn việc "thử lại bằng thao tác mới" khi kết quả chưa rõ.

</details>

---

## 🏆 Challenge

<details>
<summary>Gợi ý</summary>

```sql
CREATE TABLE idempotency_keys (
  client_id    text        NOT NULL,
  key          text        NOT NULL,
  request_hash text        NOT NULL,
  state        text        NOT NULL,           -- IN_PROGRESS | DONE
  status       int,
  body         jsonb,
  created_at   timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (client_id, key)                 -- key chỉ duy nhất trong phạm vi một client
);

-- trong transaction tạo đơn:
INSERT INTO idempotency_keys (client_id, key, request_hash, state)
VALUES (:c, :k, :h, 'IN_PROGRESS')
ON CONFLICT DO NOTHING
RETURNING key;                                  -- 0 dòng → key đã có: SELECT để quyết định 409/422/phát lại
```

Key và đơn hàng cùng transaction → đơn rollback thì key cũng biến mất (test: ném exception sau `INSERT orders`, kiểm tra `SELECT count(*) FROM idempotency_keys WHERE key = :k` = 0). Xóa key cũ: `DELETE … WHERE created_at < now() - interval '24 hours'` theo lô, hoặc partition theo ngày rồi `DROP PARTITION`.

OpenAPI: khai báo `Idempotency-Key` là `components.parameters` dùng lại cho mọi POST; response `409`/`422` với `content: application/problem+json` và schema `ProblemDetail`; `GET /orders` trả `{items, nextCursor}`. Tiếp tục ở [ARCH-05](../05-error-model-versioning/README.md).

</details>

---

## Self-check — đáp án

<details>
<summary>1. Safe vs idempotent; DELETE trả 404 lần 2</summary>

Safe = không thay đổi trạng thái server (GET, HEAD). Idempotent = gửi N lần có cùng **hiệu ứng** lên server như gửi 1 lần (GET, HEAD, PUT, DELETE); mọi method safe đều idempotent, ngược lại không đúng. DELETE lần 2 trả 404 nhưng trạng thái server giống hệt sau lần 1 (tài nguyên không còn) → vẫn idempotent; idempotent không yêu cầu response giống nhau. Quan trọng với retry: client HTTP, proxy, service mesh được phép **tự động** retry method idempotent khi không chắc request đã tới đích; với POST thì không — cần idempotency key.

</details>

<details>
<summary>2. PUT vs PATCH vs POST</summary>

- PUT: thay toàn bộ biểu diễn tại URI client biết — `PUT /stores/s-1/opening-hours` (đủ 7 ngày), `PUT /devices/dev-17`.
- PATCH: sửa một phần — `PATCH /customers/c-1` merge patch `{"phone": "…"}`.
- POST: tạo khi server chọn id — `POST /orders`; hành động — `POST /orders/{id}/cancellation`.
- Dùng sai PUT: `PUT /customers/c-1 {"phone": "…"}` để chỉ đổi số điện thoại → theo ngữ nghĩa PUT, các trường không gửi (email, địa chỉ) bị đặt về null; client cũ không biết trường mới `loyaltyTier` → gửi PUT → xóa mất hạng thành viên.

</details>

<details>
<summary>3. Giao thức Idempotency-Key</summary>

Client sinh 1 key (UUID) cho mỗi thao tác logic, dùng lại đúng key cho mọi lần retry. Server lưu `(phạm vi client, key, hash request, trạng thái, status + body + header response)`; `begin` nguyên tử (unique constraint / `putIfAbsent` / `SET NX`). Bốn nhánh: key mới → xử lý, lưu response; DONE + hash khớp → phát lại response cũ; DONE + hash khác → 422; IN_PROGRESS → 409 (hoặc chờ có giới hạn). Lỗi trước side effect → xóa key cho retry. Giữ ~24 giờ. Lưu trong cùng DB/transaction với dữ liệu nghiệp vụ; truyền key (hoặc key dẫn xuất) xuống downstream có side effect.

</details>

<details>
<summary>4. Offset vs cursor</summary>

Offset định vị theo **số thứ tự**: thêm dòng phía trước làm mọi dòng dịch xuống → dòng cuối trang trước xuất hiện lại (trùng); xóa → dịch lên → sót. Chậm vì DB phải đọc và bỏ `offset` dòng (O(offset); lab: 22µs → 1.993µs từ offset 0 tới 190.000). Cursor định vị theo **giá trị** của dòng cuối `(created_at, id)`: `WHERE (created_at, id) < (…)` dùng index nhảy thẳng tới vị trí (O(log n + limit); lab 6–31µs), không bị ảnh hưởng khi dữ liệu đầu danh sách thay đổi. Giá phải trả: không nhảy tới trang N, không có tổng số trang dễ dàng, sắp xếp phải có tie-breaker và index phù hợp, cursor gắn với bộ lọc.

</details>

<details>
<summary>5. 200 + success:false khi DB lỗi</summary>

(1) Metric/alert tỉ lệ lỗi theo status code (Prometheus `http_server_requests{status=~"5.."}`, SLO error budget) thấy 0% → sự cố không được phát hiện. (2) Retry, circuit breaker của client/gateway/service mesh dựa vào 5xx → không retry khi nên retry, không mở circuit để bảo vệ DB đang chết. (3) Cache (CDN, reverse proxy, HTTP cache của client) có thể cache response 200 lỗi → lỗi tiếp tục được trả cho người dùng sau khi DB đã hồi. Thêm: load balancer health check không loại instance lỗi; log access hiển thị toàn 200 khi điều tra.

</details>
