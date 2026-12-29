# INC-22 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Thứ Tư, connector Debezium `orders-cdc` bị gỡ khỏi Kafka Connect, nhưng **replication slot** `debezium_orders` vẫn còn trong PostgreSQL. Slot buộc PostgreSQL giữ mọi WAL từ vị trí nó đọc lần cuối. Không ai đọc nữa, nên vị trí đó đứng yên và WAL dồn lại.

`pg_wal` tăng khoảng 90 GB/ngày × 4,7 ngày ≈ 430 GB: khớp với dung lượng, và khớp ngày.

## 2. Loại trừ
Bốn lý do PostgreSQL giữ WAL:

| Lý do | Bằng chứng | Kết luận |
| :--- | :--- | :--- |
| Chưa checkpoint | `checkpoint_timeout` 5 phút, log checkpoint đều | loại |
| Archive hỏng | `failed_count = 0`, vừa archive 04:51 | loại |
| `wal_keep_size` | 1 GB | không đủ lớn |
| **Replication slot** | `debezium_orders`, `active = f`, giữ 428 GB | **thủ phạm** |

Replica `standby1` cũng có slot, nhưng đang hoạt động và chỉ giữ 16 MB.

## 3. Vì sao không được xóa tay trong `pg_wal`?
Trong đó có WAL cần để crash recovery. Xóa nhầm thì DB không khởi động được, hoặc khởi động với dữ liệu hỏng. Nó cũng có thể gồm WAL chưa kịp archive, làm đứt chuỗi PITR ([DB-16](../../../01-software-engineering/database/16-backup-pitr/README.md)). Tên file nhìn "cũ" không nói lên điều gì. PostgreSQL tự xóa khi *lý do giữ* biến mất.

## 4. Vì sao `max_wal_size` không chặn được?
Nó là ngưỡng *kích hoạt checkpoint*, không phải trần dung lượng. Trần cho slot là một tham số khác: `max_slot_wal_keep_size`, mặc định `-1`, tức là **không giới hạn**.

Lab đo:

| Cấu hình | `pg_wal` sau khi ghi | Slot |
| :--- | ---: | :--- |
| Không giới hạn | 432 MB, dù `max_wal_size = 64MB` | giữ hết |
| Bỏ slot, chạy checkpoint | 64 MB | — |
| `max_slot_wal_keep_size = 64MB` | 64 MB | `lost` |

## 5. Đưa DB sống lại
1. **Tạo chỗ trống mà không đụng vào `pg_wal`**: mở rộng ổ đĩa (nhanh nhất trên cloud), hoặc dời một thứ không phải dữ liệu PostgreSQL. Cần vài GB để crash recovery chạy.
2. Khởi động, chờ recovery xong. Chặn tạm traffic ghi nếu chỗ trống còn ít: 90 GB/ngày là khoảng 1 GB mỗi 16 phút.
3. Xác nhận slot không còn người dùng: hỏi đội sở hữu, xem `active`. Rồi `SELECT pg_drop_replication_slot('debezium_orders');`
4. `CHECKPOINT;` và xem `pg_wal` co lại.
5. Mở lại traffic. Lấy base backup mới.

Bước 3 là quyết định **không quay lại được**: connector có quay lại cũng không đọc tiếp được từ chỗ cũ.

Người trực xóa log được 1,3 GB và DB sống 20 phút: đủ để chẩn đoán, và `queries.txt` có được là nhờ vậy. Đó là 20 phút quý nhất của sự cố.

## 6. Hệ quả ở nơi khác
Mọi hệ đọc topic đơn hàng (báo cáo, index tìm kiếm) thiếu dữ liệu từ thứ Tư. Nếu việc gỡ connector là *có chủ ý*, xác nhận với các đội đó. Nếu chưa, tạo connector mới với snapshot lại từ đầu; consumer phải lũy đẳng vì sẽ thấy lại dữ liệu cũ ([DIST-10](../../../01-software-engineering/distributed-systems/10-delivery-semantics/README.md)).

## 7. Phòng ngừa
- `max_slot_wal_keep_size = '100GB'` (khoảng một phần năm ổ đĩa). **Đánh đổi:** vượt ngưỡng thì slot thành `lost` và consumer phải snapshot lại. Hy sinh một pipeline phụ để giữ DB chính là lựa chọn đúng, *miễn là có cảnh báo trước khi tới ngưỡng*.
- PostgreSQL 18 có thêm `idle_replication_slot_timeout`: slot bỏ không quá lâu thì tự vô hiệu.
- Cảnh báo theo slot: `pg_wal_lsn_diff(pg_current_wal_lsn(), restart_lsn) > 20 GB`, và slot `active = f` quá 30 phút.
- Cảnh báo ổ đĩa theo **tốc độ**: "đầy trong 72 giờ nữa" kêu từ sáng thứ Sáu, còn trong giờ làm việc; ngưỡng tĩnh 95% kêu khoảng 22:00 Chủ nhật.
- Checklist gỡ connector có dòng "xóa slot và publication", kèm câu SQL.

## 8. Kiến thức liên quan
[DB-02 · WAL](../../../01-software-engineering/database/02-wal-durability/README.md) · [DIST-11 · Outbox & CDC](../../../01-software-engineering/distributed-systems/11-outbox-pattern/README.md) · [DB-16 · Backup & PITR](../../../01-software-engineering/database/16-backup-pitr/README.md)
</details>
