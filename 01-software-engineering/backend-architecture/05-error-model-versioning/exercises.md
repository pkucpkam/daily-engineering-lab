# ARCH-05 · Bài tập — Error model, validation & versioning

> Làm theo thứ tự. **Đừng mở [`solutions.md`](./solutions.md) trước khi tự làm xong.**
> Mỗi bài ghi rõ: Mục tiêu · Đầu vào · Yêu cầu · Tiêu chí đạt.

---

## Level 1 — Hiểu khái niệm

### E1. Mổ xẻ ba error response
- **Mục tiêu:** nhận ra một error response thiếu gì để client xử lý.
- **Đầu vào:** ba response từ ba endpoint của cùng một hệ thống:
  ```text
  (A) POST /api/transfer
  HTTP/1.1 200 OK
  {"success": false, "errorCode": "E1023", "message": "Số dư không đủ"}

  (B) POST /api/customers
  HTTP/1.1 400 Bad Request
  {"timestamp": "2026-12-20T09:12:44.120+00:00", "status": 400, "error": "Bad Request", "path": "/api/customers"}

  (C) GET /api/customers/77/statements?from=2026-13-01
  HTTP/1.1 500 Internal Server Error
  {"error": "java.time.format.DateTimeParseException: Text '2026-13-01' could not be parsed: Invalid value for MonthOfYear (valid values 1 - 12): 13\n\tat java.base/java.time.format.DateTimeFormatter.createError(...)\n\tat com.bank.core.statement.StatementService.load(StatementService.java:88)\n ..."}
  ```
- **Yêu cầu:** với mỗi response, liệt kê mọi vấn đề (status, khả năng rẽ nhánh, vị trí lỗi, bảo mật, khả năng retry, khả năng tra log). Viết lại cả ba theo RFC 9457 (status, header, body).
- **Tiêu chí đạt:** (A) chỉ ra hậu quả với monitoring/retry; (B) chỉ ra thiếu thông tin theo trường; (C) phân loại lại đúng nhóm status (đây là lỗi của ai?) và chỉ ra ít nhất 2 thông tin bị lộ.

### E2. Breaking hay không?
- **Mục tiêu:** áp dụng quy tắc theo hướng dữ liệu.
- **Đầu vào:** 12 thay đổi trên API `orders` đang có app mobile, web và 3 đối tác dùng:
  1. Thêm trường `estimatedDelivery` (tùy chọn) vào response `GET /orders/{id}`.
  2. Thêm trường `channel` **bắt buộc** vào request `POST /orders`.
  3. Thêm trường `giftMessage` **tùy chọn** vào request `POST /orders`.
  4. Đổi `customerName` thành `customer.name` trong response.
  5. Đổi `amount` từ đơn vị **đồng** sang **xu** (×100), cùng tên, cùng kiểu.
  6. Tăng `maxLength` của `note` từ 200 lên 500.
  7. Giảm `maxLength` của `note` từ 500 xuống 200.
  8. Thêm trạng thái `ON_HOLD` vào enum `status` trong response.
  9. Bỏ giá trị `COD` khỏi enum `paymentMethod` trong request.
  10. Đổi status code của `POST /orders` thành công từ `200` thành `201`.
  11. Đổi `type` lỗi `…/out-of-stock` thành `…/insufficient-stock`.
  12. Đổi page size mặc định của `GET /orders` từ 20 thành 50.
- **Yêu cầu:** phân loại từng thay đổi: **An toàn** / **An toàn nếu client là tolerant reader** / **Breaking**. Với mỗi cái breaking, đề xuất cách đạt cùng mục tiêu mà không phá vỡ.
- **Tiêu chí đạt:** ≥ 11/12 đúng; chỉ ra (5) và (12) là breaking dù schema không đổi.

### E3. Status code và `type` cho lỗi validation
- **Mục tiêu:** chọn status nhất quán; phân biệt tầng validation.
- **Đầu vào:** API đăng ký tài khoản `POST /accounts` (body: `email`, `password`, `birthDate`, `referralCode`):
  1. Body không phải JSON (`email=a@b.c&password=…`) với `Content-Type: application/json`.
  2. `Content-Type: text/plain`.
  3. Thiếu `email`.
  4. `birthDate: "20/12/2000"` (định dạng sai).
  5. `password` 5 ký tự (tối thiểu 8).
  6. `birthDate` cho thấy người dùng 12 tuổi (quy định ≥ 16).
  7. `email` đã có tài khoản.
  8. `referralCode` không tồn tại.
  9. Gửi `API-Version: 7` (chỉ hỗ trợ 1, 2).
  10. Gửi quá 5 lần/phút từ một IP.
