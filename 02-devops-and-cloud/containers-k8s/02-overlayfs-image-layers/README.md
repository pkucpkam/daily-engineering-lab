---
id: CTR-02
title: "Image layers & OverlayFS"
domain: 02-devops-and-cloud/containers-k8s
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CTR-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# CTR-02 · Image layers & OverlayFS

> **TL;DR** — Image là một **chồng layer chỉ đọc** cộng metadata. Mỗi layer là một gói tar chứa phần *khác biệt* so với layer dưới.
> - OverlayFS ghép các layer thành một cây thư mục. Container thêm một layer ghi được ở trên cùng; sửa file cũ là **chép cả file lên** (copy-on-write).
> - Xóa file ở layer sau **không** làm image nhỏ đi, và không xóa được secret.
> - Cache build đứt ở đâu thì *mọi* bước sau phải làm lại. Đặt thứ ít đổi lên trước.
> - **Tag** là nhãn có thể dán lại; **digest** là dấu vân tay của nội dung. Production ghim digest.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-01](../01-namespaces-cgroups/README.md) |

**Phạm vi bắt buộc**
- layer, union filesystem
- copy-on-write
- cache layer khi build
- image digest vs tag

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao đổi thứ tự lệnh trong Dockerfile làm build chậm? → §3.4
- Tag latest nguy hiểm ra sao? → §3.5

