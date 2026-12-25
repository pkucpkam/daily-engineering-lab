# DIST-09 · Bài tập — Consumer groups

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chia bài
Topic 6 partition. Group có 1, 4, 6, 9 consumer: mỗi người mấy partition? Thêm một group khác 2 consumer thì group đầu ảnh hưởng gì?

### E2. Crash ở đâu?
Lô offset 100–109. Crash khi vừa xử lý xong 104. Người kế tiếp đọc từ đâu nếu: (a) commit sau cả lô; (b) commit sau từng tin; (c) commit trước khi xử lý; (d) auto commit, xử lý đồng bộ.

### E3. Tính
p99 = 800 ms mỗi tin, `max.poll.interval.ms` = 300 s. `max.poll.records` tối đa với biên 2 lần? Nếu buộc giữ 500, p99 phải là bao nhiêu?

### E4. Lag
Lag 1,2 triệu, tin tới 800/s, group xử lý 1.000/s. Bao lâu đuổi kịp? Tăng gấp đôi consumer (còn đủ partition)?

## 🟡 L2 — Apply
### E5. Gây và chữa vòng xoáy
Làm [lab/](./lab/README.md).
- [ ] Số lần mỗi tin được xử lý, trước và sau.

### E6. Deploy êm
Đo số rebalance và thời gian dừng khi restart lần lượt 3 consumer: (a) mặc định, không `close()`; (b) có `close()`; (c) `group.instance.id` + CooperativeSticky.
- [ ] Bảng so sánh.

### E7. Song song có thứ tự
Viết bộ xử lý: trong mỗi lô chia theo key cho 8 luồng, chờ hết rồi commit.
- [ ] Test chứng minh thứ tự theo key được giữ, và một tin lỗi không làm commit vượt qua nó.

## 🔴 L3 — Deep
### E8. Black Friday của consumer
```text
Topic payments 24 partition, group ledger 8 → 24 pod (KEDA scale theo lag, kiểm tra mỗi 15 s, giảm sau 60 s)
09:00 PSP chậm: xử lý mỗi tin 40 ms → 900 ms; max.poll.records=500, interval 300 s
09:06 "consumer poll timeout has expired" ở vài pod; KEDA tăng 24 pod
09:06–10:30 rebalance-rate: 38 lần/giờ; lag tăng đều; payments bị ghi sổ trùng 6.200 dòng
Log PSP: số lời gọi tăng gấp 3 so với bình thường, dù số thanh toán không đổi
```
1. Chuỗi nhân quả đầy đủ. 2. Vì sao thêm pod không giúp, thậm chí hại? 3. Vì sao lời gọi PSP tăng gấp 3? 4. Hành động trong 10 phút đầu. 5. Sửa lâu dài: consumer, KEDA, sổ cái.
- [ ] Có phép tính với 500 × 0,9.

## 🏆 Challenge
Đọc KIP-848 và viết 10 dòng: việc gì chuyển từ client sang broker, và lợi ích khi rolling deploy.

---
➡️ Đáp án: [solutions.md](./solutions.md)
