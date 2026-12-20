# ARCH-05 · Đáp án — Error model, validation & versioning

> Chỉ mở sau khi đã tự làm [exercises.md](./exercises.md). Mỗi đáp án nằm trong `<details>`.

---

## Level 1

### E1. Mổ xẻ ba error response

<details>
<summary>Đáp án</summary>

**(A) `200` + `success: false`**
- Status sai nhóm: mọi công cụ dựa vào status (metric tỉ lệ lỗi, alert, circuit breaker, retry của gateway, cache) coi đây là thành công.
- `errorCode: "E1023"` là mã nội bộ không có tài liệu, client phải hard-code bảng tra.
- Không có dữ liệu để client tự xử lý (thiếu bao nhiêu, số dư hiện tại — nếu được phép hiển thị).
- Không có `traceId`.

```http
HTTP/1.1 422 Unprocessable Content
Content-Type: application/problem+json

{"type": "https://api.bank.example/problems/insufficient-funds",
 "title": "Số dư không đủ",
 "status": 422,
 "detail": "Số dư khả dụng không đủ cho giao dịch 5.000.000 VND",
 "instance": "/api/transfers",
 "requiredAmount": 5000000, "currency": "VND",
 "traceId": "7c1e…"}
```
(422 vì request hợp lệ về dạng nhưng vi phạm quy tắc phụ thuộc trạng thái; 409 cũng chấp nhận được nếu nhất quán. Hiển thị số dư thật hay không là quyết định nghiệp vụ/bảo mật.)

**(B) mặc định của Spring Boot (`BasicErrorController`)**
- Status đúng, nhưng không nói **trường nào** sai, sai **thế nào** → client chỉ hiện được "Đã có lỗi". Không có `type` để rẽ nhánh. `timestamp`/`path` vô ích với client. Không có `traceId`.
- Nguyên nhân thường gặp: không có `@ControllerAdvice`, hoặc lỗi xảy ra ngoài DispatcherServlet (filter) nên rơi về `/error`.

```http
HTTP/1.1 400 Bad Request
Content-Type: application/problem+json

{"type": "https://api.bank.example/problems/validation-error",
 "title": "Dữ liệu không hợp lệ", "status": 400,
 "detail": "2 lỗi dữ liệu — xem 'errors'", "instance": "/api/customers",
 "errors": [{"pointer": "#/phone", "code": "Pattern", "detail": "số điện thoại gồm 10 chữ số"},
            {"pointer": "#/email", "code": "Email", "detail": "email không hợp lệ"}],
 "traceId": "…"}
```

**(C) `500` + stack trace**
- **Sai nhóm**: `from=2026-13-01` là lỗi của *client* → phải là **400** với `parameter: "from"`. Trả 500 làm (1) client tưởng server hỏng và **retry** một request không bao giờ thành công, (2) dashboard 5xx/SLO bị nhiễu, on-call bị gọi dậy vì lỗi nhập liệu.
- **Lộ thông tin**: tên package `com.bank.core.statement`, tên class + số dòng (`StatementService.java:88`), phiên bản/thư viện Java — kẻ tấn công biết công nghệ và cấu trúc code, dò được lỗ hổng theo phiên bản. Stack trace ở chỗ khác có thể lộ SQL, host DB.
- Không có `traceId` để hỗ trợ tra log.

```http
HTTP/1.1 400 Bad Request
Content-Type: application/problem+json

{"type": "https://api.bank.example/problems/validation-error", "title": "Dữ liệu không hợp lệ", "status": 400,
 "detail": "1 lỗi dữ liệu — xem 'errors'", "instance": "/api/customers/77/statements",
 "errors": [{"parameter": "from", "code": "InvalidFormat", "detail": "ngày theo định dạng yyyy-MM-dd, tháng 01–12"}],
 "traceId": "…"}
```
Cách sửa trong Spring: khai báo `@RequestParam @DateTimeFormat(iso = DATE) LocalDate from` → Spring ném `MethodArgumentTypeMismatchException` (một `TypeMismatchException`) → `ResponseEntityExceptionHandler.handleTypeMismatch` → 400. Lỗi phát sinh sâu trong service vì tự parse chuỗi là dấu hiệu validate muộn.

**Sai lầm phổ biến:** "chỉ cần đổi 200 thành 400 ở (A)" — 400 nói "request sai cú pháp/schema", còn (A) là quy tắc nghiệp vụ; quan trọng hơn status là có `type` ổn định.

