# ARCH-05 · Lab — Problem Details, validation theo field, versioning và contract OpenAPI

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt*:
> (1) mọi loại lỗi — validation 5 trường, sai kiểu JSON, tham số query, quy tắc nghiệp vụ, 404 route lạ, 405, 503, bug 500 — ra **cùng một** định dạng `application/problem+json`, có `type` ổn định, `pointer` + `code` theo trường, `traceId`, và **không lộ** chuỗi JDBC/tên class;
> (2) cùng một đơn hàng qua hai hợp đồng `/v1` và `/v2`, header `Deprecation`/`Sunset`, header versioning có `Vary`, và v1 **từ chối** đơn USD thay vì trả số sai;
> (3) phía client: thêm trường làm vỡ client nghiêm ngặt, thêm enum làm vỡ client không có `UNKNOWN`, đổi tên trường làm client dễ tính đọc ra `amount = 0` âm thầm;
> (4) contract-first: detector bắt 6/6 thay đổi "trông vô hại" (8 BREAKING + 1 WARNING), đề xuất additive ra 0, và code được kiểm tra là khớp contract.
> **Thời lượng:** ~75 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| curl | bất kỳ | `curl --version` |

> Spring Boot 3.5.4 (`starter-web`, `starter-validation`), springdoc-openapi 2.8.9 (sinh `/v3/api-docs`), jackson-dataformat-yaml (đọc contract). Lưu trữ in-memory — không cần DB/Docker. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001` (PowerShell: thêm `[Console]::OutputEncoding=[Text.Encoding]::UTF8`).
> Nếu `mvn` báo `release version 21 not supported`, `JAVA_HOME` đang trỏ JDK cũ: đặt `JAVA_HOME` về JDK 21.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml
├── contract/
│   └── orders-api.yaml                 # CONTRACT viết tay — nguồn sự thật (OpenAPI 3.0.3)
├── src/main/java/lab/architecture/errors/
│   ├── ErrorsApiApplication.java
│   ├── Order.java, Money.java, OrderLine.java, OrderStatus.java   # mô hình nội bộ (canonical)
│   ├── CreateOrderRequest.java         # Bean Validation: @NotBlank, @Size, List<@Valid OrderLine>, @Pattern
│   ├── OrderV1.java, OrderV2.java      # hai hợp đồng, chiếu từ Order
│   ├── OrdersApi.java                  # phiên bản hỗ trợ, ngày Deprecation/Sunset
│   ├── OrderService.java               # sinh từng loại lỗi: not found, hết hàng, dependency chết, bug (sku CRASH)
│   ├── DomainExceptions.java, UnsupportedApiVersionException.java  # exception KHÔNG biết HTTP
│   ├── ProblemTypes.java               # danh mục "type" — một phần của hợp đồng
│   ├── RequestIdFilter.java            # X-Request-Id → MDC, header, traceId trong body lỗi
│   ├── GlobalExceptionHandler.java     # ★ một chỗ map exception → Problem Details
│   ├── OrdersV1Controller.java         # /v1/orders — deprecated, header Deprecation/Sunset/Link
│   ├── OrdersV2Controller.java         # /v2/orders — validation tham số query (@Min/@Max)
│   ├── HeaderVersionedOrdersController.java  # /orders/{id} + header API-Version, Vary
│   └── contract/
│       ├── BreakingChangeDetector.java # so 2 OpenAPI theo hướng request/response
│       └── BreakingChangeCheck.java    # CLI cho CI: có BREAKING → exit 1
├── src/test/java/lab/architecture/errors/
│   ├── ErrorModelTest.java             # 10 test: mỗi loại lỗi một test
│   ├── VersioningTest.java             # 5 test
│   ├── TolerantReaderTest.java         # 4 test: góc nhìn client
│   └── ContractTest.java               # 4 test: conformance + breaking/additive
├── src/test/resources/proposals/
│   ├── additive.yaml                   # đề xuất chỉ có thay đổi tương thích
│   └── breaking.yaml                   # đề xuất có 6 thay đổi đánh số (1)…(6)
└── solutions/lab/architecture/errors/solutions/
    └── DeliveryWindowSolutionTest.java # lời giải E6: validation liên trường
```

