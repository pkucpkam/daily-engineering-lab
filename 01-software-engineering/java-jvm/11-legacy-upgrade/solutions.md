# JVM-11 · Đáp án — Nâng cấp hệ thống legacy: Java 7/8 → 21, javax → jakarta

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(c) → (f) → (d) → (b) → (a) → (e).

Test trước để biết mình có làm hỏng gì không. Charset sau khi có test và *trước* khi đổi JDK, để khi đổi JDK nó không còn là nghi phạm. Boot 2.7 trước JDK 17 vì bản Spring cũ không đọc được class file mới. JDK 17 trước Boot 3 vì Boot 3 đòi 17. `record` cuối cùng vì nó cắt đường lùi.

Sai phổ biến: để (b) trước (d). Có thể chạy được, nhưng Spring cũ dùng ASM cũ sẽ lỗi khi quét class biên dịch cho 17.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) JDK (gỡ ở 11). (b) JDK (khóa ở 17), thường do thư viện. (c) Thư viện công cụ cũ gặp class của Java 21. (d) Namespace: thư viện còn `javax` trên server `jakarta`. (e) JDK, dữ liệu locale; loại im lặng.
</details>

### E3
<details><summary>Xem đáp án</summary>

Giữ: `javax.sql`, `javax.crypto`, `javax.naming`, `javax.net.ssl` (thuộc JDK). Đổi: `javax.persistence`, `javax.validation`, `javax.annotation.PostConstruct` → `jakarta.*`.

Bẫy: `javax.annotation.processing` thuộc JDK và giữ nguyên, dù cùng tiền tố với `PostConstruct`.
</details>

### E4
<details><summary>Xem đáp án</summary>

Ném lỗi: JAXB, reflection, `Thread.stop()`. Im lặng: charset, số byte, ngày giờ, ngày `vi_VN`, tiền. Nhóm im lặng cần **so sánh đầu ra** với bản chuẩn đã chụp; unit test kiểm logic thường không so định dạng cuối cùng.
</details>

### E5
<details><summary>Xem đáp án</summary>

Kết quả tùy JDK bạn có; so với README §3.4. Điểm cần rút ra: hai JDK *cùng là "mới"* (18 và 26) vẫn khác nhau, nên nâng cấp định kỳ về sau cũng cần bộ so sánh này.
</details>

### E6
<details><summary>Xem đáp án</summary>

- Charset: `new OutputStreamWriter(bytes, "UTF-8")`.
- Ngày: `new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT)`.
- Tiền: tự tạo `DecimalFormatSymbols`, `setGroupingSeparator('.')`, rồi `new DecimalFormat("#,##0", symbols).format(n) + " đ"`.

Sai phổ biến: đổi `Locale("vi","VN")` thành `Locale.US` cho "ổn định". Lab cho thấy `en_US` cũng đổi giữa các bản JDK. Vấn đề là *định dạng theo locale*, không phải locale nào.
</details>

### E7
<details><summary>Xem đáp án</summary>

Cột quan trọng nhất là "dữ liệu đi đâu". Chỗ in cho người đọc trên màn hình: rủi ro thấp. Chỗ ghi file, tính chữ ký, gửi đối tác: sửa trước khi nâng JDK. `getBytes()` trong đoạn tính hash hoặc HMAC là nghiêm trọng nhất: chữ ký sai với mọi tên có dấu.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Một phương án hợp lý:

| # | Trạng thái | Trục đổi | Cổng bước sang | Lùi |
| :-: | :--- | :--- | :--- | :--- |
| 0 | Java 7, AS 7, build lặp lại được, có so sánh đầu ra | không | job cuối tháng chạy hai lần ra cùng file | — |
| 1 | Charset, ngày, locale tường minh | không | qua một kỳ cuối tháng | deploy bản trước |
| 2 | WildFly 26 trên Java 8, thư viện nâng tối thiểu | app server **và** JDK 7 → 8 | canary 2 tuần | giữ cụm cũ |
| 3 | Spring 5.3, Hibernate 5.6 | framework | so SQL và đầu ra | bản trước |
| 4 | Java 17 rồi 21, vẫn `javax` | JDK | canary qua một kỳ cuối tháng | đổi `JAVA_HOME` |
| 5 | `jakarta` + Spring 6 (hoặc Boot 3) | namespace + framework | như trên | bản trước |

Bước 2 gộp hai trục vì WildFly 26 không chạy trên Java 7: ràng buộc thật, nêu rõ. Có thể tách bằng cách thử chạy AS 7 trên Java 8 trước nếu nó chạy ổn. Bước 5 cũng gộp vì Spring 6 chỉ có `jakarta`.

**2.** (i) Build từ máy sạch ra đúng file EAR đang chạy, ghi lại phiên bản của mọi thứ. Rất nhiều hệ cũ không làm được việc này. (ii) Chụp đầu vào và đầu ra của job cuối tháng làm chuẩn. (iii) Dựng một môi trường chạy được với dữ liệu ẩn danh, dù nhỏ.

**3.** Phần tính phí cuối tháng và ba tích hợp đối tác: sai ở đó mất tiền hoặc mất đối tác, và đầu ra là file/message nên so được mà không cần hiểu hết code. Không chạy theo con số độ phủ toàn cục.

**4.** Class trong session đổi (kể cả class của framework) thì instance này không đọc được session instance kia ghi: `InvalidClassException`, người dùng bị đẩy ra ngẫu nhiên tùy request rơi vào máy nào. Cách xử lý: tách vùng cache theo phiên bản và giữ người dùng ở một phiên bản (sticky), chấp nhận đăng nhập lại một lần; lâu dài, session chỉ chứa id.

**5.** Không nói "không thể". Đưa ra kết quả theo mốc: tháng 2 hết phụ thuộc môi trường; tháng 4 chạy Java 8 trên app server còn vá; tháng 6 ở Java 17 hoặc 21, còn `javax`. Boot 3 sau đó. Nêu điều đổi được: thêm một người chuyên trách hoặc ngừng tính năng mới sẽ rút ngắn. Với 9% độ phủ, hứa cả bốn trục trong 6 tháng là hứa thay cho phần chưa ai đo.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. JDK, framework/thư viện, namespace, app server. Gộp lại thì một lỗi có bốn nghi phạm và không có điểm nào giao được ở giữa.
2. Tách "runtime đổi hành vi" khỏi "trình biên dịch và code đổi". Còn lùi được bằng cách đổi `JAVA_HOME`; tăng `--release` thì không.
3. Charset mặc định (nêu charset), định dạng ngày/tiền theo CLDR (mẫu tường minh), khoảng trắng không ngắt trong chuỗi định dạng (không parse chuỗi dành cho người). Cũng tính: TLS cũ bị tắt, GC mặc định đổi.
4. `javax.servlet.Filter` và `jakarta.servlet.Filter` là hai kiểu khác nhau, thư viện bên này không dùng được bên kia. Giữ nguyên các gói thuộc JDK: `javax.sql`, `javax.crypto`, `javax.net`, `javax.naming`.
5. Dữ liệu dùng chung được serialize: session, cache, message; và ngày lưu dạng chuỗi.
</details>
