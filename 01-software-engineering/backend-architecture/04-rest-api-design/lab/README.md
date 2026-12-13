# ARCH-04 · Lab — API orders có Idempotency-Key và cursor pagination

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) không có idempotency key, một lần retry tạo **2 đơn, trừ tiền 2 lần**; có key thì phát lại response cũ, **1 lần** trừ tiền; cùng key khác body → **422**; hai request đồng thời cùng key → **201 + 409**; (2) offset pagination **trùng** một đơn khi có đơn mới chen vào, cursor thì không; chi phí offset tăng tuyến tính (22µs → 1.993µs), cursor giữ 6–31µs; (3) PATCH merge-patch, hành động hủy idempotent, ETag/`If-Match` → 412.
> **Thời lượng:** ~60 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| curl | bất kỳ | `curl --version` |

> Spring Boot 3.5.4 (`starter-web` + `starter-validation`), lưu trữ in-memory — không cần DB/Docker. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml
├── src/main/java/lab/architecture/restapi/
│   ├── OrdersApiApplication.java  # @SpringBootApplication
│   ├── ApiConfig.java             # bean OrderStore, PaymentGateway (-Dlab.paymentLatencyMs, mặc định 50), IdempotencyStore
│   ├── Order.java, CreateOrderRequest.java
│   ├── OrderStore.java            # sắp xếp (createdAt desc, id desc); pageByOffset vs pageAfter (keyset)
│   ├── IdempotencyStore.java      # begin (putIfAbsent) / complete / abandon
│   ├── PaymentGateway.java        # đếm số lần trừ tiền
│   ├── OrdersController.java      # POST/GET/PATCH/cancellation, /legacy/orders (offset)
│   └── PaginationDemo.java        # offset vs cursor: trùng dữ liệu + chi phí
├── src/test/java/lab/architecture/restapi/
│   └── OrdersApiTest.java         # 8 test MockMvc
└── solutions/lab/architecture/restapi/solutions/
    └── ETagSolutionTest.java      # E7: 428 / 412 / 200
```

## 2. Chạy

```bash
mvn -B verify                       # 9 test (~10 giây)
mvn -B -q compile exec:java         # PaginationDemo
mvn -B -q spring-boot:run           # API thật ở http://localhost:8080
```

## 3. Các bước thí nghiệm

### Bước 1 — Retry không có và có idempotency key
- Đọc `OrdersController.create`. **Dự đoán** `charges` sau khi gửi cùng body 2 lần không key; 2 lần cùng key.
- Đọc và chạy `withoutKey_…`, `withKey_…`, `sameKeyWithADifferentBodyIsRejected`, `concurrentDuplicateWhileTheFirstIsInFlightGets409`.

### Bước 2 — Gọi API thật bằng curl
```bash
K=$(uuidgen)   # PowerShell: $K = [guid]::NewGuid()
curl -i -X POST localhost:8080/orders -H "Content-Type: application/json" -H "Idempotency-Key: $K" \
     -d '{"customerId":"c-1","amount":250000}'