## 2. Chạy

```bash
mvn -B verify                         # 27 test (~15 giây)
mvn -B -q exec:java                   # detector: contract → proposals/breaking.yaml (exit 1)
mvn -B -q exec:java -Dexec.args="contract/orders-api.yaml src/test/resources/proposals/additive.yaml"   # exit 0
mvn -B -q spring-boot:run             # API thật ở http://localhost:8080 (Ctrl+C để dừng)
```

## 3. Các bước thí nghiệm

### Bước 1 — Một định dạng cho mọi lỗi
- Đọc `GlobalExceptionHandler`. **Dự đoán** trước khi chạy: body `POST /v2/orders` với `customerId: ""`, `lines[0].quantity: 0`, `lines[1] = {sku: "", quantity: 500}`, `couponCode: "sale!"` có bao nhiêu phần tử `errors`? Những `pointer` nào?
- Chạy API rồi gọi:

```bash
B=localhost:8080
curl -i -X POST $B/v2/orders -H "Content-Type: application/json" \
  -d '{"customerId":"","lines":[{"sku":"SKU-1","quantity":0},{"sku":"","quantity":500}],"couponCode":"sale!"}'
curl -X POST $B/v2/orders -H "Content-Type: application/json" -d '{"customerId":"c-1","lines":[{"sku":"SKU-1","quantity":"two"}]}'
curl -X POST $B/v2/orders -H "Content-Type: application/json" -d '{"customerId":"c-1",'          # JSON hỏng
curl "$B/v2/orders?limit=500"                                                                       # tham số query
curl -X POST $B/v2/orders -H "Content-Type: application/json" -d '{"customerId":"c-1","lines":[{"sku":"SKU-2","quantity":5}]}'
curl $B/v3/orderz                                                                                   # route lạ
curl -i -X DELETE $B/v2/orders/ord_000001                                                           # 405
curl -i -X POST $B/v2/orders -H "X-Request-Id: req-12345678" -H "Content-Type: application/json" \
  -d '{"customerId":"c-1","lines":[{"sku":"CRASH","quantity":1}]}'                                  # bug → 500
```

- Với lệnh cuối: so body response với **log của server** (cùng `traceId`). Cái gì nằm trong log mà không nằm trong body?

### Bước 2 — Versioning
```bash
curl -i -X POST $B/v2/orders -H "Content-Type: application/json" -d '{"customerId":"c-1","lines":[{"sku":"SKU-1","quantity":2}]}'
curl -i $B/v1/orders/ord_000001                      # để ý Deprecation, Sunset, Link
curl -i $B/orders/ord_000001                         # không header → v1? v2?
curl -i -H "API-Version: 2" $B/orders/ord_000001     # để ý Vary
curl -H "API-Version: 9" $B/orders/ord_000001
curl $B/v1/orders/ord_usd_000                        # đơn USD có sẵn — v1 biểu diễn được không?
```
- **Dự đoán** trước lệnh cuối: v1 nên trả gì cho một đơn 19,99 USD? Vì sao `"amount": 1999` là câu trả lời tệ nhất?

### Bước 3 — Góc nhìn client: tolerant reader
- Đọc `TolerantReaderTest`. **Dự đoán** cho từng ô của bảng ở mục 4 trước khi chạy `mvn -B test -Dtest=TolerantReaderTest`.

### Bước 4 — Contract-first
- Đọc `contract/orders-api.yaml`, rồi `diff` nó với hai file trong `proposals/`. **Dự đoán** thay đổi nào trong `breaking.yaml` là BREAKING, cái nào chỉ là WARNING.
- Chạy `mvn -B -q exec:java` (cả hai đề xuất), đối chiếu với dự đoán.
- Mở `http://localhost:8080/v3/api-docs` (tài liệu springdoc sinh từ code) và so với contract: phiên bản OpenAPI, content type, `minLength` của `customerId`. Rồi đọc `ContractTest.implementationConformsToTheContract`.

## 4. Kết quả của bạn

