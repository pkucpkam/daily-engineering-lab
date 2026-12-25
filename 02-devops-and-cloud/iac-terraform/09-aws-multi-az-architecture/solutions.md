# IAC-09 · Đáp án — Multi-AZ

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Điểm hay thiếu: route table *mỗi AZ* cho tầng app; tầng data không có route ra ngoài; app tới Secrets Manager phải đi qua NAT hoặc interface endpoint.
</details>

### E2
<details><summary>Xem đáp án</summary>

- NAT a: app ở AZ a không gọi được ra ngoài; request nội bộ vẫn chạy nên health check *vẫn xanh*, lỗi khoảng một nửa số lần gọi ngoài, kéo dài tới khi có người sửa route.
- EC2: vài lỗi trong ~20 giây, rồi hết.
- RDS primary: ghi và đọc lỗi 1–2 phút, cộng phần của app.
- Node ALB: vài giây tới vài phút cho client giữ DNS cũ.
- Internet gateway: là dịch vụ của AWS theo vùng, không có "một cái chết"; nhưng *xóa nhầm route* thì mất hết.
- Secrets Manager: không ai thấy nếu app có cache; máy mới không khởi động được.
</details>

### E3
<details><summary>Xem đáp án</summary>

Cần 5 máy cho 900 req/s (4,5 làm tròn). 2 AZ: mỗi AZ 5 → **10** máy. 3 AZ: hai AZ còn lại phải có 5 → mỗi AZ 3 → **9** máy. Tiết kiệm một máy, thêm một NAT ($33) và traffic chéo AZ: với t3.small ($15) thì 2 AZ rẻ hơn, với máy lớn thì 3 AZ rẻ hơn.
</details>

### E4
<details><summary>Xem đáp án</summary>

DB là phần dùng chung: hỏng một cái làm mọi target cùng "không khỏe". Rút hết máy không giúp gì vì không máy nào tốt hơn. Nên dùng khi phụ thuộc là *riêng của từng máy* (đĩa cục bộ, cache nạp sẵn), nơi chuyển sang máy khác thật sự có ích.
</details>

### E5
<details><summary>Xem đáp án</summary>

Plan lần hai không rỗng thường do: AMI `most_recent`, `desired_capacity` do scaling đổi, hoặc rule SG khai báo hai kiểu.
</details>

### E6
<details><summary>Xem đáp án</summary>

Terminate máy: vài lỗi 502/504 cho request đang bay. Failover RDS: phần vượt quá 60–120 giây là phần *app* phải sửa.
</details>

### E7
<details><summary>Xem đáp án</summary>

Ví dụ dòng chấp nhận tốt: "Mất region: khách nội địa chấp nhận ngừng 8 giờ; backup chép sang region khác, $3/tháng; không dựng dự phòng ($200/tháng)."
</details>

### E8
<details><summary>Xem đáp án</summary>

1. DB failover → readiness (có DB) đỏ ở cả 4 → ALB hết target → 503 → ASG coi 4 máy *khỏe* là hỏng và giết hết → phải dựng lại từ đầu → 2 máy lên trước gánh toàn bộ tải → quá tải → bị giết tiếp.
2. Máy không bị giết. Lỗi trong lúc DB chuyển là không tránh được. Sau 10:01:20: DNS JVM thêm tối đa ~30 giây (bản hiện đại); nhưng connection cũ *không có socketTimeout* có thể treo rất lâu, giữ hết pool. Vậy vẫn có thể ngừng nhiều phút.
3. Boot chậm (~5 phút, nghi cài lúc boot), và máy lên từng cái một dưới tải đầy.
4. (i) Readiness bỏ DB: 14 phút → ngừng theo DB cộng phần pool. (ii) `socketTimeout`, `connectTimeout`, DNS TTL 5 giây: còn khoảng 90–120 giây. (iii) AMI nấu sẵn và nhiều máy hơn: không rút ngắn failover này, nhưng rút ngắn mọi sự cố mất máy. Con số là ước tính; kiểm chứng bằng diễn tập.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. public → IGW; app → NAT cùng AZ; data → không có.
2. Bản deploy lỗi, region, chứng chỉ, tài khoản/quyền, dịch vụ thứ ba, con người.
3. Mất một AZ, phần còn lại phải gánh gấp đôi.
4. DNS cache, không có socket timeout, pool giữ connection chết; hoặc health check giết máy.
5. Multi-AZ sao chép cả lỗi; backup cho quay về quá khứ.
</details>
