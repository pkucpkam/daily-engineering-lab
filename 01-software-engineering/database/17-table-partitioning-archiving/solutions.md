# DB-17 · Đáp án — Partition bảng lớn và lưu trữ dữ liệu cũ

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) RANGE theo ngày. (b) Không partition: 200.000 dòng là nhỏ. (c) LIST theo quốc gia, có thể chia tiếp RANGE bên trong; mỗi nước gỡ theo luật riêng. (d) Không partition theo thời gian vì dọn theo từng phiên. Nếu nút thắt thật là tranh chấp ghi thì HASH theo `session_id`; nhưng hãy đo trước, và cân nhắc Redis.

Sai phổ biến: chọn HASH cho (a) để "dàn đều". Dàn đều xong thì mỗi lần dọn vẫn phải `DELETE` ở mọi bảng con.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) 1. (b) 24: bọc hàm nên không loại được. (c) 24. (d) 2 (tháng 5 và 6).
</details>

### E3
<details><summary>Xem đáp án</summary>

Lỗi `must include all partitioning columns`. Với `(id, created_at)`, hai dòng cùng `id` khác `created_at` hợp lệ. Với `id` sinh từ identity thì thực tế không trùng, nhưng đó là nhờ sequence, không nhờ ràng buộc. Khóa do bên ngoài gửi vào (mã giao dịch) thì phải có bảng khóa riêng.
</details>

### E4
<details><summary>Xem đáp án</summary>

2 triệu × 400 B = 0,8 GB/ngày. Ngày: 0,8 GB, khoảng 400 partition. Tuần: 5,6 GB, khoảng 58. Tháng: 24 GB, khoảng 14. Chọn **tuần**: vừa RAM, số lượng vừa phải. Chọn ngày cũng chạy được nhưng truy vấn không có điều kiện thời gian phải dò 400 bảng. Chưa tính index, thường thêm 30–100%.
</details>

### E5
<details><summary>Xem đáp án</summary>

1, 6, 6. `VACUUM` trả chỗ cho *bảng dùng lại*, không trả cho hệ điều hành, trừ các page trống ở cuối file; ở đây tháng 1 nằm rải khắp file (dữ liệu chèn xen kẽ các tháng) nên không có đoạn cuối nào trống.
</details>

### E6
<details><summary>Xem đáp án</summary>

```sql
CREATE TABLE payment_key (order_id bigint PRIMARY KEY, created_at timestamptz NOT NULL);
```
Trong một transaction: chèn vào `payment_key` với `ON CONFLICT DO NOTHING`; nếu số dòng bằng 0 thì dừng; ngược lại chèn vào `payment_event`.

Phải cùng transaction: nếu tách, chết giữa hai bước để lại khóa mà không có sự kiện, và lần thử lại bị coi là trùng, tức là **mất** giao dịch. Khi dọn, xóa khóa muộn hơn sự kiện một khoảng bằng thời gian đối tác còn có thể gửi lại.
</details>

### E7
<details><summary>Xem đáp án</summary>

```sql
SELECT max((regexp_match(pg_get_expr(c.relpartbound, c.oid), 'TO \(''([^'']+)''\)'))[1]::timestamptz)::date - current_date AS days_left
FROM pg_inherits i JOIN pg_class c ON c.oid = i.inhrelid
WHERE i.inhparent = 'payment_event'::regclass;
```
Partition mặc định có cận là `DEFAULT`, `regexp_match` trả NULL và `max` bỏ qua: đúng ý. Cảnh báo khi `days_left < 45`.

(Đã chạy trên lab, thay `current_date` bằng 01/01/2027: tạo sẵn 6 tháng ra 181, 9 tháng ra 273, thêm partition mặc định vẫn 273.)
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Hợp lý để cầm máu: thanh toán chạy lại ngay. Tốt hơn: tạo thẳng `payment_event_2027_07`, cũng một câu lệnh và không để lại hậu quả. Lý do nhiều người chọn DEFAULT là nó nghe "bao hết"; runbook có sẵn câu lệnh đúng sẽ tránh được.

**2.** Mọi dòng từ 00:20 nằm trong partition mặc định; tạo tháng 7 sẽ khiến các dòng đó nằm sai chỗ. Các bước:
1. `CREATE TABLE payment_event_2027_07 (LIKE payment_event INCLUDING ALL)`: bảng độc lập, không khóa gì.
2. Trong một transaction có `lock_timeout = '3s'`: `DETACH` partition mặc định (`ACCESS EXCLUSIVE` trên bảng cha); chép dòng tháng 7 sang bảng mới; `ATTACH` bảng mới. Bảng cha bị khóa suốt lúc chép: 8 tiếng dữ liệu có thể mất vài giây tới vài phút, nên làm lúc tải thấp.
3. So `count(*)` và tổng tiền của hai bảng trước khi commit. Xóa bảng mặc định sau vài ngày.

Muốn khóa ngắn hơn: tạo và gắn partition từ **ngày mai** trở đi trước (không dòng nào vi phạm), rồi xử lý đoạn hôm nay lúc tải thấp.

Nếu cột `id` là `GENERATED ALWAYS`, khi chép phải `OVERRIDING SYSTEM VALUE`.

**3.** Job lỗi quyền từ tháng 5 nhưng còn partition tới hết tháng 6 nên không ai đau. Cảnh báo "job lỗi" có thể bị bỏ sót hoặc không tồn tại. Cảnh báo đúng đo **kết quả**: `days_left` ở E7. Nó bắt được mọi nguyên nhân: job lỗi, job bị tắt, job chạy nhầm DB.

**4.** Ghi sự kiện nằm cùng transaction với thanh toán. Nếu là outbox thì bắt buộc như vậy, nên phải coi partition là hạ tầng trọng yếu. Nếu chỉ là log để phân tích thì không nên cho nó quyền làm hỏng thanh toán: ghi bất đồng bộ.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Gỡ partition bỏ cả file, chi phí gần như không theo số dòng. `DELETE` đánh dấu từng dòng, ghi WAL, cập nhật index; `VACUUM` chỉ cho *bảng đó* dùng lại chỗ trống.
2. Tìm theo `order_id` trên bảng chia theo thời gian: từ một lần dò index thành N lần, vì điều kiện không loại được partition nào.
3. Index nằm riêng ở từng bảng con, không có index chung để kiểm toàn bảng. Giữ luật bằng bảng khóa riêng không partition, ghi cùng transaction.
4. Dòng lạc vào đó chặn việc tạo partition đúng; và nó làm `DETACH CONCURRENTLY` không dùng được.
5. Partition chia bảng trong một máy, giúp quản lý và dọn dữ liệu. Sharding chia ra nhiều máy, tăng năng lực ghi, đổi lại mất transaction và join xuyên máy.
</details>