</details>

### E2. Breaking hay không?

<details>
<summary>Đáp án</summary>

| # | Phân loại | Lý do / cách làm không phá vỡ |
| :--- | :--- | :--- |
| 1 | **An toàn nếu tolerant reader** | thêm trường response; client nghiêm ngặt (`FAIL_ON_UNKNOWN_PROPERTIES`, JSON Schema `additionalProperties: false`) sẽ vỡ — lab `addingAResponseField_…` |
| 2 | **Breaking** | client cũ không gửi → 400. Cách khác: tùy chọn + mặc định (`channel` mặc định `UNKNOWN`, hoặc suy ra từ credential của client) |
| 3 | **An toàn** | request được nới |
| 4 | **Breaking** | response bớt `customerName`; tolerant client đọc `null`. Cách khác: expand–contract — thêm `customer.name`, giữ `customerName`, đo, xóa ở major sau |
| 5 | **Breaking (ngữ nghĩa)** | schema giữ nguyên nên **không công cụ nào bắt được**, nhưng mọi client hiển thị sai ×100. Cách khác: trường mới `amountMinor` hoặc `{amount, currency, scale}`, hoặc version mới |
| 6 | **An toàn** | nới validation request (nhưng nếu `note` cũng được *trả về* cho client có giới hạn độ dài hiển thị/DB phía client → kiểm tra) |
| 7 | **Breaking** | dữ liệu 300 ký tự hôm qua hợp lệ, hôm nay bị từ chối; client lưu nháp không gửi lại được |
| 8 | **Breaking với client có enum đóng** (⚠️) | lab `addingAnEnumValue_…`. Cách khác: tài liệu hoá "enum mở" từ đầu; với client đã phát hành không có fallback → chiếu `ON_HOLD` về giá trị cũ cho các client đó (xem E8) |
| 9 | **Breaking** | client đang gửi `COD` bị từ chối. Cách khác: tiếp tục chấp nhận, trả lỗi nghiệp vụ rõ ràng nếu thật sự không phục vụ được, deprecate có lịch |
| 10 | **Breaking** | client viết `if (status == 200)`; Hyrum's Law. Đúng chuẩn hơn nhưng vẫn phải coi là breaking → làm ở version mới |
| 11 | **Breaking** | `type` là mã máy đọc, client rẽ nhánh theo nó. Cách khác: giữ `type` cũ (tên xấu cũng được), sửa `title` |
| 12 | **Breaking (hành vi)** | client hiển thị "20 đơn/trang", tính toán phân trang, hoặc giới hạn bộ nhớ theo 20. Cách khác: giữ mặc định, client muốn 50 thì gửi `limit=50` |

Quy luật rút ra: thay đổi **schema** do máy bắt được (detector/oasdiff); thay đổi **ngữ nghĩa/hành vi** (5, 10, 12) chỉ bắt được bằng review và consumer contract test.

</details>

### E3. Status code và `type` cho lỗi validation

<details>
<summary>Đáp án</summary>

| # | Status | `type` | `errors[]` |
| :--- | :--- | :--- | :--- |
| 1 | **400** | `malformed-request` | không (không xác định được trường) |
| 2 | **415** Unsupported Media Type | `about:blank` hoặc `unsupported-media-type` (header `Accept-Post: application/json` nếu muốn) | không |
| 3 | **400** | `validation-error` | `{pointer: "#/email", code: "NotBlank"}` |
| 4 | **400** | `validation-error` | `{pointer: "#/birthDate", code: "InvalidFormat", detail: "định dạng yyyy-MM-dd"}` |
| 5 | **400** | `validation-error` | `{pointer: "#/password", code: "Size"}` — **không** trả lại mật khẩu |
| 6 | **422** (hoặc 400 nếu coi tuổi là quy tắc tĩnh) | `age-requirement-not-met` | có thể kèm `pointer: "#/birthDate"` để form tô đúng ô |
| 7 | **409** Conflict hoặc 422 | `email-already-registered` — xem ghi chú | `pointer: "#/email"` |
| 8 | **422** | `unknown-referral-code` | `pointer: "#/referralCode"` |
| 9 | **400** | `unsupported-api-version` | không; extension `supportedVersions: ["1","2"]` |
| 10 | **429** + `Retry-After` | `rate-limited` | không |

