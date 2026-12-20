---
id: ARCH-05
title: "Error model, validation & versioning"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-04]
related_lessons: [ARCH-04, ARCH-08, CICD-10, OBS-05, SEC-01]
related_existing: [01-software-engineering/concept-decisions/validate-client-vs-server.md]
last_updated: 2026-12-21
---

# ARCH-05 · Error model, validation & versioning

> **TL;DR** — API là một **hợp đồng**. Lỗi là một phần của hợp đồng, và mọi thay đổi hợp đồng phải giữ cho client cũ chạy đúng.
> - **Error response tốt** = status code đúng nhóm + `type` ổn định cho máy đọc + `errors[]` chỉ đúng trường (`pointer`) với `code` ổn định + dữ liệu để client tự xử lý (`available: 3`) + `Retry-After` khi lỗi tạm thời + `traceId` + **không lộ nội bộ**. Định dạng chuẩn: **RFC 9457 Problem Details** (`application/problem+json`), và *mọi* đường lỗi (validation, 404 route lạ, 405, filter, 500) đều phải ra cùng định dạng.
> - **Validation** có 4 cửa vào trong Spring MVC (`HttpMessageNotReadableException`, `MethodArgumentNotValidException`, `HandlerMethodValidationException`, `ConstraintViolationException`) — gom về một định dạng, báo **tất cả** lỗi trong một response.
> - **Breaking change** = thay đổi làm một client *đang đúng* chạy sai mà không sửa gì. Quy tắc theo hướng dữ liệu: **request chỉ được nới, response chỉ được thêm**. Lab: thêm trường làm vỡ client đọc nghiêm ngặt; thêm giá trị enum làm vỡ client không có nhánh `UNKNOWN`; đổi tên trường làm client "dễ tính" đọc ra **`amount = 0`, không có exception nào**.
> - **Versioning** là phương án cuối: tiến hóa bằng thay đổi cộng thêm (additive), expand–contract cho đổi tên; khi buộc phải phá vỡ thì ra phiên bản mới (URI `/v2` hoặc header `API-Version`), chiếu từ một mô hình nội bộ, công bố `Deprecation` + `Sunset`.
> - **Contract-first**: file OpenAPI viết tay là nguồn sự thật; CI kiểm tra (1) code khớp contract, (2) contract mới không phá contract cũ. Lab: detector bắt đủ 6/6 thay đổi "trông vô hại" (8 BREAKING + 1 WARNING), đề xuất additive ra 0.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-04](../04-rest-api-design/README.md) |
| **Đã có trong repo** | [validate-client-vs-server.md](../../concept-decisions/validate-client-vs-server.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- RFC 9457 Problem Details
- validation lỗi theo field
- versioning (URI, header)
- backward compatibility
- contract-first (OpenAPI)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Breaking change là gì và tránh thế nào? → §3.4, §3.5, lab `TolerantReaderTest`, `ContractTest.breakingProposal_…`
- Error response tốt cần những gì để client xử lý? → §3.1, lab `ErrorModelTest`

**Ý tưởng lab / demo**
- ControllerAdvice trả Problem Details + OpenAPI spec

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

Ba sự cố, cùng một tuần:

1. **App mobile hiện "Đã có lỗi xảy ra" cho mọi lỗi nhập liệu.** Backend trả `400` với body `{"timestamp":…,"status":400,"error":"Bad Request","path":"/orders"}` — mặc định của Spring Boot. Không có trường nào sai, sai thế nào. Đội mobile tự đoán bằng cách parse chuỗi `message` ở vài endpoint có trả — tới khi backend đổi câu chữ.
2. **Bảo mật báo cáo lộ thông tin.** Một request sai kiểu trả về `Cannot deserialize value of type 'int' from String "two": not a valid int value at [Source: …; line: 1, column: 52] (through reference chain: com.company.order.api.CreateOrderRequest["lines"]…)`. Endpoint khác trả cả stack trace có chuỗi JDBC.
3. **Bản phát hành "chỉ thêm một trạng thái đơn `ON_HOLD`"** làm app Android bản cũ crash ở màn hình lịch sử đơn: enum trong app không có giá trị đó. Không ai sửa API "một cách phá vỡ" — chỉ *thêm*.

Cả ba là cùng một vấn đề: API là hợp đồng với những client bạn **không kiểm soát được** (app đã cài trên máy người dùng, hệ thống đối tác), nhưng hợp đồng đó chưa từng được viết ra — về lỗi, về validation, và về việc hợp đồng được phép thay đổi thế nào.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: hợp đồng thuê nhà đã ký với nhiều người thuê.** Chủ nhà (server) được phép *thêm* tiện ích (thêm trường response, thêm endpoint), được phép *bớt* yêu cầu với người thuê (nới validation). Không được *rút* tiện ích đã hứa (xóa trường response), không được *thêm* nghĩa vụ mới cho người thuê (trường request bắt buộc). Muốn đổi điều khoản cốt lõi thì soạn **hợp đồng mới** (v2) và cho người thuê thời gian chuyển (Deprecation → Sunset). Khi người thuê vi phạm, chủ nhà gửi **thông báo theo mẫu** có mã điều khoản bị vi phạm (Problem Details với `type`), chứ không gọi điện nói chung chung "có vấn đề".

```mermaid
flowchart LR
    subgraph Request["Request: client → server"]
      direction TB
      R1["Nới: OK ✅<br/>bỏ required, tăng maxLength,<br/>thêm trường tùy chọn, thêm enum"]
      R2["Siết: BREAKING ❌<br/>thêm required, giảm max,<br/>bỏ enum, đổi kiểu"]
    end
    subgraph Response["Response: server → client"]
      direction TB
      S1["Thêm: OK ✅ (với tolerant reader)<br/>thêm trường, thêm endpoint"]
      S2["Bớt / đổi: BREAKING ❌<br/>xóa/đổi tên trường, đổi kiểu,<br/>trường 'luôn có' thành có thể vắng"]
      S3["Thêm giá trị enum: ⚠️<br/>vỡ client không có nhánh UNKNOWN"]
    end
```

**Chỗ ẩn dụ không còn đúng:** hợp đồng giấy chỉ có những điều khoản viết ra. API thì có **Hyrum's Law** — *"với đủ nhiều người dùng, mọi hành vi quan sát được của hệ thống sẽ có người phụ thuộc vào"*: thứ tự trường trong JSON, thứ tự phần tử mặc định, câu chữ trong `detail`, thời gian phản hồi. Contract viết ra là **mức sàn**, không phải toàn bộ những gì bạn phải giữ.

---

## 3. Cơ chế bên trong

### 3.1 Error response tốt cần những gì để client xử lý?

Đặt câu hỏi từ phía client: khi nhận lỗi, code client phải **quyết định** được mấy việc:

| Client cần biết | Lấy từ đâu | Ví dụ trong lab |
| :--- | :--- | :--- |
| Lỗi của mình hay của server? Có nên retry? | **status code** đúng nhóm: 4xx sửa request, 5xx/429 có thể retry | `400`, `422`, `503` |
| Chính xác là lỗi gì (để rẽ nhánh code)? | **`type`** — URI ổn định, là một phần của hợp đồng | `https://api.example.com/problems/insufficient-stock` |
| Ô nào trên form cần tô đỏ? | **`errors[].pointer`** (JSON Pointer, RFC 6901) / `parameter` | `#/lines/1/quantity` |
| Lỗi gì ở ô đó (để hiển thị/dịch)? | **`errors[].code`** — tên constraint ổn định | `Max`, `NotBlank`, `InvalidFormat` |
| Có thể tự khắc phục không? | **extension member** có dữ liệu | `"requested":5, "available":3` → "Chỉ còn 3, đặt 3?" |
| Khi nào thử lại? | **`Retry-After`** header | `Retry-After: 30` |
| Báo hỗ trợ thế nào? | **`traceId`** = id trong log server | `"traceId":"req-12345678"` |
| Đọc cho người | `title` (theo type, không đổi), `detail` (theo lần xảy ra) | — |

**RFC 9457 Problem Details** (07/2023, thay RFC 7807) chuẩn hoá phần khung: media type `application/problem+json` và năm thành viên `type`, `title`, `status`, `detail`, `instance`; ngoài ra cho phép **extension member** tùy ý (`errors`, `traceId`, `available`…). Điểm mấu chốt của RFC:
- `type` là **định danh chính** của loại lỗi — client rẽ nhánh theo `type`, **không bao giờ** theo `detail`. Nên là URI tuyệt đối trỏ tới tài liệu; `about:blank` (mặc định) nghĩa là "không có gì thêm ngoài status code".
- `title` cố định theo `type`; `detail` mô tả *lần xảy ra này*, dành cho người — client không parse.
- `status` trong body chỉ là thông tin tham khảo; status thật là của HTTP response.
- Nhiều lỗi cùng loại (validation) → một problem với mảng chi tiết; RFC minh hoạ bằng `errors` gồm `detail` + `pointer` — lab dùng đúng hai tên đó, thêm `code`.
- Problem Details **không** phải công cụ debug: không đưa stack trace, tên class, câu SQL, IP nội bộ — RFC 9457 §5 (Security Considerations) nói rõ.

Năm điều thường bị bỏ sót:
1. **Nhất quán trên mọi đường lỗi.** Validation ra Problem Details, nhưng 404 route lạ, 405, 415, lỗi từ Spring Security filter, lỗi từ API gateway, lỗi 502 của load balancer thì ra HTML hoặc JSON khác → client phải viết 4 parser. Lab kiểm tra 404 route lạ và 405 cũng ra `application/problem+json` có `traceId`.
2. **Báo tất cả lỗi một lần**, không phải lỗi đầu tiên — tránh vòng "sửa-gửi-sửa-gửi".
3. **Không trả lại giá trị bị từ chối** (`rejectedValue`) — có thể là mật khẩu, số thẻ, PII; và nó làm log/response phình.
4. **Ngôn ngữ:** message để người đọc; app đa ngôn ngữ nên dịch theo `code` ở client, hoặc server dịch theo `Accept-Language`. Đừng bắt client parse câu tiếng Việt.
5. **`type` và `code` là API.** Đổi `insufficient-stock` thành `out-of-stock` là breaking change y như đổi tên trường.

Các định dạng khác cũng hợp lệ nếu nhất quán: Google AIP-193 (`google.rpc.Status` + `ErrorInfo.reason`), Microsoft/Azure (`{"error": {"code", "message", "target", "details", "innererror"}}`), JSON:API `errors[]`. Microsoft REST API Guidelines yêu cầu header `x-ms-error-code` để client rẽ nhánh mà không cần parse body — cùng ý tưởng với `type`.

### 3.2 Exception đi đường nào trong Spring MVC

```mermaid
flowchart TB
    F["Filter chain<br/>(RequestIdFilter, Spring Security…)"] --> DS[DispatcherServlet]
    DS --> H["Controller → Service<br/>ném exception"]
    H --> HER{"HandlerExceptionResolver<br/>(theo thứ tự)"}
    HER -->|1| EH["ExceptionHandlerExceptionResolver<br/>@ExceptionHandler trong controller,<br/>rồi @ControllerAdvice theo @Order,<br/>chọn handler có kiểu exception GẦN nhất"]
    HER -->|2| RS["ResponseStatusExceptionResolver<br/>@ResponseStatus, ResponseStatusException"]
    HER -->|3| DH["DefaultHandlerExceptionResolver<br/>exception chuẩn của Spring MVC"]
    HER -->|không ai xử lý| C["Servlet container → /error<br/>BasicErrorController (Spring Boot)"]
    F -. "exception trong filter:<br/>KHÔNG qua @ControllerAdvice" .-> C
```

Những điều cần nắm:
- `@ControllerAdvice` chỉ bắt exception **trong DispatcherServlet**. Exception ném từ filter (ví dụ Spring Security) đi thẳng tới `/error`. Spring Security có `AuthenticationEntryPoint` (401) và `AccessDeniedHandler` (403) riêng — phải cấu hình để chúng cũng viết Problem Details.
- Trong một advice, Spring chọn `@ExceptionHandler` có kiểu exception **gần nhất** trong cây kế thừa (`ExceptionDepthComparator`), nên `@ExceptionHandler(Exception.class)` không nuốt mất handler cụ thể hơn. Giữa nhiều advice, thứ tự do `@Order` quyết định.
- Spring 6 có sẵn `ProblemDetail`, interface `ErrorResponse` (mọi exception MVC chuẩn đều cài), và lớp nền **`ResponseEntityExceptionHandler`** xử lý ~20 exception chuẩn (`HttpRequestMethodNotSupportedException` → 405 + header `Allow`, `HttpMediaTypeNotSupportedException` → 415, `NoResourceFoundException` → 404 từ 6.1…). `spring.mvc.problemdetails.enabled=true` của Boot chỉ đăng ký một bản mặc định của lớp này **khi bạn chưa có** bean nào kế thừa nó.
- Mọi nhánh của `ResponseEntityExceptionHandler` đi qua `handleExceptionInternal` → nơi duy nhất để thêm `traceId` cho mọi lỗi. **Bẫy lab bắt được:** với exception chuẩn của Spring, `body` truyền vào là `null` — `super` mới dựng `ProblemDetail` từ `ErrorResponse`. Thêm `traceId` *trước* khi gọi `super` thì 404 route lạ mất `traceId`; phải thêm *sau* (test `domainNotFound_and_unknownRoute_…` đỏ ở lần chạy đầu vì đúng lỗi này).
- `instance` được Spring tự điền bằng đường dẫn request nếu để trống.
- **Exception nghiệp vụ không biết HTTP.** `InsufficientStockException` chỉ mang dữ liệu (`sku`, `requested`, `available`); việc map sang `422` + `type` nằm duy nhất ở advice. Service dùng lại được trong batch job, consumer.

### 3.3 Validation lỗi theo field

**Ba tầng validation, ba loại lỗi:**

| Tầng | Ai kiểm tra | Ví dụ | Lỗi |
| :--- | :--- | :--- | :--- |
| Cú pháp, kiểu | Jackson khi đọc body | JSON hỏng; `"quantity": "two"` | `400` `malformed-request` / `validation-error` + pointer |
| Hình dạng, định dạng (không cần trạng thái) | Bean Validation | trống, quá dài, `quantity` ngoài 1..100, sai pattern | `400` `validation-error` |
| Quy tắc nghiệp vụ (cần đọc trạng thái) | Domain/service | hết hàng, sản phẩm không tồn tại, đơn đã giao không hủy được | `422` / `409` + `type` riêng |

**Bốn cửa vào của lỗi validation trong Spring MVC** — cả bốn phải ra cùng một định dạng:

| Exception | Khi nào | Lấy vị trí lỗi |
| :--- | :--- | :--- |
| `HttpMessageNotReadableException` | Jackson không đọc được body | `cause` là `MismatchedInputException`/`InvalidFormatException` → `getPath()` → pointer `#/lines/0/quantity`; nếu không có path → `malformed-request` |
| `MethodArgumentNotValidException` | `@Valid @RequestBody` vi phạm constraint | `BindingResult.getFieldErrors()`: `lines[0].quantity` → `#/lines/0/quantity`; `getGlobalErrors()` cho constraint cấp class |
| `HandlerMethodValidationException` | constraint đặt thẳng trên `@RequestParam`/`@PathVariable`/`@RequestHeader` — **built-in method validation từ Spring 6.1**, không cần `@Validated` | `getParameterValidationResults()` → tên tham số |
| `ConstraintViolationException` | `@Validated` trên bean service (AOP proxy, xem [ARCH-02](../02-bean-lifecycle-proxies/README.md)) | `getPropertyPath()` |

Chi tiết cơ chế đáng nhớ:
- **Cascade không tự xảy ra.** `List<OrderLine> lines` không có `@Valid` trên phần tử (`List<@Valid OrderLine>`, container element constraint của Bean Validation 2.0) thì `@Positive` bên trong `OrderLine` **không bao giờ** chạy.
- **`code` lấy từ tên constraint** (`FieldError.getCode()` = `NotBlank`, `Max`…) — ổn định, không phụ thuộc ngôn ngữ, client dựa vào đây.
- **Message mặc định phụ thuộc `Locale` của JVM** (Hibernate Validator có bản dịch). Server ở máy `vi_VN` và máy `en_US` trả message khác nhau → lab đặt message tường minh, test chỉ assert `code`.
- **Validation liên trường** (`to > from`) dùng constraint cấp class; khi object đó nằm lồng trong request, lỗi thành `FieldError` trên chính trường chứa nó (`#/deliveryWindow`) — lời giải E6.
- **Trường lạ bị bỏ qua.** Spring Boot tắt `FAIL_ON_UNKNOWN_PROPERTIES` của Jackson: client gõ nhầm `"quantitty"` thì server lặng lẽ bỏ qua, áp giá trị mặc định. Đó là tolerant reader *phía server* — tốt cho tương thích (client mới gửi trường mà server cũ chưa biết), nhưng che lỗi gõ. Muốn chặt hơn thì bật `FAIL_ON_UNKNOWN_PROPERTIES` cho riêng request DTO quan trọng, và chấp nhận rằng client mới gửi trường mới sẽ bị server cũ từ chối.
- **400 hay 422?** RFC 9110 định nghĩa `422 Unprocessable Content`: hiểu được nội dung nhưng không xử lý được. Quy ước của lab (và của nhiều API lớn): **400** khi request vi phạm schema (ai cũng kiểm tra được mà không cần dữ liệu server), **422** khi vi phạm quy tắc nghiệp vụ phụ thuộc trạng thái. Chọn cách nào cũng được — quan trọng là **nhất quán** và client rẽ nhánh theo `type`, không theo status.
- **Validate ở client không thay thế validate ở server** — đã phân tích ở [validate-client-vs-server.md](../../concept-decisions/validate-client-vs-server.md). Bài này lo phần server *báo lỗi thế nào* để client hiển thị đúng ô.

### 3.4 Breaking change là gì?

> **Breaking change** = thay đổi trên server làm một client **đang dùng đúng hợp đồng** chạy sai, **mà client không đổi gì**.

"Chạy sai" gồm cả crash, lỗi hiển thị, lẫn — nguy hiểm nhất — **đọc ra dữ liệu sai mà không báo lỗi**.

| Thay đổi | Request | Response | Ghi chú |
| :--- | :---: | :---: | :--- |
| Thêm trường **tùy chọn** | ✅ | ✅* | *vỡ client đọc nghiêm ngặt (`FAIL_ON_UNKNOWN_PROPERTIES`, JSON Schema `additionalProperties: false`, code generator) |
| Thêm trường **bắt buộc** | ❌ | ✅ | client cũ không gửi → 400 |
| Xóa / **đổi tên** trường | ⚠️ | ❌ | response: client đọc `null`/`0`; request: server bỏ qua dữ liệu client gửi |
| Đổi kiểu (`int` → object, số → chuỗi, đổi đơn vị) | ❌ | ❌ | đổi đơn vị (VND → xu) là đổi **ngữ nghĩa**, không công cụ nào bắt được |
| Trường "luôn có" thành có thể `null`/vắng | ✅ | ❌ | NPE ở client |
| Siết validation (giảm `maxLength`, thêm pattern) | ❌ | — | dữ liệu hôm qua hợp lệ hôm nay bị từ chối |
| Nới validation | ✅ | — | |
| Thêm giá trị enum | ✅ | ⚠️ | vỡ client không có nhánh mặc định |
| Bỏ giá trị enum | ❌ | ✅ | |
| Xóa endpoint, đổi URL, đổi method | ❌ | ❌ | |
| Đổi status code thành công (200 → 201), đổi `type`/`code` lỗi | — | ❌ | client rẽ nhánh theo chúng |
| Đổi mặc định (page size, sắp xếp, timezone), đổi rate limit | ❌ | ❌ | hành vi, không phải schema — Hyrum's Law |
| Thêm header/query **bắt buộc**, đổi cách xác thực | ❌ | — | |

**Thêm trường "an toàn" là điều kiện có điều kiện.** Nó chỉ an toàn khi client là **tolerant reader** (Martin Fowler): đọc những gì cần, bỏ qua phần lạ, có giá trị mặc định cho enum lạ. Lab `TolerantReaderTest` cho thấy ba mặt:

| Payload server gửi | Client nghiêm ngặt | Client dễ tính (tolerant) |
| :--- | :--- | :--- |
| thêm trường `createdAt` | ❌ `UnrecognizedPropertyException` | ✅ |
| `status: "ON_HOLD"` (enum mới) | ❌ `InvalidFormatException` | ✅ → `UNKNOWN` nhờ `@JsonEnumDefaultValue` |
| `amount` đổi thành `total.amount` | — | 😱 **`amount = 0`**, không exception |

Dòng cuối là bài học quan trọng nhất: **tolerant reader làm cho thay đổi cộng thêm an toàn, nhưng làm cho breaking change *im lặng*.** Kiểu wrapper (`Long` → `null` thay vì `0`) và `FAIL_ON_MISSING_CREATOR_PROPERTIES` biến "số sai âm thầm" thành lỗi phát hiện được. Server không kiểm soát được client đọc thế nào → phải giả định client tệ nhất.

### 3.5 Tránh breaking change thế nào?

Thứ tự ưu tiên — **phương án sau chỉ dùng khi phương án trước không được**:

1. **Chỉ thay đổi cộng thêm (additive).** Trường mới là tùy chọn, có mặc định hợp lý; endpoint mới thay vì sửa endpoint cũ; nới thay vì siết. Phần lớn tiến hóa API nằm ở đây.
2. **Thiết kế từ đầu để tiến hóa được:**
   - tiền là `{amount, currency}` ngay từ đầu (lab: v1 chỉ có `amount` VND → khi có USD buộc phải ra v2);
   - enum trong response được tài liệu ghi rõ "có thể thêm giá trị mới, client phải xử lý giá trị lạ";
   - id là chuỗi, không phải số; danh sách trả về object `{items, nextCursor}` chứ không phải mảng trần (thêm metadata về sau được);
   - hướng dẫn client dùng tolerant reader.
3. **Expand–contract (parallel change)** cho đổi tên/đổi cấu trúc: (a) *expand* — thêm `total` bên cạnh `amount`, server ghi cả hai; (b) *migrate* — client chuyển dần, **đo** bao nhiêu client còn đọc `amount` (log theo client id/User-Agent/app version); (c) *contract* — chỉ xóa `amount` khi số đo về 0, hoặc ở phiên bản lớn tiếp theo. Cùng kỹ thuật với migration DB không downtime ([CICD-10](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md)).
4. **Ra phiên bản mới** (§3.6) khi không thể biểu diễn hợp đồng mới cùng với cái cũ.
5. **Quy trình deprecation có số đo:**
   - header `Deprecation` (RFC 9745, giá trị là thời điểm, ví dụ `@1764547200`), `Sunset` (RFC 8594, ngày ngừng), `Link: <…>; rel="successor-version"` (RFC 5829) trên **mọi** response của phiên bản cũ;
   - đánh dấu `deprecated: true` trong OpenAPI; thông báo trong changelog;
   - **metric lưu lượng theo phiên bản × client**; chỉ tắt khi gần về 0 — hoặc làm **brownout** (tắt v1 vài phút theo lịch báo trước) để lộ ra client chưa chuyển.
6. **Máy kiểm tra, không phải người nhớ:** detector breaking change chạy trong CI trên mọi PR đổi contract (§3.7).

Khi đã lỡ: **roll forward bằng tương thích** thường nhanh hơn rollback — ví dụ với `ON_HOLD`, server tạm thời chiếu `ON_HOLD` → `PLACED` cho client phiên bản cũ (bài E8).

### 3.6 Versioning: URI hay header?

| Chiến lược | Ví dụ | Ưu | Nhược |
| :--- | :--- | :--- | :--- |
| **URI** | `/v1/orders`, `/v2/orders` | rõ ràng, thấy trong log/URL, dễ route ở gateway, cache không cần `Vary`, test bằng trình duyệt | "cùng một tài nguyên, hai URI"; client phải đổi mọi URL khi lên v2 |
| **Header tùy chỉnh** | `API-Version: 2` | URI ổn định; mặc định linh hoạt | vô hình trong log/URL; **bắt buộc `Vary: API-Version`** nếu có cache; khó test tay |
| **Media type** | `Accept: application/vnd.example.order.v2+json` | đúng tinh thần HTTP content negotiation; version theo từng tài nguyên | phức tạp nhất cho client, tooling hỗ trợ kém |
| **Query** | `?api-version=2024-10-01` | dễ dùng, thấy trong URL | trộn với tham số lọc; Azure dùng kiểu này, bắt buộc với mọi request |
| **Không version, tiến hóa liên tục** | GraphQL deprecate field; Stripe pin phiên bản theo **tài khoản** + lớp chuyển đổi | client không phải chọn | đòi hỏi kỷ luật additive rất cao, hoặc hạ tầng chuyển đổi |

Nguyên tắc chung bất kể chiến lược:
- **Chỉ version theo major** (breaking). Thay đổi additive không tăng version.
- **Một mô hình nội bộ, nhiều "view" ở biên.** Lab: `Order` là mô hình canonical; `OrderV1.from(order)`, `OrderV2.from(order)` chiếu ra từng hợp đồng. Không nhân đôi service/DB theo version. Stripe đi xa hơn: mỗi thay đổi là một "version change module" biến đổi response mới nhất ngược về phiên bản client đang pin.
- **Khi phiên bản cũ không biểu diễn được dữ liệu mới, báo lỗi rõ ràng** chứ không trả số sai. Lab: đơn bằng USD đọc qua v1 → `406` `not-representable-in-version` + `successor`. Trả `"amount": 1999` cho 19,99 USD là bug tài chính.
- **Header versioning cần mặc định.** Lab chọn mặc định là phiên bản cũ nhất còn hỗ trợ — client chưa biết header vẫn chạy. Phiên bản lạ → `400` + `supportedVersions`, không phải 404.
- **Spring Framework 7** (Spring Boot 4) có versioning tích hợp: `@GetMapping(version = "2")` cùng `ApiVersionConfigurer` (đọc version từ header, path, query hoặc media type; khai báo phiên bản được hỗ trợ; tự thêm header deprecation). Lab dùng Boot 3.5 (Spring 6.2) nên tự cài — cơ chế bên dưới giống nhau: chọn handler theo version, từ chối version lạ.

Lựa chọn thực dụng: **API công khai/đối tác → URI version** (rõ ràng, gateway route được); **API nội bộ giữa các service → không version, tiến hóa additive + contract test**; app mobile của chính mình → URI hoặc header, kèm số đo theo app version.

### 3.7 Contract-first với OpenAPI

| | Code-first | Contract-first |
| :--- | :--- | :--- |
| Nguồn sự thật | annotation trong code → springdoc sinh `/v3/api-docs` | file `openapi.yaml` viết tay, review trong PR |
| Thiết kế API | là hệ quả của code | được thảo luận **trước** khi code (frontend/đối tác làm song song nhờ mock) |
| Rủi ro | refactor code vô tình đổi hợp đồng; tài liệu sinh ra thiếu ý | contract và code lệch nhau nếu không kiểm tra |
| Công cụ | springdoc | openapi-generator (sinh interface `interfaceOnly`/client SDK), Spectral (lint), oasdiff (breaking diff), Prism (mock) |

Lab cho thấy vì sao **tài liệu sinh từ code là bằng chứng, không phải hợp đồng**: springdoc 2.8.9 sinh OpenAPI **3.1.0** (contract viết bằng 3.0.3), content type `*/*` thay vì `application/json`, `customerId` có `@NotBlank @Size(max = 40)` nhưng tài liệu ghi `minLength: 0`; trường primitive không được đánh dấu "luôn có" nếu thiếu `@Schema(requiredMode = REQUIRED)`.

Quy trình contract-first trong lab (và trong CI):
1. PR sửa `contract/orders-api.yaml` → reviewer đọc thay đổi hợp đồng như đọc code.
2. **Breaking check:** `BreakingChangeDetector.compare(contract trên main, contract trong PR)` → có BREAKING thì pipeline đỏ (`BreakingChangeCheck` trả exit code 1). Detector đi từ từng operation, giải `$ref`, so schema **theo hướng** request/response với quy tắc ở §2.
3. **Conformance check:** so contract với tài liệu sinh từ code bằng *chính detector đó* — "code không được phá hợp đồng đã hứa". Lần chạy đầu, check này bắt được **9 lệch thật**: contract chưa ghi `minLength: 1` cho trường `@NotBlank`, `minItems: 1` cho `@NotEmpty`, và `OrderLine.quantity` không được đánh dấu "luôn có". Sửa contract và code cho khớp → xanh.
4. Thay đổi phá vỡ thật sự cần thiết → không sửa contract cũ, thêm phiên bản mới.

Bổ sung: **consumer-driven contract** (Pact) — mỗi client khai báo phần API nó thật sự dùng, provider chạy các kỳ vọng đó trong CI. Bắt được cả những thứ ngoài OpenAPI (Hyrum's Law), đổi lại phải vận hành broker.

---

## 4. Code minh họa

### 4.1 Sai

```java
@PostMapping("/orders")
public ResponseEntity<?> create(@RequestBody CreateOrderRequest req) {          // ❌ thiếu @Valid
    try {
        return ResponseEntity.ok(service.place(req));
    } catch (OutOfStockException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage())); // ❌ chuỗi tự do, client phải parse
    } catch (Exception e) {
        return ResponseEntity.status(500).body(Map.of(
            "error", e.toString(),                                              // ❌ lộ class, SQL, IP nội bộ
            "trace", Arrays.toString(e.getStackTrace())));
    }
}

public record OrderDto(String id, long amount, String status) {}                // ❌ đổi amount → Money tại chỗ ở bản sau
```

Mỗi controller tự `try/catch` → mỗi nơi một định dạng; lỗi từ Spring (JSON hỏng, 405) vẫn ra định dạng mặc định khác.

### 4.2 Đúng (rút gọn từ lab)

```java
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @Override   // @Valid @RequestBody → mọi lỗi, mỗi lỗi một pointer + code
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        List<Violation> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new Violation(toPointer(fe.getField()), null, fe.getCode(), fe.getDefaultMessage()))
                .toList();
        return handleExceptionInternal(ex, validationProblem(errors), headers, status, request);
    }

    @ExceptionHandler(InsufficientStockException.class)   // nghiệp vụ → 422 + dữ liệu để client tự xử lý
    ResponseEntity<Object> insufficientStock(InsufficientStockException ex, WebRequest request) {
        ProblemDetail pd = problem(UNPROCESSABLE_ENTITY, ProblemTypes.INSUFFICIENT_STOCK, "Không đủ hàng", "...");
        pd.setProperty("available", ex.available);
        return handleExceptionInternal(ex, pd, new HttpHeaders(), UNPROCESSABLE_ENTITY, request);
    }

    @ExceptionHandler(Exception.class)                    // lưới an toàn: chi tiết vào log, ra ngoài chỉ traceId
    ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        log.error("unhandled exception", ex);
        return handleExceptionInternal(ex, problem(INTERNAL_SERVER_ERROR, ProblemTypes.INTERNAL, "Lỗi hệ thống", "..."),
                new HttpHeaders(), INTERNAL_SERVER_ERROR, request);
    }

    @Override   // điểm hội tụ: gắn traceId SAU super (exception chuẩn của Spring có body == null ở đây)
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> r = super.handleExceptionInternal(ex, body, headers, status, request);
        if (r != null && r.getBody() instanceof ProblemDetail pd) pd.setProperty("traceId", traceIdOf(request));
        return r;
    }
}

// Versioning: một mô hình nội bộ, hai hợp đồng
public record OrderV1(String id, String customerId, long amount, OrderStatus status) {
    static OrderV1 from(Order o) {
        if (!"VND".equals(o.total().currency())) throw new NotRepresentableException(o.id(), "1", "/v2/orders/" + o.id());
        return new OrderV1(o.id(), o.customerId(), o.total().amount(), o.status());
    }
}
public record OrderV2(String id, String customerId, Money total, List<OrderLine> lines, OrderStatus status) { … }
```

### 4.3 Legacy corner (Java 7 / JBoss)

- **JAX-RS (RESTEasy trên JBoss AS 7 / EAP 6)** không có `@ControllerAdvice`; tương đương là `@Provider class XxxMapper implements ExceptionMapper<XxxException>` trả `Response.status(422).type("application/problem+json").entity(map)`. Viết một mapper cho `Throwable` làm lưới an toàn và một mapper cho từng exception nghiệp vụ — JAX-RS cũng chọn mapper có kiểu **gần nhất**.
- **Bean Validation trên JBoss AS 7.1 / EAP 6 là 1.0** (Hibernate Validator 4.x, namespace `javax.validation`): không có method validation chuẩn (từ 1.1) và không có container element constraint `List<@Valid X>` (từ 2.0) — dùng `@Valid List<X>` (cascade cả list). Lỗi validation của RESTEasy ra `ResteasyViolationException` → viết `ExceptionMapper` cho nó để ra cùng định dạng.
- Java 7 không có record: DTO version là class bất biến (final field, constructor, getter). Jackson 1.x (`org.codehaus.jackson`) trên hệ cũ: tolerant reader = `@JsonIgnoreProperties(ignoreUnknown = true)` trên DTO, hoặc `DeserializationConfig.Feature.FAIL_ON_UNKNOWN_PROPERTIES` = false.
- Hệ SOAP: WSDL chính là contract-first. Quy tắc tương thích giống hệt: thêm phần tử tùy chọn (`minOccurs="0"`) an toàn; thêm phần tử bắt buộc là breaking; lỗi đi qua `SOAP Fault` với `faultcode` ổn định (tương đương `type`).
- Không đổi được API cũ → đặt façade mới ở trước, chuẩn hoá lỗi ở façade ([CQ-05](../../code-quality/05-seams-strangler/README.md)).

---

## 5. Quan sát & đo đạc

Output thật từ lab (đầy đủ ở [lab/README.md](./lab/README.md#4-kết-quả-của-bạn)):

```text
mvn -B verify → Tests run: 27, Failures: 0

POST /v2/orders (5 trường sai) → 400 application/problem+json
{"type":"https://api.example.com/problems/validation-error","title":"Dữ liệu không hợp lệ","status":400,
 "detail":"5 lỗi dữ liệu — xem 'errors'","instance":"/v2/orders",
 "errors":[{"pointer":"#/couponCode","code":"Pattern","detail":"couponCode gồm 4–12 ký tự A-Z, 0-9"},
           {"pointer":"#/customerId","code":"NotBlank",…}, … 3 lỗi nữa ở #/lines/…],
 "traceId":"104bdeb7-e438-4176-b91b-6e0d329c6a73"}

POST /v2/orders sku=CRASH, X-Request-Id: req-12345678 → 500
{"type":"…/internal-error","title":"Lỗi hệ thống","status":500,"detail":"Đã có lỗi không mong đợi. …",
 "instance":"/v2/orders","traceId":"req-12345678"}     ← "jdbc:postgresql://10.0.3.7…" chỉ nằm trong log

contract → proposals/breaking.yaml : 8 BREAKING, 1 WARNING (exit 1)
contract → proposals/additive.yaml : 0 BREAKING, 0 WARNING (exit 0)
```

| Câu hỏi vận hành | Metric / cách xem |
| :--- | :--- |
| Lỗi nào client gặp nhiều nhất? | đếm response theo `type` (tag metric bằng `type`, **không** bằng `detail` — cardinality) |
| Client có đang dùng API sai? | tỉ lệ `validation-error` theo client id / app version; `errors[].code` phổ biến nhất |
| Còn ai dùng v1? | request theo version × client (log có `X-Request-Id`, path/`API-Version`, User-Agent) — điều kiện để Sunset |
| 500 có tương quan với bản phát hành? | số `internal-error` theo phút + `traceId` → log có stack trace ([OBS-05](../../../02-devops-and-cloud/observability-sre/05-structured-logging-loki/README.md)) |
| Có lộ thông tin không? | test tự động assert body 4xx/5xx không chứa tên package, `jdbc:`, `Exception` (như `ErrorModelTest`) |

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Problem Details (RFC 9457) | chuẩn, tooling hiểu (`ProblemDetail` trong Spring, client generator) | phải thiết kế danh mục `type` và giữ ổn định | API HTTP mới |
| Định dạng lỗi riêng | khớp hệ có sẵn | client phải học định dạng riêng | đã có định dạng nhất quán toàn công ty |
| `FAIL_ON_UNKNOWN_PROPERTIES` bật (server) | bắt lỗi gõ trường | client mới gửi trường mới → server cũ từ chối | request tài chính quan trọng, client do mình kiểm soát |
| URI versioning | rõ ràng, route/cache dễ | nhân đôi URL | API công khai, đối tác |
| Header versioning | URI ổn định | vô hình, cần `Vary`, cần mặc định | API nội bộ, client SDK do mình phát hành |
| Không version, chỉ additive | không có chi phí chạy song song nhiều bản | cần kỷ luật + contract test | service nội bộ |
| Contract-first | thiết kế trước, song song frontend/backend, review hợp đồng | thêm bước, phải kiểm tra code khớp contract | API công khai, nhiều đội tích hợp |
| Code-first | nhanh | hợp đồng là "tác dụng phụ" của refactor | prototype, API nội bộ một client |

**Không cần làm đầy đủ** khi: API nội bộ có đúng một client do chính đội mình deploy cùng lúc (monorepo, deploy nguyên khối) — thay đổi đồng bộ cả hai bên rẻ hơn duy trì hai phiên bản. Nhưng error model nhất quán và không lộ nội bộ thì **luôn** cần.

---

## 7. Cạm bẫy production

1. **Lỗi trả 200 / mỗi endpoint một định dạng lỗi** — client parse chuỗi, monitoring mù → một advice duy nhất, Problem Details cho mọi đường kể cả filter/Security/gateway.
2. **Lộ nội bộ qua lỗi** — stack trace, `e.getMessage()` của Jackson/JDBC (tên class, SQL, host) → `detail` tự viết; chi tiết vào log theo `traceId`; test assert body không chứa `jdbc:`/tên package.
3. **Thêm giá trị enum ở response** làm crash app cũ → tài liệu hoá "enum mở", client có `UNKNOWN`; với client đã phát hành không có fallback: chiếu giá trị mới về giá trị cũ gần nhất cho các phiên bản đó.
4. **Đổi tên/đổi đơn vị trường "cho đẹp"** — tolerant client đọc `0`/`null` âm thầm → expand–contract, đo trước khi xóa.
5. **Siết validation trong bản vá** (`maxLength` 255 → 100) — dữ liệu client đã lưu không gửi lại được → coi là breaking; nới thì an toàn.
6. **Header versioning thiếu `Vary`** — CDN trả biểu diễn v1 cho client v2 → `Vary: API-Version`, hoặc dùng URI version.
7. **Tắt v1 theo lịch mà không đo** — đối tác lớn chưa chuyển → metric theo version × client, brownout trước khi Sunset.
8. **Message validation phụ thuộc Locale máy chủ** — hai pod khác cấu hình trả message khác nhau, test flaky → message tường minh hoặc `MessageSource` theo `Accept-Language`; client dựa vào `code`.
9. **Quên `@Valid` cho phần tử lồng** — `List<OrderLine>` không `@Valid` → constraint bên trong không chạy, dữ liệu bẩn lọt vào DB.

---

## 8. Liên hệ thực tế công việc

- Gọi 5 lỗi khác nhau vào API của bạn (JSON hỏng, thiếu trường, sai kiểu, route lạ, method sai) và một lỗi 500: có bao nhiêu định dạng body khác nhau? Có cái nào lộ tên class/SQL không?
- Mở code app mobile/web đang gọi API: họ phân biệt lỗi bằng gì — status, `code`, hay `message.contains(...)`?
- Tìm enum trong response API (trạng thái đơn, loại giao dịch). Client có xử lý giá trị lạ không? Lần thêm giá trị gần nhất có ai kiểm tra?
- API có version không? Nếu có v1 + v2: bạn có biết hôm nay bao nhiêu request còn gọi v1, từ client nào?
- Với API đối tác bạn gọi (ngân hàng, vận chuyển): họ công bố thay đổi thế nào? Code của bạn có phải là tolerant reader không (`FAIL_ON_UNKNOWN_PROPERTIES`)?

---

## 9. Self-check — Explain-back

1. Liệt kê những gì một error response cần để client xử lý tự động, và chỉ ra trường nào trong Problem Details đáp ứng từng nhu cầu. Vì sao client không được rẽ nhánh theo `detail`?
2. Kể bốn cửa vào của lỗi validation trong Spring MVC và cách mỗi cái cho ra vị trí lỗi (pointer/tham số). Vì sao `@Positive` trong `OrderLine` có thể không bao giờ chạy?
3. Định nghĩa breaking change. Giải thích quy tắc "request chỉ được nới, response chỉ được thêm" bằng ba ví dụ, và vì sao "thêm giá trị enum" là trường hợp đặc biệt.
4. Vì sao tolerant reader vừa giúp vừa hại? Dùng kết quả `amount = 0` trong lab để giải thích.
5. So sánh URI và header versioning (ít nhất 4 tiêu chí). Khi một đơn USD được đọc qua v1, lab trả gì và vì sao không trả `amount: 1999`?

---

## 10. Cheatsheet 1 trang

- **Problem Details (RFC 9457):** `application/problem+json`; `type` (URI ổn định — client rẽ nhánh theo đây), `title` (theo type), `status`, `detail` (cho người), `instance`; extension: `errors[] {pointer "#/a/0/b" | parameter, code, detail}`, `traceId`, dữ liệu nghiệp vụ. Không stack trace, không `e.getMessage()` của thư viện, không `rejectedValue`.
- **Status:** 400 schema/kiểu · 422 quy tắc nghiệp vụ · 404 · 405 + `Allow` · 406 không biểu diễn được · 409 xung đột trạng thái · 429/503 + `Retry-After` · 500 chỉ `traceId`.
- **Spring:** `@RestControllerAdvice extends ResponseEntityExceptionHandler`; override `handleMethodArgumentNotValid`, `handleHandlerMethodValidationException`, `handleHttpMessageNotReadable`, `handleExceptionInternal` (traceId *sau* `super`); `@ExceptionHandler(Exception.class)` làm lưới an toàn. Filter/Security không qua advice.
- **Validation:** `@Valid @RequestBody`; `List<@Valid X>`; constraint trên `@RequestParam` (Spring 6.1+ tự kiểm tra); class-level cho liên trường; báo tất cả lỗi; message tường minh hoặc i18n, client dùng `code`.
- **Breaking:** request — thêm required, siết ràng buộc, bỏ enum, đổi kiểu. Response — xóa/đổi tên, đổi kiểu/đơn vị, "luôn có" → có thể vắng; thêm enum = ⚠️. Đổi `type`/status/mặc định cũng là breaking.
- **Tránh:** additive → thiết kế tiến hóa được (Money, `{items}`, enum mở) → expand–contract có đo → version mới → Deprecation (RFC 9745) + Sunset (RFC 8594) + `Link rel="successor-version"` + metric theo client + brownout.
- **Versioning:** major only; một mô hình nội bộ, chiếu ra từng version; URI cho public, header cần `Vary` + mặc định + 400 cho version lạ; dữ liệu không biểu diễn được → lỗi rõ ràng, không số sai.
- **Contract-first:** OpenAPI là nguồn sự thật → lint → breaking diff với main (oasdiff/detector) → conformance code ↔ contract → sinh stub/client. Doc sinh từ code là bằng chứng, không phải hợp đồng.

---

## 11. Tài liệu tham khảo

- [RFC 9457 — Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457) (thay RFC 7807): §3 thành viên chuẩn và ví dụ `errors`/`pointer`, §5 Security Considerations.
- [RFC 9110 — HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110) §15.5.21 (422 Unprocessable Content), §15.5.7 (406), §12.5.5 (`Vary`).
- [RFC 6901 — JSON Pointer](https://www.rfc-editor.org/rfc/rfc6901) (dạng URI fragment `#/a/0/b`, §6).
- [RFC 8594 — The Sunset HTTP Header Field](https://www.rfc-editor.org/rfc/rfc8594), [RFC 9745 — The Deprecation HTTP Response Header Field](https://www.rfc-editor.org/rfc/rfc9745), [RFC 5829 — Link Relation Types for Simple Version Navigation](https://www.rfc-editor.org/rfc/rfc5829) (`successor-version`).
- Spring Framework Reference — [Error Responses (`ProblemDetail`, `ErrorResponse`, `ResponseEntityExceptionHandler`)](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html), [Validation & method validation](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-validation.html), [Exceptions / `HandlerExceptionResolver`](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-servlet/exceptionhandlers.html); mục *API Versioning* trong reference của Spring Framework 7.
- [Jakarta Bean Validation 3.0 specification](https://jakarta.ee/specifications/bean-validation/3.0/) (container element constraints, class-level constraints).
- [Microsoft REST API Guidelines](https://github.com/microsoft/api-guidelines) — Azure guidelines: error response (`code`, `x-ms-error-code`), versioning bằng `api-version`, breaking changes.
- Michael Nygard — *Release It!* (2nd ed.), chương *Handling Versions* (ứng xử với client cũ/mới, Postel's law, kiểm thử tương thích).
- Martin Fowler — [TolerantReader](https://martinfowler.com/bliki/TolerantReader.html), Danilo Sato — [ParallelChange](https://martinfowler.com/bliki/ParallelChange.html); [Hyrum's Law](https://www.hyrumslaw.com/).
- Stripe — [APIs as infrastructure: future-proofing Stripe with versioning](https://stripe.com/blog/api-versioning).
- Google — [AIP-193 Errors](https://google.aip.dev/193), [AIP-180 Backwards compatibility](https://google.aip.dev/180).
- [OpenAPI Specification](https://spec.openapis.org/oas/latest.html), [springdoc-openapi](https://springdoc.org/), [oasdiff](https://github.com/oasdiff/oasdiff), [OpenAPI Generator](https://openapi-generator.tech/), [Pact](https://docs.pact.io/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
