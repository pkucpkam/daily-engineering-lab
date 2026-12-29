# JVM-11 · Bài tập — Nâng cấp hệ thống legacy: Java 7/8 → 21, javax → jakarta

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Sắp thứ tự
Sắp lại cho đúng và nêu lý do mỗi cặp kề nhau: (a) Spring Boot 3; (b) JDK 17; (c) characterization test cho phần tính tiền; (d) Spring Boot 2.7; (e) dùng `record`; (f) ghi rõ charset khi đọc ghi file.

### E2. Lỗi này thuộc trục nào?
(a) `NoClassDefFoundError: javax/xml/bind/JAXBContext`. (b) `InaccessibleObjectException: Unable to make field private final byte[] java.lang.String.value accessible`. (c) `Unsupported class file major version 65`. (d) `ClassNotFoundException: javax.servlet.Filter`. (e) File CSV có `31/1/27`.

### E3. Giữ hay đổi?
`javax.sql.DataSource`, `javax.persistence.Entity`, `javax.crypto.Cipher`, `javax.validation.Valid`, `javax.naming.InitialContext`, `javax.annotation.PostConstruct`, `javax.net.ssl.SSLContext`.

### E4. Lỗi ồn, lỗi im
Trong bảng §3.4, chia các dòng thành hai nhóm: có ném lỗi và không. Nhóm nào cần kiểu test khác, và là kiểu gì?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md) với ít nhất hai JDK.
- [ ] Có bảng so sánh của máy bạn.
- [ ] Mỗi khác biệt được gắn nhãn: ném lỗi hay im lặng, và cách chặn.

### E6. Làm cho tường minh
Sửa bản sao của `LegacyProbe.java` sao cho phần charset, ngày và tiền in ra **giống hệt nhau** trên mọi JDK bạn có, vẫn biên dịch được với mức Java 7 hoặc 8.
- [ ] `diff` hai kết quả của các dòng đó trống.

<details><summary>💡 Hint</summary>`DecimalFormat` nhận `DecimalFormatSymbols` mà bạn tự đặt dấu phân cách, không lấy theo locale.</details>

### E7. Quét một codebase
Chọn một dự án thật hoặc một lab cũ của repo. Tìm mọi chỗ phụ thuộc mặc định: `new FileReader(`, `new FileWriter(`, `getBytes()`, `new String(` với mảng byte, `DateFormat.get`, `toUpperCase()`.
- [ ] Bảng gồm: vị trí, dữ liệu đi đâu (máy đọc hay người đọc), rủi ro, cách sửa.

## 🔴 L3 — Deep

### E8. Kế hoạch cho hệ mười hai năm tuổi
```text
Java 7u80, JBoss AS 7.1.1, 400.000 dòng, 12 module trong một EAR
Spring 3.2, Hibernate 4.2, JAX-WS gọi 3 đối tác, JMS (HornetQ)
HTTP session lưu trong cluster cache (Java serialization)
Test: 180 test, độ phủ 9%. Job cuối tháng tính phí, chạy 5 giờ.
4 lập trình viên, vẫn phải làm tính năng mới. Không có staging giống production.
Mục tiêu của sếp: "Java 21 và Spring Boot 3 trong 6 tháng".
```
1. Vẽ các trạng thái trung gian. Mỗi trạng thái: đổi trục nào, cổng để bước sang, cách lùi.
2. Ba việc đầu tiên trong 4 tuần đầu, trước khi đổi bất kỳ phiên bản nào?
3. Chọn phần nào để viết characterization test trước, với 9% độ phủ?
4. Session trong cluster cache gây vấn đề gì khi chạy lẫn hai phiên bản?
5. Trả lời sếp thế nào về mốc 6 tháng?
- [ ] Mọi trạng thái đều chạy được trên production; không trạng thái nào đổi hai trục cùng lúc mà không nêu lý do.

## 🏆 Challenge
Lấy một lab nhỏ của repo, viết lại theo kiểu Java 7, rồi đi đủ các tảng đá tới Java 21, mỗi bước một commit có test xanh. Dùng `git bisect` tìm commit đổi định dạng ngày.

---
➡️ Đáp án: [solutions.md](./solutions.md)
