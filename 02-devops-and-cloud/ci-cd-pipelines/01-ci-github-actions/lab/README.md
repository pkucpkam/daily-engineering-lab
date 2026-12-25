# CICD-01 · Lab — CI cho Project 1

> **Mục tiêu:** từ repo trống tới PR có dấu xanh, rồi image có tag commit.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần một repo GitHub của bạn (public thì không tốn phút chạy). Lab đẩy code lên GitHub: kiểm tra repo không chứa secret trước.

## 1. Bước nhỏ nhất
`.github/workflows/ci.yml`: chỉ checkout + setup-java + `mvn -B -ntp verify`. Tạo PR, xem chạy. Ghi thời gian từng step.

## 2. Làm nó đỏ
Sửa một test cho sai. Từ trang PR, mất bao nhiêu cú bấm để biết *test nào* hỏng và vì sao? Thêm upload báo cáo với `if: always()`.

## 3. Tách job, thêm image
Dùng README §4.1. `Dockerfile.ci`:
```dockerfile
FROM eclipse-temurin:21-jre
COPY target/*.jar /app.jar
USER 10001
ENTRYPOINT ["java","-jar","/app.jar"]
```
(Sau đó đổi sang layered jar theo [CTR-03](../../../containers-k8s/03-dockerfile-best-practices/README.md).)

## 4. Đo
| Thay đổi | Tổng thời gian | Ghi chú |
| :--- | ---: | :--- |
| ban đầu | | |
| + cache Maven, lần 1 | | cache trống |
| + cache Maven, lần 2 | | |
| + tách job song song | | |

Lần nào *chậm hơn* dự đoán? Vì sao?

## 5. Khóa cửa
Settings → Branches (hoặc Rulesets) → bắt buộc check `build` và `integration`. Thử gộp khi đỏ.

## 6. Khi gặp lỗi
- `Resource not accessible by integration`: thiếu `permissions: packages: write`.
- Tên image có chữ hoa: GHCR từ chối; chuyển tên repo sang chữ thường.
- Cache không bao giờ trúng: khóa cache tính theo hash của `**/pom.xml`; PR đọc được cache của main, không ngược lại.
