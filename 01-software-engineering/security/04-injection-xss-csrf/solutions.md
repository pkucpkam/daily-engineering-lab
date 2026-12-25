# SEC-04 · Đáp án — Injection, XSS, CSRF

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Không: ghép trước khi prepare. (b) Có: chỉ hằng số của mình. (c) Không. (d) An toàn vì là số, nhưng dùng `?` cho nhất quán. (e) Không. (f) Có.
</details>

### E2
<details><summary>Xem đáp án</summary>

Escape HTML; kiểm tra scheme `https` rồi escape thuộc tính; tránh, nếu buộc phải thì mã hóa JSON có thay `<` bằng `\u003c`; đúng `Content-Type` + `nosniff`, không escape HTML trong JSON.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Không. (b) Không từ site khác (vẫn được từ subdomain anh em bị chiếm). (c) Được: khó chịu, ít hại. (d) Không, nhờ token. (e) XSS làm được mọi thứ, CSRF không còn là vấn đề.
</details>

### E4
<details><summary>Xem đáp án</summary>

Dòng hai: 200, đều đặn, hàng nghìn lần = blind injection **đang thành công**, rút dữ liệu từng bit. Dòng một là lần thử bị lỗi cú pháp (vẫn chứng tỏ có ghép chuỗi: phải vá).
</details>

### E5
<details><summary>Xem đáp án</summary>

Đăng nhập không mật khẩu bằng `' OR '1'='1`; `UNION` đọc bảng khác; `ORDER BY CASE WHEN … THEN id ELSE -id END` để hỏi đúng/sai; keyword `%` trả tất cả (không phải injection nhưng là lỗi logic).
</details>

### E6
<details><summary>Xem đáp án</summary>

Mẫu Semgrep: `$STMT.executeQuery("..." + $X)` và `$C.prepareStatement("..." + $X)`. Báo giả nhiều nhất: ghép hằng số nội bộ. Đánh dấu bằng enum để công cụ và người đọc cùng thấy.
</details>

### E7
<details><summary>Xem đáp án</summary>

"Site" = scheme + tên miền đăng ký được, **không tính cổng**: hai cổng localhost là cùng site nên SameSite không chặn. Thử đúng: `127.0.0.1` và `localhost` (khác site), hoặc hai tên miền trong file hosts. Kết quả: None: GET, POST đều kèm cookie (và đòi `Secure`); Lax: chỉ GET điều hướng; Strict: không.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Đăng ký username `x'; DELETE FROM audit; --<img src=…>`. Lưu an toàn. 03:00 job đọc ra, ghép vào SQL; driver PostgreSQL với `Statement` cho nhiều câu lệnh → xóa audit bằng quyền chủ schema.
2. WAF nhìn request đăng ký: có thể không khớp mẫu, và không thấy job. Kiểm tra đầu vào không biết giá trị sẽ đi đâu. Pentest endpoint thấy endpoint đó đúng là an toàn.
3. SQL injection và HTML injection trong email.
4. `?` trong job; escape HTML khi dựng email; role DB riêng cho job chỉ `SELECT`; bảng audit chỉ cho `INSERT`, không ai trong app có `DELETE`; giới hạn ký tự username (chất lượng dữ liệu, lớp phụ).
5. Luật tĩnh tìm *mọi* chỗ ghép chuỗi vào JDBC, kể cả từ entity; coi dữ liệu trong DB là không tin cậy; ưu tiên job và báo cáo cũ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Dữ liệu bị trình thông dịch hiểu thành lệnh (CSRF hơi khác: trình duyệt gửi danh tính tự động cho một request không do người dùng muốn).
2. DB sắp theo một hằng số.
3. Chỉ lúc xuất mới biết ngữ cảnh.
4. Không; có.
5. Dữ liệu lưu an toàn, về sau được ghép chuỗi ở chỗ khác.
</details>
