# DIST-10 · Đáp án — Delivery semantics

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Trước khi ghi DB: đọc lại, đúng. Giữa ghi DB và commit offset: **trùng**. Sau commit: đúng. Đổi thứ tự: crash giữa commit offset và ghi DB = **mất**.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Producer lũy đẳng. (b) Idempotency key ở API. (c) Khóa khử trùng cùng transaction DB. (d) Transaction của Kafka. (e) Khóa nghiệp vụ ở consumer.
</details>

### E3
<details><summary>Xem đáp án</summary>

Có (nhưng coi chừng lùi trạng thái khi tin cũ đến muộn). Không. Không. Có. Có. Không.
</details>

### E4
<details><summary>Xem đáp án</summary>

`2.000 × 86.400 × 60 ≈ 10,4 tỉ` dòng × 120 B ≈ **1,2 TB**. Quá lớn. Dùng unique trên bảng nghiệp vụ (đằng nào cũng lưu); hoặc theo dõi offset; hoặc giữ 7 ngày bằng retention và cấm phát lại cũ hơn mà không qua quy trình.
</details>

### E5
<details><summary>Xem đáp án</summary>

Điểm trước DB commit: transaction rollback, làm lại. Sau DB commit, trước offset commit: đọc lại, khóa đã có, bỏ qua. Số dư đúng ở cả bốn. Bản sai lệch đúng một lần trừ mỗi lần crash ở khe đó.
</details>

### E6
<details><summary>Xem đáp án</summary>

Nguồn phát *hai bản ghi khác offset* cho cùng một thanh toán (outbox gửi lại, app gọi send hai lần): offset khác nhau nên không phát hiện. Theo offset chỉ chống trùng ở phía đọc.
</details>

### E7
<details><summary>Xem đáp án</summary>

Không có khóa: trước khi gọi lại, *hỏi* PSP bằng mã tham chiếu của mình; không hỏi được thì chuyển sang đối soát bằng tay hoặc file cuối ngày. Rủi ro còn lại: lời gọi đầu tới trễ, *sau* khi ta đã hỏi và thấy "không có".
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (a) `transactional.id` ngẫu nhiên: instance cũ không bị fence. (b) ledger đọc `read_uncommitted`: thấy tin của transaction bị hủy. (c) `eventId` sinh mới: làm lại thì có id khác, khử trùng vô dụng. (d) SETNX *trước* DB: đặt khóa rồi crash → lần sau coi là đã làm. (e) TTL 24 giờ ngắn hơn thời gian có thể phát lại. (f) không có đối soát.
2. Trùng: (a), (b), (c), (e). Mất: (d).
3. Ưu tiên: khóa = `paymentId` gốc + unique trong DB cùng transaction (xử lý một lúc c, d, e và phần lớn a, b). Rồi `read_committed`. Rồi `transactional.id` ổn định; client mới cũng fence qua group metadata khi dùng `sendOffsetsToTransaction(offsets, consumer.groupMetadata())`.
4. Trùng: nhóm theo `paymentId` có > 1 dòng → bút toán đảo, không `DELETE`. Mất: so `payments` gốc (retention còn) với sổ cái theo `paymentId` → phát lại.
5. Khóa theo `paymentId`, chấp nhận trùng hiếm; gửi sau khi sổ cái đã commit.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Mất xác nhận thì người gửi chỉ có thể gửi lại hoặc bỏ.
2. Chống retry nội bộ của một producer; không chống restart hay gọi hai lần.
3. Để "đã làm" và "nhớ là đã làm" không thể tách rời.
4. Không có khe giữa kiểm tra và ghi; người thứ hai chờ rồi thấy trùng.
5. Không, trừ khi nhà cung cấp nhận khóa; ngay cả vậy hộp thư nhận cũng ngoài tầm.
</details>
