# DIST-11 · Bài tập — Outbox

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Ma hay câm?
(a) `send()` rồi unique constraint lỗi lúc commit. (b) commit rồi `kill -9`. (c) `AFTER_COMMIT`, Kafka sập 10 phút. (d) outbox, relay chết 1 giờ. (e) outbox, relay chết sau khi ack.

### E2. Bỏ sót
Vẽ dòng thời gian hai transaction làm `id > lastId` mất sự kiện. `created_at > lastTime` có bị không? Vì sao?

### E3. Năng lực relay
Lô 500, mỗi vòng mất 120 ms, nghỉ 500 ms. Tối đa bao nhiêu sự kiện/giây? Độ trễ xấu nhất khi rảnh? Kafka sập 1 giờ với 300 sự kiện/s: đuổi kịp sau bao lâu? Cải thiện bằng cách nào mà không đổi thiết kế?

### E4. Polling hay CDC?
(a) 20 đơn/phút, một service. (b) Hệ Oracle cũ không được sửa code. (c) 8.000 sự kiện/s. (d) Đội 3 người, chưa có Kafka Connect, cần trễ < 2 s.

## 🟡 L2 — Apply
### E5. Giết ở mọi điểm
Làm [lab/](./lab/README.md).
- [ ] Bảng mất/trùng cho dual write, AFTER_COMMIT, outbox.

### E6. Sự kiện hỏng
Thêm `attempts`, `last_error`, `next_attempt_at`. Sự kiện hỏng không chặn sự kiện của *đơn khác*, nhưng phải chặn sự kiện sau của *cùng đơn*.
- [ ] Test cả hai điều kiện.

### E7. Dọn bảng
So `DELETE` một lần 1 triệu dòng, `DELETE` theo lô 5.000, và `DROP PARTITION`: thời gian, dead tuple, ảnh hưởng tới query polling.
- [ ] Bảng số đo.

## 🔴 L3 — Deep
### E8. Đĩa đầy lúc 4 giờ sáng
```text
Outbox + Debezium. Thứ Sáu đội tắt connector "orders-cdc" để nâng cấp Kafka Connect, quên bật lại
Chủ Nhật 04:10 PostgreSQL: PANIC: could not write to file "pg_wal/xlogtemp": No space left on device
Mọi service dùng DB đó sập. pg_wal: 412 GB. max_slot_wal_keep_size = -1
Người trực xóa bớt file trong pg_wal bằng rm. PostgreSQL không khởi động được nữa.
```
1. Chuỗi nhân quả. 2. Vì sao xóa file trong `pg_wal` là sai, và đáng lẽ làm gì? 3. Sau khi DB sống lại, những sự kiện nào mất? Phục hồi từ đâu? 4. `max_slot_wal_keep_size=50GB` thay đổi gì, giá là gì? 5. Alert và quy trình.
- [ ] So với việc polling bị quên bật: hỏng khác nhau ra sao?

## 🏆 Challenge
Dựng Debezium với Outbox Event Router; đo độ trễ commit → Kafka so với polling 500 ms.

---
➡️ Đáp án: [solutions.md](./solutions.md)
