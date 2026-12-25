# CTR-02 · Bài tập — Image layers & OverlayFS

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính dung lượng
Base 80 MB; `RUN` tải file 300 MB; `RUN` giải nén ra 350 MB; `RUN` xóa file tải; `COPY` jar 40 MB; `RUN chown -R app /opt` (thư mục giải nén ở `/opt`). Image bao nhiêu MB? Viết lại tối ưu thì còn bao nhiêu?

### E2. Đọc, ghi, xóa
Container chạy từ image có `/etc/app.conf` (2 KB) và `/data/seed.db` (800 MB). Mô tả điều xảy ra trên `upperdir` khi: đọc `seed.db`; thêm một dòng vào `app.conf`; `UPDATE` một dòng trong `seed.db`; xóa `seed.db`; xóa container.

### E3. Cache còn hay đứt?
Dockerfile: (1) `FROM jdk` (2) `COPY pom.xml .` (3) `RUN mvn dependency:go-offline` (4) `COPY src src` (5) `RUN mvn package`. Bước nào chạy lại khi: a) sửa một file Java; b) thêm thư viện; c) sửa README; d) base image ra bản mới, tag không đổi, build không `--pull`; e) thư viện SNAPSHOT trên Nexus có bản mới?

### E4. Tag hay digest?
Chọn cho từng chỗ: manifest production; `FROM` trong Dockerfile; ghi chú phát hành cho người đọc; thử nhanh ở máy cá nhân; báo cáo sự cố.

## 🟡 L2 — Apply
### E5. Cứu Dockerfile
```dockerfile
FROM maven:3.9-eclipse-temurin-21
COPY . /app
WORKDIR /app
RUN apt-get update
RUN apt-get install -y curl
ARG NEXUS_PASSWORD
RUN mvn -B package -Dnexus.password=$NEXUS_PASSWORD
RUN rm -rf /root/.m2
CMD java -jar target/app.jar
```
Liệt kê ≥ 6 vấn đề và viết lại.
- [ ] Sửa một dòng Java chỉ chạy lại đúng bước biên dịch.
- [ ] Mật khẩu không xuất hiện trong `docker history --no-trunc`.

### E6. Tìm secret trong image
Build image có `COPY secret.txt` rồi `RUN rm secret.txt`. Dùng `docker save` + `tar` để lấy lại nội dung.
- [ ] Ghi lại từng lệnh; nêu cách build đúng.

### E7. Kích thước mỗi lần deploy
Dùng [lab/](./lab/README.md) phần 3: đo số byte phải đẩy lên khi chỉ sửa một dòng code, với fat jar và với layered jar.
- [ ] Bảng so sánh, kèm tính toán cho 20 node × 5 lần deploy/ngày.

## 🔴 L3 — Deep
### E8. Hai node, một tag, hai hành vi
```text
Deployment: image: shop/api:release   (imagePullPolicy: IfNotPresent)
10:02 CI đẩy bản vá lên shop/api:release, rồi restart lần lượt các pod
10:10 Khách báo lỗi vẫn còn, "lúc bị lúc không"
node-1: RepoDigests shop/api@sha256:aaa…   (kéo ngày 03)
node-2: RepoDigests shop/api@sha256:bbb…   (kéo hôm nay)
node-3: RepoDigests shop/api@sha256:aaa…
```
1. Giải thích từng bước. 2. `imagePullPolicy: Always` có sửa được không, còn thiếu gì? 3. Thiết kế quy trình đặt tên, đẩy và deploy image để lỗi này *không thể* xảy ra. 4. Làm sao để từ một pod đang chạy truy ra đúng commit?
- [ ] Quy trình của bạn trả lời được "rollback về bản thứ Ba" bằng một lệnh.

## 🏆 Challenge
Build cùng một commit hai lần và làm cho digest **giống hệt nhau** (reproducible build). Ghi lại những gì đã gây khác biệt.

---
➡️ Đáp án: [solutions.md](./solutions.md)