Ghi chú:
- (6): tuổi tối thiểu không cần trạng thái server, nên 400 cũng hợp lý; thứ quan trọng là `type`/`code` riêng để app hiển thị thông điệp phù hợp (không phải "sai định dạng ngày").
- (7) **User enumeration:** trả "email đã đăng ký" cho phép dò email nào là khách hàng (OWASP). Lựa chọn: (a) vẫn trả lỗi rõ ràng nhưng **rate-limit** chặt + CAPTCHA (UX tốt, rủi ro chấp nhận được với nhiều sản phẩm); (b) luôn trả `202 Accepted` "kiểm tra email để hoàn tất" và gửi email "bạn đã có tài khoản" cho chủ email (an toàn hơn, UX kém hơn). Ngân hàng/y tế → (b). Đây là quyết định sản phẩm + bảo mật ([SEC-01](../../security/01-owasp-top10-backend/README.md)), không phải quyết định của framework.
- Với (3), (4), (5) đến cùng lúc → **một** response với 3 phần tử trong `errors`.

**Sai lầm phổ biến:** trả 422 cho mọi thứ "vì body đúng JSON" — khi đó client không phân biệt được "form nhập sai" với "quy tắc nghiệp vụ"; và trả 500 cho (4) vì `LocalDate.parse` ném exception trong service.

</details>

### E4. Chọn chiến lược versioning

<details>
<summary>Đáp án</summary>

| API | Chiến lược | Deprecation | Khi nào tắt bản cũ |
| :--- | :--- | :--- | :--- |
| (a) Public, 200 đối tác | **URI** `/v1`, `/v2` (rõ ràng, đối tác thấy ngay trong code/log, gateway route theo prefix); tiến hóa additive trong một major; major mới hiếm (1–2 năm) | `Deprecation` + `Sunset` + `Link successor-version`, email + changelog, ≥ 12 tháng chồng lấn | metric request theo **API key**; liên hệ trực tiếp từng đối tác còn gọi; brownout có lịch báo trước; tắt khi còn ~0 |
| (b) Backend app mobile | **URI** hoặc header, nhưng **quyết định theo app version**: server đọc `User-Agent`/`X-App-Version` để biết client nào còn sống | thông báo trong app ("vui lòng cập nhật"), **force update** cho bản quá cũ | khi % phiên từ app version cũ < ngưỡng (vd. 0,5%) — nhìn analytics, không nhìn lịch |
| (c) Nội bộ, một đội, 3 consumer | **Không version**; chỉ thay đổi additive + expand–contract; **consumer contract test** (Pact) hoặc breaking-check OpenAPI trong CI | PR sửa cả 3 consumer trước bước "contract" | log/metric của trường cũ về 0 ở cả 3 consumer |
| (d) Danh mục, cache CDN 5 phút | **URI** (khóa cache tự nhiên khác nhau); nếu buộc dùng header → **`Vary: API-Version`** và CDN phải cấu hình đưa header đó vào cache key | như (a) | như (a) |

(d): `Vary` làm giảm hit ratio (mỗi version một bản cache) và không phải CDN nào cũng tôn trọng `Vary` với header tùy ý theo mặc định → URI an toàn hơn.

**Sai lầm phổ biến:** chọn một chiến lược cho cả công ty vì "chuẩn". Chiến lược phụ thuộc vào việc **ai kiểm soát client** và **client cập nhật nhanh thế nào**.

</details>

---

## Level 2

### E5. Chạy lab

<details>
<summary>Đáp án</summary>

