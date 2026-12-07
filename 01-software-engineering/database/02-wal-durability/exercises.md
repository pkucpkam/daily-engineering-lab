# DB-02 · Bài tập — WAL, checkpoint & durability

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm WAL vs Dirty Pages, Checkpoint/FPI, `synchronous_commit` vs `fsync` & Replication | 5 | 25' |
| 🟡 L2 — Apply | Đo LSN/WAL bytes trên PG 14.15, đo TPS `sync_commit on/off` & phân loại tx | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Đĩa `pg_wal` đầy 100% sập DB + Bão I/O mỗi 5 phút do Checkpoint | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Ngay tích tắc sau khi `COMMIT` trả về thành công, mất điện đột ngột toàn bộ Server — liệu dữ liệu trong `shared_buffers` chưa kịp flush có bị mất không?
Dựa vào quy trình **Write-Ahead Logging (`pg_wal`)** và bước **Crash Recovery** (Redo Point của lần `CHECKPOINT` gần nhất), chứng minh PostgreSQL khôi phục lại giao dịch vừa `COMMIT` ra sao nếu `synchronous_commit = on` và `fsync = on`.

---

### E2. So sánh hai hậu quả: chỉnh `synchronous_commit = off` vs `fsync = off`
Một kỹ sư trẻ thấy hệ thống ghi chậm nên muốn tắt một trong hai cờ trên để tăng tốc. Giải thích sự khác biệt sinh tử giữa 2 cờ này nếu hệ điều hành crash hoặc rút dây nguồn đột ngột.

---

### E3. Vì sao phải có `full_page_writes = on`? Và nó liên hệ gì tới `checkpoint_timeout`?
Giải thích bài toán **Torn Page** giữa OS block size (`4 KB`) và PostgreSQL heap page size (`8 KB`), và lý do tại sao đặt `checkpoint_timeout = 30s` làm dung lượng WAL phình to đột ngột.

---

### E4. Vì sao `COMMIT` bằng `autoCommit = true` cho 5,000 lệnh `INSERT` đơn lẻ lại sinh chi phí khác hẳn gộp vào 1 `BEGIN ... COMMIT`?
Phân tích ở tầng hệ điều hành (`fsync`) và **WAL Group Commit** của PostgreSQL.

---

### E5. Ba chế độ đồng bộ replication với `synchronous_commit`: `local`, `on`, `remote_apply`
Khi cấu hình PostgreSQL Primary + 1 Synchronous Standby Replica (`synchronous_standby_names = 'standby1'`), giải thích điều kiện để lệnh `COMMIT` được trả về cho client ở 3 mức trên.

---

## 🟡 L2 — Apply

