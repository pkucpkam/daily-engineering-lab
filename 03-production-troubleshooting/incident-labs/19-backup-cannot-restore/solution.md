# INC-19 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Hai lỗi nhỏ, ghép lại thành thảm họa:

1. **Pipe che mã lỗi.** `pg_dump … | gzip > file` rồi `if [ $? -eq 0 ]`: `$?` là mã của `gzip`. `pg_dump` bị firewall cắt kết nối, thoát với mã 1, nhưng `gzip` nén rất thành công phần dữ liệu ít ỏi nó nhận được.
2. **Dọn bản cũ mà không biết bản mới có tốt không.** Giữ 7 bản mới nhất. Sau 7 đêm hỏng liên tiếp, bản tốt cuối cùng (04/12) bị xóa.

## 2. Bằng chứng
- `backup.err` có 10 dòng `PQgetCopyData() failed`, ứng với 10 đêm từ 05/12 tới 14/12. Không ai đọc file này.
- Nhật ký: 04/12 16:30 firewall mới cắt phiên sau 60 giây. Đêm kế tiếp là đêm hỏng đầu tiên.
- Mọi file còn lại cùng cỡ 527 byte. Bản tốt là 21.105 byte (thấy khi chạy lab).
- Bản 04/12 bị xóa vào đêm 11/12: các đêm 05–11 đủ 7 bản. Tới hết ngày 10/12 vẫn còn cứu được. Phát hiện chậm **bốn ngày**.

## 3. Các "bằng chứng tốt" chứng minh được gì?
| Tín hiệu | Chứng minh | Không chứng minh |
| :--- | :--- | :--- |
| Log `OK` | `gzip` chạy xong | dump đủ |
| Cảnh báo im lặng | có file mới mỗi ngày | file có nội dung |
| `gzip -t` | file nén không hỏng | dữ liệu bên trong đủ |
| `psql` trả về 0 | các câu lệnh *có mặt* đều chạy được | không câu nào bị thiếu |

`psql` còn trả về 0 cả khi một câu SQL lỗi, trừ khi có `-v ON_ERROR_STOP=1`.

## 4. Tìm lại dữ liệu ở đâu?
1. **Dừng mọi thứ ghi vào DB** và giữ nguyên ổ đĩa. Đừng chạy VACUUM: dòng vừa `DELETE` vẫn nằm trong page. Chụp snapshot ổ đĩa ngay.
2. WAL archive hoặc replica trễ, nếu có. Snapshot máy ảo, đặc biệt là bản chụp quanh lần nâng cấp 04/12.
3. Bản sao vô tình: môi trường staging, kho dữ liệu báo cáo, file export cho kế toán, topic Kafka còn hạn.
4. Dựng lại từ bên ngoài: cổng thanh toán, email xác nhận, log ứng dụng.
5. Cuối cùng mới là công cụ đọc dòng chết trong page (ví dụ `pg_dirtyread`), làm trên **bản sao** của ổ đĩa.

## 5. Sửa
Bản sửa: [lab/fixed/backup.sh](./lab/fixed/backup.sh). Chạy `bash simulate.sh ./fixed/backup.sh`: 10 đêm báo `FAILED` và **bốn bản tốt vẫn còn nguyên**.

- `set -o pipefail` để lỗi của `pg_dump` lộ ra.
- Ghi vào `.partial`, kiểm tra xong mới đổi tên.
- Tìm dòng `PostgreSQL database dump complete` ở cuối: `pg_dump` chỉ in nó khi xong thật.
- So kích thước với bản trước.
- Dọn bản cũ là bước **cuối cùng**, chỉ tới được khi bản mới đã đạt.

Có thể bỏ hẳn pipe: `pg_dump -Fc -f file` tự nén, và mã thoát là của chính nó. Vẫn cần các bước còn lại.

## 6. Phòng ngừa
- **Khôi phục thử hằng đêm** ra DB tạm, đếm dòng, xem dòng mới nhất bao nhiêu tuổi. Cảnh báo khi *quá 26 giờ chưa có lần khôi phục thử thành công*. Riêng việc này đủ bắt lỗi vào 05/12.
- Giữ theo tầng: 7 bản ngày, 4 bản tuần, 6 bản tháng. Lỗi âm thầm 10 ngày sẽ không xóa sạch mọi thứ.
- Thêm WAL archiving: khi đó mất tối đa khoảng một phút thay vì cả ngày.
- Rà mọi script có dấu `|`: `grep -rn '| *gzip' /opt/scripts`.
- Thay đổi hạ tầng phải kiểm tra cả các kết nối **dài và chạy ban đêm**, không chỉ ứng dụng ban ngày.

## 7. Kiến thức liên quan
[DB-16 · Backup và PITR](../../../01-software-engineering/database/16-backup-pitr/README.md) · [LNX-06 · Shell scripting](../../../02-devops-and-cloud/linux-networking/06-shell-scripting/README.md) · [OBS-08 · Cảnh báo theo triệu chứng](../../../02-devops-and-cloud/observability-sre/08-symptom-based-alerting/README.md)
</details>
