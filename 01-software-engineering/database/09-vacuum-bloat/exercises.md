# DB-09 · Bài tập — VACUUM, autovacuum & bloat

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 20' |
| 🟡 L2 — Apply | Đo bloat, XID age & chặn VACUUM | 3 | 60–90' |
| 🔴 L3 — Deep | Điều tra bloat 100GB & wraparound emergency | 1 | 2h |

---

## 🟢 L1 — Recall

### E1. Plain `VACUUM` sau khi dọn hết `50,000` dead tuples
Trong bước `[4]` của lab ([VacuumLabRunner.java](./lab/src/main/java/com/lab/db/VacuumLabRunner.java)), `deadTupleCount` tụt từ `50,000` về `0`, nhưng `heapBytes` vẫn giữ nguyên `12,181,504` B (`10.9×` baseline). Nếu lúc này bạn chạy **`INSERT` thêm `40,000` dòng mới** vào bảng `bloat_orders` (không có `VACUUM FULL`), dung lượng `heapBytes` có tăng vọt lên `24 MB` không? Tại sao?

### E2. Tại sao câu `SELECT` thông thường cũng có thể chặn `VACUUM`?
Trong lab `[3a]` và `[3b]`, transaction `staleTx` không hề `INSERT`/`UPDATE`/`DELETE` một dòng nào — nó chỉ chạy mỗi `SELECT COUNT(*) FROM bloat_orders` dưới chế độ `REPEATABLE READ` rồi giữ kết nối mở. Làm sao một transaction **chỉ đọc** lại khiến `VACUUM` không dọn nổi 1 dead tuple nào?

### E3. Công thức kích hoạt `autovacuum` và ngưỡng chống XID wraparound
Tính hai con số cho một bảng `events` có `80,000,000` dòng:
1. Dùng giá trị mặc định (`autovacuum_vacuum_threshold = 50`, `autovacuum_vacuum_scale_factor = 0.2`), cần tối thiểu bao nhiêu dead tuples mới tự động vacuum?
2. Nếu bảng này là bảng **chỉ `INSERT` (append-only, 0 `DELETE/UPDATE`)** trên PostgreSQL 14, `autovacuum` có bao giờ chạy trên bảng đó không? (Gợi ý: nhớ ngưỡng `autovacuum_freeze_max_age` và `insert_scale_factor`).

### E4. Phân biệt `VACUUM FULL` vs `pg_repack`
Đúng hay Sai + Giải thích: *"Để thu hồi 80 GB dung lượng trống bên trong bảng `orders` 100 GB trên production mà không ảnh hưởng user, DBA có thể tranh thủ giờ vắng buổi trưa chạy `VACUUM FULL orders;` vì câu lệnh đó chạy khá nhanh."*

### E5. Ba thủ phạm ngoài transaction quên commit trên primary
Ngoài câu `idle in transaction` trên primary, kể tên thêm **2 thủ phạm khác** trong kiến trúc PostgreSQL có thể giữ `OldestXmin` không tiến lên được khiến bloat phình to trên primary.

---

## 🟡 L2 — Apply

### E6. Quan sát hành vi "Tail Page Truncation" hiếm hoi của Plain `VACUUM`
**Bối cảnh:** Đọc lại cơ chế ở README §3.2 — plain `VACUUM` *có thể* thu gọn dung lượng OS ở đuôi file **chỉ nếu nhiều page cuối cùng trống trơn (0 live tuples)**.
**Yêu cầu:**
1. Tạo bảng thử nghiệm `10,000` dòng (`id = 1..10000`, `autovacuum_enabled = false`) trong SQL hoặc test JUnit copy từ [`VacuumBloatLab.java`](./lab/src/main/java/com/lab/db/VacuumBloatLab.java).
2. Thử **2 kịch bản xóa 90% dữ liệu**:
   - **Case A (`DELETE FROM tbl WHERE id > 1000`):** Xóa 9,000 dòng ở phần đuôi bảng → chạy `VACUUM tbl;` → đo `pg_relation_size('tbl')`.
   - **Case B (`DELETE FROM tbl WHERE id <= 9000`):** Xóa 9,000 dòng ở phần đầu bảng (giữ lại `id 9001..10000` nằm ở các page cuối!) → chạy `VACUUM tbl;` → đo `pg_relation_size('tbl')`.
