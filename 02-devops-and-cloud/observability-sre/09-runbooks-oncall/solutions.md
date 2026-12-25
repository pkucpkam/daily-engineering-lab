# OBS-09 · Đáp án — Runbook & on-call

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Không nói "chậm" là bao nhiêu; server nào; lệnh gì; giết query nào (có thể là backup, là giao dịch thanh toán); restart DB là hành động nặng không có cảnh báo, không có cách quay lại; mật khẩu trong wiki; không có leo thang; không nói ảnh hưởng khách.
</details>

### E2
<details><summary>Xem đáp án</summary>

Worker: 5, có đếm. Failover: 4 (hoặc 5 bằng công cụ chuyên như Patroni đã thử kỹ, không phải script tự viết). Xóa log: 5. Hoàn tiền: 4. Tăng bản: 5 (HPA).
</details>

### E3
<details><summary>Xem đáp án</summary>

29% hành động: cảnh báo ồn; đêm bị gọi 30%: không bền; 3 người: trực 1/3 cuộc đời. Đầu tiên: xóa/hạ các cảnh báo không hành động (có tác dụng ngay tuần sau), song song xin người từ đội viết mã.
</details>

### E4
<details><summary>Xem đáp án</summary>

"Hóa đơn đang trễ, lag 200.000 và không giảm. Khách nhận muộn; đối soát 23:45 sẽ thiếu. Đã scale 4 lên 12 lúc 22:25, không tác dụng; mọi partition đều lag, p99 DB 3 giây. Cần bạn xem DB cùng tôi ngay bây giờ."
</details>

### E5
<details><summary>Xem đáp án</summary>

Mỗi câu người thử *hỏi* là một lỗi của tài liệu, không phải của họ.
</details>

### E6
<details><summary>Xem đáp án</summary>

Đọc YAML, lọc `labels.severity == page`, kiểm `annotations.runbook_url`, ánh xạ URL về đường dẫn trong repo.
</details>

### E7
<details><summary>Xem đáp án</summary>

Bốn mục: sự cố trong tuần (link), đang treo (chủ, hạn), thay đổi sắp tới, cảnh báo đã im và hạn im.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Người trực làm đúng quy trình. Thủng: runbook sai từ đầu và hai năm không kiểm; người mới trực một mình; không có cảnh báo sớm (80%, xu hướng 24 giờ); không giám sát slot; quyền cho xóa thẳng file của DB.
2. **⚠️ KHÔNG BAO GIỜ xóa gì trong `pg_wal`.** (1) Mua thời gian: mở rộng ổ (EBS nới được khi đang chạy), hoặc xóa file giữ chỗ 5 GB đặt sẵn. (2) Tìm nguyên nhân: `SELECT slot_name, active, pg_size_pretty(pg_wal_lsn_diff(pg_current_wal_lsn(), restart_lsn)) FROM pg_replication_slots;`. (3) Slot không hoạt động và *đã xác nhận với chủ* là bỏ → `pg_drop_replication_slot`. Phải thấy: dung lượng giảm sau checkpoint. (4) Sau 10 phút không xong: gọi DBA.
3. Dừng mọi thử nghiệm, *chụp lại ổ trước*. Nâng cấp replica còn sống nếu có. Không có: phục hồi từ backup + WAL đã lưu tới điểm gần nhất. `pg_resetwal` là lựa chọn cuối, chấp nhận mất và hỏng dữ liệu, chỉ trên bản sao.
4. Runbook có ngày kiểm chứng, quá 6 tháng tự gắn cờ; bước phá hủy phải hai người; diễn tập runbook định kỳ; người mới có trực kèm; `max_slot_wal_keep_size` để slot chết không ăn hết đĩa.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tiêu đề/chủ, nghĩa/ảnh hưởng, mức độ, giảm thiểu, chẩn đoán, leo thang, lịch sử.
2. Khách đang đau; nguyên nhân tìm sau được.
3. Lặp lại không cần phán đoán; hành động khó đảo ngược thì giữ người xác nhận.
4. Bốn dòng bất kỳ trong bảng §3.5.
5. Chuyện gì, ảnh hưởng, đã làm gì, cần gì.
</details>
