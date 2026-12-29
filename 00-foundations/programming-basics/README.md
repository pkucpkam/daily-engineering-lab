# Nhập môn lập trình Java & Backend

Dành cho người **chưa lập trình**, hoặc đã học nhưng còn hổng: từ dòng Java đầu tiên tới một API có database và test.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** tự viết một ứng dụng web nhỏ có database, có test, và đọc được lỗi của nó. Đó là điểm xuất phát mà mọi chủ đề khác trong repo giả định.

### Có cần học không? Làm 10 câu này trước
Trả lời trên giấy, không chạy code, 20 phút.

1. `7 / 2` trong Java ra gì? Vì sao?
2. So sánh hai chuỗi bằng `==` thì sai ở đâu?
3. `Account b = a;` rồi rút tiền từ `b`. Số dư của `a` có đổi không?
4. Interface dùng để làm gì? Cho một ví dụ của bạn.
5. Khi nào chọn `Set`, khi nào chọn `Map`?
6. `try-with-resources` giải quyết vấn đề gì?
7. `JOIN` khác `LEFT JOIN` thế nào?
8. Vì sao hai câu `UPDATE` khi chuyển tiền phải nằm trong một transaction?
9. SQL injection xảy ra thế nào, chặn bằng gì?
10. 401, 403, 404, 500 khác nhau thế nào?

<details><summary>Đáp án ngắn và cách chọn điểm bắt đầu</summary>

1. `3`, chia hai số nguyên bỏ phần lẻ. 2. `==` hỏi có cùng một object không, dùng `equals`. 3. Có, cùng một object. 4. Nói *làm được gì* mà không nói *làm thế nào*, để thay cách làm mà không sửa code gọi. 5. `Set`: có hay chưa; `Map`: tra theo khóa. 6. Luôn đóng tài nguyên, kể cả khi có lỗi. 7. `LEFT JOIN` giữ cả dòng bên trái không có đôi. 8. Hỏng ở giữa thì tiền biến mất. 9. Nối dữ liệu người dùng vào câu SQL; dùng tham số `?`. 10. Chưa đăng nhập; không có quyền; không có thứ đó; lỗi của server.

| Đúng | Làm gì |
| :-- | :-- |
| 9–10 | Bỏ qua chủ đề này, vào [STUDY-PLAN](../../STUDY-PLAN.md) tuần 1 |
| 6–8 | Chỉ học bài ứng với câu sai: 1–2 → BASE-01, 3–4 → BASE-02, 5 → BASE-03, 6 → BASE-04, 7 → BASE-06, 8–9 → BASE-07, 10 → BASE-08 |
| 0–5 | Học từ [BASE-01](./01-first-java-program/README.md), theo thứ tự |
</details>

### Bản đồ
```mermaid
flowchart LR
    B1["01 Biến, vòng lặp, hàm"] --> B2["02 Class, interface"] --> B3["03 List, Set, Map"]
    B3 --> B4["04 Lỗi, file, debugger"] --> B5["05 Maven, test"]
    B3 --> B6["06 SQL"]
    B5 & B6 --> B7["07 Bảng, transaction, JDBC"] --> B8["08 HTTP, Spring Boot"]
    B8 --> N["Git, Java hiện đại, và phần còn lại của lộ trình"]
```

### Khái niệm gốc
| Khái niệm | Giải thích ngắn |
| :-- | :-- |
| Kiểu | mỗi giá trị thuộc một loại; loại quyết định phép tính ra gì |
| Tham chiếu | biến kiểu object chứa mũi tên tới object, không chứa object |
| Bất biến | điều luôn đúng về một object hoặc một bảng; code và DB cùng giữ nó |
| Transaction | nhiều thay đổi cùng xong hoặc cùng không có |
| Request / response | client gửi chữ, server trả chữ kèm mã trạng thái |

### Thứ tự học
Tuần tự 01 → 08, mỗi bài khoảng một tuần với 6–8 giờ, nên cả chủ đề mất khoảng **8–10 tuần**. Đây là ước tính; người đã biết một ngôn ngữ khác sẽ nhanh hơn nhiều.

- **Bài 1–4 dùng terminal, không framework, không nhờ AI viết hộ.** Phần khó chịu lúc đầu chính là phần đang học.
- Học [GIT-01](../git-workflow/01-git-internals/README.md) sớm nếu muốn, nhưng `git add`, `commit`, `push` là đủ cho giai đoạn này.
- Xong bài 8 thì làm challenge của nó: một ứng dụng todo **từ project trống**. Làm được là qua.

### Tự thí nghiệm
- Mỗi ví dụ, đổi một ký tự rồi đoán kết quả trước khi chạy.
- Cố tình gây ra 5 lỗi biên dịch khác nhau, chép thông báo và viết lại bằng lời của mình.

### Kiểm tra cả chủ đề
<details><summary>Kể đường đi của <code>POST /books</code> từ lúc bấm Enter tới khi dữ liệu nằm trên đĩa.</summary>

Chữ đi qua mạng tới cổng 8080 → Tomcat nhận → Spring chọn hàm trong controller, đổi JSON thành object, kiểm đầu vào → service áp luật → repository gửi SQL kèm tham số qua một connection lấy từ pool → DB kiểm ràng buộc, commit → kết quả đi ngược lại thành 201 và JSON.
</details>
<details><summary>Trả về sai số tiền nhưng không có lỗi nào. Tìm ở đâu trước?</summary>

Chọn một ví dụ nhỏ và tính tay. Rồi cắt đôi: SQL trả đúng chưa (chạy riêng, đếm dòng trước và sau `JOIN`)? Đúng rồi thì đặt breakpoint ở service và so từng biến. Viết test tái hiện trước khi sửa.
</details>

**Bẫy khi học:** xem video và gật đầu. Chỉ khi tắt video, mở file trống và viết lại được thì mới là đã học.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| BASE-01 | [Chương trình Java đầu tiên: biến, kiểu, điều kiện, vòng lặp, hàm](01-first-java-program/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-02 | [Lập trình hướng đối tượng: class, đóng gói, interface](02-classes-and-objects/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-03 | [Collections và Stream: List, Set, Map](03-collections/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-04 | [Exception, đọc ghi file và debugger](04-exceptions-files-debugging/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-05 | [Maven và bài test đầu tiên](05-maven-and-first-tests/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-06 | [SQL cơ bản: SELECT, JOIN, GROUP BY](06-sql-queries/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-07 | [Thiết kế bảng, transaction và JDBC](07-tables-transactions-jdbc/README.md) | Quý 0 · Nhập môn | ✍️ |
| BASE-08 | [HTTP và ứng dụng Spring Boot đầu tiên](08-http-and-spring-boot/README.md) | Quý 0 · Nhập môn | ✍️ |

**Tài liệu gốc của chủ đề:** [dev.java/learn](https://dev.java/learn/) · *Head First Java* · [PostgreSQL Tutorial](https://www.postgresql.org/docs/17/tutorial.html) · [Spring Guides](https://spring.io/guides)

<!-- CURRICULUM:END -->
