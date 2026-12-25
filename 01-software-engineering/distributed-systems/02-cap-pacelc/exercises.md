# DIST-02 · Bài tập — CAP & PACELC

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đúng hay sai
1. Hệ thống phải bỏ hẳn C, A hoặc P. 2. MySQL một node là CA. 3. Uptime 99,99% nghĩa là "A" theo CAP. 4. Serializable bảo đảm đọc được dữ liệu mới nhất. 5. Không có partition thì có cả C lẫn độ trễ thấp nhất.

### E2. Hai kho hàng
Cáp đứt 5 phút; mỗi kho nhận 20 đơn cho mặt hàng còn 25 chiếc. Mô tả kết quả theo CP và AP. Đề xuất cách "ở giữa" không cần liên lạc.

### E3. Linearizable?
Thời gian từ trái sang phải; ghi `W(x)` từ 0 tới 10. (a) đọc tại 12 → giá trị cũ. (b) đọc tại 5 → mới; đọc khác tại 7 → cũ. (c) đọc tại 5 → cũ; đọc tại 7 → mới. Cái nào vi phạm?

### E4. Tính ELC
Ba vùng, độ trễ một vòng: A–B 30 ms, A–C 80 ms, B–C 90 ms. Leader ở A, ghi cần 2/3 xác nhận. Độ trễ ghi cho client ở A? Client ở C? Yêu cầu cả 3 xác nhận thì sao?

## 🟡 L2 — Apply
### E5. Quan sát đọc cũ
Làm [lab/](./lab/README.md) phần A và B.
- [ ] Bảng: thời gian từ lúc ghi tới lúc replica thấy, trước và trong "partition".

### E6. Bảng quyết định
Cho Project 1, liệt kê ≥ 8 thao tác, mỗi thao tác: mức nhất quán, khi partition làm gì, giá của sai lệch.
- [ ] Ít nhất hai thao tác chọn khác nhau, có lý do nghiệp vụ.

### E7. Máy kiểm tra
Viết chương trình ghi số tăng dần, nhiều reader đọc từ hai nguồn, phát hiện: đọc lùi (monotonic) và đọc cũ sau khi ghi xong (linearizable).
- [ ] Báo cáo số vi phạm mỗi loại.

## 🔴 L3 — Deep
### E8. Phê bình thiết kế
> "Chúng tôi dùng Cassandra RF=3, đọc và ghi QUORUM, nên hệ thống nhất quán mạnh. Tồn kho lưu ở đó: đọc số lượng, nếu > 0 thì ghi số lượng − 1. Hệ thống CP nên không thể bán vượt."

1. Tìm ≥ 3 sai lầm. 2. Dựng một lịch sử cụ thể dẫn tới bán vượt dù mọi thao tác đạt quorum. 3. Đề xuất hai thiết kế đúng, so độ trễ và khả năng sẵn sàng. 4. Trong partition 1 | 2 node, chuyện gì xảy ra với từng thiết kế?
- [ ] Lịch sử có đủ thời điểm của hai client.

## 🏆 Challenge
Đọc một báo cáo Jepsen, viết nửa trang: DB hứa gì, Jepsen tìm thấy gì, cấu hình nào tránh được.

---
➡️ Đáp án: [solutions.md](./solutions.md)
