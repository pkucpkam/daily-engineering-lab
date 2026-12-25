# DIST-13 · Đáp án — CQRS & Event sourcing

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) CQRS mức 3. (b) Gần ES: chuỗi commit bất biến, working tree là trạng thái tính ra (Git thật ra lưu snapshot, không lưu diff). (c) Event-driven. (d) CQRS mức 2. (e) Audit, không phải ES: sự thật vẫn là bảng `account`.
</details>

### E2
<details><summary>Xem đáp án</summary>

`CustomerMoved` hoặc `AddressCorrected` (hai lý do khác nhau!). `OrderShipped`, `OrderCancelled{reason}`. Tách theo ý nghĩa nghiệp vụ. Đó là *lệnh*, không phải sự kiện: sự kiện là `CustomerRegistered`.
</details>

### E3
<details><summary>Xem đáp án</summary>

`500 − 102 + 50 − 202 = 246`. Phí trong sự kiện: vẫn 246. `evolve` tự tính: `500 − 105 + 50 − 205 = 240`: quá khứ bị viết lại, sao kê đã gửi khách trở thành sai.
</details>

### E4
<details><summary>Xem đáp án</summary>

`40.000.000 / 8.000 = 5.000 s ≈ 83 phút`. Bắt kịp: `40.000.000 / (8.000 − 500) ≈ 5.333 s ≈ 89 phút`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Hai lệnh cùng đọc version 7, cùng chèn version 8: một nhận lỗi trùng khóa, nạp lại, quyết định *lại từ đầu* trên trạng thái mới. Lỗi thường gặp: thử lại bằng cách chèn cùng sự kiện với version 9 mà không chạy lại `decide`.
</details>

### E6
<details><summary>Xem đáp án</summary>

(1) Tạo `dashboard_v2` + vị trí riêng = 0. (2) Chạy projector v2 song song với v1. (3) Lag v2 < 1 s: so mẫu với v1. (4) Đổi đọc sang v2 bằng feature flag hoặc view: `CREATE OR REPLACE VIEW dashboard AS SELECT … FROM dashboard_v2`. (5) Giữ v1 chạy thêm vài ngày để quay lại, rồi xóa.
</details>

### E7
<details><summary>Xem đáp án</summary>

Đọc `(type='Deposited', schema=1)` → `new DepositedV2(amount, "VND")`; domain chỉ biết v2. Mặc định "VND" phải *đúng về nghiệp vụ* cho mọi sự kiện cũ; không chắc thì để `UNKNOWN`, đừng bịa.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Audit: cần, nhưng bảng lịch sử đủ. Scale: 3.000 người không cần. Dễ thêm tính năng: thường ngược lại với CRUD. Trạng thái tại thời điểm: cần thật cho hợp đồng và lương, làm bằng bảng có hiệu lực theo ngày.
2. Xóa hồ sơ ứng viên theo yêu cầu/quy định; 4 dev học công nghệ mới và gánh vận hành Kafka; mỗi màn hình CRUD thành command + event + projection (khoảng 3–4 lần code); giao diện trễ sau khi lưu; báo cáo bằng SQL phải viết lại; đổi cấu trúc sự kiện.
3. Không có `expectedVersion`; đọc một stream phải quét partition; retention/compaction; không unique; xóa một người rất khó.
4. ```sql
   CREATE TABLE contract (
     id bigint, employee_id bigint, salary bigint, valid_from date NOT NULL, valid_to date,
     changed_by text NOT NULL, reason text NOT NULL, recorded_at timestamptz DEFAULT now(),
     PRIMARY KEY (id, valid_from));
   -- ngày X: WHERE valid_from <= :x AND (valid_to IS NULL OR valid_to > :x)
   ```

   Cộng bảng audit chung (Envers) cho phần còn lại.
5. Có thể là bảng lương/kỳ công, nơi có tranh chấp; ngay cả vậy sổ bút toán thường đã đủ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tách mô hình đọc/ghi; lưu sự kiện làm sự thật. Outbox → Elasticsearch là CQRS không ES.
2. Sự kiện cũ hợp lệ theo luật cũ phải luôn nạp được.
3. Đổi cấu trúc, luật đổi, xóa dữ liệu cá nhân, sửa lỗi, con người.
4. Dựng lại sẽ gửi lại tất cả.
5. Cần lịch sử số dư và lý do, không cần dựng lại mọi trạng thái từ đầu.
</details>
