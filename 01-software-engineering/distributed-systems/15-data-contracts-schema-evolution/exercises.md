# DIST-15 · Bài tập — Hợp đồng dữ liệu

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Ai vỡ?
Với Avro, mỗi thay đổi sau: BACKWARD, FORWARD, FULL hay không gì cả?
(a) thêm `note` kiểu `["null","string"]`, default `null`. (b) thêm `note` kiểu `["null","string"]`, **không** default. (c) bỏ `amount` (không default). (d) `quantity` từ `int` sang `long`. (e) đổi tên `sku` thành `productCode`.

### E2. Ai trước?
Với từng câu ở E1 còn làm được, nâng producer hay consumer trước?

### E3. Tìm giá trị
Avro ghi `(orderId:string, quantity:long, amount:long)` = `("A", 3, 90000)`. Đọc bằng `(orderId:string, amount:long)` làm *cả* writer lẫn reader schema. Nhận được gì? Còn nếu truyền đúng writer schema?

### E4. Protobuf
Message có `string coupon = 3;`. Đội bỏ nó, sau đó thêm `string note = 3;`. Consumer cũ nhận tin mới thì thấy gì? Phải làm thế nào?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md) và điền ma trận 7 schema × 2 chiều.
- [ ] Ma trận tự đoán trước, rồi kiểm tra bằng `MiniRegistry.canRead`.

### E6. Ổn từng cặp, hỏng cả chuỗi
Tạo ba phiên bản mà BACKWARD nhận hết nhưng v3 không đọc được v1. Viết test, và chứng minh chế độ transitive chặn được.
- [ ] Mô tả một tình huống production làm lỗi này lộ ra.

### E7. Cổng CI
Viết test nạp mọi file trong `schemas/released/` và so với schema hiện tại theo chế độ FULL.
- [ ] Thông báo lỗi nói rõ phiên bản nào, trường nào, chiều nào.

<details><summary>💡 Hint</summary>`SchemaCompatibility.checkReaderWriterCompatibility(...).getResult().getIncompatibilities()`.</details>

## 🔴 L3 — Deep

### E8. Đổi đơn vị tiền
```text
Topic orders (JSON, không schema), giữ 30 ngày, 6 consumer group, 2 group không rõ của ai.
amount hiện là số tiền CHƯA thuế, đơn vị đồng, kiểu số. Cần: có thuế, kèm mã tiền tệ (sắp bán ra nước ngoài).
Kho dữ liệu đọc lại toàn bộ topic mỗi Chủ nhật. Không được dừng nhận đơn. Đề xuất hiện tại: "đổi amount, báo mọi người trên chat".
```
1. Viết ra điều gì xảy ra với từng loại consumer nếu làm theo đề xuất hiện tại. 2. Thiết kế schema mới. 3. Chọn expand–contract hay topic mới, nêu lý do. 4. Kế hoạch từng bước, mỗi bước có điều kiện đi tiếp và cách quay lại. 5. Làm gì với 2 group không rõ chủ? 6. Khi nào được bỏ trường cũ? 7. Kiểm tra gì để biết không ai hỏng *im lặng*?
- [ ] Kế hoạch tính tới kho dữ liệu đọc lại từ đầu.

## 🏆 Challenge
**Gắn với:** Project 1 — Milestone 2. Đưa schema của `OrderPlaced` vào git, thêm cổng CI ở E7, viết ADR chọn định dạng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
