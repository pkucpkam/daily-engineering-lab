# DB-02 · Đáp án — WAL, checkpoint & durability

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
**KHÔNG MẤT!** Với cấu hình mặc định (`fsync = on`, `synchronous_commit = on`):
1. Trước khi PostgreSQL trả lời client `COMMIT OK`, bản ghi WAL của giao dịch đó đã được **`fsync()` xuống file tuần tự trong `pg_wal/` trên đĩa** (dù trang dữ liệu trong `shared_buffers` vẫn chưa kịp đẩy ra Heap/Index files!).
2. Khi mất điện và server khởi động lại, cơ chế **Crash Recovery** tự động tìm điểm **Redo Point** của lần `CHECKPOINT` hoàn chỉnh gần nhất, đọc lần lượt mọi bản ghi WAL từ điểm đó trở đi và **tái thực thi (Redo)** toàn bộ giao dịch đã COMMIT lên các trang dữ liệu $\implies$ phục hồi đủ 100% giao dịch đã xác nhận!
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **`synchronous_commit = off` (nhưng vẫn giữ `fsync = on`):**
  - Giao dịch `COMMIT` không đợi lệnh `fsync()`, nên tiết kiệm I/O và tăng TPS. Tiến trình nền `walwriter` vẫn ghi + `fsync` định kỳ mỗi `wal_writer_delay` (`200ms`).
  - **Hậu quả khi mất điện đột ngột:** Có thể bị mất âm thầm tối đa **~3 chu kỳ `wal_writer_delay` (`~0.6 giây`) các giao dịch mới nhất vừa COMMIT**, nhưng **cấu trúc nội tại của cơ sở dữ liệu VẪN TOÀN VẸN 100%** và DB khởi động lại bình thường!
- **`fsync = off` (CẤM TUYỆT ĐỐI trên production):**
  - PostgreSQL không bao giờ ép hệ điều hành ghi thật xuống đĩa cho cả file WAL lẫn file dữ liệu.
  - **Hậu quả khi cúp điện:** Dữ liệu ghi lộn xộn không theo thứ tự WAL-trước-Data-sau (`torn page`, mất chuỗi WAL), dẫn tới **hỏng cấu trúc nhị phân của toàn bộ cơ sở dữ liệu (Database Corruption)** đến mức không thể bật lên được!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Torn Page (`4 KB` vs `8 KB`):** PostgreSQL làm việc với page `8,192 bytes`, trong khi hệ điều hành / ổ đĩa ghi theo block `4,096 bytes`. Nếu cúp điện đúng lúc Checkpointer mới ghi được 4KB đầu ra đĩa (4KB sau còn là dữ liệu cũ), trang đó bị xé đôi (*torn page*) — WAL record delta bình thường sẽ không vá được nửa trang lỗi đó!
- **Vai trò của `full_page_writes = on`:** Lần đầu tiên một trang 8KB bị sửa đổi **ngay sau mỗi Checkpoint**, PostgreSQL ghi **trọn vẹn cả ảnh trang 8,192 bytes (*Full-Page Image*)** vào WAL (thay vì chỉ ghi vài byte delta) để Crash Recovery khôi phục lại nguyên trang sạch!
- **Liên hệ `checkpoint_timeout`:** Nếu `checkpoint_timeout` quá nhỏ (`30s`), mỗi 30 giây vòng đời này lặp lại 1 lần khiến hàng loạt trang nóng đều phải chép lại nguyên 8KB FPI vào WAL $\to$ phình dung lượng WAL cực nhanh và tăng IOPS ghi đĩa nặng nề!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Với **`autoCommit = true` cho 5,000 `INSERT` riêng lẻ**: PostgreSQL buộc phải tạo `5,000` Transaction độc lập và thực hiện tới **`~5,000` lần gọi `COMMIT` $\to$ hàng nghìn lệnh `fsync()` tuần tự** (mất rất nhiều I/O chờ đĩa xác nhận!).
- Khi gộp **5,000 dòng vào 1 `BEGIN ... COMMIT` (hoặc chia lô 500–1000 dòng/batch)**: toàn bộ các dòng được viết liên tiếp vào `wal_buffers` và **CHỈ CẦN DUY NHẤT `1` LẦN `fsync()` lúc kết thúc batch**! Đồng thời dưới tải nhiều luồng đồng thời, PostgreSQL áp dụng **Group Commit**: các thread cùng gọi `COMMIT` trong vài trăm microsecond được gom lại **dùng chung `1` lượt `fsync()` WAL** thay vì mỗi luồng 1 lần!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án (khi có Synchronous Standby Replica):**
1. **`local`:** `COMMIT` chỉ đợi `fsync` vào đĩa cục bộ trên Primary (không đợi Replica — tốc độ nhanh nhưng failover sang Replica có thể thiếu các giao dịch mới nhất!).
2. **`on` (mặc định khi bật `synchronous_standby_names`):** `COMMIT` đợi Primary ghi WAL xuống đĩa **VÀ Standby Replica xác nhận đã nhận + ghi `fsync` WAL xuống đĩa của Replica** (chống mất dữ liệu ngay cả khi Primary cháy nổ, dù câu `SELECT` đọc ngay từ Replica có thể vẫn chậm hơn 1 vài millisecond do Replay lag!).
3. **`remote_apply`:** Mạnh nhất (cho *Read-your-writes* trên Read Replica!) — `COMMIT` chỉ trả về sau khi Standby **đã `fsync` WAL VÀ đã replay/apply xong thay đổi lên dữ liệu thực để query được trên Standby**!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Theo kết quả đo thật trong lab trên PG 14.15:
   - Trước 2,000 `INSERT`: `0/17207A0`
   - Sau 2,000 `INSERT`: `0/179C788` $\implies$ sinh ra **`507,880` bytes WAL** (`~254 bytes/dòng` bao gồm cả Heap header + B-Tree PK entry + ảnh trang FPI nếu chạm trang mới).
   - Sau `CHECKPOINT`: `0/179C838` $\implies$ tổng **`508,056` bytes** (`CHECKPOINT` ghi thêm `176 bytes` bản ghi Checkpoint Record để làm cột mốc Redo mới!).
