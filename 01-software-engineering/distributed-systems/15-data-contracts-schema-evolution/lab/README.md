# DIST-15 · Lab — Ghi bằng schema này, đọc bằng schema kia

> **Mục tiêu:** thấy thay đổi nào vỡ, vỡ ở chiều nào, và một trường hợp đọc sai mà **không có lỗi**.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ✅ Đã chạy ngày 28/12/2026: 11/11 test xanh (JDK 21, Avro 1.12.0, Windows 11).

## 0. Yêu cầu môi trường
JDK 21, Maven 3.9+. Không cần Kafka: mọi thứ của bài này xảy ra ở bước mã hóa. Phần chạy với registry thật nằm ở mục 6.

## 1. Cấu trúc
```text
lab/
├── src/main/resources/schemas/        # 7 file .avsc: v1 và 6 cách thay đổi
├── src/main/java/lab/distributed/schema/
│   ├── AvroCodec.java                 # encode / decode(writer, reader)
│   └── MiniRegistry.java              # id trong tin + kiểm tra tương thích
├── src/test/java/…                    # SchemaEvolutionTest (7), MiniRegistryTest (3)
└── solutions/                         # E6
```

## 2. Chạy
```bash
mvn -B verify
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán ma trận
Mở 7 file schema. Điền bảng "đọc được dữ liệu v1?" và "v1 đọc được dữ liệu nó?" cho từng file, *trước khi* mở test.

### Bước 2 — Đọc sai mà không lỗi
Chạy `guessingTheWriterSchemaCorruptsSilentlyOrFails`. Đổi `quantity` từ `2L` thành `-7L` rồi thành kiểu `string` và đoán kết quả.

### Bước 3 — Registry
Đọc `MiniRegistry.serialize`: 5 byte đầu là gì? Chạy `plainJsonOnTheTopicIsAPoisonPill` và giải thích vì sao tin JSON bị phát hiện (byte đầu của `{` là bao nhiêu?).

## 4. Kết quả tham khảo

| Phép thử | Kết quả |
| :--- | :--- |
| Cùng một đơn | Avro 11 byte, JSON 37 byte |
| Tin v1, đọc bằng v2 có default | `coupon = null` |
| Tin v1, đọc bằng schema thêm trường bắt buộc | `AvroTypeException` |
| Tin `(quantity=2, amount=500000)` đọc bằng schema đoán sai | `amount = 2`, **không lỗi** |

## 5. Giải thích kết quả
README §3.2 (writer/reader), §3.3 (chiều tương thích), §3.5 (khung tin).

## 6. Biến thể để tự khám phá
> ⚠️ Phần này chưa chạy kiểm chứng.

Thêm Schema Registry vào cụm Kafka của [lab DIST-08](../../08-kafka-architecture/lab/README.md) (image `confluentinc/cp-schema-registry`, hoặc Apicurio), đăng ký `order-v1`, rồi thử `order-bad-required` qua `POST /compatibility/subjects/orders-value/versions/latest`.

## 7. Dọn dẹp
Không cần.
