---
id: CTR-03
title: "Dockerfile: multi-stage, distroless, jlink, non-root"
domain: 02-devops-and-cloud/containers-k8s
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CTR-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# CTR-03 · Dockerfile: multi-stage, distroless, jlink, non-root

> **TL;DR** — Image production chỉ nên chứa thứ cần để *chạy*, không chứa thứ cần để *build*.
> - **Multi-stage:** stage đầu có JDK + Maven, stage cuối chỉ chép kết quả.
> - **JRE thay JDK**, hoặc **jlink** để chỉ lấy module cần dùng.
> - **Layered jar:** tách thư viện (ít đổi) khỏi code (hay đổi), mỗi lần deploy chỉ đẩy vài trăm KB.
> - **Non-root, exec form, `.dockerignore`** là ba thứ rẻ nhất và hay thiếu nhất.
> - Alpine nhỏ vì dùng **musl** thay glibc: phải dùng JDK build cho musl, và thư viện native có thể không chạy.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-02](../02-overlayfs-image-layers/README.md) |

**Phạm vi bắt buộc**
- multi-stage build
- base image (distroless, alpine, ubi)
- jlink custom runtime
- non-root user
- .dockerignore
- layered jar Spring Boot

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Image Java 600MB giảm xuống thế nào? → §3.1
- Alpine + Java có vấn đề gì (musl)? → §3.3

**Ý tưởng lab / demo**
- Tối ưu image Spring Boot từ ~500MB xuống < 150MB, đo kích thước và thời gian build

