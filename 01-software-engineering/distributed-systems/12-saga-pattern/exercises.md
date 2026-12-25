# DIST-12 · Bài tập — Saga

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Phân loại bước
Bù được, pivot, hay thử mãi: tạo đơn; giữ kho; authorize thẻ; capture; trừ điểm thưởng; tạo vận đơn; gửi email; xuất hóa đơn điện tử. Sắp thứ tự hợp lý.

### E2. Viết bù
Viết hành động bù và điểm "không hoàn hảo" cho: giữ ghế rạp phim; trừ điểm thưởng; gửi SMS; chuyển khoản sang ngân hàng khác.

### E3. Dị thường
Tên và đối sách: (a) khách bấm Hủy khi saga đang `CHARGING`; (b) dashboard doanh thu giảm sau 1 phút; (c) hai saga cùng lấy chiếc cuối.

### E4. 2PC
Coordinator chết sau khi hai bên đã prepare. Mỗi bên được phép làm gì? Vì sao không được tự rollback?

## 🟡 L2 — Apply
### E5. Order → Inventory → Payment
Làm [lab/](./lab/README.md).
- [ ] Bất biến kho và tiền đúng qua mọi kịch bản lỗi.

### E6. Lệnh đảo thứ tự
Viết test: `release` tới trước `reserve`. Chạy với bản không có tombstone và có.
- [ ] Test đỏ rồi xanh.

### E7. Hủy giữa chừng
Thêm tính năng khách hủy đơn. Với từng trạng thái: cho phép, từ chối, hay ghi nhận để hủy sau?
- [ ] Bảng trạng thái × hành động, và code cho `CHARGING`.

## 🔴 L3 — Deep
### E8. Kho bốc hơi
```text
Saga choreography 5 service. Sau 3 tháng:
- 4,2% tồn kho ở trạng thái RESERVED, đơn tương ứng CANCELLED
- 310 đơn CANCELLED có tiền đã capture
- 87 đơn được hoàn tiền hai lần
- Payment timeout 5 s → phát PaymentFailed. PSP p99.9 = 11 s
- Inventory nhận OrderCancelled: nếu không thấy reservation thì log warn, bỏ qua
- Topic: order-events (key = orderId), payment-events (key = paymentId)
```
1. Ghép từng triệu chứng với nguyên nhân. 2. Vì sao choreography làm việc này khó tìm? 3. Sửa từng lỗi. 4. Truy vấn/đối soát để dọn hậu quả. 5. Có nên chuyển sang orchestration? Lập luận.
- [ ] Giải thích vai trò của hai key khác nhau.

## 🏆 Challenge
Cài lại lab bằng Temporal (Java SDK), so số dòng code và những gì engine làm hộ.

---
➡️ Đáp án: [solutions.md](./solutions.md)
