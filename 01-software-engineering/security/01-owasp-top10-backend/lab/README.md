# SEC-01 · Lab — Tìm lỗi trong app mẫu

> **Mục tiêu:** tìm ≥ 6 lỗ hổng, khai thác bằng `curl`, vá, viết test.
> **Thời lượng:** 90 phút · **Cấp:** L2 · Chỉ cần JDK 21.
> ⚠️ **Chưa chạy kiểm chứng.** App cố ý có lỗ hổng: chỉ chạy trên `127.0.0.1`, không đưa lên mạng.

`VulnerableShop.java`:
```java
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class VulnerableShop {
    static final Map<String, String> passwords = new HashMap<>(Map.of("an", "123456", "binh", "654321", "admin", "admin"));
    static final Map<String, String> roles = new HashMap<>(Map.of("an", "USER", "binh", "USER", "admin", "ADMIN"));
    static final Map<Integer, String[]> orders = new ConcurrentHashMap<>(Map.of(
            1001, new String[]{"an", "12 Lý Thường Kiệt"}, 1002, new String[]{"binh", "8 Trần Phú"}));

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8080), 0);
        server.createContext("/login", VulnerableShop::login);
        server.createContext("/orders/", VulnerableShop::order);
        server.createContext("/profile", VulnerableShop::profile);
        server.createContext("/admin/users", VulnerableShop::users);
        server.createContext("/debug", x -> reply(x, 200, passwords + "\n" + System.getProperties()));
        server.start();
    }

    static void login(HttpExchange x) throws IOException {
        Map<String, String> form = form(x);
        String user = form.get("user");
        if (!passwords.containsKey(user)) { reply(x, 401, "Không có tài khoản " + user); return; }
        if (!passwords.get(user).equals(form.get("password"))) { reply(x, 401, "Sai mật khẩu"); return; }
        x.getResponseHeaders().add("Set-Cookie", "user=" + user);
        reply(x, 200, "Chào " + user);
    }

    static String currentUser(HttpExchange x) {
        String cookie = x.getRequestHeaders().getFirst("Cookie");
        return cookie == null ? null : cookie.replace("user=", "");
    }

    static void order(HttpExchange x) throws IOException {
        if (currentUser(x) == null) { reply(x, 401, "Cần đăng nhập"); return; }
        try {
            int id = Integer.parseInt(x.getRequestURI().getPath().substring("/orders/".length()));
            reply(x, 200, String.join(" | ", orders.get(id)));
        } catch (Exception e) {
            StringWriter trace = new StringWriter();
            e.printStackTrace(new PrintWriter(trace));
            reply(x, 500, trace.toString());
        }
    }

    static void profile(HttpExchange x) throws IOException {
        String user = currentUser(x);
        Map<String, String> form = form(x);
        if (form.containsKey("password")) passwords.put(user, form.get("password"));
        if (form.containsKey("role")) roles.put(user, form.get("role"));
        reply(x, 200, user + " " + roles.get(user));
    }

    static void users(HttpExchange x) throws IOException {
        if (!"ADMIN".equals(roles.get(currentUser(x)))) { reply(x, 403, "Không được phép"); return; }
        reply(x, 200, roles.toString());
    }

    static Map<String, String> form(HttpExchange x) throws IOException {
        Map<String, String> form = new HashMap<>();
        for (String pair : new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) form.put(parts[0], parts[1]);
        }
        return form;
    }

    static void reply(HttpExchange x, int status, String text) throws IOException {
        byte[] body = (text + "\n").getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(status, body.length);
        x.getResponseBody().write(body);
        x.close();
    }
}
```

## 1. Khởi động
`java VulnerableShop.java`, rồi `curl -i -d 'user=an&password=123456' localhost:8080/login`.

## 2. Tìm
Đọc code 20 phút trước khi khai thác. Điền bảng:

| # | Lỗ hổng | Nhóm OWASP | Lệnh `curl` chứng minh | Cách vá |
| :---: | :--- | :--- | :--- | :--- |
| 1 | | | | |

## 3. Vá
Tạo `SafeShop.java`. Yêu cầu: session ngẫu nhiên phía server; mật khẩu băm bằng PBKDF2 (có sẵn trong JDK: `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`); 404 cho đơn của người khác; không lộ stack trace. Chạy lại mọi lệnh ở bảng: phải thất bại hết.

<details><summary>Danh sách lỗ hổng (mở sau khi tìm được ít nhất 5)</summary>

1. IDOR ở `/orders/{id}` (A01). 2. Cookie `user=…` tự khai, sửa thành `admin` là xong (A07/A01). 3. `role` sửa được qua `/profile` (mass assignment, A01). 4. `/debug` lộ mật khẩu và cấu hình (A05). 5. Mật khẩu lưu thô (A02). 6. Tài khoản `admin/admin` (A05/A07). 7. Stack trace trả ra ngoài (A05). 8. Thông báo khác nhau cho "không có tài khoản" và "sai mật khẩu" (dò tên, A07). 9. Không giới hạn số lần đăng nhập (A04/A07). 10. Cookie không `HttpOnly`, `Secure`, `SameSite`. 11. Đổi mật khẩu không hỏi mật khẩu cũ. 12. Không log bất kỳ sự kiện nào (A09).
</details>

## Khi gặp lỗi
- `Address already in use`: đổi cổng 8080.
- Ký tự tiếng Việt vỡ trong terminal Windows: `chcp 65001`.
