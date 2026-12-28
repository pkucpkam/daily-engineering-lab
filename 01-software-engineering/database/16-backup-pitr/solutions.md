# DB-16 · Đáp án — Backup, PITR và khôi phục sau thảm họa

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Đơn hàng: RPO gần 0 (replica đồng bộ, hoặc WAL gửi liên tục kèm đối soát với cổng thanh toán), RTO ví dụ 30 phút. Báo cáo: RPO 24 giờ, RTO một ngày; thường dựng lại từ đơn hàng nên không cần backup riêng.

Hỏi lại: "Mất 5 giây đơn hàng nhưng dựng lại được từ cổng thanh toán thì có chấp nhận không?" và "Dừng một giờ thiệt hại bao nhiêu?". RPO bằng 0 có giá: mỗi commit chậm thêm và phụ thuộc một máy nữa.

Sai phổ biến: ghi "RPO = 0" vì nghe an toàn, trong khi cấu hình chỉ có `pg_dump` hằng đêm.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Replica cứu được, mất tối đa vài giây. `pg_dump`: mất 14 tiếng. (b) Replica **không** (đã chép lệnh sai). `pg_dump` lấy lại giá trị cũ nhưng mất thay đổi trong ngày; PITR là đúng nhất. (c) Không cách nào quay ngược ba tuần. Cần dữ liệu gốc (từng giao dịch) để tính lại; backup cũ dùng để *so sánh*. (d) Chỉ bản sao mà tài khoản đó không xóa được: tài khoản khác, có khóa thời hạn.
</details>

### E3
<details><summary>Xem đáp án</summary>

Máy cháy: không đặt đích thời gian, lấy mọi WAL còn lại (và đếm lại vì thiếu file giữa chừng sẽ không báo lỗi). Lấy lại bảng: `recovery_target_time = '… 10:30:11'` trên server phụ, hoặc tìm chính xác bằng `pg_waldump` rồi dùng xid với `recovery_target_inclusive = off`. Kiểm bản backup: `recovery_target = 'immediate'`.
</details>

### E4
<details><summary>Xem đáp án</summary>

Chép: 800.000 / 250 = 3.200 giây ≈ 53 phút. Phát lại: 60.000 / 100 = 600 giây = 10 phút. Cộng 20 phút quyết định = **khoảng 83 phút**, chưa tính kiểm tra và trỏ ứng dụng.

Giảm phần chép trước (chép song song, hoặc giữ sẵn một replica: gần như bỏ hẳn 53 phút). Phần quyết định giảm bằng runbook và quyền đã trao sẵn, gần như miễn phí. Backup dày hơn chỉ giảm phần phát lại, tức phần nhỏ nhất.
</details>

### E5
<details><summary>Xem đáp án</summary>

100, 150, 150, 7. Trong log: `consistent recovery state reached at …`; `recovery stopping at restore point "before_disaster"`; `selected new timeline ID: 2`.
</details>

### E6
<details><summary>Xem đáp án</summary>

**0** đơn: `DELETE` đã phát lại, 7 đơn mới thì chưa. Lệch một giây về phía sau là mất tất cả, lệch một giây về phía trước chỉ mất một giây đơn hàng. Vì vậy khi không chắc hãy chọn sớm hơn, để `recovery_target_action = 'pause'`, xem dữ liệu, rồi chỉ tiến lên. Tiến được, lùi thì phải làm lại từ base backup.
</details>

### E7
<details><summary>Xem đáp án</summary>

1. Chặn ghi vào `orders` trên server chính.
2. Trên server phụ: `COPY (SELECT * FROM orders) TO STDOUT` rồi nạp vào bảng tạm `orders_rescued` ở server chính.
3. `INSERT INTO orders OVERRIDING SYSTEM VALUE SELECT * FROM orders_rescued ON CONFLICT (id) DO NOTHING;`
4. Kiểm tra: `count(*) = 157`; `setval` của sequence ≥ `max(id)`; dòng con (order_line, payment) không mồ côi.

`DELETE` không đặt lại sequence, nên 7 đơn mới có id 151–157, không đụng 1–150. Nếu tai nạn là `TRUNCATE … RESTART IDENTITY`, đơn mới mang id 1–7 **trùng** với đơn cũ: `ON CONFLICT DO NOTHING` sẽ lặng lẽ bỏ 7 đơn cũ. Vì thế phải đếm số dòng thực chèn và so với 150, không chỉ xem lệnh có lỗi hay không.

`OVERRIDING SYSTEM VALUE` cần thiết vì cột là `GENERATED ALWAYS`.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Máy archive đầy, `archive_command` trả lỗi. PostgreSQL không được phép bỏ WAL chưa lưu, nên giữ hết và thử lại. Sau một giờ tích 412 GB, đĩa DB đầy, không ghi được WAL mới nên phải dừng. `max_wal_size` chỉ là *ngưỡng kích hoạt checkpoint*, không phải giới hạn cứng.

**2.** Có thể xóa đúng WAL cần cho crash recovery: DB không khởi động được, hoặc mất giao dịch đã commit. Đồng thời tạo lỗ trong archive, mọi PITR sau 02:10 không còn dùng được. **Không bao giờ xóa tay trong `pg_wal`.**

**3.**
1. Kiểm tra replica: đã nhận tới đâu (`pg_last_wal_receive_lsn()`). Nếu cần dịch vụ ngay: chặn hẳn máy cũ trước, rồi promote. Chấp nhận mất tối đa khoảng 0,3 giây, *hoặc* làm bước 2 để không mất gì.
2. Không mất gì: **mở rộng ổ đĩa** của máy DB (hoặc giải phóng thứ khác, không phải WAL), khởi động. DB tự crash recovery.
3. Giải phóng máy archive theo đúng chính sách giữ, bằng công cụ, không bằng `rm`. Archive tự chạy tiếp và `pg_wal` co lại.
4. Lấy ngay một base backup mới và chạy khôi phục thử.

**4.** File WAL cuối vào được archive là trước 02:10, nên PITR mất khoảng **một giờ**. Replica thì chỉ mất 0,3 giây. Con số "RPO 60 giây" trong tài liệu không còn đúng từ 02:10 mà không ai biết.

**5.** (a) `failed_count` của `pg_stat_archiver` tăng, hoặc `now() - last_archived_time > 5 phút`. (b) `pg_wal` lớn hơn 3 lần `max_wal_size`. Thêm: dung lượng còn lại của máy archive.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. RPO: mất bao nhiêu *dữ liệu*; RTO: dừng bao lâu. Sổ cái kế toán cuối ngày: không được mất bút toán nào (RPO gần 0) nhưng dừng vài giờ ban đêm chấp nhận được.
2. Replica sao chép cả lệnh sai trong mili giây và không quay ngược được. Nó chống máy hỏng, không chống con người hay bug.
3. Bản chép không nhất quán, nhưng WAL từ checkpoint đầu tới lúc chép xong đủ để sửa mọi page. Điều kiện: có `backup_label` và đủ WAL liên tục trong khoảng đó.
4. Vì mất mọi thay đổi hợp lệ sau thời điểm đó ở *mọi* bảng khác. Khôi phục ra server phụ rồi chép lại đúng phần bị mất.
5. Chỉ có một cách chắc chắn: khôi phục nó ra nơi khác, truy vấn, so số dòng và thời điểm của dòng mới nhất. Tự động hóa và cảnh báo khi quá hạn.
</details>