| Kịch bản | Status | `type` | Ghi chú |
| :--- | :---: | :--- | :--- |
| 5 trường sai | | | số `errors`: |
| `quantity: "two"` | | | pointer: |
| JSON hỏng | | | |
| `?limit=500` | | | `parameter`: |
| hết hàng | | | extension: |
| route lạ | | | có `traceId`? |
| `CRASH` | | | body có lộ gì? |
| v1 đọc đơn USD | | | |

| Payload | Client nghiêm ngặt | Client dễ tính |
| :--- | :--- | :--- |
| thêm `createdAt` | | |
| `status: ON_HOLD` | | |
| `amount` → `total.amount` | | |

> Số tham khảo của người soạn (JDK 21.0.10, Spring Boot 3.5.4, springdoc 2.8.9, Windows 11):
>
> ```text
> mvn -B verify → Tests run: 27, Failures: 0, Errors: 0
>   ContractTest 4 · ErrorModelTest 10 · TolerantReaderTest 4 · VersioningTest 5 · DeliveryWindowSolutionTest 4
>
> 5 trường sai   → 400 validation-error, 5 errors: #/couponCode Pattern, #/customerId NotBlank,
>                  #/lines/0/quantity Positive, #/lines/1/quantity Max, #/lines/1/sku NotBlank
> "two"          → 400 validation-error, 1 error: #/lines/0/quantity InvalidFormat "giá trị sai kiểu, cần số nguyên"
> ?limit=500     → 400 validation-error, {"parameter":"limit","code":"Max","detail":"limit tối đa 100"}
> hết hàng       → 422 insufficient-stock, "sku":"SKU-2","requested":5,"available":3
> route lạ       → 404 about:blank, "detail":"No static resource v3/orderz.", có traceId
> CRASH          → 500 internal-error, "traceId":"req-12345678" (header X-Request-Id cùng giá trị); không có jdbc:/IP/tên class
> GET /v1/...    → 200 Deprecation: @1764547200 · Sunset: Wed, 30 Jun 2027 23:59:59 GMT · Link: </v2/orders>; rel="successor-version"
>                  {"id":"ord_000001","customerId":"c-1","amount":240000,"status":"PLACED"}
> API-Version: 2 → 200 Vary: API-Version, {"total":{"amount":240000,"currency":"VND"},"lines":[…],…}
> API-Version: 9 → 400 unsupported-api-version, "supportedVersions":["1","2"]
> v1 đơn USD     → 406 not-representable-in-version, "successor":"/v2/orders/ord_usd_000"
>
> Tolerant reader: thêm trường → strict ❌ UnrecognizedPropertyException / tolerant ✅
>                  ON_HOLD     → enum đóng ❌ InvalidFormatException / có @JsonEnumDefaultValue ✅ UNKNOWN
>                  đổi tên     → tolerant: amount = 0 (không exception) · Long: null · FAIL_ON_MISSING_CREATOR_PROPERTIES: exception
>
> == contract/orders-api.yaml → proposals/breaking.yaml
>   BREAKING GET /v1/orders/{id} — operation bị xóa
>   BREAKING POST /v1/orders request.channel — thêm trường bắt buộc vào request
>   BREAKING POST /v1/orders 201.amount — đổi kiểu integer → object
>   WARNING  POST /v1/orders 201.status — thêm giá trị enum ON_HOLD — client đọc enum nghiêm ngặt sẽ lỗi
>   BREAKING GET /v2/orders/{id} 200.status — trường bị xóa khỏi response
>   BREAKING GET /v2/orders param limit — siết maximum 100 → 50
>   BREAKING GET /v2/orders 200.items[].status — trường bị xóa khỏi response
>   BREAKING POST /v2/orders request.channel — thêm trường bắt buộc vào request
>   BREAKING POST /v2/orders 201.status — trường bị xóa khỏi response
> == 8 BREAKING, 1 WARNING   (exit code 1)
> == contract/orders-api.yaml → proposals/additive.yaml
> == 0 BREAKING, 0 WARNING   (exit code 0)
> ```

## 5. Giải thích kết quả

