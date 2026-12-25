# DIST-07 · Đáp án — Thời gian & thứ tự

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) monotonic. (b) không phải đồng hồ: `LocalDate`, không múi giờ. (c) monotonic. (d) wall, UTC, tốt nhất từ DB. (e) không đồng hồ nào: version. (f) wall, có biên lệch.
</details>

### E2
<details><summary>Xem đáp án</summary>

70 ppm × 86.400 s ≈ **6 giây** mỗi ngày; 30 ngày ≈ 3 phút. Sau một ngày, 2 giây < 6 giây: có thể đảo.
</details>

### E3
<details><summary>Xem đáp án</summary>

p1=1, p2=2, p3=3. q1=1, q2=max(1,2)+1=3, q3=4. p4=max(3,4)+1=5. r1=1, r2=2.
p3 (3) và q3 (4): đồng thời dù L nhỏ hơn. r2 (2) và q3 (4): đồng thời, R không trao đổi với ai. Số nhỏ hơn không nói lên gì.
</details>

### E4
<details><summary>Xem đáp án</summary>

Trước; đồng thời (vị trí 2 nhỏ hơn, vị trí 3 lớn hơn); trước; cùng một phiên bản.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lệch 0: vẫn có thể mất khi trùng mili giây. Lệch càng lớn so với khoảng cách hai lần ghi thì tỉ lệ mất càng gần **37,5%** với 3 lần sửa: lần cuối phải rơi vào node chậm (1/2) và ít nhất một trong hai lần trước rơi vào node nhanh (3/4). Khách sửa càng nhiều lần thì giới hạn này càng gần 50%. Version: 0, vì thứ tự do một nơi quyết định.
</details>

### E6
<details><summary>Xem đáp án</summary>

Hay gặp: `System.currentTimeMillis() - start` trong filter; `new Date()` rải rác; `LocalDateTime.now()` dùng múi giờ máy. Sửa: `nanoTime` / Micrometer Timer; tiêm `Clock`.
</details>

### E7
<details><summary>Xem đáp án</summary>

T1 bắt đầu 10:00:00 (`now()` = 10:00:00), commit 10:01:30. Job chạy 10:01:00 thấy bản ghi khác tới 10:00:59, đặt `last = 10:00:59`. T1 commit với `updated_at = 10:00:00` < last: không bao giờ được đọc.

Cách 1: đọc chồng lại 5 phút, bên nhận lũy đẳng: có trùng. Cách 2: CDC/logical replication: đúng thứ tự commit, nặng hơn. Cách 3: chỉ đọc tới trước transaction cũ nhất đang mở (`pg_snapshot_xmin` với cột xid8): không trùng, trễ theo transaction dài nhất.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Bản SG có giờ ở tương lai (2027). Mọi lần sửa có `updated_at` = hôm nay nhỏ hơn, nên thua ở mỗi lần đồng bộ. Tại vùng VN khách thấy số mới cho tới khi đồng bộ chạy.
2. Timestamp sai đã nằm trong *dữ liệu*, đã lan ra 3 vùng.
3. Không thể chỉ sửa bằng giao diện. Dừng đồng bộ → với từng bản ghi, tìm lần sửa thật mới nhất từ audit log của các vùng → ghi cùng giá trị và `updated_at` hợp lệ ở **cả ba vùng** (hoặc xóa ở hai vùng rồi đồng bộ lại từ một) → bật lại. Sửa ở một vùng trong khi đồng bộ đang chạy thì bản 2027 từ vùng khác lại thắng.
4. Từ chối ghi có timestamp vượt giờ hiện tại quá 1 phút; dùng `max(now, last + 1)` cho từng bản ghi; alert NTP; node lệch > 500 ms tự rút khỏi cụm.
5. Mỗi khách có một vùng chủ, version do DB vùng chủ cấp; hoặc vector clock theo vùng và giao diện giải xung đột. Vì sửa đồng thời hiếm với danh bạ, vùng chủ là đơn giản nhất.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Đo khoảng: `nanoTime`. Giờ thật: `currentTimeMillis`.
2. Node nhanh 3 giây ghi trước vẫn thắng node đúng giờ ghi sau 2 giây.
3. Chỉ biết B không xảy ra trước A.
4. Đồng thời.
5. Transaction commit muộn mang giờ bắt đầu cũ hơn mốc đã đọc.
</details>
