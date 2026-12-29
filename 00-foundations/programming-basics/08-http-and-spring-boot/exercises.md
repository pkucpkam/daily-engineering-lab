# BASE-08 · Bài tập — HTTP và ứng dụng Spring Boot đầu tiên

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Mã nào?
(a) Xem sách 999 không tồn tại. (b) Gửi giá âm. (c) Đăng ký email đã có. (d) Xem đơn của người khác. (e) DB chết. (f) Xóa thành công, không trả gì. (g) Token hết hạn.

### E2. Thiết kế đường dẫn
Viết động từ và đường dẫn: xem đơn 5; danh sách đơn của khách 7; thêm đơn; hủy đơn 5; sửa số điện thoại khách 7.

### E3. Lần theo
`POST /books` với `{"title":"","price":1}`. Trong lab, những hàm nào của bốn class được gọi? Ai trả 400?

### E4. Tìm lỗi
```java
@Service class CartService { private long total; long add(long price) { total += price; return total; } }
```
Một người dùng thử thì đúng. 100 người dùng thì sao?

## 🟡 L2 — Apply

### E5. Thêm sửa sách
Thêm `PUT /books/{id}` vào [lab/](./lab/README.md).
- [ ] Có → 200 và sách mới. Không có → 404. Giá âm → 400. Mỗi ca một test.

<details><summary>💡 Hint</summary>`UPDATE … WHERE id = ?` trả số dòng. Dùng lại `NewBook`.</details>

### E6. Tìm theo tên
`GET /books?title=clean`: không phân biệt hoa thường, tối đa 20 kết quả.
- [ ] Tìm `%` không trả về mọi sách.

<details><summary>💡 Hint</summary>`lower(title) LIKE lower(?)`. Ký tự `%` và `_` trong đầu vào phải được thoát.</details>

### E7. Không trùng tên
Hai sách không được trùng tên. Vi phạm thì trả 409 kèm lý do.
- [ ] Luật do DB giữ. Service đổi lỗi của DB thành lỗi nghiệp vụ, controller đổi thành 409.

<details><summary>💡 Hint</summary>`UNIQUE` và `DuplicateKeyException` của Spring.</details>

## 🔴 L3 — Deep

### E8. Review pull request đầu tiên
```java
@RestController
public class UserController {
    @Autowired JdbcTemplate jdbc;
    Map<String, Object> user;

    @PostMapping("/user/update")
    public String update(@RequestBody Map<String, Object> body) {
        try {
            user = jdbc.queryForMap("SELECT * FROM users WHERE id = " + body.get("id"));
            for (String k : body.keySet())
                jdbc.update("UPDATE users SET " + k + " = '" + body.get(k) + "' WHERE id = " + body.get("id"));
            return "OK " + user;
        } catch (Exception e) {
            return "FAIL " + e;
        }
    }
}
```
1. Tìm ít nhất bảy vấn đề. Xếp thành: bảo mật, đúng đắn, dễ bảo trì.
2. Viết một request làm người gọi thành quản trị viên.
3. Viết lại theo ba tầng, chỉ cho sửa tên và số điện thoại.
4. Viết ba nhận xét review sao cho người mới đọc xong muốn sửa, không muốn nghỉ việc.
- [ ] Mỗi nhận xét có: vấn đề, hậu quả cụ thể, gợi ý.

## 🏆 Challenge
Xây API quản lý công việc (todo) từ project trống ở [start.spring.io](https://start.spring.io/), không chép lab. Có PostgreSQL, validation, 404/409, và test. Đây là tấm vé vào [GIT-01](../../git-workflow/01-git-internals/README.md) và phần còn lại của lộ trình.

---
➡️ Đáp án: [solutions.md](./solutions.md)