2. Bởi vì các thư viện Embedded / Testcontainer thường tắt `fsync = off` mặc định để ép test unit chạy nhanh, nên nếu không truyền tường minh `.setServerConfig("fsync", "on")`, `synchronous_commit = on` vẫn **không hề gọi OS `fsync()`**, làm bài đo sai hoàn toàn thực tế production!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Số đo thật trên máy lab (NVMe SSD Windows, 4 threads x 120 auto-commit tx, `fsync = on`):
   - `synchronous_commit = on`: `157 ms` (**`3,057.3 TPS`**)
   - `synchronous_commit = off`: `126 ms` (**`3,809.5 TPS`**)
   - **Đánh đổi:** Bật `off` giúp tăng TPS (càng cách biệt `5x–30x` trên ổ đĩa cloud EBS không có cache RAM vật lý hoặc chạy 1 thread không gộp Group Commit), đổi lại có thể mất `~3 * wal_writer_delay` (`~600 ms`) giao dịch cuối nếu máy chủ chết đột ngột.
2. Trên Docker + `pgbench` (`scripts/wal-pgbench.sql`): dùng `-c 8` (8 client connections), `-j 4` (4 worker threads pgbench), `-T 10` (chạy benchmark trong 10 giây) — chạy cả 2 lượt với `synchronous_commit = on` và `off` để so sánh độ chênh TPS ổn định lâu dài!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Trong môi trường sử dụng **Connection Pool (`HikariCP`)**, kết nối vật lý tới PostgreSQL **không bị đóng khi app gọi `conn.close()`**, mà được trả về pool để tái sử dụng cho hàng nghìn request tiếp theo!
- Nếu bạn chạy `SET synchronous_commit = 'off'` (không có từ khóa **`LOCAL`**), thiết lập đó áp dụng lên **toàn bộ phiên (`SESSION`) của kết nối đó mãi mãi**! Lượt sau khi 1 transaction **chuyển tiền / trừ ví** mượn trúng lại kết nối đó từ HikariCP, nó sẽ thừa hưởng lén `synchronous_commit = off` và mất an toàn dữ liệu!
- Ngược lại, **`SET LOCAL synchronous_commit = 'off'`** chỉ có tác dụng trong đúng giao dịch `BEGIN ... COMMIT/ROLLBACK` hiện tại; kết thúc transaction, PostgreSQL **tự động reset về mặc định `on`**!
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Sự cố 1 (`pg_wal/` phình 180 GB do Logical Replication Slot chết):**
- **Cơ chế gây phình:** Khi có một Replication Slot tên `debezium_test_slot` ở trạng thái `active = false`, PostgreSQL buộc phải giữ nguyên mọi file WAL từ vị trí `restart_lsn` mà Debezium đọc dở lần cuối để chờ nó kết nối lại $\implies$ ngăn Checkpoint tái sử dụng / xóa các file WAL cũ khiến `pg_wal/` phình vô hạn dù dữ liệu bảng chỉ 18 GB!
- **Xử lý khẩn cấp (KHÔNG BAO GIỜ chạy `rm` xóa tay file bên trong `pg_wal/` vì sẽ hỏng DB!):**
  1. Dọn tạm ít log hệ thống không quan trọng (`/var/log/...`) hoặc mở rộng volume ổ cứng vài GB đủ để PostgreSQL có thể khởi động lên được.
  2. Ngay khi vào được `psql`, kiểm tra slot chết: `SELECT slot_name, active, pg_size_pretty(pg_wal_lsn_diff(pg_current_wal_lsn(), restart_lsn)) FROM pg_replication_slots;`.
  3. Xóa bỏ slot thử nghiệm quên tắt: **`SELECT pg_drop_replication_slot('debezium_test_slot');`**, rồi chạy **`CHECKPOINT;`** để PostgreSQL tự thu hồi an toàn hơn 170 GB trong `pg_wal/`!
