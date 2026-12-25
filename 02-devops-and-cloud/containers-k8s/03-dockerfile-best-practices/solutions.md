# CTR-03 · Đáp án — Dockerfile cho Java

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Cần: JRE (hoặc runtime jlink), app, chứng chỉ CA (nếu gọi HTTPS; JRE có `cacerts` riêng), dữ liệu múi giờ (JDK có `tzdb` riêng). Tùy: font (khi vẽ PDF/Excel/ảnh), shell (đánh đổi gỡ lỗi và bề mặt tấn công). Không: JDK, Maven, mã nguồn, `.m2`, `curl`. JDK "để có jcmd" là lý do nghe được; tốt hơn là debug container.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) `temurin:21-jre`. (b) base Debian/Ubuntu + `fontconfig` + font có dấu tiếng Việt. (c) glibc; tránh Alpine trừ khi bản RocksDB hỗ trợ musl đã được test. (d) UBI + OpenJDK của Red Hat. (e) distroless non-root, root filesystem chỉ đọc, kèm quy trình `kubectl debug`.
</details>

### E3
<details><summary>Xem đáp án</summary>

10 service: A = `200 + 500 = 700 MB`; B = `30 + 10 × 120 = 1.230 MB`. B lớn hơn. 2 service: A = 300, B = 270: ngang nhau. Kết luận: so tổng trên node, không so từng image.
</details>

### E4
<details><summary>Xem đáp án</summary>

- Kubernetes không biết `appuser` có phải UID 0 không và từ chối chạy → dùng số.
- Dạng shell: PID 1 là `sh`. Muốn tùy chọn qua biến môi trường, dùng `JAVA_TOOL_OPTIONS` (JVM tự đọc) và giữ dạng exec.
- Secret nằm trong image → truyền lúc chạy.
- `ADD` từ URL: không kiểm checksum (trừ khi dùng `--checksum`) → tải + kiểm hash.
- 777: ai cũng sửa được code đang chạy; và chép lại toàn bộ file thành layer mới.
</details>

### E5
<details><summary>Xem đáp án</summary>

Con số tùy app. Thường thì ba bước đầu (multi-stage, JRE, layered) lấy được phần lớn lợi ích; đưa về dưới 150 MB cần jlink hoặc distroless/alpine. Với đa số dự án nội bộ, dừng sau bước 3 là hợp lý.

**Sai phổ biến:** đo `docker images` rồi kết luận; con số ảnh hưởng tới deploy là layer *mới* phải kéo.
</details>

### E6
<details><summary>Xem đáp án</summary>

```bash
docker exec app cat /proc/1/cmdline | tr '\0' ' '     # distroless: đọc /proc/<pid> từ host
docker exec app id -u
time docker stop app                                  # trong lúc có request chậm đang chạy
docker run --read-only --tmpfs /tmp app
```
Nếu `docker stop` mất đúng 10 giây: PID 1 không phải Java, hoặc `spring.lifecycle.timeout-per-shutdown-phase` dài hơn thời gian ân hạn.
</details>

### E7
<details><summary>Xem đáp án</summary>

`jdeps` thường bỏ sót: `jdk.crypto.ec`, `jdk.localedata`, `java.naming`, `jdk.zipfs`, `jdk.management.agent`: chúng được nạp qua service provider hoặc reflection. Smoke test chạy *trong image cuối*:
```java
HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(ecHttpsUrl)).build(), ofString());
String day = LocalDate.of(2025, 9, 1).format(DateTimeFormatter.ofPattern("EEEE", Locale.of("vi")));
if (day.equals("Monday")) throw new IllegalStateException("thiếu jdk.localedata");
```
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Tuần 1: có thể do bộ cấp phát của musl khi nhiều thread dùng native memory, hoặc CDS archive không còn sau jlink; kiểm chứng bằng cùng tải trên hai image, async-profiler. Tuần 2: không có font/fontconfig → cài `fontconfig` và font. Tuần 3: thiếu `jdk.crypto.ec`, chứng chỉ mới dùng khóa EC; kiểm bằng `java --list-modules`. Tuần 4: jlink không chứa công cụ.
2. Tiết kiệm 175 MB × 2 node mỗi tuần. Ở 100 MB/s là khoảng **3,5 giây mỗi tuần**. Đổi lại 4 sự cố.
3. Quay lại `temurin:21-jre` + layered jar. Vấn đề thật (nếu có) là thời gian node mới sẵn sàng: đo xem phần nào chiếm nhiều nhất, thường là khởi động node và JVM, không phải kéo image.
4. Checklist: smoke test (TLS EC, font, locale, DB) trên image mới; load test so p99; thử lấy thread dump; canary một tuần; lý do đổi được ghi bằng số.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. JDK → JRE; Maven và `.m2` → multi-stage; OS đầy đủ → base nhỏ.
2. Thư viện C thay cho glibc. `UnsatisfiedLinkError` nhắc tới `ld-linux`.
3. Chỉ layer `application` thay đổi, phần còn lại đã có trên node.
4. Khi nhiều service cùng node: mất chia sẻ layer JRE.
5. Debug container chung PID namespace, cùng UID, dùng `jcmd`; hoặc `kill -3` rồi đọc stdout.
</details>
