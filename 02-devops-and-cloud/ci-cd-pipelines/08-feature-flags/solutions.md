# CICD-08 · Đáp án — Feature flags

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) ops, lâu dài, người trực. (b) release, vài tuần, đội phát triển. (c) permission, lâu dài, kinh doanh. (d) experiment, tới khi đủ mẫu.
</details>

### E2
<details><summary>Xem đáp án</summary>

Ngưỡng = percent × 100: 1000 không; 1800 không; 1850 **có**; 2500 có. Tăng % không làm mất, vì ô cố định và ngưỡng chỉ tăng.
</details>

### E3
<details><summary>Xem đáp án</summary>

(1) `Math.abs(Integer.MIN_VALUE)` vẫn âm → `% 100` âm → luôn bật. (2) Không có tên flag: mọi flag trúng cùng nhóm người. (3) `hashCode` phân bố kém với mã liên tiếp, không giống ở ngôn ngữ khác. Thêm: 100 ô nên không mở được 0,5%.
</details>

### E4
<details><summary>Xem đáp án</summary>

JDK: canary. Tính phí: flag (kèm so kết quả hai công thức trước khi bật). Chính tả: không. Thư viện JSON: canary. Báo cáo: flag theo danh sách khách.
</details>

### E5
<details><summary>Xem đáp án</summary>

Độc lập: trong nhóm trúng flag A 10%, tỉ lệ trúng flag B 10% phải khoảng 10%, không phải 100%.
</details>

### E6
<details><summary>Xem đáp án</summary>

Phân tích và kiểm tra cấu hình mới *trước* khi thay bản đang dùng (`AtomicReference.set` sau khi hợp lệ). Bản cũ dùng mãi cũng nguy: cảnh báo khi tuổi > 10 phút.
</details>

### E7
<details><summary>Xem đáp án</summary>

Build đỏ vì *thời gian trôi qua* có thể chặn một bản vá khẩn. Vì vậy: 30 ngày ân hạn có cảnh báo, và nhánh hotfix bỏ qua nhóm test này.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Dữ liệu do đường mới ghi không đọc được bằng đường cũ.
2. Người đã lưu địa chỉ trong 2,5 giờ với flag bật. 20% người có flag, nhưng chỉ một phần đã ghi: không suy ra "6% = 20% × 30%" nếu chưa đếm trong DB.
3. Bật lại flag cho *đúng những người đã ghi dữ liệu mới* (danh sách cho phép), hoặc bật lại 20% như cũ: lỗi hiển thị nhỏ hơn lỗi NPE. Đừng deploy vội. Sau đó điền `address_line` từ `address_json`.
4. Giai đoạn 1: mọi đường **đọc** được cả hai cột; đường mới **ghi cả hai**. Giai đoạn 2: mở flag. Giai đoạn 3: 100%, chờ, gỡ flag. Giai đoạn 4: thôi ghi cột cũ, rồi xóa. Flag tắt được trong suốt 1–3.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Deploy: mã có trên máy. Release: người dùng thấy.
2. Để nhóm người trúng của các flag độc lập nhau.
3. Lỗi ở mã ngoài flag: thư viện, JDK, khởi động, rò bộ nhớ.
4. Gỡ mã → deploy → xóa cấu hình; ngược lại thì mã cũ rơi về mặc định.
5. Đường mới có thể đã ghi dữ liệu mà đường cũ không hiểu.
</details>