**Tài liệu gốc gợi ý**
- Docker docs
- Kubernetes docs
- Kubernetes in Action
- Kubernetes the Hard Way
- Learnk8s blog

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1–E3 | chọn được base image và nói được lý do |
| 2 (60') | §3.4–§4 | [lab/](./lab/README.md) bước 1–4 | có image chạy non-root nhỏ hơn 300 MB |
| 3 | §5–§8 | lab bước 5–6, E5–E8 | biết khi nào *không* cần nhỏ hơn nữa |

**Hướng tiếp cận:** tối ưu theo thứ tự lợi ích trên công sức: bỏ JDK/Maven → tách layer → non-root → rồi mới jlink/distroless. Đo sau mỗi bước; dừng khi con số không còn đổi quyết định nào.

## 1. Vấn đề: tại sao phải biết cái này?

Image "chạy được" thường thấy: base Maven + JDK, mã nguồn, thư mục `.m2`, chạy bằng root. Hệ quả: 600 MB tới hơn 1 GB; node mới mất cả phút để kéo; công cụ quét báo 200 lỗ hổng, đa số nằm ở thứ app không dùng; kẻ tấn công có sẵn shell, curl, trình biên dịch.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** xưởng mộc và cái ghế. Khách mua ghế, không mua cưa, mùn cưa và bản vẽ. Multi-stage là đóng cửa xưởng lại, chỉ giao ghế.

```mermaid
flowchart LR
    subgraph build["Stage build: bỏ đi"]
      S[mã nguồn] --> M["JDK + Maven"] --> J[app.jar] --> X["tách layer"]
    end
    subgraph run["Stage chạy: giao đi"]
      R["JRE"] --> D[thư viện] --> A[class của app]
    end
    X -->|"COPY --from"| D
    X --> A
```
**Chỗ ẩn dụ không còn đúng:** đôi khi bạn cần cái cưa ở nhà khách, lúc 3 giờ sáng. Image quá tối giản không có `jcmd`, không shell. Phải tính trước cách gỡ lỗi (§3.6).

## 3. Cơ chế bên trong

### 3.1 Image Java 600MB giảm xuống thế nào?

Kích thước *ước lượng*, thay đổi theo phiên bản; hãy đo lại ở lab:

| Thành phần | Cỡ xấp xỉ | Cách bỏ |
| :--- | ---: | :--- |
| OS đầy đủ | 80–120 MB | distroless / alpine / ubi-micro |
| JDK | 300 MB | JRE (150–200 MB) → jlink (40–90 MB) |
| Maven + `.m2` | 100–300 MB | multi-stage |
| Fat jar | 20–80 MB | bỏ thư viện thừa |
| Mã nguồn, `.git` | tùy | `.dockerignore` |

### 3.2 Base image

| | Ubuntu/Debian (`temurin:21-jre`) | Alpine | Distroless | UBI minimal/micro |
| :--- | :--- | :--- | :--- | :--- |
| libc | glibc | **musl** | glibc | glibc |
| Shell, trình gói | có | có (busybox, apk) | **không** | micro: không |
| Gỡ lỗi | dễ | vừa | khó | vừa |
| Hợp với | mặc định | cần nhỏ, không có native lạ | bề mặt tấn công nhỏ | doanh nghiệp dùng Red Hat |

### 3.3 Alpine + Java có vấn đề gì (musl)?

JVM là chương trình C++ liên kết với thư viện C. Binary build cho glibc **không chạy** trên musl. Hiện nay có bản JDK build riêng cho Alpine (`eclipse-temurin:21-jre-alpine`), nên JVM tự nó ổn. Những thứ còn lại có thể đau:

- **Thư viện native qua JNI** đóng gói `.so` cho glibc: Netty tcnative, Snappy, RocksDB, một số driver. Lỗi điển hình: `UnsatisfiedLinkError … ld-linux-x86-64.so.2: No such file`. Nhiều thư viện nay đã kèm bản musl; phải kiểm tra từng cái.
- **Stack mặc định của thread** nhỏ hơn nhiều so với glibc: code native đệ quy sâu có thể tràn stack. Thread Java dùng `-Xss` của JVM nên ít bị ảnh hưởng.
- **DNS resolver** cư xử khác glibc trong vài trường hợp (danh sách `search`, truy vấn song song; bản cũ không hỗ trợ DNS qua TCP).
- **Bộ cấp phát bộ nhớ** của musl chậm hơn khi nhiều thread cùng xin bộ nhớ native.
- Thiếu font: xuất PDF/Excel lỗi `NullPointerException` trong `sun.font`. Không riêng Alpine, mọi image tối giản đều gặp.

Lời khuyên: chỉ chọn Alpine khi đã đo thấy vài chục MB đó *quan trọng*, và chạy toàn bộ integration test trên chính image Alpine.

### 3.4 Layered jar

Fat jar trộn 50 MB thư viện với 300 KB code vào **một** file, nên sửa một dòng là đẩy lại cả 50 MB. Spring Boot tách được thành bốn thư mục theo tần suất đổi: `dependencies` → `spring-boot-loader` → `snapshot-dependencies` → `application`. Mỗi thư mục một `COPY`, thành một layer.

Từ Spring Boot 3.3, dùng `java -Djarmode=tools -jar app.jar extract --layers --destination …`. Bản cũ hơn: `-Djarmode=layertools -jar app.jar extract`.

### 3.5 jlink

`jlink` ghép một JRE riêng chỉ chứa các module app cần. `jdeps` gợi ý danh sách, nhưng **không thấy được** thứ nạp bằng reflection hay service loader. Hay thiếu nhất: `jdk.crypto.ec` (TLS với khóa EC; từ JDK 22 gộp vào `java.base`), `java.naming` (JNDI, nhiều thư viện pool cần), `jdk.localedata` (định dạng tiếng Việt), `jdk.management.agent` (JMX).

Đánh đổi: mỗi app một runtime riêng nên **mất chia sẻ layer JRE** giữa các service. Mười service cùng base JRE 200 MB chỉ tốn 200 MB một lần trên mỗi node; mười runtime jlink 70 MB tốn 700 MB. Jlink có lợi khi ít service trên mỗi node, hoặc khi cần giảm bề mặt tấn công.

### 3.6 Non-root và gỡ lỗi

Mặc định tiến trình trong container là UID 0 của host ([CTR-01 §3.5](../01-namespaces-cgroups/README.md)). `USER 10001`: dùng *số*, vì Kubernetes `runAsNonRoot` không kiểm tra được tên. File app thuộc root, chỉ đọc; chỉ `/tmp` ghi được. Kết hợp `readOnlyRootFilesystem: true` với một volume tạm cho `/tmp` (Tomcat nhúng cần).

Gỡ lỗi image không có shell: `kubectl debug -it pod --image=eclipse-temurin:21 --target=app` rồi `jcmd`; trên Docker: `docker run -it --pid=container:app --network=container:app eclipse-temurin:21 bash`. Phải cùng UID thì `jcmd` mới gắn được, và nó tìm socket trong `/tmp` của tiến trình đích.

## 4. Code minh họa

### 4.1 Chưa tốt
```dockerfile
FROM maven:3.9-eclipse-temurin-21
COPY . .
RUN mvn package
CMD java -jar target/app.jar
```

### 4.2 Bản nên dùng
```dockerfile
# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests   # test chạy ở bước CI riêng
RUN java -Djarmode=tools -jar target/app.jar extract --layers --destination /out

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /out/dependencies/ ./
COPY --from=build /out/spring-boot-loader/ ./
COPY --from=build /out/snapshot-dependencies/ ./
COPY --from=build /out/application/ ./
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
```

### 4.3 jlink
```dockerfile
FROM eclipse-temurin:21 AS jre
RUN jlink --add-modules java.base,java.sql,java.naming,java.management,java.instrument,java.desktop,java.security.jgss,jdk.crypto.ec,jdk.unsupported,jdk.localedata \
          --include-locales en,vi --strip-debug --no-header-files --no-man-pages --compress zip-6 --output /jre
FROM debian:12-slim
COPY --from=jre /jre /opt/jre
```
`java.desktop` nghe lạ với server nhưng Spring dùng `java.beans` nằm trong đó.

### 4.4 .dockerignore
```text
.git
target
*.md
.env*
.idea
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Multi-stage | tự co giãn lúc cao điểm nhanh hơn | ít MB phải kéo |
| Non-root | giảm thiệt hại khi bị xâm nhập, qua được kiểm toán | mất một điều kiện để thoát container |
| Exec form | deploy không cắt giao dịch đang dở | Java nhận `SIGTERM` |
| `ExitOnOutOfMemoryError` | thà khởi động lại còn hơn trả kết quả sai | sau OOM trạng thái JVM không đáng tin |

### 4.5 Không viết Dockerfile
`mvn spring-boot:build-image` (Buildpacks) hoặc Jib. Jib không cần Docker daemon, tách layer sẵn, hợp với CI bị hạn chế quyền. Đổi lại ít tùy biến hơn.

### 4.6 Legacy corner
Java 7/JBoss: `FROM` image JBoss của Red Hat, chép EAR vào `deployments/`, cấu hình bằng script CLI chạy lúc build. Đừng để cấu hình bấm tay trong container. Java 7 không biết cgroup: bắt buộc `-Xmx`. Image Java 7 không còn bản vá công khai; coi là bước chuyển tiếp.

## 5. Quan sát & đo đạc
`docker images`, `docker history`, `dive`; `trivy image app:1` đếm lỗ hổng theo mức; thời gian từ lúc lập lịch tới lúc sẵn sàng trên node *chưa có* image. Nhớ rằng con số quan trọng là **MB phải kéo thêm**, không phải tổng.

## 6. Trade-offs & khi nào KHÔNG dùng
- Giảm từ 600 xuống 250 MB: gần như miễn phí, làm ngay. Từ 250 xuống 100 MB: trả bằng khả năng gỡ lỗi và công bảo trì danh sách module. Chỉ làm khi có lý do.
- Đội nhỏ: `temurin:21-jre` + layered jar là điểm dừng hợp lý.
- GraalVM native image: khởi động rất nhanh, build lâu, reflection phải khai báo; hợp với serverless và CLI.

## 7. Cạm bẫy production
1. **`-DskipTests` trong Dockerfile mà CI không chạy test ở đâu khác** — không ai test cả.
2. **jlink thiếu module, chỉ lỗi khi chạm tới** — gọi HTTPS tới đối tác lỗi sau hai tuần → chạy integration test trên chính image.
3. **Non-root không ghi được volume** — volume thuộc root → `fsGroup` trong Kubernetes hoặc đặt quyền trước.
4. **Múi giờ và locale** — image tối giản chạy UTC, định dạng số khác máy dev → chỉ định rõ trong code, không dựa vào mặc định.
5. **`HEALTHCHECK` dùng `curl` trong image không có curl** — luôn unhealthy → dùng probe của orchestrator.

## 8. Liên hệ thực tế công việc
- Kiểm tra image đang chạy: `docker inspect -f '{{.Config.User}}'` rỗng là root.
- Đếm lỗ hổng trước và sau khi đổi từ JDK sang JRE.

## 9. Self-check — Explain-back
1. Nêu ba thứ chiếm chỗ nhất trong một image Java thường và cách bỏ.
2. musl là gì? Lỗi nào báo hiệu bạn đang gặp nó?
3. Vì sao layered jar giúp deploy nhanh dù tổng kích thước không đổi?
4. Khi nào jlink làm *tăng* tổng dung lượng?
5. Image không có shell: làm sao lấy thread dump?

## 10. Cheatsheet 1 trang
- `pom.xml` → deps → `src` → package → extract layers → JRE.
- `USER 10001`, ENTRYPOINT dạng exec, `.dockerignore`.
- Mặc định `temurin:21-jre`; distroless khi cần cứng cáp; Alpine khi đã test native.
- Test trên image thật, không chỉ trên máy dev.

## 11. Tài liệu tham khảo
- [Docker — Building best practices](https://docs.docker.com/build/building/best-practices/), [Multi-stage](https://docs.docker.com/build/building/multi-stage/).
- [Spring Boot — Container Images](https://docs.spring.io/spring-boot/reference/packaging/container-images/index.html).
- [distroless](https://github.com/GoogleContainerTools/distroless), [Jib](https://github.com/GoogleContainerTools/jib).
- [Functional differences from glibc (musl wiki)](https://wiki.musl-libc.org/functional-differences-from-glibc.html).
- [jlink — Oracle docs](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jlink.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