- **Phòng ngừa vĩnh viễn (PostgreSQL 13+):** Đặt tham số **`max_slot_wal_keep_size = '20GB'`** trong `postgresql.conf` — nếu một consumer/replica chết làm WAL tích quá 20 GB, PostgreSQL tự đánh dấu invalidate slot đó để bảo vệ sự sống của Primary DB!

**2. Sự cố 2 (`checkpoints are occurring too frequently` mỗi 42s):**
- **Nguyên nhân:** Vì tốc độ ghi WAL lớn hơn `512 MB` (`max_wal_size`) trong vòng chưa tới 5 phút nên PostgreSQL chưa kịp chờ `checkpoint_timeout` đã bị **cưỡng bức chạy Checkpoint liên tục mỗi 42 giây**! Kết hợp **`checkpoint_completion_target = 0.5`** ép đẩy toàn bộ Dirty Pages dồn nén trong nửa đầu chu kỳ, đồng thời mỗi lần checkpoint kết thúc lại kích hoạt **`full_page_writes`** làm phình thêm hàng đống ảnh 8KB vào WAL $\implies$ càng nhanh đụng ngưỡng `512MB` nữa!
- **Cấu hình tuning chuẩn production:**
  - `max_wal_size = '8GB'` (hoặc `16GB` tùy dung lượng ổ đĩa, đủ chứa WAL cho 15–30 phút).
  - `checkpoint_timeout = '15min'` (giảm tần suất kích hoạt FPI 8KB sau checkpoint).
  - `checkpoint_completion_target = 0.9` (dàn đều I/O flush suốt 90% khoảng thời gian giữa 2 checkpoint thay vì dồn cục!).
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

**Trang Heap/Index thật thường CHƯA ghi xuống đĩa** (chúng vẫn là Dirty Pages trong RAM `shared_buffers`). Thứ **ĐÃ được ghi bằng `fsync()` xuống đĩa** (với cấu hình mặc định `synchronous_commit = on`, `fsync = on`) là **bản ghi WAL record** tương ứng nằm tuần tự trong `pg_wal/`. Nếu sập điện, Crash Recovery sẽ dùng WAL tái tạo lại đầy đủ thay đổi từ `CHECKPOINT` gần nhất.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

**Checkpointer** định kỳ ghi toàn bộ Dirty Pages trong `shared_buffers` ra data files và ghi cột mốc **Redo Point** xuống `pg_control` để giới hạn thời gian khôi phục sau crash. Phải bật **`full_page_writes = on`** vì ổ đĩa/OS ghi block `4 KB` trong khi trang PG rộng `8 KB`: nếu cúp điện giữa lúc ghi 1 trang sẽ sinh ra **Torn Page** (4KB mới + 4KB cũ) không thể dùng WAL delta thường vá lại được; ảnh FPI 8KB đầy đủ giúp hồi phục nguyên vẹn trang đó.
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

- **`synchronous_commit = off`** (giữ `fsync = on`): Khi `COMMIT` không đợi `fsync()` WAL; nếu cúp điện **có thể mất ~`0.6s` giao dịch cuối cùng** nhưng **KHÔNG bao giờ làm hỏng cấu trúc DB**.
- **`fsync = off`**: Không bao giờ ép đĩa flush cả WAL lẫn data files; nếu cúp điện **làm hỏng cấu trúc nhị phân của toàn bộ DB (Database Corruption)** đến mức không thể khởi động lại!
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

Vì sau **mỗi lần Checkpoint kết thúc**, lần sửa đổi đầu tiên vào mỗi trang 8KB trên `shared_buffers` bắt buộc phải ghi **nguyên ảnh đầy đủ `8,192 bytes` (`full_page_writes`)** vào file WAL! Nếu Checkpoint diễn ra dày đặc mỗi phút 1 lần, phần lớn các trang nóng liên tục phải chụp lại ảnh 8KB đẩy ra đĩa $\implies$ làm phình file `pg_wal/` và bão hòa Disk IOPS!
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

- **Streaming Physical Replication (`wal_level = replica`):** Primary phát từng dòng bytes WAL sang Standby để Standby replay chính xác biến động vật lý của từng trang đĩa theo gần thời gian thực.
- **Logical Replication / CDC (`wal_level = logical`):** Ghi thêm ngữ nghĩa thay đổi từng dòng logic (INSERT/UPDATE/DELETE theo khóa) vào WAL để công cụ như Debezium xuất event sang Kafka hoặc migrate đa phiên bản.
</details>