- **Yêu cầu:** status + `type` (đặt tên ngắn) + có `errors[]` không, `pointer` gì. Với (7), cân nhắc rủi ro **user enumeration** (dò email đã đăng ký).
- **Tiêu chí đạt:** ≥ 9/10; tách được lỗi schema (400) với lỗi phụ thuộc trạng thái (422/409); (7) có lập luận bảo mật.

### E4. Chọn chiến lược versioning
- **Mục tiêu:** chọn theo bối cảnh, không theo sở thích.
- **Đầu vào:** bốn API:
  - (a) API công khai cho ~200 đối tác thương mại điện tử, tích hợp một lần rồi ít khi sửa.
  - (b) Backend riêng của app mobile công ty; 30% người dùng không cập nhật app trong 6 tháng.
  - (c) Service `inventory` nội bộ, có 3 service khác gọi, cùng một đội sở hữu cả 4, deploy độc lập.
  - (d) API danh mục sản phẩm, response được cache ở CDN 5 phút.
- **Yêu cầu:** với mỗi API: chiến lược (URI / header / media type / query / không version + additive), cách công bố deprecation, cách biết khi nào được tắt phiên bản cũ.
- **Tiêu chí đạt:** lập luận theo client (ai kiểm soát client, cập nhật được không, cache); (d) nhắc tới `Vary` hoặc lý do tránh header.

---

## Level 2 — Áp dụng

### E5. Chạy lab
- **Mục tiêu:** thấy cả bốn phần của lab hoạt động.
- **Đầu vào:** [lab/](./lab/README.md) bước 1–4.
- **Yêu cầu:**
  1. Điền hai bảng ở mục 4 của lab README (dự đoán trước, rồi chạy).
  2. Với request `CRASH`: chép dòng log server có cùng `traceId`. Liệt kê những gì có trong log nhưng không có trong body.
  3. Giải thích vì sao `TolerantReaderTest.renamingAField_…` là kịch bản nguy hiểm nhất trong bốn test, dù không có exception nào.
  4. Chạy hai lệnh `exec:java`; giải thích vì sao thay đổi (6) `ON_HOLD` chỉ xuất hiện **một** lần trong output dù `OrderStatus` được dùng ở 4 response.
- **Tiêu chí đạt:** hai bảng đầy đủ; (4) giải thích bằng (2) và (5).

### E6. Validation liên trường
- **Mục tiêu:** viết constraint cấp class và đưa lỗi về đúng định dạng chung.
- **Đầu vào:** request đặt lịch giao hàng:
  ```json
  { "deliveryWindow": { "from": "2026-12-20T13:00:00Z", "to": "2026-12-20T15:00:00Z" } }
  ```
  Quy tắc: `to` phải sau `from`; cửa sổ tối đa 4 giờ; `from` phải sau thời điểm hiện tại ít nhất 2 giờ; thiếu `from`/`to` báo lỗi riêng cho trường thiếu.
- **Yêu cầu:** viết `@ValidDeliveryWindow` + `ConstraintValidator`, một controller nhỏ dùng `GlobalExceptionHandler` của lab, và test MockMvc cho: hợp lệ; `to` trước `from`; quá 4 giờ; quá sớm; thiếu `to`. Mỗi nhánh có message riêng. Test không được phụ thuộc giờ chạy.
- **Tiêu chí đạt:** test xanh trong `mvn verify`; lỗi liên trường có `pointer` `#/deliveryWindow` và `code` `ValidDeliveryWindow`; thiếu `to` → `#/deliveryWindow/to` `NotNull` (không bị validator liên trường báo trùng).

### E7. Tiến hóa API theo cách additive — và dạy detector một quy tắc mới
- **Mục tiêu:** làm một thay đổi tương thích trọn vẹn, có máy kiểm tra.
- **Đầu vào:** lab; yêu cầu nghiệp vụ: hiển thị thời điểm tạo đơn trong v2.
- **Yêu cầu:**
  1. Thêm `createdAt` (ISO 8601, UTC) vào `OrderV2` **và** `contract/orders-api.yaml`. `ContractTest` phải xanh. Chạy detector giữa contract trước và sau thay đổi → 0 BREAKING.
  2. Một đồng nghiệp đề xuất: "đánh dấu `customerId` trong `OrderV2` là `nullable: true` vì đơn của khách vãng lai không có customer". Detector hiện tại có bắt được không? Thêm quy tắc: trong **response**, schema chuyển sang chấp nhận `null` (`nullable: true` ở OpenAPI 3.0, hoặc `type` chứa `"null"` ở 3.1) là BREAKING. Viết test.
  3. Đề xuất cách đáp ứng yêu cầu khách vãng lai mà không phá v2.
