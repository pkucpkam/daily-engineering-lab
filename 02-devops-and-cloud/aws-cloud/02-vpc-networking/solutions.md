# AWS-02 · Đáp án — VPC

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) 4.096 − 5 = 4.091. (b) App: `10.1.0.0/20`, `10.1.16.0/20`, `10.1.32.0/20`; public: `10.1.48.0/24`, `.49`, `.50`; DB: `10.1.52.0/24`, `.53`, `.54`; phần còn lại để dành. (c) Không: chồng lấn.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Không, không. (b) Ra được qua NAT; vào không được: gói trả lời đi đường khác. (c) Ra được (SG nhớ kết nối); vào không.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Tiến trình/cổng/địa chỉ nghe. (b) SG hoặc route. (c) Không có NAT, hoặc NAT đặt sai subnet. (d) NACL thiếu cổng tạm chiều ra.
</details>

### E4
<details><summary>Xem đáp án</summary>

alb: vào 443 từ `0.0.0.0/0`. app: vào 8080 từ sg-alb; ra 5432 → sg-db, 6379 → sg-redis, 443 → `203.0.113.10/32` (và 443 tới prefix list của S3 nếu cần). db: 5432 từ sg-app. redis: 6379 từ sg-app. Siết chiều ra là lớp chống SSRF và rò dữ liệu.
</details>

### E5
<details><summary>Xem đáp án</summary>

Internet → public máy: tùy SG. Internet → private: không có đường. Private → internet: chỉ khi có NAT. Private → S3 khi không có NAT: chỉ khi có gateway endpoint.
</details>

### E6
<details><summary>Xem đáp án</summary>

Route: ra ngoài timeout, trong VPC bình thường → route table. NACL: timeout, Flow Logs ACCEPT vào, REJECT ra. SG: timeout, Flow Logs REJECT chiều vào. `127.0.0.1`: refused → `ss -ltnp` trên máy.
</details>

### E7
<details><summary>Xem đáp án</summary>

Với giá tham khảo us-east-1 $0,045/giờ và $0,045/GB (Singapore cao hơn; tra lại): 2 NAT × 730 × 0,045 = $65,7; xử lý 3.700 GB × 0,045 = $166,5 → **$232/tháng**. Thêm gateway endpoint S3 (miễn phí): bớt 3.000 GB = −$135. Layer của ECR nằm trên S3 nên phần lớn 500 GB cũng đi qua endpoint S3; API của ECR cần interface endpoint nếu muốn bỏ hẳn NAT. Còn khoảng $65,7 + 200 × 0,045 = $75, cộng chút cho ECR.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Route private của AZ-b, AZ-c trỏ về NAT ở AZ-a; NAT chết theo AZ. Trong VPC vẫn thông nên DB, ALB bình thường.
2. Thread chờ 30 giây chiếm hết năng lực chung: thiếu timeout ngắn, breaker, bulkhead.
3. Health check không gọi ra ngoài. *Không* đổi: nếu kiểm tra cổng thanh toán, cả cụm bị loại và trang chủ chết hẳn. Thêm metric và alert riêng cho đường ra.
4. Mỗi AZ một NAT và một route table: thêm 2 × 730 × ~$0,045 ≈ $66/tháng (us-east-1), bù một phần nhờ hết phí chéo AZ. AWS cũng có NAT gateway dạng *regional* tự mở rộng theo AZ: tra tài liệu hiện hành trước khi chọn.
5. Tạo NAT mới ở AZ-b, đổi route (IP nguồn đổi: đối tác có whitelist IP không?); tắt tính năng thanh toán bằng cờ để cứu trang chủ.
6. Ở staging: đổi route của AZ-a sang blackhole hoặc dùng AWS Fault Injection Service; kỳ vọng thanh toán chỉ mất phần nhỏ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Route `0.0.0.0/0` tới IGW.
2. NAT, gateway endpoint, interface endpoint, NAT instance; gateway endpoint miễn phí.
3. SG tự cho chiều về; NACL phải mở cổng tạm.
4. Mạng/luật; tiến trình.
5. Theo vai trò, không theo địa chỉ; tự đúng khi co giãn.
</details>
