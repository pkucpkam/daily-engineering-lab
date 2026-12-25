# CICD-09 · Đáp án — Automated rollback

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Tự động: 5xx, đơn hàng/phút so với stable. Còn lại: hiển thị và cảnh báo mềm. 404 tăng *chỉ ở canary* thì đáng dùng: có thể mất một route.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Quay lại. (b) Không quay lại được: sửa tiếp, thêm lại cột. (c) Sửa tiếp, tắt trang báo cáo. (d) Tắt flag. (e) Quay lại, *rồi* sửa: một phút gõ + pipeline + review > 3 phút rollback.
</details>

### E3
<details><summary>Xem đáp án</summary>

Lần đo đầu ở 3:00, rồi 3:30, 4:00 → khoảng **4 phút**. Bản hỏng nặng nên có đường tắt: readiness hoặc restart count chặn ngay trong phút đầu.
</details>

### E4
<details><summary>Xem đáp án</summary>

Không có traffic vào canary; sai tên metric hoặc nhãn; Prometheus chết hoặc chưa scrape. Cả ba: "đạt" là đưa bản chưa ai kiểm chứng tới 100%.
</details>

### E5
<details><summary>Xem đáp án</summary>

Không có đáp án duy nhất. Lập luận tốt so *giá* của hai loại sai: một lần rollback oan tốn 20 phút của một người; một bản lỗi lọt tốn bao nhiêu?
</details>

### E6
<details><summary>Xem đáp án</summary>

Giới hạn: `failures` cộng dồn không bao giờ giảm nên canary chạy lâu *chắc chắn* hỏng vì nhiễu; dùng cửa sổ trượt "3 trên 5 lần gần nhất". Và `Sample` phải là số *trong chu kỳ*, không phải lũy kế từ đầu, nếu không lỗi mới bị pha loãng.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lần đầu gần như luôn phát hiện thiếu quyền, thiếu lệnh, hoặc image cũ không còn. Đó là mục đích.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Dữ liệu v14 để lại: (i) đơn `SPLIT` trong DB; (ii) JSON dạng mới trong cache, còn 24 giờ.
2. `SELECT count(*) FROM orders WHERE status='SPLIT'`; log v13 có `No enum constant … SPLIT`? Cache: log `JsonMappingException`; so tỉ lệ lỗi theo khóa đã được ghi trong 20:00–20:05. Đếm số lỗi theo từng loại exception là cách nhanh nhất.
3. Cache: xóa các khóa `order:*` đã bị v14 ghi (dùng `SCAN` + `UNLINK`, không `KEYS`; xóa dồn dập có thể gây [stampede](../../../01-software-engineering/backend-architecture/07-cache-stampede-hot-key/README.md)). Đơn `SPLIT`: chuyển về trạng thái v13 hiểu được *nếu nghiệp vụ cho phép*, ghi lại danh sách để khôi phục.
4. Rollback chỉ đổi traffic, `main` vẫn chứa v14. Sau rollback phải khóa pipeline của service và `git revert`.
5. (a) v13.1: đọc được `SPLIT` và cả hai dạng JSON (hoặc coi lỗi giải mã cache là cache miss). (b) v14: ghi `SPLIT`, dùng tiền tố khóa mới `order:v2:`. (c) Dọn mã đọc dạng cũ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Phát hiện, quyết định, thực hiện, xác nhận; cắt hai phần đầu.
2. Không phải thứ người dùng cảm thấy; tăng có thể vô hại.
3. Khi nguyên nhân chung làm cả hai phiên bản cùng xấu.
4. Dữ liệu quá điểm quay lại, bản cũ nguy hiểm hơn, lỗi có từ trước.
5. Lần deploy kế tiếp mang bản lỗi trở lại.
</details>