- **Tiêu chí đạt:** (1) và (2) có test xanh; (3) không làm trường đang "luôn có" thành có thể `null`.

---

## Level 3 — Tình huống thực tế

### E8. Sự cố sau bản phát hành "chỉ thêm"
- **Mục tiêu:** điều tra, giảm thiệt hại và đặt chính sách tương thích.
- **Đầu vào:**
  - **Ticket #4471 (P1), 21/12 10:40:** "App Android 3.2.x crash khi mở *Lịch sử đơn hàng*. Web báo 'Đã có lỗi xảy ra' khi đặt hàng sai số điện thoại, trước đây hiện đúng ô lỗi."
  - Bản phát hành backend `orders-api 5.8.0` lúc 09:30, changelog:
    ```text
    - feat: trạng thái mới ON_HOLD cho đơn nghi ngờ gian lận
    - feat: thêm refundAmount (tùy chọn) vào OrderResponse
    - refactor: chuẩn hoá lỗi theo RFC 9457 (application/problem+json), bỏ định dạng {"code","message","field"} cũ
    ```
  - Crashlytics (Android):
    ```text
    Fatal Exception: com.squareup.moshi.JsonDataException: Expected one of [PLACED, PAID, SHIPPED, CANCELLED] but was ON_HOLD at path $.items[3].status
        at com.shop.app.orders.OrderListViewModel.load(OrderListViewModel.kt:57)
    Crash-free users: 99.6% → 87.9% (app 3.2.x — 41% người dùng)
    ```
  - Code web (React), file `api/handleError.ts`:
    ```typescript
    if (res.status === 400) {
      const body = await res.json();
      if (body.field) { form.setError(body.field, body.message); return; }
    }
    toast("Đã có lỗi xảy ra");
    ```
  - Số liệu: 0,8% đơn hiện có trạng thái `ON_HOLD`; app 3.3 (có xử lý enum lạ) chưa phát hành.
- **Yêu cầu:**
  1. Root cause của từng triệu chứng. Thay đổi nào trong changelog là breaking, theo định nghĩa của bài? Thay đổi nào **không** gây sự cố và vì sao?
  2. Giảm thiệt hại trong **1 giờ** mà không rollback toàn bộ 5.8.0 (đội chống gian lận cần `ON_HOLD`). Nêu cụ thể server làm gì và dựa vào thông tin nào trong request.
  3. Thiết kế lại cách phát hành đổi định dạng lỗi để web không vỡ.
  4. Đề xuất chính sách tương thích cho đội (≤ 10 quy tắc) và những kiểm tra tự động trong CI để sự cố này bị chặn từ PR.
- **Tiêu chí đạt:** (1) chỉ ra cả hai thay đổi breaking và vì sao `refundAmount` an toàn với Moshi mặc định; (2) có cơ chế phân biệt client cũ và không làm sai dữ liệu nghiệp vụ; (4) có ít nhất: tài liệu hoá enum mở, breaking-change check trong CI, định dạng lỗi là một phần của contract, quy trình deprecation có số đo.

---

## 🏆 Challenge (tùy chọn)

- Nâng lab lên Spring Boot 4 / Spring Framework 7 và thay `HeaderVersionedOrdersController` bằng versioning tích hợp (`ApiVersionConfigurer`, `@GetMapping(version = …)`). So sánh: version lạ trả gì, header deprecation được thêm thế nào.
- Thay `BreakingChangeDetector` bằng `oasdiff breaking` trong một GitHub Actions workflow: chạy trên PR, so `contract/orders-api.yaml` của nhánh với `main`, comment kết quả lên PR.
- Đa ngôn ngữ cho lỗi: `MessageSource` + `Accept-Language` (`vi`, `en`), `detail` theo ngôn ngữ, `code` không đổi. Test cho cả hai ngôn ngữ.
- Viết `AuthenticationEntryPoint` + `AccessDeniedHandler` (Spring Security) trả Problem Details có `traceId`, chứng minh 401/403 từ filter cũng cùng định dạng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