3. So sánh kích thước heap OS của Case A vs Case B và giải thích rõ!
**Tiêu chí hoàn thành:**
- [ ] Có số đo `pg_relation_size` trước và sau `VACUUM` của cả Case A và Case B
- [ ] Giải thích chính xác sự khác biệt từ 10× về gần 1/10 giữa Case A và Case B

<details><summary>💡 Hint</summary>

`1..1000` nằm gọn trong vài chục page đầu tiên; xóa `id > 1000` để lại toàn bộ dải page cuối trống 100% → plain `VACUUM` được phép cắt bỏ các page cuối (*tail truncation*) trả đĩa OS! Ngược lại khi giữ `9001..10000` ở cuối file, phần đuôi có live tuple làm plain `VACUUM` bất lực giữ nguyên toàn bộ 100% file cũ!
</details>

### E7. Tính ngưỡng `autovacuum` tối ưu & viết `AutovacuumThresholdCalculator` nâng cao
**Bối cảnh:** Mở [`solutions/AutovacuumThresholdCalculator.java`](./lab/solutions/AutovacuumThresholdCalculator.java).
**Yêu cầu:**
1. Bổ sung vào calculator một hàm tính **số giờ/phút ước tính giữa 2 lần `autovacuum`** dựa trên tốc độ `updatesPerSecond` của bảng.
2. Cho bảng `50,000,000` rows nhận trung bình `500` `UPDATE`/giây: tính chu kỳ tự kích hoạt với `scale_factor = 0.2` vs `scale_factor = 0.01`, kèm số MB bloat tích tụ giữa hai lần vacuum (giả sử `250 bytes/tuple`).
3. Thêm ước tính thời gian chạm ngưỡng `autovacuum_freeze_max_age = 200,000,000` với tốc độ `3,000 write tx/giây`.
**Tiêu chí hoàn thành:**
- [ ] Chạy được bằng JDK 21 (`java ...`)
- [ ] In ra bảng kết quả định lượng (giờ, GB bloat, thời gian chạm freeze age)

<details><summary>💡 Hint</summary>

Ở `500 UPDATE/s`: với `scale_factor = 0.2`, cần `10,000,050` dead tuple → `20,000 giây (~5.55 giờ)` mới vacuum 1 lần, tích lũy `~2.5 GB` dead tuples + bloat index! Còn với `3,000 write XID/s`, `200,000,000 / 3,000 ≈ 66,667 giây (~18.5 giờ)` là chạm mốc emergency anti-wraparound freeze!
</details>

### E8. Theo dõi `age(relfrozenxid)` và chứng minh HOT vs non-HOT update trong `VacuumBloatLab`
**Bối cảnh:** Trong [`VacuumBloatLab.java`](./lab/src/main/java/com/lab/db/VacuumBloatLab.java), `CREATE INDEX idx_bloat_seq ON bloat_orders (seq);` ép mỗi `UPDATE bloat_orders SET seq = seq + 1` thành **non-HOT update**, làm phình **cả heap lẫn index** (`indexBytes` tăng từ `188,416` lên `1,163,264` bytes!).
**Yêu cầu:**
1. Thử tạo một biến thể tạm với bảng **`WITH (fillfactor = 65)` và KHÔNG có index trên cột `seq`** (hoặc `UPDATE bloat_orders SET note = ...`), chỉ cập nhật `seq`.
2. Đo `pg_indexes_size` sau `10` lượt update xem `indexBytes` có còn phình `6.2×` như trước không, và kiểm tra lại với `pg_stat_user_tables` (`n_tup_hot_upd`).
**Tiêu chí hoàn thành:**
- [ ] Ghi lại `indexBytes` khi có `idx_bloat_seq` vs không có `idx_bloat_seq` (`fillfactor = 65`)
- [ ] Giải thích mối liên hệ trực tiếp với HOT update trong [DB-01](../01-storage-page-heap-toast/README.md)

<details><summary>💡 Hint</summary>

Khi bỏ index trên `seq` và đặt `fillfactor = 65` (chừa `35%` chỗ trống trên mỗi trang), `UPDATE seq` trở thành **HOT update** — các dead tuple trên trang được **in-page HOT pruning** thu hồi ngay trong các lượt update tiếp theo mà không cần phình `idx_bloat_orders_pkey` chút nào (`indexBytes` gần như giữ nguyên `~188 KB`!).
</details>

