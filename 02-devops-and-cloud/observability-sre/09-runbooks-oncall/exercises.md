# OBS-09 · Bài tập — Runbook & on-call

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tìm lỗi
> "Nếu DB chậm: ssh vào server DB, chạy lệnh kill các query lâu. Nếu không được thì restart DB. Pass ở trong wiki."

Tìm ít nhất 5.

### E2. Bậc nào?
Đặt vào bậc 1–5 và nói bậc tối đa nên tới: khởi động lại worker treo; failover DB; xóa log cũ khi đĩa 90%; hoàn tiền trùng; tăng số bản.

### E3. Đọc số
Tháng qua: 41 cảnh báo/ca, 12 có hành động, 9 đêm bị gọi trong 30, 3 người trong lịch. Ba kết luận, việc làm đầu tiên?

### E4. Bốn câu
Viết tin leo thang cho tình huống: lag 200.000, đã scale 4→12 không giảm, 22:40.

## 🟡 L2 — Apply
### E5. Ba runbook
Làm [lab/](./lab/README.md).
- [ ] Người khác xử lý được mà không hỏi bạn.

### E6. Từ cảnh báo tới link
Script CI kiểm mọi luật `page` có `runbook_url` và file tồn tại.
- [ ] Đỏ khi thiếu; thông báo nêu tên luật.

### E7. Bàn giao
Viết mẫu bàn giao ca một trang và dùng thử với một tuần thật/giả.
- [ ] Người nhận biết: đang treo gì, sắp có gì, đừng ngạc nhiên vì gì.

## 🔴 L3 — Deep
### E8. Làm đúng runbook, hỏng nặng hơn
```text
Runbook "DiskFull-db01" (sửa lần cuối 2024): "Xóa /var/lib/postgresql/*/pg_wal/ cũ hơn 1 ngày"
02:15 đĩa 97%, người trực mới (ca đầu, một mình) làm theo
02:17 PostgreSQL PANIC, không khởi động được: "could not locate a valid checkpoint record"
Nguyên nhân đĩa đầy: replication slot của một replica đã bỏ từ tháng trước
```
1. Lỗi ở người trực, runbook, hay hệ thống? Liệt kê các lớp đã thủng. 2. Viết lại runbook này. 3. Khôi phục: hướng đi và thứ tự. 4. Ba thay đổi để loại này không lặp lại, không chỉ cho đĩa.
- [ ] Runbook mới có bước an toàn mua thời gian, và một câu cấm rõ ràng.

## 🏆 Challenge
Biến một runbook của bạn thành ChatOps: lệnh trong Slack → hiện kế hoạch → xác nhận → chạy → ghi nhật ký.

---
➡️ Đáp án: [solutions.md](./solutions.md)
