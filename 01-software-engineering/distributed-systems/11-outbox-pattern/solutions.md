# DIST-11 · Đáp án — Outbox

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Ma. (b) Câm. (c) Câm, sau khi hết `delivery.timeout.ms`. (d) Không mất, chỉ trễ. (e) Trùng.
</details>

### E2
<details><summary>Xem đáp án</summary>

T1 lấy id 10 lúc 0 ms, commit 200 ms. T2 lấy id 11 lúc 50 ms, commit 60 ms. Relay đọc lúc 100 ms: thấy 11, bỏ 10 mãi mãi. `created_at` bị y hệt: `now()` là giờ *bắt đầu* transaction.
</details>

### E3
<details><summary>Xem đáp án</summary>

`500 / 0,62 ≈ 806/s`. Trễ xấu nhất khi rảnh ~620 ms. Tồn 1.080.000; dư 806 − 300 = 506/s → ~36 phút. Cải thiện: còn đầy lô thì chạy vòng tiếp ngay, không nghỉ → `500/0,12 ≈ 4.166/s` → dưới 5 phút; tăng lô.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Polling. (b) CDC trên bảng nghiệp vụ, có lớp dịch sang hợp đồng riêng. (c) CDC. (d) Polling 500 ms.
</details>

### E5
<details><summary>Xem đáp án</summary>

Dual write: ma và câm. AFTER_COMMIT: chỉ câm. Outbox: 0 mất, có trùng (tối đa bằng lô bị gửi lại). Consumer lũy đẳng đưa trùng về 0 hiệu quả.
</details>

### E6
<details><summary>Xem đáp án</summary>

```sql
SELECT o.* FROM outbox o
WHERE o.sent_at IS NULL AND o.next_attempt_at <= now()
  AND NOT EXISTS (SELECT 1 FROM outbox earlier
                  WHERE earlier.aggregate_id = o.aggregate_id AND earlier.sent_at IS NULL
                    AND earlier.seq < o.seq AND earlier.next_attempt_at > now())
ORDER BY o.seq LIMIT 500;
```
`seq` là identity; trong *cùng đơn* thứ tự seq đáng tin nếu mọi thay đổi đơn khóa dòng đơn đó trước. Hết số lần thử: alert cho người xử lý, không tự bỏ.
</details>

### E7
<details><summary>Xem đáp án</summary>

Xu hướng: một lần lớn: transaction dài, giữ xmin, nhiều dead tuple; theo lô: tổng chậm hơn nhưng êm; `DROP PARTITION`: vài ms, không dead tuple, cần khóa ngắn trên bảng cha (đặt `lock_timeout`).
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Connector tắt → slot không tiến → PostgreSQL phải giữ mọi WAL từ thứ Sáu → đầy đĩa → không ghi được WAL → PANIC → *mọi* service, kể cả không liên quan outbox, sập.
2. `pg_wal` cần cho crash recovery; xóa file có thể làm mất dữ liệu đã commit. Đáng lẽ: thêm dung lượng (hoặc xóa file *ngoài* PGDATA), khởi động, `pg_drop_replication_slot('…')`, `CHECKPOINT`. Đã xóa rồi: khôi phục từ backup + WAL archive; `pg_resetwal` là đường cuối, dữ liệu có thể không nhất quán.
3. Bỏ slot thì CDC không biết đã gửi tới đâu. Sự kiện vẫn nằm *trong bảng outbox* (nếu không dùng mẹo xóa ngay): snapshot lại hoặc phát lại từ thứ Sáu; consumer lũy đẳng.
4. Slot vượt 50 GB bị vô hiệu; DB sống, connector phải snapshot lại. Hy sinh CDC để cứu DB: đúng ưu tiên.
5. Alert WAL giữ bởi slot > 10 GB, slot `active = false` > 15 phút, tuổi outbox. Checklist nâng cấp có dòng "bật lại và kiểm tra slot tiến".
Polling bị quên: bảng lớn dần, sự kiện trễ, **DB không chết**. Hỏng hiền hơn nhiều.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Ma: gửi trước commit. Câm: commit trước gửi.
2. Tiến trình chết sau commit thì không ai gửi.
3. Chết giữa ack và đánh dấu.
4. Thứ tự commit khác thứ tự cấp id.
5. Thông lượng cao, cần trễ thấp, nhiều bên dùng, hoặc không sửa được nguồn.
</details>