1. Bảng kết quả: đúng như khối "Số tham khảo" trong [lab/README.md](./lab/README.md#4-kết-quả-của-bạn) — `mvn -B verify` 27 test xanh.

2. Log server cho `CRASH` (rút gọn):
   ```text
   ERROR … l.a.errors.GlobalExceptionHandler : unhandled exception
   java.lang.IllegalStateException: price_rules cache corrupted at lab.architecture.errors.OrderService,
       jdbc:postgresql://10.0.3.7:5432/pricing user=pricing_rw
       at lab.architecture.errors.OrderService.place(OrderService.java:…)
       …
   ```
   Có trong log, không có trong body: loại exception, message gốc (chuỗi JDBC, IP nội bộ, user DB), tên class/package, stack trace. Body chỉ có `type: internal-error`, câu chung và `traceId: req-12345678`. (`traceId` nằm trong MDC — thêm `%X{traceId}` vào pattern log để mỗi dòng log mang nó.)

3. `renamingAField_…` nguy hiểm nhất vì là **lỗi âm thầm**: ba test kia kết thúc bằng exception — client crash, có crash report, có người sửa. Ở đây client tolerant đọc `amount = 0` (giá trị mặc định của `long`) và chạy tiếp: hiển thị đơn 0đ, tính tổng doanh thu sai, có thể ghi số sai vào hệ thống khác. Không alert nào kêu. Đây là lý do "thêm thì được, đổi tên thì không" — và lý do client nên dùng kiểu wrapper/kiểm tra trường bắt buộc.

4. `OrderStatus` được dùng ở `OrderV1.status` (2 response v1) và `OrderV2.status` (`GET /v2/orders/{id}`, `POST /v2/orders`, `GET /v2/orders` items). Trong `breaking.yaml`: (5) xóa hẳn `GET /v1/orders/{id}` → detector báo "operation bị xóa" và không so schema của nó; (2) đổi `OrderV2.status` thành `state` → ba response v2 báo "trường bị xóa", không còn `status` để so enum. Chỉ còn `POST /v1/orders 201.status` là nơi enum cũ và mới cùng tồn tại → một WARNING. Bài học: khi nhiều thay đổi chồng lên nhau, finding này che finding kia — review từng thay đổi riêng (PR nhỏ).

</details>

### E6. Validation liên trường

<details>
<summary>Đáp án</summary>

Code đầy đủ: [`lab/solutions/.../DeliveryWindowSolutionTest.java`](./lab/solutions/lab/architecture/errors/solutions/DeliveryWindowSolutionTest.java) — chạy trong `mvn verify`, 4 test xanh.

Điểm chính:

```java
@ValidDeliveryWindow                                     // constraint cấp class
record DeliveryWindow(@NotNull Instant from, @NotNull Instant to) {}

record ScheduleRequest(@NotNull @Valid DeliveryWindow deliveryWindow) {}   // @Valid để cascade

public boolean isValid(DeliveryWindow w, ConstraintValidatorContext ctx) {
    if (w == null || w.from() == null || w.to() == null) return true;      // phần thiếu là việc của @NotNull
    String problem = …;                                                    // to ≤ from / > 4 giờ / quá sớm
    if (problem == null) return true;
    ctx.disableDefaultConstraintViolation();                               // message riêng cho từng nhánh
    ctx.buildConstraintViolationWithTemplate(problem).addConstraintViolation();
    return false;
}
```

- **Pointer:** constraint cấp class trên object **lồng** tạo `FieldError` trên đường dẫn của object đó (`deliveryWindow`) → `toPointer` → `#/deliveryWindow`. Nếu đặt trên chính request gốc thì là `ObjectError` (global) → lab dùng pointer `#` (toàn tài liệu).
- **Không phụ thuộc giờ chạy:** `Clock.fixed(...)`; trong code thật inject `Clock` làm bean.
- **Trả `true` khi thiếu trường:** nếu validator liên trường cũng báo lỗi khi `to == null`, client nhận hai lỗi cho một nguyên nhân. Mỗi constraint một trách nhiệm.
- **Có thể trỏ lỗi vào trường con:** `ctx.buildConstraintViolationWithTemplate(msg).addPropertyNode("to").addConstraintViolation()` → `#/deliveryWindow/to` — tốt cho UX nếu form có hai ô riêng.

**Sai lầm phổ biến:** kiểm tra `to > from` trong controller bằng `if` rồi ném `IllegalArgumentException` → ra 500 (hoặc một định dạng khác), mất pointer, không thể tái dùng ở endpoint khác.

</details>

### E7. Tiến hóa additive và quy tắc `nullable`

<details>
<summary>Đáp án</summary>

**(1) Thêm `createdAt`** (đã kiểm chứng trên một bản sao của lab):

```java
public record OrderV2(…, @Schema(requiredMode = REQUIRED) OrderStatus status,
                      @Schema(requiredMode = REQUIRED) Instant createdAt) {
    public static OrderV2 from(Order o) {
        return new OrderV2(o.id(), o.customerId(), o.total(), o.lines(), o.status(), o.createdAt());
    }
}
```
```yaml
OrderV2:
  required: [id, customerId, total, lines, status, createdAt]
  properties:
    …
    createdAt: { type: string, format: date-time, description: "UTC, ISO 8601" }
```

Kết quả: `ContractTest.implementationConformsToTheContract` xanh (springdoc sinh `Instant` thành `string/date-time`; Spring Boot ghi `Instant` dạng ISO 8601 vì `WRITE_DATES_AS_TIMESTAMPS` tắt). Detector giữa contract trước/sau: `0 BREAKING, 0 WARNING` — thêm trường response, kể cả *required* (= "luôn có"), là an toàn.

Một test **đỏ**: `additiveProposal_hasNoBreakingChanges` — `proposals/additive.yaml` được viết dựa trên contract *cũ* (có `createdAt` tùy chọn); so với contract mới (đã hứa `createdAt` luôn có), nó báo "trường từng luôn có, nay có thể vắng". Đúng: đề xuất phải được **rebase** lên contract hiện hành, giống rebase code.

**(2) Quy tắc `nullable`:** detector hiện tại **không** bắt — `customerId` vẫn nằm trong `required`, chỉ giá trị có thể là `null`. Thêm vào `compareSchema` (sau phần so kiểu) và `typeOf`:

```java
if (dir == Direction.RESPONSE && !acceptsNull(o) && acceptsNull(n)) {
    add(Severity.BREAKING, where, "response có thể trả null");
}

private static boolean acceptsNull(JsonNode s) {
    if (s.path("nullable").asBoolean(false)) return true;                         // OpenAPI 3.0
    for (JsonNode x : s.path("type")) if ("null".equals(x.asText())) return true;  // OpenAPI 3.1: ["string","null"]
    return false;
}

private static String typeOf(JsonNode s) {
    JsonNode t = s.path("type");
    if (t.isArray()) {                       // 3.1: lấy kiểu không phải null — nếu không, ["string","null"] bị coi là "đổi kiểu"
        for (JsonNode x : t) if (!"null".equals(x.asText())) return x.asText();
        return "null";
    }
    if (t.isTextual()) return t.asText();
    …
}
```

Test (đã chạy xanh trên bản sao lab):

```java
@Test
void responseFieldBecomingNullable_isBreaking_in30_and31() throws Exception {
    JsonNode base = BreakingChangeDetector.load(Path.of("contract/orders-api.yaml"));
    JsonNode v30 = base.deepCopy();
    ((ObjectNode) v30.at("/components/schemas/OrderV2/properties/customerId")).put("nullable", true);
    assertThat(breaking(compare(base, v30)))
            .anySatisfy(f -> assertThat(f.toString()).contains("GET /v2/orders/{id} 200.customerId", "null"));

    JsonNode v31 = base.deepCopy();
    ((ObjectNode) v31.at("/components/schemas/OrderV2/properties/customerId")).putArray("type").add("string").add("null");
    var findings = breaking(compare(base, v31));
    assertThat(findings).anySatisfy(f -> assertThat(f.toString()).contains("200.customerId", "null"));
    assertThat(findings).noneSatisfy(f -> assertThat(f.toString()).contains("đổi kiểu"));
}

@Test
void requestFieldBecomingNullable_isFine() throws Exception {      // request: chấp nhận null = nới → an toàn
    JsonNode base = load(Path.of("contract/orders-api.yaml"));
    JsonNode next = base.deepCopy();
    ((ObjectNode) next.at("/components/schemas/CreateOrderRequest/properties/couponCode")).put("nullable", true);
    assertThat(compare(base, next)).isEmpty();
}
```

**(3) Khách vãng lai không phá v2:** client v2 đang hiển thị/tra cứu theo `customerId` và tin là luôn có. Các cách:
- Gán **giá trị có nghĩa** thay vì `null`: mỗi khách vãng lai một id dạng `guest_…` (vẫn là chuỗi, vẫn luôn có), thêm trường tùy chọn mới `customerType: "GUEST" | "REGISTERED"` (enum mở, tài liệu hoá).
- Hoặc ẩn đơn khách vãng lai khỏi v2 (chỉ trả ở v3) nếu client v2 không có ý nghĩa gì với chúng.
- Không làm: trả `""` (chuỗi rỗng) — vẫn là thay đổi ngữ nghĩa ngầm, client tra cứu `""` lỗi ở chỗ khác.

</details>

---

## Level 3

### E8. Sự cố sau bản phát hành "chỉ thêm"

<details>
<summary>Đáp án</summary>

**1. Root cause**

| Triệu chứng | Nguyên nhân | Breaking? |
| :--- | :--- | :--- |
| App Android 3.2.x crash ở lịch sử đơn | `status: ON_HOLD` không có trong enum Kotlin; Moshi ném `JsonDataException` khi đọc enum lạ; `items[3]` là một trong 0,8% đơn `ON_HOLD` → ai có ít nhất một đơn như vậy trong trang đầu đều crash | ⚠️→**Breaking** với client này: response thêm giá trị enum, client không có fallback |
| Web không tô ô lỗi | `handleError.ts` đọc `body.field`/`body.message`; định dạng mới có `errors[].pointer`/`detail` → `body.field` = `undefined` → rơi xuống toast chung | **Breaking**: đổi hình dạng error response (error là một phần của hợp đồng) |
| — | `refundAmount` (tùy chọn) | **An toàn**: Moshi mặc định bỏ qua trường lạ (chỉ lỗi khi bật `failOnUnknown()`) → tolerant reader |

"Chỉ thêm" không đúng: changelog có một thay đổi *thay thế* (định dạng lỗi) và một thay đổi *thêm* nhưng vào enum mà client đóng.

**2. Giảm thiệt hại trong 1 giờ (không rollback cả 5.8.0)**

- **Enum:** ở biên API, chiếu `ON_HOLD` thành giá trị cũ cho client không hiểu nó:
  - Nhận diện client: `User-Agent`/`X-App-Version` (`ShopApp/3.2.4 Android`) — hoặc tốt hơn, phát hành từ nay header `API-Version`/capability (`Accept-Order-Status: ON_HOLD`).
  - `app < 3.3` → trả `status: "PLACED"` (giá trị gần nhất về mặt người dùng: đơn chưa xử lý xong) **chỉ trong response**, không đổi dữ liệu trong DB. Đội chống gian lận vẫn dùng `ON_HOLD` nội bộ và trên web/admin.
  - Đây chính là mô hình "một mô hình nội bộ, nhiều view ở biên" của lab, chỉ khác là chọn view theo app version thay vì `/v1`/`/v2`.
  - Kiểm tra: crash-free users trở lại ~99,6% trong vòng một chu kỳ mở app; metric số response đã chiếu.
- **Định dạng lỗi:** bật lại định dạng cũ **song song** trong body (expand): `{"type":…, "errors":[…], "field": "<errors[0] field>", "message": "<errors[0] detail>", "code": "<mã cũ>"}` — các extension member cũ vẫn hợp lệ trong Problem Details. Web hoạt động lại ngay, không cần deploy web.
- Feature flag cho cả hai thay đổi để bật/tắt không cần deploy.

**3. Phát hành đổi định dạng lỗi đúng cách (expand–contract)**
1. **Expand:** thêm các trường RFC 9457 vào body *bên cạnh* trường cũ (`field`, `message`, `code`); `Content-Type` có thể giữ `application/json` trong giai đoạn đầu — hoặc trả `application/problem+json` chỉ khi client gửi `Accept: application/problem+json` (content negotiation).
2. **Migrate:** web/app chuyển sang đọc `type`/`errors[]`; **đo** bao nhiêu client còn phụ thuộc trường cũ (theo app version / `Accept`).
3. **Contract:** bỏ trường cũ ở major version tiếp theo hoặc khi số đo về 0.

**4. Chính sách tương thích (đề xuất)**
1. API là hợp đồng; error response, `type`, status code, enum, giá trị mặc định đều thuộc hợp đồng.
2. Request chỉ được nới; response chỉ được thêm.
3. Enum trong response là **enum mở**, ghi rõ trong OpenAPI (mô tả, hoặc extension `x-extensible-enum` theo quy ước của Zalando) và trong hướng dẫn client: mọi client phải có nhánh `UNKNOWN` (Moshi: `EnumJsonAdapter.create(Status::class.java).withUnknownFallback(Status.UNKNOWN)` trong `moshi-adapters`; Jackson: `@JsonEnumDefaultValue` + `READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE`).
4. Thêm giá trị enum chỉ phát hành sau khi phiên bản client có fallback chiếm ≥ X% người dùng — hoặc kèm chiếu ở biên cho client cũ.
5. Đổi tên/đổi cấu trúc chỉ qua expand–contract có số đo; không xóa trường khi số đo chưa về 0.
6. Breaking thật sự → version mới + `Deprecation`/`Sunset` + thông báo.
7. Mọi request mang `X-App-Version`/client id; metric theo version × client là bắt buộc.
8. Changelog phân loại từng mục: `additive` / `behavior` / `breaking`; reviewer phải duyệt mục `breaking`.
9. Feature flag cho thay đổi hướng client.
10. Kiểm tra tự động trong CI:
    - breaking-change check (oasdiff / detector của lab) trên mọi PR sửa contract — **WARNING thêm enum cũng chặn**, cần approve tường minh;
    - conformance code ↔ contract (như `ContractTest`);
    - consumer contract test (Pact) cho web và app: kỳ vọng của client về `errors[].field` cũ sẽ đỏ ngay ở PR đổi định dạng;
    - test hồi quy "client cũ": bộ JSON fixture của response từng phiên bản, deserialize bằng DTO của app đã phát hành (giống `TolerantReaderTest`).

**Sai lầm phổ biến:**
- Rollback toàn bộ 5.8.0 → mất `ON_HOLD` mà đội chống gian lận cần, và lần phát hành sau lặp lại y hệt nếu không có chính sách.
- Chiếu `ON_HOLD` → `CANCELLED` "cho an toàn" → khách tưởng đơn bị hủy, đặt lại, sinh đơn trùng; chọn giá trị chiếu theo **ý nghĩa với người dùng**.
- Sửa ở DB (đổi `ON_HOLD` thành `PLACED`) → làm hỏng dữ liệu nghiệp vụ để chữa một vấn đề trình bày.
- "Bắt app cập nhật" là giải pháp — 41% người dùng đang crash *ngay bây giờ*, và force update cũng cần app tải được màn hình.

</details>

---

## 🏆 Challenge — gợi ý

<details>
<summary>Gợi ý</summary>

- **Spring Framework 7 versioning:** cấu hình `WebMvcConfigurer.configureApiVersioning(ApiVersionConfigurer c)` → `c.useRequestHeader("API-Version")` (hoặc path segment), khai báo phiên bản hỗ trợ, phiên bản mặc định; handler dùng `@GetMapping(path = "/orders/{id}", version = "2")`. Version không hỗ trợ → exception riêng của framework được `ResponseEntityExceptionHandler` chuyển thành Problem Details 400. Kiểm tra reference của Spring Framework 7 để biết tên chính xác của các lớp và cách thêm header deprecation.
- **oasdiff trong CI:** `oasdiff breaking base.yaml revision.yaml --fail-on ERR`; lấy `base.yaml` bằng `git show origin/main:contract/orders-api.yaml`.
- **i18n:** message của constraint dạng `{order.quantity.max}`, file `ValidationMessages_vi.properties`/`_en.properties` (hoặc `MessageSource` của Spring + `LocalValidatorFactoryBean.setValidationMessageSource`); `LocaleResolver` theo `Accept-Language`. `code` giữ nguyên giữa hai ngôn ngữ — test assert điều đó.
- **Spring Security:** `http.exceptionHandling(e -> e.authenticationEntryPoint(...).accessDeniedHandler(...))`; trong đó dùng `ObjectMapper` ghi `ProblemDetail.forStatus(401)` với `Content-Type: application/problem+json` và `traceId` lấy từ request attribute của `RequestIdFilter` (filter này phải đứng **trước** Security filter chain).

</details>

---

## Self-check — đáp án

<details>
<summary>1. Error response cần gì; vì sao không rẽ nhánh theo detail</summary>

Client cần: biết lỗi của ai/có retry không (**status**); lỗi gì để rẽ nhánh (**`type`**, ổn định); ô nào sai (**`errors[].pointer`**/`parameter`); sai thế nào (**`errors[].code`**); dữ liệu để tự khắc phục (**extension** như `available`); khi nào thử lại (**`Retry-After`**); mã tra log (**`traceId`**); câu cho người (**`title`**, **`detail`**). Thêm: cùng một định dạng ở mọi đường lỗi, không lộ nội bộ. `detail` là văn bản cho người, mô tả từng lần xảy ra — có thể đổi câu chữ, dịch ngôn ngữ, chứa số liệu cụ thể; rẽ nhánh theo nó làm client vỡ khi server sửa chính tả. RFC 9457 xác định `type` là định danh chính của loại lỗi.

</details>

<details>
<summary>2. Bốn cửa vào validation; vì sao @Positive có thể không chạy</summary>

`HttpMessageNotReadableException` (Jackson không đọc được; `cause` `MismatchedInputException` có `getPath()` → pointer), `MethodArgumentNotValidException` (`@Valid @RequestBody`; `FieldError.getField()` `lines[0].quantity` → `#/lines/0/quantity`), `HandlerMethodValidationException` (constraint trên `@RequestParam`/`@PathVariable`, built-in từ Spring 6.1; tên tham số → `parameter`), `ConstraintViolationException` (`@Validated` trên bean service qua AOP; `getPropertyPath()`). `@Positive` trong `OrderLine` chỉ chạy khi validation **cascade** vào phần tử: cần `List<@Valid OrderLine>` (hoặc `@Valid List<…>`). Thiếu `@Valid`, Bean Validation chỉ kiểm tra constraint trên chính trường `lines` (`@NotEmpty`), không đi vào bên trong.

</details>

<details>
<summary>3. Breaking change và quy tắc theo hướng</summary>

Breaking change: thay đổi trên server làm một client đang dùng đúng hợp đồng chạy sai mà không đổi gì. Request (client → server): server phải chấp nhận mọi thứ trước đây hợp lệ → được nới, không được siết. Ví dụ: thêm trường request bắt buộc (breaking), tăng `maxLength` (an toàn), giảm `maximum` của `limit` 100 → 50 (breaking, lab finding). Response (server → client): client đang đọc những gì server đã hứa → server được thêm, không được bớt/đổi. Ví dụ: thêm `createdAt` (an toàn với tolerant reader), xóa/đổi tên `status` (breaking), đổi `amount` integer → object (breaking). Thêm giá trị enum ở response là trường hợp đặc biệt: về hình thức là "thêm", nhưng client ánh xạ enum vào kiểu đóng (Java/Kotlin enum, `switch` không `default`) sẽ lỗi — nên detector báo WARNING, và chính sách tốt là tài liệu hoá enum mở + bắt client có nhánh `UNKNOWN`.

</details>

<details>
<summary>4. Tolerant reader vừa giúp vừa hại</summary>

Giúp: client bỏ qua trường lạ và enum lạ (với giá trị mặc định) → server thêm trường/thêm enum mà không làm client crash; thay đổi additive trở nên an toàn. Hại: client "dễ tính" cũng bỏ qua việc một trường **mong đợi** biến mất — Jackson điền giá trị mặc định (`0` cho `long`, `null` cho object) mà không báo gì. Lab: payload đổi `amount` → `total.amount`, `TolerantClientOrder.amount()` = `0`, không exception — đơn hiển thị 0đ, số liệu sai lan sang hệ khác. Phòng: client dùng kiểu wrapper (`Long` → `null` rõ ràng) và kiểm tra trường bắt buộc (`FAIL_ON_MISSING_CREATOR_PROPERTIES`, `@JsonProperty(required = true)`); phía server: không bao giờ đổi tên/xóa trường ngoài expand–contract.

</details>

<details>
<summary>5. URI vs header versioning; đơn USD qua v1</summary>

| Tiêu chí | URI `/v2/...` | Header `API-Version: 2` |
| :--- | :--- | :--- |
| Hiển thị | thấy trong URL, log access, trình duyệt | ẩn; phải log header riêng |
| Cache/CDN | khóa cache tự khác nhau | cần `Vary: API-Version` và CDN tôn trọng nó |
| Routing ở gateway | theo prefix, đơn giản | phải route theo header |
| URI tài nguyên | đổi theo version | ổn định |
| Mặc định khi client không chỉ định | không có khái niệm | phải chọn (lab: cũ nhất còn hỗ trợ) |
| Test tay | `curl`/trình duyệt | cần thêm header |

Đơn USD đọc qua `/v1/orders/ord_usd_000` → **406** `not-representable-in-version` + `successor: /v2/orders/ord_usd_000` + `Link rel="successor-version"`. Không trả `amount: 1999` vì hợp đồng v1 ngầm định đơn vị là VND: client v1 sẽ hiểu là 1.999 VND thay vì 19,99 USD (~500.000 VND) — **số sai im lặng**, tệ hơn mọi lỗi rõ ràng. Lỗi tường minh buộc tích hợp chuyển sang v2 cho trường hợp này.

</details>