---

## 🔴 L3 — Deep

### E9. Khẩn cấp PROD-3812: Cảnh báo Anti-Wraparound & `VACUUM` chạy không dừng nhưng `n_dead_tup` không giảm!
**Tình huống (Ticket PROD-3812):**
Sáng thứ Bảy, hệ thống nhận liên tiếp 3 cảnh báo từ RDS PostgreSQL 14:
1. `Disk usage` tăng tuyến tính từ `400 GB` lên `890 GB` dù tổng số dòng nghiệp vụ mới tăng có 5%.
2. Các worker **`autovacuum: VACUUM public.payments (to prevent wraparound)`** chạy chiếm 100% quota I/O suốt 14 tiếng đồng hồ liên tục, thậm chí trên log hiện `oldest xmin` vẫn tụt hậu 2 ngày.
3. Khi kiểm tra nhanh các bảng lớn nhất:
   - `pg_database`: `datfrozenxid age = 1,450,000,000` (đã qua mức `1.45 tỷ`, đang tiến sát giới hạn `~2 tỷ`!).
   - `pg_stat_activity`: **KHÔNG thấy session `idle in transaction` nào kéo dài quá 10 giây**!
   - `pg_replication_slots`: có một slot **`cdc_debezium_analytics`** (`slot_type = logical`, `active = false`, `xmin = NULL`, `catalog_xmin = 2104501200`) nhưng **cũng thấy một slot `standby_reporting` (`slot_type = physical`, `active = true`, `xmin = 2104501200`)**.
   - Ngoài ra trên `pg_prepared_xacts` trả về `0` dòng.

**Yêu cầu:**
1. Phân tích **tại sao không có `idle in transaction` trên `pg_stat_activity` mà `VACUUM (to prevent wraparound)` vẫn kẹt ở `oldest xmin` cách đây 2 ngày**? Đâu là thủ phạm trực tiếp?
2. Giải thích **nguy cơ sống còn** nếu không xử lý trước khi `datfrozenxid age` chạm `~2 tỷ` (`~2^31 - offset`).
3. Trình bày **quy trình từng bước xử lý an toàn** (thứ tự thực hiện, lệnh kiểm tra, lệnh xử lý `slot`, cách chạy `VACUUM (FREEZE)` tăng tốc mà không sập I/O, và phương án dọn `490 GB` bloat sau khi dứt điểm khẩn cấp).

**Tiêu chí hoàn thành:**
- [ ] Xác định đúng thủ phạm `xmin = 2104501200` trên replication slot (vì sao `catalog_xmin` vs `xmin` khác nhau!)
- [ ] Chỉ ra cách xử lý khẩn cấp giảm `age` tránh wraparound shutdown trước rồi mới dọn disk bloat sau
- [ ] Có giải pháp phòng ngừa dài hạn cho cả slot CDC lẫn physical standby

<details><summary>💡 Hint</summary>

1. Hãy soi kỹ sự khác nhau giữa 2 slot trong đề:
   - `cdc_debezium_analytics` (`active = false`, `xmin = NULL`, `catalog_xmin = 2104501200`): logical slot chỉ giữ **`catalog_xmin`** (chặn vacuum catalog `pg_class`/`pg_attribute` và giữ lại **WAL** trên đĩa), **KHÔNG giữ data table `xmin`** trừ khi kết nối lại/tùy trường hợp catalog!
   - `standby_reporting` (`physical`, `active = true`, **`xmin = 2104501200`**!): có **`hot_standby_feedback = on`** trên Read Replica đang chạy một **query báo cáo 2 ngày chưa xong** hoặc một `idle in transaction` nằm **BÊN PHÍA READ REPLICA** chứ không nằm trên Primary `pg_stat_activity`! Replica gửi ngược `xmin` về Primary qua physical slot, khiến **`VACUUM` trên Primary bất lực toàn tập!**
2. Ngay lập tức kiểm tra `pg_stat_activity` **trên chính Read Replica (`standby_reporting`)**, hoặc tạm tắt `hot_standby_feedback = off` / ngắt query dài trên Replica đó để giải phóng `xmin` ngay lập tức, sau đó nâng `vacuum_cost_limit` và chạy **`VACUUM (FREEZE, VERBOSE) public.payments;`** để kéo `age(datfrozenxid)` tụt nhanh về mức an toàn!
</details>
