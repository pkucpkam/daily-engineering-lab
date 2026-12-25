# OBS-08 · Bài tập — Cảnh báo theo triệu chứng

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Page, ticket, hay xóa?
(a) CPU node 85%; (b) 8% thanh toán lỗi; (c) chứng chỉ hết hạn sau 12 ngày; (d) một pod restart; (e) đĩa đầy sau 3 giờ theo xu hướng; (f) backup đêm qua hỏng; (g) p99 tăng 20% nhưng dưới SLO; (h) lag consumer hóa đơn 2 giờ.

### E2. Suy ra ngưỡng
SLO 99,5%, cửa sổ 30 ngày. Tỉ lệ lỗi nào kích hoạt mức 14,4? Mức 6?

### E3. Một hay hai cửa sổ
Lỗi 5% trong 4 phút rồi hết, SLO 99,9%. Luật (chỉ 5m), (chỉ 1h), (1h và 5m): luật nào kêu, tắt lúc nào?

### E4. Im lặng
Service chết hẳn, không còn metric. Luật tỉ lệ lỗi làm gì? Viết luật bù.

## 🟡 L2 — Apply
### E5. Kích hoạt
Làm [lab/](./lab/README.md).
- [ ] Bảng thời điểm kêu/tắt, dự đoán và đo.

### E6. Unit test
Viết `promtool test rules` cho fast burn: kêu khi lỗi 3%, không kêu khi đỉnh 2 phút.
- [ ] Có ca "tự tắt".

### E7. Dọn nhà
Lấy 20 luật cảnh báo (của bạn hoặc của một repo mẫu); phân loại theo sơ đồ §2.
- [ ] Ít nhất 5 luật bị xóa hoặc hạ, có lý do.

## 🔴 L3 — Deep
### E8. 340 tin nhắn trong 6 phút
```text
03:10 DB failover 90 giây. 340 cảnh báo: PodNotReady×112, HighLatency×40 (từng pod), HikariPending×96, ErrorRate×31 …
Người trực xử lý từng cái; 03:40 mới nhận ra DB đã tự phục hồi lúc 03:12
Trong đống đó, chìm mất: "ReplicationStopped" (03:12) → 6 giờ sau phát hiện replica trễ 6 giờ
```
1. Vẽ lại: nên có mấy tin, là những tin nào? 2. Grouping và inhibition cụ thể. 3. Vì sao ReplicationStopped đáng lẽ *không* bị nén? 4. Kế hoạch giảm từ 340 xuống dưới 5, không làm mất tín hiệu.
- [ ] Có đoạn cấu hình `group_by` và `inhibit_rules`.

## 🏆 Challenge
Mô phỏng 30 ngày lỗi ngẫu nhiên (Java/Python), chạy bốn chiến lược cảnh báo, so: số lần kêu, độ trễ phát hiện, ngân sách mất trước khi báo.

---
➡️ Đáp án: [solutions.md](./solutions.md)
