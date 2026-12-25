# SEC-04 · Lab — Khai thác endpoint JDBC

> **Mục tiêu:** khai thác bốn điểm ghép chuỗi, vá, thấy `ORDER BY ?` không hoạt động.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Chỉ chạy trên máy mình.

## 1. Dữ liệu
PostgreSQL (`docker run --rm -d -p 127.0.0.1:5432:5432 -e POSTGRES_PASSWORD=lab --name sqli postgres:16-alpine`):
```sql
CREATE TABLE account(id int primary key, username text, password_hash text);
CREATE TABLE product(id int primary key, name text, price int);
INSERT INTO account VALUES (1,'admin','s3cr3t-hash'),(2,'an','abc');
INSERT INTO product VALUES (1,'Bàn phím',500),(2,'Chuột',200),(3,'Màn hình',3000);
```

## 2. Code có lỗi
Dự án Maven có driver `postgresql`:
```java
static List<String> login(Connection c, String user, String hash) throws SQLException {
    return rows(c, "SELECT username FROM account WHERE username = '" + user + "' AND password_hash = '" + hash + "'");
}
static List<String> search(Connection c, String keyword, String sort) throws SQLException {
    return rows(c, "SELECT name FROM product WHERE name ILIKE '%" + keyword + "%' ORDER BY " + sort);
}
static List<String> rows(Connection c, String sql) throws SQLException {
    System.out.println("SQL> " + sql);
    List<String> out = new ArrayList<>();
    try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
        while (rs.next()) out.add(rs.getString(1));
    }
    return out;
}
```

## 3. Khai thác
| # | Đầu vào | Dự đoán | Kết quả |
| :---: | :--- | :--- | :--- |
| 1 | `login("admin' --", "x")` | | |
| 2 | `search("zzz' UNION SELECT password_hash FROM account --", "name")` | | |
| 3 | `search("", "(CASE WHEN (SELECT substr(password_hash,1,1) FROM account WHERE id=1)='s' THEN price ELSE -price END)")` rồi đổi `'s'` thành `'a'` | | |
| 4 | `search("%", "name")` | | |

Với #3: viết vòng lặp tự lấy toàn bộ `password_hash`. Bao nhiêu lần gọi? So nếu dùng tìm kiếm nhị phân theo mã ký tự.

## 4. Vá
1. Tham số cho giá trị. Chạy lại #1, #2.
2. Thử `ORDER BY ?` với `"price"` và `"name"`: thứ tự có đổi không? (Có thể PostgreSQL báo lỗi kiểu dữ liệu tùy cách driver gửi; ghi lại.)
3. Dùng enum như [README §4.1](../README.md). Chạy lại #3, #4.
4. Tạo role `shop_app` chỉ có `SELECT` trên `product`, chạy lại *bản lỗi*: #2 và #3 ra gì?

## 5. Dọn dẹp
`docker stop sqli`

## Khi gặp lỗi
- `UNION types text and integer cannot be matched`: số cột/kiểu phải khớp; đó cũng là thông tin mà lỗi SQL lộ ra cho kẻ tấn công.
