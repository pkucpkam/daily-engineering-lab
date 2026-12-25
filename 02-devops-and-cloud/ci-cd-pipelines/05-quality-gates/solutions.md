# CICD-05 · Đáp án — Quality gates

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) SAST. (b) SCA. (c) secret scan. (d) lint (Error Prone, SpotBugs). (e) **không công cụ nào ở đây**: cần test phân quyền và review. (f) image scan.
</details>

### E2
<details><summary>Xem đáp án</summary>

1: chặn, và vá gấp cả bản đang chạy. 2: không chặn; ticket, cân nhắc image nền nhỏ hơn để bỏ gói đó. 3: ticket (môi trường build vẫn là mục tiêu, nên không bỏ hẳn). 4: để PR nâng định kỳ xử lý.
</details>

### E3
<details><summary>Xem đáp án</summary>

Ngưỡng tổng: đỏ mọi PR, bị tắt trong một tuần, hoặc sinh test rỗng. Ngưỡng dòng mới: ai cũng đạt được, tổng tăng dần ở đúng chỗ hay sửa.
</details>

### E4
<details><summary>Xem đáp án</summary>

"Format: `OrderService.java` chưa đúng chuẩn. Chạy `./mvnw spotless:apply` rồi commit lại." Ba phần: cái gì, ở đâu, làm gì.
</details>

### E5
<details><summary>Xem đáp án</summary>

Nếu SAST không bắt được nối chuỗi SQL: luật có thể không coi tham số của phương thức là nguồn không tin cậy. Đó là ví dụ *bỏ sót*, loại lỗi ít được nhắc hơn báo nhầm.
</details>

### E6
<details><summary>Xem đáp án</summary>

Người mở PR hôm nay nhận cảnh báo của ngoại lệ do người khác đặt. Nên có job đêm nhắc chủ của ngoại lệ trước hạn 14 ngày.
</details>

### E7
<details><summary>Xem đáp án</summary>

Path traversal: gửi `../../etc/passwd`, `..%2f`, đường dẫn tuyệt đối, và với Windows là `..\`. Test đỏ → cảnh báo đúng.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 41% đỏ, phần lớn người mở PR không thể tự sửa, chờ 11 phút: bỏ qua là cách duy nhất để giao việc. Hệ dạy người ta bỏ qua.
2. Đỏ: 0,41 × 640 ≈ 262. (i) Bỏ chặn CVE chưa có bản vá: 0,58 × 0,71 ≈ 41% số lần đỏ → ~108 lần. (ii) Format tự sửa ở máy dev và bot: 12% → ~31 lần. (iii) SAST chỉ xét mã mới với bộ luật tin cậy cao: 24% → ~63 lần, giảm được bao nhiêu phải đo. Còn khoảng 262 − 108 − 31 = 123, tức 19% PR, trước khi đụng tới SAST.
3. Tuần này: vá lỗ hổng, tìm các chỗ cùng mẫu, xem lại mọi cảnh báo path traversal đã bỏ qua. Tháng này: phân loại, giữ luật có độ chính xác cao, tắt luật sai quá nửa. "Toàn báo nhầm" chưa ai đo.
4. Có, nhưng *sau* khi cổng đáng tin (đỏ < 15%). Khóa trước, công việc tắc và người ta tháo cổng. Luôn giữ đường khẩn cấp có ghi lý do.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. SAST: mã của bạn; SCA: thư viện.
2. Người mở PR sửa được, và tồn đọng không chặn việc.
3. Chưa có bản vá, hoặc không tới được trong ngữ cảnh; vẫn phải có ticket.
4. Thử khai thác → sửa / chấp nhận có hạn / tắt tại chỗ có lý do.
5. CVE mới xuất hiện cho mã không đổi.
</details>
