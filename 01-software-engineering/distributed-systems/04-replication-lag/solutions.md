# DIST-04 · Đáp án — Replication lag

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Read-your-writes. (b) Monotonic reads. (c) Consistent prefix. (d) Không vi phạm bảo đảm phiên nào: đó là eventual consistency bình thường, thường chấp nhận được.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) replica. (b) primary, và tốt hơn là điều kiện nằm trong `UPDATE`. (c) replica. (d) primary/LSN. (e) primary + unique constraint. (f) replica.
</details>

### E3
<details><summary>Xem đáp án</summary>

Lag vượt 3 giây; người dùng chuyển sang thiết bị khác; thay đổi do *hệ thống* thực hiện thay họ (job nền) nên cookie không được đặt. Thêm: cache phía sau giữ bản cũ.
</details>

### E4
<details><summary>Xem đáp án</summary>

`0/5000000 ≥ 0/4FFFFF8`: replica1 được. replica2 kém 8 byte: không. `1/10` nghĩa là phần cao = 1, lớn hơn cả hai: về primary.
</details>

### E5
<details><summary>Xem đáp án</summary>

Trước khi sửa: lag 0 vẫn có thể có vài vi phạm (đọc quá nhanh). Lag 200 ms: gần 100% nếu đọc ngay. Sau khi sửa theo LSN: **0** ở mọi mức lag; đổi lại phần đọc về primary tăng theo lag. Nếu còn vi phạm, thường do lấy LSN trước commit.
</details>

### E6
<details><summary>Xem đáp án</summary>

Monotonic: sau khi đọc từ replica có LSN L, `session.required = max(required, L)`. Lần sau chỉ replica ≥ L được chọn, dù là replica khác. Giới hạn: `Semaphore` cho đọc lùi; hết chỗ thì chờ ngắn hoặc trả 503, đừng để primary chết.
</details>

### E7
<details><summary>Xem đáp án</summary>

Dấu hiệu của "quyết định": kết quả đi vào `if` trước một lệnh ghi, hoặc được chép vào bản ghi khác.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Báo cáo dài trên replica → replay bị chặn bởi xung đột (tới `max_standby_streaming_delay`), hoặc tranh CPU/IO → lag > 150 ms, có lúc nhiều giây. Sự kiện tới worker trước WAL → `SELECT` rỗng → worker coi là bình thường và commit offset → sự kiện mất vĩnh viễn.
2. Hệ dựa vào một cuộc đua luôn thắng: 20 < 150 ms. Không ai ghi giả định đó ra.
3. (a) Đọc replica trong luồng do sự kiện kích hoạt; (b) "không thấy" được coi là kết luận chứ không phải "chưa biết"; (c) commit offset khi chưa xử lý; (d) báo cáo và luồng nghiệp vụ dùng chung replica; (e) không alert khi có log "đơn không tồn tại".
4. Lấy danh sách đơn 09:00–09:25 trên primary không có bản ghi "đã gửi", gửi lại, dùng mã đơn làm khóa chống trùng.
5. Đọc primary: đơn giản, thêm tải. Đưa dữ liệu vào sự kiện: không phụ thuộc DB, sự kiện to hơn và là ảnh tại thời điểm phát; tốt nhất cho email xác nhận. Thử lại: vẫn cần làm lưới an toàn, chỉ một mình nó thì chậm và phải có DLQ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Của mình / không lùi / đúng thứ tự.
2. Lag có thể lớn hơn 5 giây.
3. Sau: LSN trước commit chưa gồm bản ghi commit.
4. Bản ghi trùng có thể chưa tới replica; chỉ unique constraint trên primary phân định được.
5. TTL của cache kéo dài bản cũ hơn cả lag.
</details>
