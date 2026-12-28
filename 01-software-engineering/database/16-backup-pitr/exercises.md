# DB-16 · Bài tập — Backup, PITR và khôi phục sau thảm họa

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Đổi lời nói thành con số
Người phụ trách nói: "Đơn hàng thì tuyệt đối không được mất. Báo cáo thì chậm một ngày cũng được." Đề xuất RPO, RTO cho từng phần và câu hỏi bạn sẽ hỏi lại.

### E2. Cái gì cứu được?
Với mỗi tai nạn, replica có cứu được không, `pg_dump` lúc 01:00 có cứu được không, mất gì? (a) Cháy ổ đĩa lúc 15:00. (b) `UPDATE` sai lúc 15:00, phát hiện 15:05. (c) Bug làm tròn sai tiền từ ba tuần trước. (d) Kẻ tấn công có tài khoản quản trị cloud.

### E3. Chọn điểm dừng
Backup 01:00. `DROP TABLE` lúc 10:30:12. Chọn recovery target cho: máy cháy lúc 15:00; muốn lấy lại bảng; muốn kiểm tra chính bản backup.

### E4. Ước lượng
DB 800 GB. Chép ở 250 MB/s. Từ lần backup tới sự cố có 60 GB WAL, phát lại ở 100 MB/s. Phát hiện và quyết định mất 20 phút. RTO là bao nhiêu? Giảm phần nào trước?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán số đơn cho cả bốn điểm dừng trước khi chạy.
- [ ] Trong `recovery.log` của bản `restored-named`, chỉ ra dòng cho biết DB bắt đầu nhất quán, dòng cho biết đã dừng, và timeline mới.

### E6. Đích là `DELETE`
Đặt `recovery_target_time` **sau** thời điểm `DELETE` nhưng trước 7 đơn mới. Dự đoán số đơn, rồi viết test.
- [ ] Test xanh, giải thích được vì sao "gần đúng" ở đây là sai hoàn toàn.

<details><summary>💡 Hint</summary>Lưu thêm một mốc `clock_timestamp()` giữa hai câu lệnh, chờ một chút ở mỗi phía.</details>

### E7. Cứu một bảng mà không quay ngược
Từ hai server của lab (server chính đang có 7 đơn mới, server phụ khôi phục có 150 đơn), viết quy trình đưa về đủ 157 đơn.
- [ ] Nêu đúng vấn đề của cột `id` kiểu identity và cách kiểm tra sau khi chép.

<details><summary>💡 Hint</summary>Bảy đơn mới có id bao nhiêu? `DELETE` có đặt lại sequence không? Còn `TRUNCATE … RESTART IDENTITY` thì sao?</details>

## 🔴 L3 — Deep

### E8. Đĩa đầy lúc 03:12
```text
02:10  archive_command: "No space left on device" (máy archive, không phải máy DB)
03:12  PANIC: could not write to file "pg_wal/xlogtemp.4711": No space left on device
03:12  database system is shut down
pg_wal: 412 GB (bình thường 4 GB)    max_wal_size = 4GB
Có replica không đồng bộ, trễ 0,3 giây. Base backup gần nhất: 01:00.
Người trực đề nghị: "xóa bớt file cũ trong pg_wal rồi khởi động lại".
```
1. Giải thích chuỗi nguyên nhân từ 02:10 tới 03:12, và vì sao `max_wal_size` không chặn được.
2. Đề nghị của người trực dẫn tới điều gì?
3. Viết các bước khôi phục dịch vụ, có thứ tự và lý do.
4. RPO thực tế của đêm đó là bao nhiêu nếu máy DB cháy lúc 03:10?
5. Hai cảnh báo nào sẽ bắt được việc này trước 02:30?
- [ ] Không bước nào có thể làm mất dữ liệu đã commit.

## 🏆 Challenge
**Gắn với:** Project 1 — Milestone 3, game day. Xóa bảng `orders` có chủ đích, khôi phục theo runbook, bấm giờ. So RTO thật với RTO bạn đã viết.

---
➡️ Đáp án: [solutions.md](./solutions.md)
