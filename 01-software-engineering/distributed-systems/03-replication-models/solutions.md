# DIST-03 · Đáp án — Replication

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Bất đồng bộ: `0,3 × 2.000 = 600`. `on` và `remote_apply`: 0. Độ trễ COMMIT: bất đồng bộ = fsync tại chỗ; `on` thêm một vòng mạng + fsync ở replica; `remote_apply` thêm thời gian replay, và replica bận truy vấn thì COMMIT trên primary cũng chậm.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Leader-follower, đồng bộ `ANY 1`. (b) Multi-leader (mỗi thiết bị), cần quy tắc gộp/CRDT. (c) Leaderless hoặc log (Kafka): ghi nhiều, không sửa, mất lẻ tẻ chịu được. (d) Leader-follower theo vùng: mỗi khách có một vùng chủ. Trông như multi-leader nhưng tránh được xung đột.
</details>

### E3
<details><summary>Xem đáp án</summary>

Chịu 2 node chết → W ≤ 3 và R ≤ 3; R+W ≥ 6 → chỉ (3,3). Đọc nhiều: muốn R=1 thì W=5: một node chết là không ghi được. Không có miễn phí.
</details>

### E4
<details><summary>Xem đáp án</summary>

LWW cả dòng: bản vùng 2 thắng nhờ đồng hồ nhanh, dù ghi trước → `C, 20`; người ở vùng 1 mất `B` mà không được báo. Gộp trường: `price=20`; `title` vẫn xung đột B/C, lại phải LWW hoặc hỏi người dùng.
</details>

### E5
<details><summary>Xem đáp án</summary>

Xu hướng: rảnh → vài ms; ghi dồn → tăng vì replay phần lớn chạy một tiến trình; truy vấn dài trên replica + primary vacuum → replay dừng tới `max_standby_streaming_delay` (mặc định 30 s) rồi hủy truy vấn.
</details>

### E6
<details><summary>Xem đáp án</summary>

Runbook tốt có: điều kiện được phép failover; **chặn primary cũ trước**; kiểm tra LSN từng replica, chọn mới nhất; `pg_promote()`; chuyển client; kiểm chứng ghi; tạo lại replica (`pg_rewind`); ghi lại số giao dịch mất. Bước hay quên: chặn primary cũ.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lịch sử điển hình: W(v2) tới node 1 rồi treo. R1 hỏi {1,2} → v2. R2 (sau R1) hỏi {2,3} → v1. Vi phạm. Thêm read repair *đồng bộ* (R1 ghi v2 cho node 2 trước khi trả lời) thì lịch sử này biến mất, đổi lại đọc chậm hơn.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. node1 không có quy tắc "mất đa số thì tự hạ". Từ góc nhìn của nó, các replica đã chết và nó vẫn khỏe.
2. Cả hai tiếp tục cùng sequence từ gần cùng giá trị: hai đơn *khác nhau* có **cùng id**. Email, cổng thanh toán, kho đã nhận id đó.
3. Hai node rẽ nhánh từ cùng một LSN: hai timeline. WAL của node này không áp lên node kia được. `pg_rewind` sẽ *vứt* nhánh của node1.
4. (1) Dừng ghi ở node1 ngay, giữ nguyên dữ liệu, sao lưu cả hai. (2) Tìm LSN/thời điểm rẽ nhánh. (3) Xuất các đơn tạo/sửa trên node1 sau 02:10. (4) Tìm id trùng; cấp id mới cho đơn từ node1, lưu bảng ánh xạ cũ→mới. (5) Nhập vào node2 theo nghiệp vụ: kiểm tra lại tồn kho. (6) Đối soát với cổng thanh toán theo mã giao dịch của họ, không theo id nội bộ. (7) Báo khách bị ảnh hưởng. (8) Dựng lại node1 làm replica.
5. Patroni + etcd ba rack: node1 mất khóa thì tự hạ sau TTL; `synchronous_standby_names`: node1 không có standby thì không commit được, tự chặn; ID không phụ thuộc node (UUIDv7); alert "hai node cùng `pg_is_in_recovery() = false`".
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Xem bảng §3.2.
2. Mất liên lạc → promote → node cũ vẫn nhận ghi. Quorum + tự hạ; fencing.
3. Ghi dở tới một node; hai người đọc hỏi hai tập khác nhau.
4. Mỗi leader kiểm tra trên bản của mình; hai lần rút hợp lệ riêng lẻ, cộng lại thì âm.
5. Nó sao chép cả sai lầm.
</details>
