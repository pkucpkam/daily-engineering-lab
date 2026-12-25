# CTR-03 · Bài tập — Dockerfile cho Java

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Cái gì ở lại?
Thứ nào cần trong image production: JDK, JRE, Maven, mã nguồn, `.m2`, fat jar, `curl`, shell, chứng chỉ CA, font, dữ liệu múi giờ? Ghi điều kiện nếu câu trả lời là "tùy".

### E2. Chọn base
(a) API Spring Boot bình thường; (b) service xuất hóa đơn PDF tiếng Việt; (c) app dùng RocksDB; (d) công ty bắt buộc hỗ trợ từ Red Hat; (e) hệ thanh toán, yêu cầu bề mặt tấn công nhỏ nhất.

### E3. Tính layer
10 service trên một node. A: base JRE 200 MB dùng chung, mỗi app thêm 50 MB. B: jlink, mỗi app 70 MB runtime riêng + 50 MB app + OS 30 MB dùng chung. Tính dung lượng node cho A và B. Với 2 service thì sao?

### E4. Tìm lỗi
Mỗi dòng sai ở đâu? `USER appuser` với `runAsNonRoot: true` · `ENTRYPOINT java $JAVA_OPTS -jar app.jar` · `ENV DB_PASSWORD=secret` · `ADD https://x/y.jar /lib/` · `RUN chmod -R 777 /app`

## 🟡 L2 — Apply
### E5. Dưới 150 MB
Làm [lab/](./lab/README.md) từ bước 1 tới 5, ghi bảng sau mỗi bước.
- [ ] App chạy được, gọi được HTTPS ra ngoài, kết nối được PostgreSQL trên image cuối.
- [ ] Bạn nêu được bước nào *không đáng* làm với dự án của mình.

### E6. Tắt êm và non-root
Chứng minh image của bạn: PID 1 là `java`; UID khác 0; `docker stop` dưới 5 giây và request đang chạy hoàn thành (`server.shutdown=graceful`); chạy được với `--read-only --tmpfs /tmp`.
- [ ] Bốn lệnh kiểm chứng, bốn kết quả.

### E7. Danh sách module
Dùng `jdeps --print-module-deps --ignore-missing-deps --recursive --multi-release 21` cho app của bạn. So với danh sách trong README §4.3. Thiếu gì mà `jdeps` không thấy? Viết một *smoke test* phát hiện.
- [ ] Smoke test kiểm tra: HTTPS với chứng chỉ EC, định dạng ngày tiếng Việt, kết nối DB.

## 🔴 L3 — Deep
### E8. Image nhỏ, sự cố lớn
```text
Đội chuyển từ temurin:21-jre (270 MB) sang alpine + jlink (95 MB).
Tuần 1: p99 tăng từ 180 lên 260 ms ở tải cao
Tuần 2: xuất Excel lỗi NullPointerException tại sun.awt.FontConfiguration
Tuần 3: đối tác đổi chứng chỉ → javax.net.ssl.SSLHandshakeException: no cipher suites in common
Tuần 4: sự cố CPU 100%, không lấy được thread dump: "jcmd: not found"
Lý do ban đầu: "kéo image nhanh hơn". Node mới xuất hiện 2 lần/tuần.
```
1. Giải thích từng tuần, kèm cách kiểm chứng. 2. Lợi ích có đáng không? Tính thử. 3. Nên làm gì: quay lại, sửa từng cái, hay phương án khác? 4. Viết checklist cho lần đổi base image sau.
- [ ] Có phép tính thời gian tiết kiệm mỗi tuần.

## 🏆 Challenge
Build cùng app bằng Dockerfile, Jib và Buildpacks. So kích thước, thời gian, số lỗ hổng, số MB phải đẩy khi sửa một dòng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
