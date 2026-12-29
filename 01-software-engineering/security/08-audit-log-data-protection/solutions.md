# SEC-08 · Đáp án — Audit log và bảo vệ dữ liệu cá nhân

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Log. (b) Audit. (c) Audit, và báo khách qua địa chỉ **cũ**. (d) Cả hai: audit để điều tra, metric để phát hiện dò mật khẩu. (e) **Không ghi**: thường chỉ sai một ký tự so với mật khẩu thật, hoặc là mật khẩu của nơi khác. (f) Audit, mỗi tài khoản một dòng, kèm mã lần chạy.
</details>

### E2
<details><summary>Xem đáp án</summary>

Vấn đề: `system` không cho biết ai; `UPDATE` không phải hành động nghiệp vụ; không có giá trị trước; chép cả tên, điện thoại và 40 trường; không có lý do, mã yêu cầu, múi giờ.

Viết lại: `2027-01-31T22:14:03+07 | u-1841 (STAFF) | ACCOUNT_LIMIT_CHANGED | ACCOUNT a-77 | limit: 50000000 → 500000000 | approval REQ-5521 | request 9f2c…`
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Token hóa qua nhà cung cấp thanh toán, không tự giữ. (b) Không thu thập: chỉ lưu "đã xác nhận đủ 18 tuổi" và thời điểm. (c) Mã hóa cấp trường, cộng audit khi xem, cộng che mặc định. (d) Tổng hợp; bảng báo cáo không cần id khách. Coi chừng tỉnh chỉ có một khách.
</details>

### E4
<details><summary>Xem đáp án</summary>

Chỉ biết: tới 411 còn đúng, và *tại vị trí 412* có gì đó không khớp. (a) và (c) đều có thể; đọc `sequence` để phân biệt: nhảy số là xóa. (b) sai: nếu 411 bị sửa thì hỏng tại 411. (d) sai: các dòng sau có thể nguyên vẹn, chỉ là không kiểm được bằng cách đi từ đầu. Muốn biết, kiểm riêng từng cặp liền nhau từ 413 trở đi.
</details>

### E5
<details><summary>Xem đáp án</summary>

Phát hiện: 3, 3, 1, không, có. Với việc bỏ độ dài: hai dòng cùng `sequence`, `at`, `target`, chỉ khác cách cắt giữa `actor` và `action`, cho cùng mã. Kẻ gian không cần khóa vẫn đổi được nội dung.
</details>

### E6
<details><summary>Xem đáp án</summary>

Kiểm: `firstBroken` rỗng, số dòng ≥ `anchor.sequence`, và mã tại vị trí đó bằng `anchor.mac`. So theo *vị trí*, không chỉ "có tồn tại".

Vẫn xóa được: các dòng ghi *sau mốc gần nhất*. Neo mỗi giờ thì khoảng mù tối đa một giờ. Mốc phải nằm ở nơi người sửa log không ghi được.
</details>

### E7
<details><summary>Xem đáp án</summary>

Danh sách hay gặp: bảng `customer`, bảng địa chỉ giao trong đơn hàng, outbox/Kafka, Redis, index tìm kiếm, log ứng dụng, log của reverse proxy (số nằm trong URL), backup, replica/kho phân tích, hệ gửi SMS, hãng vận chuyển, file xuất. Thường không có cách xóa: file xuất, topic giữ vô hạn, và bên thứ ba không có thỏa thuận.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Không loại trừ được. Chuỗi hợp lệ chỉ nói các dòng *hiện có* khớp nhau; cắt đuôi rồi ghi tiếp bằng ứng dụng vẫn ra chuỗi hợp lệ, và mốc neo chỉ có từ tuần trước nên không phủ thời điểm này. Giả thuyết khác, và khả dĩ hơn: **chưa từng có dòng audit**, vì `UPDATE` chạy thẳng vào DB bằng `app_user`, không qua ứng dụng.

**2.** WAL archive: dùng `pg_waldump` tìm giao dịch lúc 22:14:03 đụng vào bảng `account`, lấy xid. Rồi khôi phục PITR ra **server phụ** ngay trước và ngay sau xid đó để xem giá trị trước/sau và những gì đổi cùng giao dịch, kể cả có `DELETE` nào trên `audit_event` không: câu này trả lời luôn câu 1. Trước hết: chép WAL và backup ra nơi chỉ đọc, ghi checksum, ngừng việc dọn theo hạn 60 ngày. Thu thêm log VPN, bastion, lịch sử `psql` theo quy trình có người chứng kiến.

**3.** Mật khẩu `app_user` dùng chung và nằm trên wiki: ai đọc được wiki cũng dùng được. VPN chỉ cho biết ai *có mặt*. Chính ứng dụng cũng dùng user đó. WAL không ghi địa chỉ client. Trùng thời gian không phải bằng chứng về hành động.

**4.** (i) Mỗi người một tài khoản DB, truy cập có thời hạn, đổi mật khẩu `app_user` và đưa vào kho secret: *ngăn* phần lớn, và gắn được danh tính. (ii) pgAudit ghi mọi lệnh ghi không đến từ ứng dụng, đẩy ngay sang hệ khác: *phát hiện*. (iii) Đối chiếu hằng đêm giữa thay đổi trên `account` và `audit_event`; lệch thì cảnh báo: *phát hiện* trong 24 giờ thay vì chờ kiểm toán. Thêm: constraint hạn mức không vượt hồ sơ duyệt.

**5.** Viết rõ: điều đã xác nhận (kèm nguồn), điều suy luận (kèm mức tin cậy), điều **không xác định được và vì sao** (tài khoản dùng chung, không ghi lệnh). Không nêu tên hai quản trị viên như nghi phạm; chỉ nêu dữ kiện đăng nhập trong phụ lục cho người có thẩm quyền.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Để không có thay đổi thiếu dấu vết, và không có dấu vết của thay đổi đã rollback. Ngược lại: lần bị từ chối phải ghi ở transaction riêng để còn lại sau rollback.
2. Bắt: sửa, xóa hoặc chèn ở giữa, viết lại không có khóa. Không bắt: cắt đuôi (cần mốc neo), và người có khóa. Hash không khóa thì ai cũng tính lại được cả chuỗi.
3. Cột `HMAC(khóa riêng, số đã chuẩn hóa)` có index. Lộ việc các dòng có cùng số, và chỉ tìm khớp hoàn toàn.
4. Mỗi khách một khóa; xóa khóa thì mọi bản mã, kể cả trong backup, không đọc được. Giải quyết việc không sửa được backup. Điều kiện: kho khóa không bị khôi phục lại từ backup dài hạn, và mọi bản sao đều là bản mã.
5. Log chỉ chứa id và giá trị nghiệp vụ; danh tính nằm ở bảng riêng xóa được, hoặc được mã hóa bằng khóa riêng của khách. Phần luật bắt giữ thì giữ với thời hạn rõ ràng.
</details>
