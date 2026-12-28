# ARCH-12 · Lab — Đếm từng câu SQL của Hibernate

> **Mục tiêu:** *nhìn thấy* dirty checking, flush, N+1, phân trang trong bộ nhớ và insert batching qua số câu SQL và số entity được nạp.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ✅ Đã chạy ngày 28/12/2026: 16/16 test xanh (JDK 21, Spring Boot 3.5.4, H2 trong bộ nhớ, Windows 11).

## 0. Yêu cầu môi trường
JDK 21 và Maven 3.9+. Không cần Docker. Nếu tiếng Việt trong console thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc
```text
lab/
├── src/main/java/lab/architecture/jpa/       # Customer, PurchaseOrder, OrderLine, AuditIdentity, AuditSequence
├── src/test/java/lab/architecture/jpa/
│   ├── JpaLabBase.java                       # dữ liệu mẫu (20 đơn × 3 dòng) và sqlCount()
│   ├── PersistenceContextTest.java           # 7 test
│   ├── FetchingTest.java                     # 5 test
│   └── BatchingTest.java                     # 3 test
└── solutions/                                # E6
```

## 2. Chạy
```bash
mvn -B verify                                 # tất cả
mvn -B test -Dtest=FetchingTest               # một nhóm
```
Muốn đọc từng câu SQL: đổi `logging.level.org.hibernate.SQL` thành `DEBUG` trong `application.properties`.

## 3. Các bước thí nghiệm

### Bước 1 — Persistence context
Mở `PersistenceContextTest`, che phần `assertThat`, **ghi dự đoán** cho từng test, rồi chạy. Chú ý hai test: `queryTriggersFlushOfPendingChanges` và `bulkUpdateBypassesPersistenceContext`.

### Bước 2 — Cách nạp
Chạy `FetchingTest` với SQL ở mức DEBUG. Tìm dòng `HHH90003004`, rồi nhìn câu SQL ngay sau nó: có `fetch first` hay không?

### Bước 3 — Ghi hàng loạt
Chạy `BatchingTest`. Sau đó đổi `hibernate.jdbc.batch_size` thành 1 và chạy lại. **Dự đoán trước**: `sequenceAllowsInsertBatching` đỏ với con số nào? (Đã đo: 1.021, gồm 21 lần gọi sequence và 1.000 INSERT.)

Lưu ý: chỉ số này đếm câu lệnh *được chuẩn bị*, không đếm lượt đi về. Khi có batching, một câu INSERT được dùng lại cho 20 lô, nên số lượt đi về là khoảng 41 chứ không phải 22.

### Bước 4 — Phá
Đổi `customer` sang `FetchType.EAGER` và chạy lại `nPlusOne`. Dự đoán trước: 1 hay 21 câu? (Đã đo: vẫn 21.) Hai test đếm entity cũng đỏ theo, vì giờ khách hàng bị kéo về dù không ai cần.

## 4. Kết quả tham khảo

| Thí nghiệm | Số SQL | Entity nạp |
| :--- | ---: | ---: |
| N+1 (20 đơn) | 21 | |
| `join fetch` | 1 | |
| batch fetch size 10 | 3 | |
| Projection, trang 5 | 1 | 0 |
| `join fetch` collection + phân trang 5 | | **80** |
| Hai bước, trang 5 | 2 | 20 |
| 1.000 INSERT với IDENTITY | 1.000 | |
| 1.000 INSERT với SEQUENCE | 22 | |
| như trên, `batch_size=1` | 1.021 | |

Các số này là số đếm, không phải thời gian, nên máy bạn phải ra giống. Khác thì có gì đó đã đổi: tìm cho ra.

## 5. Giải thích kết quả
N+1, phân trang: README §3.4, §3.5. Batching: §3.6. H2 nằm trong cùng tiến trình nên N+1 ở đây *không chậm*; trên mạng thật mỗi câu thêm một lượt đi về. Đó chính là lý do N+1 lọt qua máy dev.

## 6. Biến thể để tự khám phá
- Thay H2 bằng PostgreSQL qua Testcontainers ([CQ-08](../../../code-quality/08-testcontainers/README.md)), so thời gian IDENTITY và SEQUENCE.
- Thêm collection thứ hai kiểu `List` và `join fetch` cả hai.

## 7. Dọn dẹp
Không cần: DB nằm trong bộ nhớ.
