# DIST-08 · Đáp án — Kiến trúc Kafka

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Broker 2 rớt khỏi mọi ISR; broker 1 rớt khỏi ISR của partition 1. `acks=all`: partition 0 và 2 được (ISR 2), partition 1 bị từ chối. Đọc: cả ba. `acks=1`: cả ba nhận, vì min ISR chỉ kiểm tra khi `acks=all`; partition 1 chỉ có một bản.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Có thể mất. (b) Mất: "all" lúc đó là một bản. (c) Không: có ở ít nhất một broker nữa. (d) Có thể mất: phần còn trong page cache của cả ba.
</details>

### E3
<details><summary>Xem đáp án</summary>

`8.000 × 1,2 KB × 0,4 = 3,84 MB/s` → mỗi ngày ~332 GB → 7 ngày ~2,3 TB → ×3 ≈ **7 TB**. Mỗi broker 1,74 TB dữ liệu; đĩa ≥ 2,5 TB. Khi một broker chết và dữ liệu dồn cho ba máy: 2,3 TB mỗi máy, nên chọn 3–4 TB.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) `orderId`. (b) Không key. (c) `accountId`: thứ tự cần thiết; tài khoản 30% là partition nóng, phải tách topic/luồng riêng hoặc xử lý gộp. (d) `storeId`, topic compact.
</details>

### E5
<details><summary>Xem đáp án</summary>

Kỳ vọng: acks=1 → có thể thiếu một ít (tùy thời điểm giết, có lần bằng 0). acks=all + min ISR 2 → tin báo thành công luôn có; có thể có tin *thừa* nếu tắt idempotence. Hai broker chết: producer nhận lỗi, không mất trong im lặng. Một lần chạy thấy 0 mất với acks=1 không chứng minh nó an toàn.
</details>

### E6
<details><summary>Xem đáp án</summary>

Ví dụ consumer 400 tin/s: hiện tại 13; gấp đôi 25. Bắt kịp: tồn `5.000 × 3.600 = 18 triệu`, trong 1.800 giây = 10.000/s cộng 5.000/s mới = 15.000/s → 38 partition. Chọn 40, hoặc tăng tốc consumer bằng ghi theo lô trước.
</details>

### E7
<details><summary>Xem đáp án</summary>

Segment đang ghi không bao giờ bị nén; cleaner còn chờ `min.cleanable.dirty.ratio` (0,5). Để thử: `segment.ms=1000`, `min.cleanable.dirty.ratio=0.01`, gửi thêm tin để cuộn segment. Consumer vì thế luôn phải chịu được bản cũ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 14:02: 2 và 3 không kéo được dữ liệu; sau khoảng 30 s ISR = {1}. min ISR = 1 nên broker 1 vẫn nhận, `acks=all` trả OK. 14:06: 2 và 3 bắt đầu chép bù. 14:07: broker 1 hỏng khi hai bản kia chưa bắt kịp, ISR vẫn {1} → rỗng. Unclean election chọn broker 2 với log dừng ở khoảng 14:02 → phần còn lại mất vĩnh viễn, consumer đã đọc xa hơn còn bị lùi offset.
2. min ISR=1: cho phép xác nhận trên một bản. Unclean: biến "tạm ngừng" thành "mất". Không callback: ở đây không có lỗi để thấy, nhưng nếu có thì cũng không ai biết.
3. Ghi bị từ chối 4 phút: luồng thanh toán lỗi, hoặc dồn ở outbox. Nghiệp vụ quyết: ngừng nhận 4 phút hay có thể mất.
4. Từ DB nguồn: có bảng outbox chưa dọn → phát lại theo khoảng thời gian; không có → dựng lại từ bảng thanh toán. Consumer phải lũy đẳng. Ổ đĩa broker 1 nếu cứu được cũng là nguồn.
5. `UnderReplicatedPartitions` > 0 từ 14:02:30. Và `UnderMinIsr` nếu min ISR=2. Thêm: khác rack.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. ISR có thể chỉ còn một bản.
2. Đọc được, ghi bị từ chối.
3. Tuần tự, page cache, gom lô/nén, zero-copy; TLS làm mất zero-copy.
4. Key ánh xạ sang partition khác; tin cũ và mới của một key nằm ở hai nơi.
5. Giữ bản cuối theo key; xóa theo tuổi/dung lượng.
</details>
