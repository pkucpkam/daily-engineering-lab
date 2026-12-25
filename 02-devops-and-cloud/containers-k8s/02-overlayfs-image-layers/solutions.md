# CTR-02 · Đáp án — Image layers & OverlayFS

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`80 + 300 + 350 + 0 + 40 + 350 = 1.120 MB` (`chown` chép lại toàn bộ 350 MB). Tối ưu: tải, giải nén, đặt quyền, xóa trong một `RUN`, và `COPY --chown`: `80 + 350 + 40 = 470 MB`. Multi-stage còn nhỏ hơn nếu không cần hết 350 MB.
</details>

### E2
<details><summary>Xem đáp án</summary>

Đọc: không ghi gì. Sửa `app.conf`: copy-up 2 KB. `UPDATE`: copy-up **800 MB** cho lần ghi đầu, các lần sau ghi thẳng. Xóa: tạo whiteout, 800 MB ở layer dưới vẫn còn. Xóa container: mất toàn bộ `upperdir`, image nguyên vẹn. Vì vậy dữ liệu DB phải ở volume.
</details>

### E3
<details><summary>Xem đáp án</summary>

a) 4, 5. b) 2, 3, 4, 5. c) không bước nào: README không được `COPY`. d) không bước nào: tag đã có sẵn ở máy; đây là lý do base cũ nhiều tháng → `--pull` trong CI. e) không bước nào: chuỗi lệnh không đổi, builder không biết. Đây là lý do không nên phụ thuộc SNAPSHOT.
</details>

### E4
<details><summary>Xem đáp án</summary>

Production: digest (kèm tag làm chú thích). `FROM`: tag + digest, có bot nâng. Ghi chú: tag phiên bản. Thử nhanh: tag gì cũng được. Báo cáo sự cố: digest, vì cần chính xác.
</details>

### E5
<details><summary>Xem đáp án</summary>

Vấn đề: `COPY .` ở đầu; `apt-get update` tách riêng; secret qua `ARG` nằm trong lịch sử; `rm -rf .m2` ở layer sau vô ích; image cuối chứa Maven, JDK, mã nguồn; chạy bằng root; `CMD` dạng shell nên tín hiệu có thể không tới Java; không ghim phiên bản; `curl` có cần không?
```dockerfile
# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 --mount=type=secret,id=maven_settings,target=/root/.m2/settings.xml \
    mvn -B dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 --mount=type=secret,id=maven_settings,target=/root/.m2/settings.xml \
    mvn -B package

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
COPY --from=build --chown=10001 /app/target/app.jar /app.jar
USER 10001
ENTRYPOINT ["java","-jar","/app.jar"]
```
Build: `docker build --secret id=maven_settings,src=$HOME/.m2/settings.xml .`
</details>

### E6
<details><summary>Xem đáp án</summary>

```bash
docker save leaky -o leaky.tar && mkdir x && tar xf leaky.tar -C x
for f in $(find x/blobs -type f); do tar tf "$f" 2>/dev/null | grep -q '^secret.txt$' && tar xOf "$f" secret.txt; done
```
Đúng: `RUN --mount=type=secret`. Nếu đã đẩy lên: coi secret là đã lộ, đổi ngay.
</details>

### E7
<details><summary>Xem đáp án</summary>

Fat jar 60 MB: sửa một dòng là đẩy lại khoảng 60 MB. Layered jar: chỉ layer `application`, thường vài trăm KB. 20 node × 5 lần × 60 MB = 6 GB/ngày so với vài chục MB. Con số của bạn sẽ khác; điều cần rút ra là tỉ lệ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. `IfNotPresent`: node đã có tag `release` (bản `aaa`) thì không kéo lại. node-2 chưa có nên lấy bản mới. Cùng manifest, hai nội dung.
2. `Always` bắt node hỏi lại registry mỗi lần khởi động pod, nên sửa được triệu chứng này. Vẫn thiếu: manifest không đổi nên lịch sử rollout không ghi gì, không rollback được; nếu CI đẩy bản mới giữa lúc rollout thì lại lẫn; registry chết thì pod không khởi động được.
3. CI build một lần → tag `git-<sha>` → registry bật immutable tag → bước deploy ghi `shop/api@sha256:…` vào repo cấu hình → rollout. Staging và production dùng cùng digest.
4. Nhãn `org.opencontainers.image.revision=<sha>` khi build; `kubectl get pod -o jsonpath='{..imageID}'` cho digest, inspect digest cho commit. Rollback: `kubectl rollout undo` hoặc revert commit cấu hình.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Cả file được chép lên `upperdir` rồi sửa ở đó; bản gốc nguyên vẹn.
2. Layer trước không đổi; whiteout chỉ che.
3. `RUN`: chuỗi lệnh + layer cha. `COPY`: checksum file + layer cha.
4. Tag là con trỏ di chuyển được, digest là nội dung. Người đọc dùng tag, máy deploy dùng digest.
5. Tránh copy-up, sống lâu hơn container.
</details>
