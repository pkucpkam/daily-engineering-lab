# AWS-05 · Đáp án — S3

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

800 GB: Standard $18,4; IA $10. File 8 KB: 100 triệu × 8 KB = 800 GB → Standard $18,4; IA tính 128 KB mỗi file = 12.800 GB × 0,0125 = **$160**. Gộp file nhỏ trước khi chuyển lớp.
</details>

### E2
<details><summary>Xem đáp án</summary>

CloudFront; presigned GET 5 phút sau khi kiểm tra chủ sở hữu; multipart presigned; không, dùng role; role khác account hoặc bucket policy, không gửi URL qua email.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Ký bằng khóa tạm của role, khóa hết hạn. (b) Trình duyệt gửi `Content-Type` khác với lúc ký (hoặc lỗi CORS trông giống vậy). (c) Người ký không có quyền trên object, hoặc bucket policy Deny.
</details>

### E4
<details><summary>Xem đáp án</summary>

Ghi đè file người khác, `../`-kiểu khóa lạ; hạn quá dài; upload HTML/SVG độc hại; bucket public; thumbnail ghi vào prefix đang nghe → vòng lặp. Sửa: khóa server sinh, 5 phút, kiểm tra loại hai lần, CloudFront OAC, prefix/bucket riêng cho thumbnail.
</details>

### E5
<details><summary>Xem đáp án</summary>

Bốn cách sai: hết hạn, đổi khóa trong URL, sai Content-Type, sai độ dài. Cả bốn đều là lỗi chữ ký/hết hạn 403.
</details>

### E6
<details><summary>Xem đáp án</summary>

Trước: 5 TB × $23,5 ≈ $118/tháng và tăng $4,6 mỗi tháng. Sau khi ổn định: 200 GB nóng ($4,6) + 11 tháng × 200 GB ở Glacier Instant (2,2 TB × $4 ≈ $9) ≈ **$14/tháng**, cộng phí chuyển lớp một lần theo số object. Nén/gộp log trước để giảm số object.
</details>

### E7
<details><summary>Xem đáp án</summary>

`CreateMultipartUpload` ở server, ký từng `UploadPart` (≥ 5 MB), client giữ ETag từng phần; khi tiếp tục gọi `ListParts` để biết phần đã có; `CompleteMultipartUpload` ở server.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 65.000 × 96 lần/ngày × 30 = **187 triệu**. Khớp.
2. Mỗi lần ghi tạo một phiên bản cũ. 187 triệu × 300 KB = 56 TB. 7 + 56 ≈ 61–63 TB. Khớp.
3. PUT: 186 triệu / 1.000 × $0,005 = **$930**. Phiên bản cũ: 54 TB tăng dần, trung bình nửa tháng ≈ 27 TB × $23 ≈ **$620** trong tháng 6 (tháng 7 sẽ hơn $1.200 và còn tăng). Multipart 3 TB ≈ $70. Phần còn lại (~$430): xem các dòng khác như phí KMS theo lời gọi, data events của CloudTrail, sao chép. Nói rõ phần *chưa giải thích được* thay vì ép số cho khớp.
4. Ngay: dừng job hoặc giãn chu kỳ; lifecycle noncurrent 7 ngày + abort multipart. Gốc: chỉ ghi khi nội dung đổi (so hash/ETag); 65.000 trạng thái nhỏ nên nằm trong DB.
5. Không có budget alert hay cost anomaly detection; không ai sở hữu chi phí của job ([AWS-09](../09-cost-awareness/README.md)).
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Khóa là chuỗi phẳng.
2. Đúng thao tác đã ký, trên đúng khóa, tới khi hết hạn hoặc khóa ký hết hạn.
3. BPA account, tắt ACL, SCP, CloudFront OAC.
4. Mỗi bản cũ tính như object thường.
5. File dưới 128 KB; dữ liệu bị xóa trước 30 ngày hoặc đọc thường xuyên.
</details>
