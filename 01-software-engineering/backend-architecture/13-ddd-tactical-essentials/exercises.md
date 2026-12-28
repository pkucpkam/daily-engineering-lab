# ARCH-13 · Bài tập — DDD vừa đủ

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Entity hay value object?
Địa chỉ giao hàng trên đơn; tài khoản ngân hàng của khách; khoảng thời gian khuyến mãi; ghế trong rạp; số tiền; tọa độ GPS. Có cái nào tùy ngữ cảnh không?

### E2. Từ mang hai nghĩa
Trong bệnh viện, "giường" với khoa điều trị, với phòng tài chính và với bộ phận thiết bị nghĩa là gì? Đề xuất tên riêng cho từng context.

### E3. Chung hay tách?
Áp câu hỏi "hai người sửa cùng lúc có vỡ luật không?":
(a) Giỏ hàng và dòng trong giỏ, giỏ tối đa 50 dòng. (b) Bài viết và bình luận. (c) Suất chiếu và ghế, một ghế chỉ bán một lần. (d) Phòng họp và các lượt đặt, không được chồng giờ.

### E4. Lệnh hay event?
`SendInvoice`, `PaymentReceived`, `StockReserved`, `CancelOrder`, `OrderUpdated`. Cái cuối có vấn đề gì?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Giải thích vì sao đúng 1/20, không phải 0 hay 10.
- [ ] Thêm vòng thử lại cho aggregate to: tổng cộng bao nhiêu lần ghi thì cả 20 người xong?

### E6. Hạn mức nợ
Khách có hạn mức. Tổng tiền các đơn chưa thanh toán không vượt hạn mức. Viết aggregate giữ luật này; `hold` phải chịu được gọi trùng.
- [ ] Test: vượt hạn mức, gọi trùng, trả lại hạn mức.

<details><summary>💡 Hint</summary>Luật thuộc về khách, không thuộc đơn. Lưu theo `orderId`, đừng chỉ lưu tổng.</details>

### E7. Từ service sang aggregate
```java
void cancel(Long id, String reason) {
  Order o = repo.find(id);
  if (o.getStatus().equals("SHIPPED")) throw new Err();
  if (o.getStatus().equals("PAID")) { refundService.refund(o.getPaymentId()); }
  o.setStatus("CANCELLED"); o.setReason(reason); repo.save(o);
  stockService.release(o.getLines()); mail.send(o.getCustomer().getEmail(), "Đã hủy");
}
```
- [ ] Tách thành: luật trong aggregate, application service, các bên nghe event. Chỉ ra 3 lỗi có thể xảy ra ở bản gốc khi một lời gọi ngoài thất bại.

## 🔴 L3 — Deep

### E8. Đặt vé xem phim
```text
Bất biến: một ghế một suất chỉ bán một lần · giữ ghế 5 phút rồi tự nhả · một khách tối đa 8 vé mỗi suất
           · vé đã xuất không đổi ghế · doanh thu suất chiếu = tổng vé
Suất hot: 300 ghế, 5.000 người bấm trong 10 giây đầu. Báo cáo doanh thu trễ 1 phút chấp nhận được.
Thiết kế hiện tại: aggregate Showtime chứa 300 Seat, có @Version. 97% yêu cầu nhận lỗi xung đột.
```
1. Bất biến nào cần đúng ngay, cái nào không? 2. Giải thích con số 97%. 3. Đề xuất ít nhất hai cách chia aggregate, so sánh theo số xung đột và theo luật nào khó giữ. 4. Luật "tối đa 8 vé" giữ ở đâu? 5. Mua 4 ghế liền nhau trong thiết kế mới xử lý thế nào khi ghế thứ 3 đã mất? 6. Viết ADR.
- [ ] Mỗi bất biến có đúng một nơi chịu trách nhiệm.

## 🏆 Challenge
**Gắn với:** Project 1 — Milestone 1, task 1.1. Vẽ context map và aggregate cho order, inventory, payment; mỗi aggregate ghi bất biến nó giữ.

---
➡️ Đáp án: [solutions.md](./solutions.md)
