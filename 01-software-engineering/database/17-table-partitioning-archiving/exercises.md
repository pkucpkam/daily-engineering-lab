# DB-17 · Bài tập — Partition bảng lớn và lưu trữ dữ liệu cũ

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Chọn kiểu chia
Chọn RANGE, LIST, HASH hoặc "không partition" cho: (a) log truy cập giữ 30 ngày; (b) bảng `product` 200.000 dòng; (c) bảng giao dịch của 4 quốc gia, mỗi nước có luật lưu riêng; (d) bảng phiên đăng nhập bị ghi rất nhiều, dọn theo từng phiên.

### E2. Đọc mấy bảng con?
Bảng chia theo tháng, có 24 partition (01/2026–12/2027). Mỗi điều kiện đọc mấy partition? (a) `created_at >= '2027-12-01+07'`. (b) `extract(year FROM created_at) = 2027`. (c) `id = 5`. (d) `created_at >= '2027-05-15+07' AND created_at < '2027-06-02+07'`.

### E3. Khóa chính
Bảng partition theo `created_at`. Đồng nghiệp muốn `PRIMARY KEY (id)`. DB trả lời gì, và nếu đổi thành `(id, created_at)` thì điều gì *không còn* được bảo đảm?

### E4. Ước lượng cỡ
Bảng nhận 2 triệu dòng/ngày, 400 byte mỗi dòng, giữ 400 ngày. Tính dung lượng một partition khi chia theo ngày, tuần, tháng và số partition tương ứng. Bạn chọn gì?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán số partition bị đọc cho cả ba điều kiện trước khi chạy.
- [ ] Giải thích được vì sao kích thước `plain_event` sau `DELETE` + `VACUUM` không giảm.

### E6. Giữ luật duy nhất
Thêm bảng `payment_key` vào lab và viết test: cùng `order_id` chèn vào hai tháng khác nhau thì lần hai bị từ chối.
- [ ] Test xanh; hai lệnh `INSERT` nằm trong cùng transaction và bạn nói được vì sao phải vậy.

<details><summary>💡 Hint</summary>`INSERT … ON CONFLICT DO NOTHING` trả về số dòng 0 khi trùng. Kiểm số dòng, đừng chờ exception.</details>

### E7. Cảnh báo sớm
Viết một câu SQL trả về số ngày từ hôm nay tới hết partition cuối cùng.
- [ ] Chạy được trên lab và ra kết quả đúng khi bạn đổi số tháng tạo sẵn.

<details><summary>💡 Hint</summary>`pg_get_expr(relpartbound, oid)` trong `pg_class` trả về chuỗi `FOR VALUES FROM (…) TO (…)`.</details>

## 🔴 L3 — Deep

### E8. 00:00 ngày 01/07
```text
00:00:01  ERROR: no partition of relation "payment_event" found for row
          DETAIL: Partition key of the failing row contains (created_at) = (2027-07-01 00:00:00.4+07)
00:00–00:20  100% request thanh toán lỗi
00:20  người trực tạo payment_event_default làm partition mặc định; hệ chạy lại
08:30  người trực tạo payment_event_2027_07
          ERROR: updated partition constraint for default partition "payment_event_default" would be violated by some row
job tạo partition: lần chạy thành công cuối 03/05, log sau đó: "permission denied for schema public"
```
1. Người trực lúc 00:20 làm vậy có hợp lý không?
2. Vì sao 08:30 lỗi? Viết các bước đưa về trạng thái chuẩn, có nêu khóa nào bị giữ và bao lâu.
3. Vì sao sự cố nằm im gần hai tháng? Thiết kế cảnh báo đúng.
4. Có điều gì trong kiến trúc khiến lỗi ghi sự kiện làm hỏng cả thanh toán?
- [ ] Các bước ở câu 2 không làm mất dòng nào và có câu kiểm tra số dòng.

## 🏆 Challenge
**Gắn với:** Project 1, bảng `outbox`. Chia theo ngày, giữ 7 ngày, relay chỉ đọc partition gần nhất. Đo kích thước bảng và thời gian relay sau 1 triệu sự kiện, trước và sau.

---
➡️ Đáp án: [solutions.md](./solutions.md)