# lặp lại lệnh trên — để ý header Idempotent-Replayed và id
# đổi amount thành 999000 với cùng K — status?
curl "localhost:8080/orders?limit=1"            # lấy nextCursor
curl "localhost:8080/orders?limit=1&cursor=<nextCursor>"
curl -i -X PATCH localhost:8080/orders/ord_000001 -H "Content-Type: application/merge-patch+json" -d '{"note":"giao sáng"}'
curl -i -X POST localhost:8080/orders/ord_000001/cancellation
```

### Bước 3 — Offset vs cursor
- **Dự đoán** (bài E5.2): 5 đơn, trang 2 phần tử, có đơn mới sau trang 1 → trang 2 của offset chứa gì?
- Chạy `PaginationDemo`, rồi đọc test `offsetPaginationDuplicatesAnItem…`.

### Bước 4 — PATCH, hủy, ETag
- Đọc `mergePatchSetsAndRemovesAField_…`, `cancellationIsIdempotentByOutcome`, rồi `ETagSolutionTest`.

## 4. Kết quả của bạn

| Kịch bản | Status | Số đơn | `charges` |
| :--- | :--- | ---: | ---: |
| không key, gửi 2 lần | | | |
| có key, gửi 2 lần | | | |
| cùng key, body khác | | | |
| 2 request đồng thời cùng key | | | |

> Số tham khảo của người soạn (JDK 21.0.10, Spring Boot 3.5.4, Windows 11):
>
> ```text
> mvn -B verify → Tests run: 9, Failures: 0 (OrdersApiTest 8 + ETagSolutionTest 1)
>
> curl: lần đầu 201 Location: /orders/ord_000001
>       gửi lại 201 Idempotent-Replayed: true, Location: /orders/ord_000001 (body giống hệt)
>       đổi body 422 application/problem+json "Idempotency-Key đã được dùng với nội dung request khác"
>
> == 5 đơn, trang 2 phần tử; giữa trang 1 và 2 có 1 đơn mới
> offset : trang1=[ord_000005, ord_000004]  trang2=[ord_000004, ord_000003]  ← 1 phần tử bị TRÙNG
> cursor : trang1=[ord_000005, ord_000004]  trang2=[ord_000003, ord_000002]  ← không trùng
>
> == Chi phí (limit 20), 200.000 đơn
> offset=      0   offset:     22 µs/trang   cursor:   14 µs/trang
> offset=  1,000   offset:    141 µs/trang   cursor:   31 µs/trang
> offset= 10,000   offset:    310 µs/trang   cursor:    7 µs/trang
> offset=100,000   offset:  1,286 µs/trang   cursor:   19 µs/trang
> offset=190,000   offset:  1,993 µs/trang   cursor:    6 µs/trang
> ```
> (đo thô, không warmup — xem xu hướng.)

## 5. Giải thích kết quả

- **Không key:** server không phân biệt được "retry" và "đơn mới" → `placeOrder` chạy 2 lần → 2 lần `charge`.
- **Có key:** `begin` dùng `putIfAbsent` → chỉ request đầu giành quyền; request sau thấy `DONE` + hash khớp → trả lại `status`/`body`/`Location` đã lưu, không gọi cổng thanh toán.
- **Body khác:** fingerprint SHA-256 của body khác → 422 — key gắn với một nội dung.
- **Đồng thời:** request thứ hai tới khi request đầu còn chờ cổng thanh toán (300ms) → thấy `IN_PROGRESS` → 409.
- **Offset trùng:** đơn mới chen vào vị trí 0 đẩy `ord_000004` từ vị trí 1 xuống vị trí 2 = đầu trang 2. Cursor neo theo `(createdAt, id)` của `ord_000004` nên chỉ lấy đơn cũ hơn nó.
- **Chi phí:** `pageByOffset` duyệt `offset` phần tử rồi bỏ (giống DB với `OFFSET`); `pageAfter` dùng `tailSet` của skip list — tìm vị trí O(log n) như index B-tree.

## 6. Biến thể để tự khám phá

- Ném exception trong `placeOrder` **sau** `payments.charge` (giả lập lỗi khi lưu đơn): `abandon(key)` xóa key → retry trừ tiền lần 2. Sửa thế nào? (gợi ý: truyền key xuống cổng thanh toán; lưu trạng thái sau side effect thay vì xóa.)
- Tạo 3 đơn có cùng `createdAt` (sửa đồng hồ trong `OrderStore`) và bỏ `id` khỏi comparator: cursor còn đúng không?
- Gửi `?limit=100000` — giới hạn 100 có hoạt động? Gửi cursor rác `?cursor=abc` — status gì? Nên là gì (400)? Sửa bằng `@ExceptionHandler` ([ARCH-05](../../05-error-model-versioning/README.md)).

## 7. Dọn dẹp

```bash
mvn -q clean
```
