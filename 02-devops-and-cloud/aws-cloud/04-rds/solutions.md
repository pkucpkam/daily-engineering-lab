# AWS-04 · Đáp án — RDS

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Multi-AZ. (b) PITR tới 14:31:59. (c) Read replica. (d) Snapshot chép sang account khác. (e) Blue/Green. (f) Tăng đĩa/autoscaling, và tìm vì sao đầy.
</details>

### E2
<details><summary>Xem đáp án</summary>

~4 GB → khoảng 400 trên lý thuyết. Tối đa 10 × 1,25 × 20 = 250: đủ số, nhưng 250 connection hoạt động trên máy 2 vCPU là quá nhiều. Pool 8–10 → 125, và đo.
</details>

### E3
<details><summary>Xem đáp án</summary>

0: 20 thread kẹt trong `read()`. 70: DB mới sẵn sàng, DNS đổi. 100: pool vẫn không còn chỗ trống, request mới lỗi `connection-timeout`. 900 (tới ~15 phút hoặc hơn, tùy TCP): hệ điều hành mới báo lỗi, app sống lại. Có `socketTimeout=30`: kết nối kẹt chết ở giây 30, tạo mới thất bại tới giây 70, app khỏe quanh giây 75–80.
</details>

### E4
<details><summary>Xem đáp án</summary>

Mất vùng: Multi-AZ không cứu; replica khác vùng RPO ~5 giây, RTO vài phút (promote thủ công); PITR chỉ khi backup được chép sang vùng khác. Xóa nhầm: Multi-AZ và replica không cứu (lag 5 giây hiếm khi kịp dừng); PITR RPO gần 0 tới thời điểm chọn, RTO ~90 phút.
</details>

### E5
<details><summary>Xem đáp án</summary>

Ghi số bạn đo. Điều đáng chú ý là khoảng cách giữa "DB available" và "app hết lỗi": cấu hình tốt thì chỉ vài giây.
</details>

### E6
<details><summary>Xem đáp án</summary>

Instance mới, endpoint mới. Hoặc chuyển cả app sang (mất dữ liệu ghi sau T), hoặc thường tốt hơn: *chỉ lấy bảng bị xóa* từ bản khôi phục bằng `pg_dump -t`, nạp lại vào DB đang chạy, rồi xử lý xung đột.
</details>

### E7
<details><summary>Xem đáp án</summary>

Wait `Lock:transactionid` → tab SQL cho câu *đang chờ*. Câu *giữ khóa* lấy bằng `pg_blocking_pids(pid)`; thường là phiên `idle in transaction`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Replication slot hứa giữ WAL cho tới khi người đọc xác nhận; người đọc không còn.
2. Tăng đĩa lên 260 GB (DB thoát `storage-full`; đợi vài phút) → kết nối → `SELECT pg_drop_replication_slot('debezium_shop')` sau khi xác nhận không ai dùng → checkpoint dọn WAL → xác nhận ghi được.
3. DB đầy đĩa có thể không nhận kết nối để chạy lệnh. Giá: đĩa không thu nhỏ được, và phải chờ khoảng 6 giờ mới sửa đĩa được lần nữa.
4. DB: `max_slot_wal_keep_size=50GB` (slot bị vô hiệu, connector phải chụp lại từ đầu, còn hơn DB chết); autoscaling có trần. Giám sát: xem 5, và gửi vào nơi *đánh thức người*. Quy trình: gỡ connector gồm bước xóa slot.
5. "slot `active=false` quá 30 phút" và "dự báo đầy trong 4 ngày" (`predict_linear`). Ngưỡng phần trăm chỉ báo ở ngày thứ 9.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Máy hỏng, tải đọc, người sai.
2. Socket chết không có timeout; DNS cache.
3. ~800; giới hạn theo CPU: pool 10 × 6 × 2 lúc deploy = 120.
4. Một instance mới ở thời điểm chọn.
5. Cần failover nhanh, nhiều replica, dữ liệu lớn dần khó đoán.
</details>
