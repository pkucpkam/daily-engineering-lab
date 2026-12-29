# BASE-08 · Lab — API sách đầu tiên

> **Mục tiêu:** chạy một backend thật bằng một lệnh, gọi nó bằng `curl`, rồi lần theo request từ HTTP tới SQL.
> **Thời lượng:** 2–3 giờ · **Cấp:** L1–L2
> ✅ Test đã chạy ngày 29/12/2026: 4/4 xanh (JDK 26 với `--release 21`, Spring Boot 3.5.4, Windows 11). Các lệnh `curl` ở bước 2 chưa chạy kiểm chứng riêng; cùng các ca đó đã có trong test.

## 0. Chuẩn bị
JDK 21 trở lên, Maven 3.9+. DB là H2 nằm trong bộ nhớ, không phải cài.

## 1. Chạy
```bash
mvn spring-boot:run
```
Đợi dòng `Tomcat started on port 8080`. Dừng bằng Ctrl+C; dữ liệu mất theo.

## 2. Gọi
Mở terminal thứ hai. Đoán mã trạng thái **trước** mỗi lệnh (Git Bash):
```bash
curl -i -X POST localhost:8080/books -H "Content-Type: application/json" -d '{"title":"Clean Code","price":250000}'
curl -i localhost:8080/books/1
curl -i localhost:8080/books/999
curl -i localhost:8080/books/abc
curl -i -X POST localhost:8080/books -H "Content-Type: application/json" -d '{"title":"","price":-1}'
curl -i -X DELETE localhost:8080/books/1
```

## 3. Đọc
Theo thứ tự request đi: `BookController` → `BookService` → `BookRepository` → `schema.sql`. Đặt breakpoint ở `BookRepository.findById`, chạy bằng Debug, gọi lại, rồi đọc call stack từ dưới lên.

## 4. Phá
- Bỏ `@Service` khỏi `BookService`. Đọc hết thông báo khi khởi động: nó nói thiếu gì, ở đâu?
- Bỏ `@Valid`. Test nào đỏ, và giá âm bị chặn ở đâu lúc này, trả mã gì?

## 5. Test
```bash
mvn verify
```
Rồi làm E5–E7.