### E6. Đo `pg_current_wal_lsn()` và kích thước bản ghi WAL sau 2,000 `INSERT` + `CHECKPOINT`
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B verify exec:java` trong `./lab/` và đọc kết quả phần `[1]` và `[2]` của `WalLabRunner.java`. Để ý chênh lệch byte giữa `lsnAfterInserts` và `lsnAfterCheckpoint`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu con số WAL bytes sinh ra sau `2,000` inserts (**`507,880` bytes**) và sau khi gọi cưỡng bức `CHECKPOINT` (**`508,056` bytes**, tăng thêm `176` bytes bản ghi checkpoint).
3. Kiểm tra lại trong code `WalLabRunner`: tại sao chúng ta phải bật tường minh `.setServerConfig("fsync", "on")` trên `EmbeddedPostgres.builder()` mới đo đúng hiệu ứng durability thật?

---

### E7. Đo TPS với `synchronous_commit = on` vs `off` (và chạy thêm với `pgbench` trên Docker)
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem output `[3]` trong `WalLabRunner.java` và kịch bản chuẩn `pgbench` ở [scripts/wal-pgbench.sql](./lab/scripts/wal-pgbench.sql). Trên Windows NVMe với 4 thread dùng Group Commit, `on` vs `off` đo được `3,057.3 vs 3,809.5 TPS`; thử giải thích vì sao khoảng cách sẽ giãn rộng hơn nhiều khi test 1 thread đơn lẻ trên HDD/EBS cloud!

</details>

1. Ghi lại số TPS đo trên máy lab ở phần `[3]` và giải thích nguyên nhân có thể mất `~0.6s` giao dịch khi dùng `synchronous_commit = off`.
2. Đọc script `scripts/wal-pgbench.sql`: nếu muốn chạy benchmark chuyên sâu tách rời ảnh hưởng Write Cache trên Linux Docker, bạn dùng cờ nào của `pgbench` (`-c`, `-j`, `-T`)?

---

### E8. Áp dụng `SET LOCAL synchronous_commit` theo từng loại Transaction
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [WalSessionDurabilityHelper.java](./lab/solutions/WalSessionDurabilityHelper.java). Chú ý dùng `SET LOCAL` bên trong `BEGIN ... COMMIT` để cấu hình chỉ có hiệu lực cho **đúng transaction hiện tại**, tự reset về `on` sau khi kết thúc giao dịch (an toàn với HikariCP connection pool!).

</details>

Chạy `java .\solutions\WalSessionDurabilityHelper.java` và trả lời câu hỏi quan trọng sau:
**Vì sao trong ứng dụng dùng HikariCP connection pool, bắt buộc phải dùng `SET LOCAL synchronous_commit = 'off'` (chỉ trong block transaction) thay vì `SET synchronous_commit = 'off'` (session-level)?**

---

## 🔴 L3 — Deep

### E9. Ticket Production: Ổ đĩa `pg_wal` phình 100% lúc 3 giờ sáng làm sập DB & Mỗi 5 phút ứng dụng bị nghẽn ghi
Trong cùng một tuần bạn nhận 2 sự cố DB PostgreSQL 14 trên production:

**Sự cố 1 (Primary Database Crash vì `PANIC: could not write to file "pg_wal/...": No space left on device`):**
- Một tuần trước, team Data thử nghiệm kết nối Debezium Kafka đọc `wal_level = logical` bằng cách tạo một **Logical Replication Slot tên `debezium_test_slot`**.
- Sau 1 ngày thử nghiệm, họ tắt container Debezium đi nhưng **quên không chạy `pg_drop_replication_slot`**.
- Một tuần sau, dù tổng dung lượng toàn bộ các bảng dữ liệu chỉ có `18 GB`, thư mục **`pg_wal/` phình lên tới `180 GB`** nuốt trọn ổ cứng và khiến cả cụm database sập cứng!

**Sự cố 2 (Throughput Spike & IOPS 100% đúng chu kỳ mỗi 5 phút):**
- Cấu hình hiện tại: `checkpoint_timeout = 5min`, `max_wal_size = 512MB`, `checkpoint_completion_target = 0.5`.
- Log DB ghi nhận dày đặc: `LOG: checkpoints are occurring too frequently (42 seconds apart)`!

**Yêu cầu:**
1. Giải thích **cơ chế nội bộ làm `pg_wal/` phình tới `180 GB` ở Sự cố 1** dù chẳng có ai chạy truy vấn nào bất thường, nêu các lệnh khẩn cấp để cứu DB lúc ổ đĩa đầy 100%, và viết cấu hình PostgreSQL **ngăn vĩnh viễn lỗi này lặp lại**.
2. Phân tích **tại sao log báo `checkpoints occurring too frequently` ở Sự cố 2** (`max_wal_size = 512MB` quá nhỏ + `full_page_writes` tự khuếch đại!), và đề xuất bộ 3 thông số tuning chuẩn (`checkpoint_timeout`, `max_wal_size`, `checkpoint_completion_target`).

<details><summary>💡 Hint</summary>

- **Sự cố 1:** Inactive replication slot ép Primary giữ lại mọi file WAL kể từ `restart_lsn` của slot đó! Khẩn cấp: `SELECT pg_drop_replication_slot('debezium_test_slot');` (không xóa tay file trong `pg_wal/` bằng `rm`!). Phòng ngừa vĩnh viễn trên PG 13+: cài **`max_slot_wal_keep_size = '20GB'`** để tự ngắt slot chết trước khi nổ ổ đĩa!
- **Sự cố 2:** `max_wal_size = 512MB` quá bé so với tốc độ ghi hệ thống khiến DB chưa kịp tới `5min` đã phải ép chạy Checkpoint sau mỗi `42 giây`; mỗi lần checkpoint xong lại kích hoạt **`full_page_writes`** đẩy ồ ạt các trang 8KB vào WAL $\implies$ càng nhanh chạm trần `512MB` lần nữa (*Vòng xoáy tự khuếch đại!*). Tăng `max_wal_size` lên `8GB–16GB`, `checkpoint_timeout = 15min–30min`, `checkpoint_completion_target = 0.9`.

</details>
