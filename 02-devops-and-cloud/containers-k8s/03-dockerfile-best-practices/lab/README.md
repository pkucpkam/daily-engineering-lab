# CTR-03 · Lab — Từ 500 MB xuống dưới 150 MB, từng bước có đo

> **Mục tiêu:** thấy từng kỹ thuật tiết kiệm được bao nhiêu và làm mất gì.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Các con số ở README là ước lượng; bảng dưới đây để bạn điền số thật.

## 1. App thử
Spring Boot 3.3+ (web, actuator, jdbc, postgresql). Thêm endpoint `/smoke`: gọi HTTPS ra ngoài, chạy `SELECT 1`, trả tên ngày trong tuần bằng tiếng Việt.

## 2. Các bước
Giữ mỗi bước là một file `Dockerfile.N`.

| # | Thay đổi | Cỡ (MB) | Build khi sửa 1 dòng (s) | MB đẩy khi sửa 1 dòng | `/smoke` đạt? | Lỗ hổng HIGH+ |
| :---: | :--- | ---: | ---: | ---: | :---: | ---: |
| 0 | base Maven, `COPY . .` | | | | | |
| 1 | multi-stage, JDK ở stage cuối | | | | | |
| 2 | JRE thay JDK | | | | | |
| 3 | layered jar + non-root | | | | | |
| 4 | distroless `gcr.io/distroless/java21-debian12:nonroot` | | | | | |
| 5 | jlink + `debian:12-slim` | | | | | |
| 6 | jlink + Alpine (jlink chạy từ JDK Alpine) | | | | | |

Dự đoán trước: bước nào giảm nhiều nhất? Bước nào làm `/smoke` hỏng?

Lưu ý bước 6: chạy `jlink` trong `eclipse-temurin:21-alpine`. Tạo runtime trên Debian rồi chép sang Alpine sẽ báo `not found` dù file có đó, vì trình nạp glibc không tồn tại.

## 3. Đo lỗ hổng
```bash
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock aquasec/trivy image --severity HIGH,CRITICAL app:2
```

## 4. Gỡ lỗi image không có shell
Với bước 4, lấy thread dump bằng debug container (README §3.6). Ghi lại lệnh đã chạy được: bạn sẽ cần nó lúc có sự cố.

## 5. Kết luận của bạn
Viết 3 câu: dừng ở bước nào cho dự án của mình, vì sao, bỏ qua điều gì.

## 6. Khi gặp lỗi
- `no main manifest attribute`: chép nhầm jar thường (`*-plain.jar`), hoặc chưa chạy `repackage`.
- Sau `extract`, `java -jar app.jar` báo thiếu class: thư mục `lib/` phải nằm cạnh jar; kiểm tra bốn dòng `COPY`.
- `AccessDeniedException: /tmp/tomcat…`: đang chạy `--read-only` mà thiếu `--tmpfs /tmp`.
- `Error: could not find or load main class` trên jlink: thiếu module; chạy với `-Xlog:class+load` hoặc thêm `java.se` để khoanh vùng.
