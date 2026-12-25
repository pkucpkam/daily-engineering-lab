# DIST-14 · Đáp án — Distributed locks & fencing

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Hiệu quả. (b) Đúng → DB. (c) Tùy: gửi đôi báo cáo nội bộ là phiền, không phải thảm họa: hiệu quả + bảng "đã gửi". (d) Hiệu quả, trừ khi hợp đồng phạt. (e) Đúng → unique.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. Chết giữa setnx và expire: khóa vĩnh viễn. 2. TTL 10 s < p99 14 s: hai người cùng làm hơn 1% số lần. 3. Xóa không kiểm tra chủ: A xóa khóa của B, C vào cùng B. 4. Không `finally`: exception giữ khóa tới hết hạn. 5. Giá trị cố định "x" nên không phân biệt được chủ. 6. Không fencing.
</details>

### E3
<details><summary>Xem đáp án</summary>

Còn `10 − 1,2 = 8,8 s`. Node restart mất khóa: giờ có 2 node chưa từng cấp + 1 node vừa mất = 3 → người khác **lấy được**. Vì vậy tài liệu Redis khuyên bật fsync hoặc để node chết nghỉ quá một TTL rồi mới vào lại.
</details>

### E4
<details><summary>Xem đáp án</summary>

`UPDATE … WHERE qty >= n`. `CREATE UNIQUE INDEX ON cart(customer_id) WHERE status = 'OPEN'`. `FOR UPDATE SKIP LOCKED`. Cột `version`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Không kiểm tra: có ghi đè sai. Kiểm tra khóa trước khi ghi: ít hơn nhưng *khác 0*. Fencing: 0. Nếu bản "kiểm tra trước" ra 0, hãy tăng xác suất dừng giữa kiểm tra và ghi.
</details>

### E6
<details><summary>Xem đáp án</summary>

Không xóa dòng khi nhả: `UPDATE lock SET holder = NULL, expires_at = now() WHERE name = ? AND token = ?`. Xin: `UPDATE lock SET holder = ?, token = token + 1, expires_at = now() + ? WHERE name = ? AND (holder IS NULL OR expires_at < now()) RETURNING token`. Xóa dòng thì token về 1 và phá fencing.
</details>

### E7
<details><summary>Xem đáp án</summary>

Thứ tự sai: khóa → đọc → ghi → **nhả** → commit. Người sau vào giữa nhả và commit, đọc bản cũ. Sửa: khóa bọc *ngoài* transaction (`TransactionTemplate` bên trong), hoặc nhả trong `afterCompletion`. Tốt nhất: `FOR UPDATE`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 3 lần/ngày: `unlock` trước commit. 41 lần: failover mất khóa vì sao chép bất đồng bộ. 2 lần: GC 35 s > TTL 30 s.
2. Watchdog là luồng trong JVM đang dừng.
3. ```sql
   UPDATE invoice_counter SET last_number = last_number + 1 WHERE series = '2026A' RETURNING last_number;
   INSERT INTO invoice(series, number, …) …;    -- cùng transaction, UNIQUE(series, number)
   ```

   Rollback thì bộ đếm cũng lùi: không nhảy số. Sequence không tham gia transaction: rollback là mất số; cache còn nhảy cả đoạn.
4. Mọi lần xuất hóa đơn xếp hàng trên một dòng tới khi commit: transaction 5 ms → ~200/s. Giảm: đặt `UPDATE` ngay trước COMMIT; nhiều series (theo chi nhánh); hoặc tạo đơn trước, cấp số sau bằng một worker theo lô.
5. Liệt kê số trùng, làm việc với kế toán: thường phải hủy/điều chỉnh theo quy định, không tự đổi số đã gửi khách. Thêm unique bằng cách tạo index sau khi dọn.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Xem sơ đồ §2; chặn ở kho dữ liệu.
2. Có thể bị dừng giữa kiểm tra và ghi.
3. Giải quyết việc chạy lâu; không giải quyết JVM bị dừng hay failover.
4. Một bên: giả định thời gian không an toàn, thiếu token. Bên kia: giả định đó thực tế, và token không phải lúc nào cũng dùng được. Cả hai: dừng sau khi có khóa là vấn đề chung. Kết luận: cần đúng thì kiểm tra ở nơi ghi.
5. Người mới chạy lại phần người cũ đã làm xong.
</details>