- **Một định dạng:** `GlobalExceptionHandler` kế thừa `ResponseEntityExceptionHandler`, nên exception của *chính Spring* (route lạ → `NoResourceFoundException`, 405, 415) cũng ra `ProblemDetail`. Mọi đường đều qua `handleExceptionInternal` → `traceId` được thêm ở một chỗ.
- **traceId cho 404 route lạ:** exception chuẩn của Spring đi vào `handleExceptionInternal` với `body = null`; `super` mới dựng `ProblemDetail`. Phiên bản đầu của lab thêm `traceId` *trước* `super` → test 404 đỏ. Bản đúng thêm *sau*.
- **5 lỗi trong một response:** Bean Validation kiểm tra hết rồi mới ném `MethodArgumentNotValidException` với toàn bộ `BindingResult`. `lines[1].sku` thành `#/lines/1/sku` (JSON Pointer dạng fragment, RFC 6901). Constraint trong `OrderLine` chạy được là nhờ `List<@Valid OrderLine>`.
- **Sai kiểu vẫn chỉ đúng trường:** `HttpMessageNotReadableException` bọc `InvalidFormatException` của Jackson, có `getPath()` → pointer. Message gốc của Jackson (`Cannot deserialize value of type int…lab.architecture.errors.OrderLine…`) bị thay bằng câu tự viết.
- **`?limit=500`:** constraint đặt thẳng trên `@RequestParam` → built-in method validation (Spring 6.1+) → `HandlerMethodValidationException`; lỗi gắn với `parameter`, không có `pointer`.
- **500 không lộ gì:** exception gốc chứa `jdbc:postgresql://10.0.3.7:5432/pricing user=pricing_rw` — chỉ vào log (kèm `traceId` qua MDC). Client nhận `traceId` = `X-Request-Id` nó đã gửi → nối được log của cả chuỗi gateway → service.
- **v1 và v2:** cùng `Order` nội bộ, hai hàm chiếu. Đơn USD không có cách biểu diễn đúng trong v1 → `406` kèm `successor`; trả `1999` sẽ khiến client v1 hiểu là 1.999 VND.
- **Header versioning:** không header → v1 (client cũ vẫn chạy). `Vary: API-Version` báo cho cache rằng cùng URL có nhiều biểu diễn.
- **Tolerant reader:** server không quyết định được client đọc thế nào. Thêm trường chỉ "an toàn" với client dễ tính; nhưng chính client dễ tính lại đọc `amount = 0` khi trường bị đổi tên — breaking change trở nên **im lặng**.
- **Detector:** đi từng operation của contract cũ, giải `$ref`, so schema theo hướng. Request: thêm `required` (`channel`), siết `maximum` → BREAKING. Response: xóa `status` (đổi tên thành `state`), đổi kiểu `amount` → BREAKING; thêm `ON_HOLD` → WARNING. Thay đổi (6) chỉ báo một lần vì (2) đã xóa `status` khỏi `OrderV2` và (5) đã xóa `GET /v1/orders/{id}`.
- **Conformance:** lần chạy đầu check này báo 9 lệch giữa contract và code (`minLength: 1` cho `@NotBlank`, `minItems: 1` cho `@NotEmpty`, `quantity` không được đánh dấu "luôn có"). Đó là lý do contract viết tay vẫn phải được kiểm tra bằng máy.

## 6. Biến thể để tự khám phá

- Bỏ `@Valid` trong `List<@Valid OrderLine>` rồi gửi `quantity: 0`: status gì? Đơn có được tạo không?
- Thêm `spring.jackson.deserialization.fail-on-unknown-properties=true` vào `application.properties`, gửi thêm trường `"note":"x"`: lỗi gì, pointer gì? Đó có phải hành vi bạn muốn cho client mới gọi server cũ?
- Chạy với `-Duser.language=en` và bỏ `message = "…"` ở một constraint: message trả về đổi thế nào? Test nào vẫn xanh, vì sao?
- Xóa `Vary` trong `HeaderVersionedOrdersController` — test nào đỏ? Mô tả sự cố CDN sẽ xảy ra.
- Thêm một rule cho detector: response từ `nullable: false` (hoặc không khai báo) chuyển sang `nullable: true` là BREAKING (bài E7).
- Thêm `createdAt` vào `OrderV2` (và contract) theo cách additive: `ContractTest` có còn xanh không? Chạy detector giữa contract cũ và mới.

## 7. Dọn dẹp

```bash
mvn -q clean
```
