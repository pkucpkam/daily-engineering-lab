# CICD-05 · Lab — Bốn lỗi, bốn cổng

> **Mục tiêu:** pipeline lint + test + quét, bắt đúng lỗi cài sẵn và không chặn nhầm.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** $0.

## 1. Dự án mồi
Một dự án Maven Java 21 nhỏ. Thêm bốn lỗi, mỗi lỗi ở *một nhánh riêng*:

| Nhánh | Lỗi |
| :--- | :--- |
| `bad-format` | xóa thụt dòng một file |
| `bad-dep` | thêm `org.apache.logging.log4j:log4j-core:2.14.1` |
| `bad-secret` | file cấu hình có chuỗi *giả* dạng khóa AWS (dùng khóa mẫu trong tài liệu AWS, không dùng khóa thật) |
| `bad-sql` | `"SELECT * FROM orders WHERE note = '" + note + "'"` với `note` là tham số HTTP |

**Dự đoán:** cổng nào bắt nhánh nào? Nhánh nào có thể lọt?

## 2. Chạy tại máy trước
```bash
./mvnw spotless:check
docker run --rm -v "$PWD:/src" aquasec/trivy:latest fs --scanners vuln,secret --severity HIGH,CRITICAL --ignore-unfixed /src
docker run --rm -v "$PWD:/src" semgrep/semgrep semgrep scan --config p/java --config p/sql-injection /src
```
Trivy đọc `pom.xml`; dependency bắc cầu cần Maven Central để phân giải.

## 3. Đưa vào CI
Workflow ở [README §4.3](../README.md), thêm một job Semgrep. Mở bốn PR và một PR sạch.

| PR | Cổng mong đợi | Đỏ? | Thời gian | Thông báo có đủ để sửa? |
| :--- | :--- | :---: | ---: | :---: |
| bad-format | | | | |
| bad-dep | | | | |
| bad-secret | | | | |
| bad-sql | | | | |
| sạch | — | | | |

`bad-secret`: khóa mẫu nổi tiếng thường nằm trong danh sách bỏ qua của công cụ. Nếu không bị bắt, đổi vài ký tự.

## 4. Ngoại lệ
Trên `bad-dep`, thêm `.trivyignore.yaml` cho *một* CVE. Còn đỏ không? Đặt `expired_at` là hôm qua, chạy lại.

## 5. Cổng tồi
Bỏ `ignore-unfixed` và hạ mức xuống `LOW`; quét image nền `eclipse-temurin:21-jre`. Bao nhiêu dòng? Bao nhiêu dòng bạn *làm gì được*?

## Kỳ vọng
Bước 5 cho nhiều cảnh báo mà gần như không cái nào sửa được từ phía bạn: đó là cảm giác của người mở PR ở E8.

## Khi gặp lỗi
- `spotless` báo thiếu `origin/main`: CI checkout nông, cần `fetch-depth: 0`.
- Trivy tải cơ sở dữ liệu bị giới hạn: cache thư mục, hoặc dùng mirror.
