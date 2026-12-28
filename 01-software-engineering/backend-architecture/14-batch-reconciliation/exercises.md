# ARCH-14 · Bài tập — Xử lý theo lô và đối soát

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Chết ở đâu, mất gì?
Job 1 triệu dòng, chunk 1.000, chết ở dòng 457.300. Bao nhiêu dòng đã được lưu, chạy lại phải làm bao nhiêu? Trả lời cho ba kiểu đặt checkpoint.

### E2. Lũy đẳng hay không?
(a) `UPDATE account SET balance = balance + 10`. (b) `UPDATE contract SET status='DONE' WHERE id=?`. (c) `INSERT` có khóa duy nhất, `ON CONFLICT DO NOTHING`. (d) Gửi SMS nhắc nợ. (e) Ghi file `report-2027-01-31.csv` đè lên bản cũ. Cái nào chưa thì sửa thế nào?

### E3. Skip, retry hay dừng?
Deadlock; ngày sinh `31/02/1990`; bảng tỷ giá của ngày hôm nay chưa có; hết connection; file đầu vào trống.

### E4. Instance hay execution?
Đêm 31/01 job chết hai lần, lần ba thành công. Sáng hôm sau có người bấm chạy lại cùng tham số. Có mấy instance, mấy execution? Lần bấm cuối cho kết quả gì?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Dự đoán số khoản phí ở từng test trước khi chạy.
- [ ] Giải thích vì sao trùng đúng các hợp đồng 41–50, không phải 41–45.

### E6. Thêm lớp chặn thứ hai
Thêm `UNIQUE (contract_id, business_date)` vào bảng `fee` và làm câu lệnh ghi thành lũy đẳng (H2: `MERGE INTO … KEY(contract_id, business_date)`).
- [ ] Hai test đang mong đợi 110 và 200 nay phải thành 100. Sửa mong đợi và giải thích vì sao checkpoint sai vị trí không còn gây trùng.
- [ ] Vậy có cần checkpoint nữa không?

### E7. Đối soát hai bên
Cổng thanh toán gửi file cuối ngày: `(gateway_id, order_id, amount, status)`. Bên mình có bảng `payment`. Viết câu truy vấn trả về mọi chênh lệch, phân loại: chỉ có ở mình, chỉ có ở cổng, lệch tiền, lệch trạng thái.
- [ ] Với mỗi loại, viết một nguyên nhân có thể và hành động.

<details><summary>💡 Hint</summary>`FULL OUTER JOIN` theo mã giao dịch. Nghĩ tới giao dịch lúc 23:59:58.</details>

## 🔴 L3 — Deep

### E8. Job lãi chạm giờ mở cửa
```text
Job tính lãi: 01:00 bắt đầu, chunk 100, một luồng, 3.000.000 hợp đồng.
Tháng 1: xong 04:30. Tháng 6: xong 06:40. Chi nhánh mở cửa 07:30.
Mỗi hợp đồng: 1 SELECT đọc số dư, 1 SELECT đọc bảng lãi suất, 1 INSERT, 1 UPDATE trạng thái.
CPU của DB 15%. Đi về mạng tới DB: 0,5 ms. Tăng trưởng hợp đồng 6%/tháng.
```
1. Tính số câu SQL và phần thời gian dành cho mạng ở tháng 6. Nút thắt là gì? Con số nào trong đề chứng minh?
2. Tháng nào vượt 07:30 nếu không làm gì?
3. Đề xuất ba thay đổi, xếp theo lợi ích trên công sức, ước lượng thời gian sau mỗi bước.
4. Sau khi chia 8 luồng, hai rủi ro mới nào xuất hiện?
5. Viết kế hoạch chuyển đổi sao cho đêm đầu tiên sai thì phát hiện và quay lại được trước 07:30.
- [ ] Có câu đối soát và tiêu chí quay lại bằng số.

## 🏆 Challenge
**Gắn với:** Project 1 — Milestone 1. Viết job hết hạn đơn chưa thanh toán sau 15 phút và nhả tồn kho, chạy an toàn trên hai instance, có đối soát `tồn kho ban đầu = còn lại + đang giữ + đã bán`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
