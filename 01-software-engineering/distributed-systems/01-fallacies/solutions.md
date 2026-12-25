# DIST-01 · Đáp án — 8 Fallacies

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Request mất: chưa có đơn, thử lại an toàn. Đang xử lý: sẽ có đơn, thử lại tạo đơn thứ hai. Đã xong, trả lời mất: đã có đơn, thử lại tạo trùng. Hai trên ba khả năng làm retry nguy hiểm → cần idempotency key.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) #7. (b) #5: DNS/connection cũ. (c) #8 (và #1): kết nối rảnh bị thiết bị giữa đường cắt. (d) #2. (e) #6. (f) #4.
</details>

### E3
<details><summary>Xem đáp án</summary>

`6 × 6 = 36 ms`. Dời 3 service: tùy cách xếp. Nếu ba service đó liền nhau thì chỉ thêm hai lần qua vùng ≈ +70 ms → ~106 ms; xen kẽ thì tới 5–6 lần → ~200 ms. Gọi 20 lần: 20 × 35 = 700 ms chỉ cho mạng. Bài học: vị trí *và* số lần gọi.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) 3 giây: tố oan rẻ, pod tự được thêm lại; phát hiện muộn làm khách lỗi. Nhưng phải có giới hạn để không loại *tất cả* pod cùng lúc. (b) 15 giây hoặc hơn: tố oan có thể tạo hai primary, mất dữ liệu; chờ thêm 12 giây rẻ hơn nhiều. Và cần fencing vì ngưỡng nào cũng có thể sai.
</details>

### E5
<details><summary>Xem đáp án</summary>

Toxic `timeout` hoặc cắt kết nối *chiều về* tái hiện "đã làm, mất trả lời". Bản sửa: khóa idempotency + unique constraint. Nếu bạn chỉ tiêm độ trễ ở chiều đi, bạn sẽ không thấy trùng: nhớ kiểm tra toxic đặt `downstream` hay `upstream`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Không có đáp án chung. Ô hay trống nhất: "không biết thì làm gì" của lời gọi ghi, và timeout của Redis/DB driver.
</details>

### E7
<details><summary>Xem đáp án</summary>

PSP giả: `charges.putIfAbsent(key, amount)` rồi ném `TimeoutException`. Lần đầu: trạng thái `UNKNOWN`. Job gọi `psp.find(key)`: có → `PAID`; không có → được phép gọi lại **với cùng key**. Hết 30 phút vẫn không rõ → chuyển người xử lý, không tự kết luận.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Ban ngày kết nối luôn bận nên không rảnh quá 60 giây. Ban đêm nó rảnh > 60 s, LB đóng, pool chưa biết và gửi request vào kết nối đã chết → RST.
2. Reset vì kết nối đã đóng *trước khi* gửi: stock-api chưa thấy gì, retry an toàn. Reset *sau khi* request đã chuyển tiếp: có thể đã trừ kho. Client chỉ thấy một loại exception.
3. LB đóng hoặc thay kết nối đúng lúc request đã tới stock-api và đang xử lý (chẳng hạn LB co giãn hoặc deploy): response bị mất, retry trừ lần hai.
4. Pool: idle tối đa 50 giây, ngắn hơn LB; kiểm tra kết nối trước khi dùng nếu rảnh lâu. Nghiệp vụ: idempotency key cho lệnh trừ kho với unique constraint. Chỉ retry POST khi có key.
5. #1, #8; #6 nếu LB thuộc đội khác không ai biết con số 60.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Chưa tới, đang làm, đã xong. Cả ba đều là im lặng.
2. Crash: mọi thứ dừng cùng lúc. Partial: phần còn lại vẫn chạy với hiểu biết đã cũ.
3. Tự chọn theo bảng §3.3.
4. Thời gian truyền không có giới hạn trên; mọi ngưỡng đánh đổi tố oan với phát hiện muộn.
5. Từ ngoài nhìn vào: node im lặng, rồi quay lại và tưởng không có gì xảy ra.
</details>
