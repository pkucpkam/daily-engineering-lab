# ARCH-13 · Lab — Kích thước aggregate và số lần xung đột

> **Mục tiêu:** thấy model nghèo chấp nhận trạng thái vô lý, và đo cái giá của aggregate quá to.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ Đã chạy ngày 28/12/2026: 7/7 test xanh (JDK 21, Windows 11).

## 0. Yêu cầu môi trường
JDK 21, Maven 3.9+. Không Spring, không DB: luật nghiệp vụ không cần chúng.

## 1. Cấu trúc
```text
lab/
├── src/main/java/lab/architecture/ddd/
│   ├── anemic/AnemicOrder.java     # SAI có chủ đích
│   ├── domain/                     # Order (root), StockItem, Money, Sku, OrderId, OrderPlaced
│   └── app/VersionedStore.java     # bảng có cột version, thu nhỏ
├── src/test/java/…/AggregateInvariantTest.java   # 4 test
├── src/test/java/…/AggregateSizeTest.java        # 2 test
└── solutions/                      # E6
```

## 2. Chạy
```bash
mvn -B verify
```

## 3. Các bước thí nghiệm

### Bước 1 — Model nghèo
Đọc `anemicModelAcceptsNonsense`. Trước khi đọc `Order`, tự viết ra những luật mà `AnemicOrder` không giữ được. So với các `throw` trong `Order`.

### Bước 2 — Aggregate to và nhỏ
Đọc `AggregateSizeTest`, **dự đoán** số người thành công ở mỗi test, rồi chạy.

### Bước 3 — Phá luật
Thêm vào `Order` một method `getLines()` trả thẳng map bên trong. Viết một test làm tổng đơn vượt hạn mức mà không có exception nào. Sửa lại bằng `Map.copyOf`.

## 4. Kết quả tham khảo

| Thiết kế | Thành công lần đầu |
| :--- | ---: |
| Aggregate = cả kho | 1/20 |
| Aggregate = một mã hàng | 20/20 |

Test cố ý chạy tuần tự (mọi người đọc trước, rồi mới ghi), nên kết quả luôn giống nhau trên mọi máy. Đây là trường hợp xấu nhất, không phải mô phỏng tải thật.

## 5. Giải thích kết quả
README §3.4: aggregate là đơn vị khóa. 19 người thua vì chung cột version, dù không ai mua cùng mã.

## 6. Biến thể để tự khám phá
- Thêm thử lại và đếm tổng số lần ghi (E5).
- Thay `VersionedStore` bằng JPA `@Version` từ lab [ARCH-12](../../12-jpa-hibernate-internals/lab/README.md).

## 7. Dọn dẹp
Không cần.
