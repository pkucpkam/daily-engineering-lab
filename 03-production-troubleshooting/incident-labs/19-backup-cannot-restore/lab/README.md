# INC-19 · Lab

> ✅ Đã chạy ngày 28/12/2026 bằng Git Bash trên Windows 11. `pg_dump` trong `bin/` là bản giả, in ra đúng dạng đầu và cuối của bản thật.

```bash
bash simulate.sh                      # 14 đêm với script hiện tại
bash simulate.sh ./fixed/backup.sh    # chỉ chạy sau khi tự sửa xong
```

Mỗi lần chạy xóa và tạo lại thư mục `backups/` *trong lab*. Từ đêm 05, `pg_dump` bị cắt kết nối giữa chừng.

**Tự làm:** sửa `backup.sh` cho tới khi sau 14 đêm vẫn còn ít nhất một bản đủ 2.000 dòng, và các đêm hỏng đều báo `FAILED`.

Dọn dẹp: `rm -rf backups`.