**Ý tưởng lab / demo**
- Phân tích layer bằng dive, tối ưu cache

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
| 1 (60') | §1–§3.3 | E1, E2 | giải thích được vì sao `RM` ở layer sau không giảm dung lượng |
| 2 (60') | §3.4–§4 | E3, E4, [lab/](./lab/README.md) phần 1–2 | sắp lại Dockerfile để sửa một dòng code chỉ build lại 1 bước |
| 3 | §5–§8 | lab phần 3, E5–E8 | đọc được kết quả `dive`, biết ghim digest |

**Hướng tiếp cận:** nghĩ về git. Layer giống commit (chỉ thêm, có địa chỉ theo nội dung), tag giống branch (con trỏ di chuyển được), digest giống mã commit.

## 1. Vấn đề: tại sao phải biết cái này?

- Sửa một dòng Java, `docker build` mất 6 phút vì tải lại toàn bộ Maven.
- Image 1,1 GB. Mỗi lần deploy 20 node kéo 22 GB.
- Rollback về `myapp:latest` hôm qua, nhưng `latest` hôm qua không còn tồn tại.
- Ai đó `COPY id_rsa`, build xong `RUN rm id_rsa`, đẩy lên registry. Khóa vẫn nằm trong image.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** chồng giấy kính trong. Mỗi tờ vẽ thêm hoặc dán đè một miếng trắng. Nhìn từ trên xuống thấy một bức tranh hoàn chỉnh. Dán đè không làm tờ dưới biến mất.

```mermaid
flowchart TB
    M["merged: cây thư mục container nhìn thấy"]
    M --- U["upperdir: layer ghi được (mất khi xóa container)"]
    U --- L3["layer 3: app.jar"]
    L3 --- L2["layer 2: thư viện"]
    L2 --- L1["layer 1: JRE"]
    L1 --- L0["layer 0: OS cơ bản"]
```

**Chỗ ẩn dụ không còn đúng:** miếng dán che được một *phần* tờ giấy. OverlayFS làm việc theo **cả file**: sửa 1 byte trong file 500 MB là chép 500 MB.

## 3. Cơ chế bên trong

### 3.1 Image gồm những gì?

```text
index (nhiều kiến trúc) → manifest → config (ENV, CMD, thứ tự layer) + danh sách layer
```
Tất cả lưu theo `sha256` của nội dung. Hai image chung base thì registry và host chỉ giữ **một** bản của các layer đó. Vì vậy 10 service cùng base 200 MB, mỗi service thêm 30 MB, tốn 500 MB chứ không phải 2,3 GB.

### 3.2 OverlayFS và copy-on-write

Bốn thư mục: `lowerdir` (các layer chỉ đọc), `upperdir` (ghi được), `workdir` (chỗ làm việc tạm), `merged` (kết quả).

| Thao tác | Điều xảy ra |
| :--- | :--- |
| Đọc | tìm từ trên xuống, lấy file đầu tiên gặp |
| Ghi file mới | vào `upperdir` |
| Sửa file có ở layer dưới | **copy-up** cả file lên `upperdir` rồi sửa |
| Xóa file ở layer dưới | tạo *whiteout*: đánh dấu che |

Hệ quả: dữ liệu ghi nhiều (DB, log lớn) phải đặt trong **volume**, vì volume bỏ qua overlay. Và 50 container cùng image chia sẻ page cache của cùng file ở layer dưới.

### 3.3 Vì sao xóa không làm image nhỏ đi?
```dockerfile
RUN curl -O https://…/tool.tar.gz        # layer A: +200 MB
RUN tar xzf tool.tar.gz && ./install.sh  # layer B: +50 MB
RUN rm tool.tar.gz                       # layer C: whiteout. Tổng vẫn 250 MB
```
Gộp thành một `RUN`, hoặc dùng multi-stage ([CTR-03](../03-dockerfile-best-practices/README.md)). Với secret thì đây là vấn đề bảo mật: `docker save` rồi giải nén layer A là lấy được. Dùng `RUN --mount=type=secret`. Đã lỡ đẩy lên registry thì phải **đổi khóa**, không phải xóa layer.

### 3.4 Vì sao đổi thứ tự lệnh trong Dockerfile làm build chậm?

Với mỗi lệnh, builder hỏi: "đã từng chạy đúng lệnh này, trên đúng layer cha này, với đúng đầu vào này chưa?".

- `RUN`: so *chuỗi lệnh*. Không biết kết quả từ mạng đã đổi.
- `COPY`/`ADD`: so checksum *nội dung* các file được chép.
- Khóa cache của một bước gồm cả bước trước nó. **Đứt một bước là đứt mọi bước sau.**

```dockerfile
# ❌ mọi thay đổi code làm tải lại thư viện
COPY . .
RUN mvn package

# ✅ thư viện chỉ tải lại khi pom.xml đổi
COPY pom.xml .
RUN mvn dependency:go-offline
COPY src ./src
RUN mvn package -o
```
Quy tắc: **sắp theo tần suất thay đổi, ít đổi lên trước.** BuildKit còn có `--mount=type=cache`: thư mục cache sống qua các lần build, kể cả khi layer bị đứt:
```dockerfile
RUN --mount=type=cache,target=/root/.m2 mvn -B package
```
Trong CI, máy sạch nên không có cache cục bộ: dùng `--cache-to`/`--cache-from` với registry hoặc GitHub cache ([CICD-03](../../ci-cd-pipelines/03-gha-advanced/README.md)).

### 3.5 Tag latest nguy hiểm ra sao?

`latest` không có nghĩa "mới nhất". Nó chỉ là tag mặc định khi bạn không ghi tag. Vấn đề là nó **di chuyển**:

- Hai node kéo cách nhau 5 phút chạy hai phiên bản khác nhau.
- Rollback: không có gì để quay về.
- "Bản nào đang chạy ở production?" không trả lời được.
- Base image `FROM eclipse-temurin:21-jre` hôm nay và tháng sau khác nhau: build lại commit cũ ra kết quả khác.

| | Tag `1.4.2` | Tag theo commit `git-a1b2c3d` | Digest `@sha256:…` |
| :--- | :--- | :--- | :--- |
| Đổi được nội dung? | có, trừ khi registry khóa | có, trừ khi khóa | **không thể** |
| Người đọc được | tốt | khá | không |

Cách làm tốt: build một lần, gắn tag commit, *deploy bằng digest*, đẩy cùng digest đó qua staging tới production. Bật tag immutability ở registry (ECR có). Với base image: ghim digest **và** để Renovate/Dependabot mở PR nâng, vì ghim mà không nâng là ngừng nhận bản vá.

## 4. Code minh họa

### 4.1 Xem layer
```bash
docker history --no-trunc myapp:1.4.2      # lệnh nào tạo bao nhiêu MB
docker buildx imagetools inspect eclipse-temurin:21-jre   # manifest nhiều kiến trúc + digest
docker diff <container>                     # container đã ghi gì vào layer trên
docker run --rm -it -v /var/run/docker.sock:/var/run/docker.sock wagoodman/dive myapp:1.4.2
```

### 4.2 Ghim base image
```dockerfile
# Tag để người đọc, digest để máy dùng. Khi có cả hai, digest quyết định.
FROM eclipse-temurin:21-jre@sha256:<digest-lấy-từ-imagetools-inspect>
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Deploy bằng digest | cái đã kiểm thử chính là cái chạy | tag có thể bị dán lại |
| Tách layer thư viện và code | deploy nhanh hơn, vá lỗi gấp nhanh hơn | mỗi lần chỉ đẩy và kéo vài trăm KB |
| Volume cho dữ liệu | dữ liệu khách không mất khi thay container | upperdir mất cùng container, và tránh copy-up |

### 4.3 Legacy corner
Image JBoss EAP + EAR 180 MB: đặt JBoss và driver JDBC ở layer dưới, EAR ở layer trên cùng. Muốn hơn nữa, triển khai dạng exploded và tách `lib/` khỏi class của mình: mỗi lần sửa chỉ đẩy vài MB. Registry nội bộ không ra internet: `docker save | gzip` rồi `docker load`; layer trùng vẫn bị chép lại vì không có so khớp như khi `push`.

## 5. Quan sát & đo đạc
- `docker system df -v`: dung lượng thật, phần dùng chung, phần dọn được.
- `docker build --progress=plain`: bước nào `CACHED`, bước nào chạy lại, mất bao lâu.
- `dive`: *image efficiency* và danh sách file bị ghi trùng ở nhiều layer.
- Chỉ số nên theo dõi: thời gian build khi chỉ đổi code; số MB phải kéo thêm mỗi lần deploy.

## 6. Trade-offs & khi nào KHÔNG dùng
- **Nhiều layer nhỏ** tận dụng cache tốt nhưng dễ để lại rác; **gộp tất cả** (`--squash`) gọn nhưng mất chia sẻ: sửa một dòng là đẩy lại toàn bộ.
- Ghim digest cho mọi thứ mà không có bot nâng cấp: an toàn về tái lập, nguy hiểm về lỗ hổng.
- Không dùng layer ghi được cho DB, hàng đợi, file upload.

## 7. Cạm bẫy production
1. **`COPY . .` ở đầu** — sửa README cũng build lại → thứ tự + `.dockerignore`.
2. **`RUN apt-get update` riêng một bước** — layer cũ được cache nhiều tháng, `install` sau đó lỗi 404 hoặc cài bản cũ → gộp `update && install` cùng một `RUN`.
3. **`chown -R` ở bước sau** — chép lại toàn bộ file, image gấp đôi → `COPY --chown`.
4. **Secret qua `ARG`** — hiện trong `docker history` → `--mount=type=secret`.
5. **Ổ đĩa node đầy** — image cũ, layer không ai dùng → dọn theo lịch; Kubernetes có image GC theo ngưỡng đĩa.
6. **Log ghi vào file trong container** — upperdir phình tới khi hết đĩa → ghi ra stdout, đặt giới hạn xoay log cho driver.

## 8. Liên hệ thực tế công việc
- Chạy `docker history` cho image lớn nhất của bạn. Ba layer lớn nhất là gì, có cần không?
- Hỏi: nếu phải chạy lại đúng bản của thứ Ba tuần trước, bạn lấy nó ở đâu?

## 9. Self-check — Explain-back
1. Container sửa một file trong image: chuyện gì xảy ra trên đĩa?
2. Vì sao `rm` ở layer sau không giảm dung lượng và không xóa được secret?
3. Cache build quyết định "dùng lại được" dựa trên gì với `RUN` và với `COPY`?
4. Tag và digest khác nhau ra sao? Khi nào dùng cái nào?
5. Vì sao DB phải nằm trong volume?

## 10. Cheatsheet 1 trang
- Ít đổi lên trước, hay đổi xuống cuối; `pom.xml` trước `src`.
- Tải + dùng + xóa trong cùng một `RUN`, hoặc multi-stage.
- Production: digest. `latest`: chỉ để thử ở máy mình.
- Volume cho mọi dữ liệu ghi.
- `history`, `dive`, `system df`, `--progress=plain`.

## 11. Tài liệu tham khảo
- [Docker — OverlayFS storage driver](https://docs.docker.com/engine/storage/drivers/overlayfs-driver/).
- [Docker — Build cache](https://docs.docker.com/build/cache/), [cache invalidation](https://docs.docker.com/build/cache/invalidation/).
- [OCI Image Specification](https://github.com/opencontainers/image-spec/blob/main/spec.md).
- [Kernel docs — Overlay Filesystem](https://docs.kernel.org/filesystems/overlayfs.html).
- [dive](https://github.com/wagoodman/dive).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
