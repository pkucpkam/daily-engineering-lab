# AWS-09 · Đáp án — Cost awareness

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Mất tiền: ALB, S3 (lưu), NAT gateway, EBS, Elastic IP. Không mất: Lambda, EC2 đã stop (nhưng đĩa của nó thì có), gateway endpoint. Sai phổ biến: "stop máy là hết tiền".
</details>

### E2
<details><summary>Xem đáp án</summary>

Trước: 2 × 33 + 20.000 × 0,045 = 66 + 900 = **$966**. Sau: **$66** nếu vẫn cần NAT cho việc khác. Nếu không còn gì khác cần ra internet, bỏ luôn NAT.
</details>

### E3
<details><summary>Xem đáp án</summary>

`NatGateway-Bytes`: xử lý qua NAT. `DataTransfer-Regional-Bytes`: chéo AZ. `DataTransfer-Out-Bytes`: ra internet. `EBS:VolumeUsage.gp3`: đĩa.
</details>

### E4
<details><summary>Xem đáp án</summary>

ECR cần **hai** interface endpoint (`ecr.api` và `ecr.dkr`), cộng S3 gateway endpoint cho các layer. 2 × 3 AZ × 0,01 × 730 = $43,8. Nhưng phần lớn byte của image là layer, nằm ở S3: chỉ cần **gateway endpoint miễn phí** là đã tránh được gần hết phí NAT. Hai interface endpoint khi đó gần như chỉ để có mạng *không cần NAT*, không phải để tiết kiệm. Đáp án "43,8/0,035 ≈ 1.250 GB" đúng phép tính nhưng bỏ sót điểm này.
</details>

### E5
<details><summary>Xem đáp án</summary>

Tự chấm: thiếu data transfer, log hoặc IPv4 là chưa xong. Kịch bản cao nên có "log DEBUG quên tắt" và "NAT 5 TB".
</details>

### E6
<details><summary>Xem đáp án</summary>

- **api:** CPU dư nhưng RAM 71% của 16 GB = 11,4 GB. Giảm xuống 8 GB là OOM. Chọn dòng nhiều RAM ít CPU: `r6g.large` (2/16). CPU p95 khi đó khoảng 24%.
- **batch:** cỡ đúng; tiết kiệm bằng Spot vì chỉ chạy 60 giờ và chạy lại được.
- **db:** để nguyên cỡ. RAM cao ở DB là cache đang làm việc, không phải thiếu. Đủ ổn định để mua Reserved, hoặc đổi Graviton cùng cỡ.

Lùi lại: đổi một máy sau ALB trước, theo dõi p99 một tuần.
</details>

### E7
<details><summary>Xem đáp án</summary>

Email không tới: kiểm tra thư rác, và SNS (nếu dùng) phải bấm xác nhận đăng ký.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. EC2-Other +$65/ngày: worker chuyển vào private subnet nên đi qua NAT; 65/0,045 ≈ **1,4 TB/ngày**. CloudWatch +$36/ngày: ghi cả body, 36/0,5 ≈ **72 GB/ngày**.
2. Usage type `NatGateway-Bytes` phải tăng; nếu thứ tăng là `EBS` hay `DataTransfer-Regional` thì giả thuyết sai. Metric NAT `BytesOutToSource` phải nhảy lúc ~17:40. Với log: `IncomingBytes` theo log group. Flow Logs cho biết đích có phải S3 không: nếu không, gateway endpoint *không giúp gì*.
3. Thêm S3 gateway endpoint (không gián đoạn đáng kể, nhưng kết nối đang mở tới S3 có thể bị ngắt); tắt cờ ghi body, hoặc lấy mẫu 1% và che dữ liệu nhạy cảm. Ghi body còn là vấn đề *bảo mật*, không chỉ tiền.
4. Cost Anomaly Detection hoặc budget theo ngày. Budget tháng $500 đến giữa tháng mới kêu.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Giờ chạy (EC2), GB lưu (S3), GB di chuyển (NAT, chéo AZ).
2. Không có endpoint thì route mặc định đưa qua NAT, tính theo GB.
3. Khi lượng dữ liệu nhỏ hơn mức hòa vốn (~420 GB/tháng cho một endpoint ở 2 AZ).
4. Cam kết khóa mức dùng hiện tại, kể cả phần thừa.
5. Không dừng tài nguyên, không tức thời.
</details>
