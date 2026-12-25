---
id: CTR-06
title: "Docker Compose cho môi trường dev"
domain: 02-devops-and-cloud/containers-k8s
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CTR-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# CTR-06 · Docker Compose cho môi trường dev

> **TL;DR** — Compose biến "hướng dẫn cài môi trường 3 trang" thành một file trong git.
> - `depends_on` dạng ngắn chỉ đợi container **khởi động**, không đợi DB **sẵn sàng**. Cần `healthcheck` + `condition: service_healthy`.
> - Kể cả vậy, app vẫn phải tự thử kết nối lại: production không có `depends_on`.
> - Dữ liệu nằm trong named volume: `down` giữ lại, `down -v` **xóa**.
> - `profiles` bật các service tùy chọn; `.env` cho giá trị thay đổi theo máy, không commit secret.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-05](../05-docker-networking/README.md) |

**Phạm vi bắt buộc**
- services, volumes, healthcheck, depends_on condition
- profiles
- env file
- Compose cho Project 1

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- depends_on có đợi DB sẵn sàng không? → §3.2
- Quản lý dữ liệu volume khi reset môi trường? → §3.4

**Ý tưởng lab / demo**
- Compose API + PostgreSQL + Redis + Kafka có healthcheck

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

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1–E3 | giải thích được vì sao app chết lần đầu và sống lần hai |
| 2 (60') | §3.4–§5 | E4, [lab/](./lab/README.md) | `docker compose up -d --wait` xong là gọi API được ngay |
| 3 | §6–§8 | E5–E8 | người mới clone repo chạy được trong 10 phút |

**Hướng tiếp cận:** thước đo duy nhất: *một người mới, máy sạch, một lệnh, bao nhiêu phút tới request đầu tiên thành công?* Mọi tính năng của Compose trong bài phục vụ con số đó.

## 1. Vấn đề: tại sao phải biết cái này?

- Ngày đầu của người mới: cài PostgreSQL 16 (máy đang có 13), Redis, Kafka, tạo user, chạy script. Mất hai ngày.
- "Máy em chạy được mà": khác phiên bản, khác cấu hình.
- `docker compose up` xong, API chết vì DB chưa sẵn sàng; chạy lại thì được. Ai cũng quen và không ai sửa.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** bản nhạc cho dàn nhạc. Compose ghi *ai chơi* (services), *ngồi đâu* (networks), *nhạc cụ cất ở đâu* (volumes), *ai vào trước* (depends_on).

```mermaid
flowchart LR
    DB[(postgres)] -->|healthy| MIG["migrate<br/>(chạy rồi thoát)"]
    MIG -->|completed_successfully| API[api]
    R[(redis)] -->|healthy| API
    K[(kafka)] -->|healthy| API
```
**Chỗ ẩn dụ không còn đúng:** nhạc trưởng nhìn dàn nhạc suốt buổi. Compose chỉ lo *lúc bắt đầu*. DB chết giữa chừng, Compose không khởi động lại API theo thứ tự; app phải tự chịu được.

## 3. Cơ chế bên trong

### 3.1 Service, dự án, và cách Compose quyết định tạo lại
Dự án có tên (mặc định là tên thư mục) làm tiền tố cho container, network, volume. `up` so cấu hình hiện tại với container đang chạy: khác thì tạo lại, giống thì để yên. Vì vậy `up -d` chạy lại thoải mái. Đổi tên thư mục là đổi dự án: volume cũ "biến mất" (thực ra vẫn còn dưới tên cũ). Đặt `name:` cố định ở đầu file.

### 3.2 depends_on có đợi DB sẵn sàng không?

| Khai báo | Đợi tới khi |
| :--- | :--- |
| `depends_on: [db]` | container `db` **đã được khởi động** |
| `condition: service_healthy` | healthcheck của `db` báo đạt |
| `condition: service_completed_successfully` | container chạy xong, exit 0 (migration, seed) |

PostgreSQL cần vài giây sau khi container chạy: khởi tạo thư mục dữ liệu, chạy script init, **khởi động lại**, rồi mới nhận kết nối. Bẫy tinh vi: trong giai đoạn init, server tạm chỉ nghe Unix socket. `pg_isready` mặc định đi qua socket nên báo "sẵn sàng" quá sớm. Dùng `pg_isready -h 127.0.0.1`.

`depends_on` không thay cho việc app tự kết nối lại: ở production DB có thể failover bất cứ lúc nào.

### 3.3 Healthcheck tốt
```yaml
healthcheck:
  test: ["CMD-SHELL", "pg_isready -h 127.0.0.1 -U shop -d shop"]
  interval: 3s
  timeout: 3s
  retries: 20
  start_period: 10s      # lỗi trong lúc này không bị tính
```
Kiểm tra đúng thứ người dùng cần (nhận truy vấn), rẻ, và công cụ dùng để kiểm tra phải *có trong image*.

### 3.4 Quản lý dữ liệu volume khi reset môi trường?

| | Named volume | Bind mount |
| :--- | :--- | :--- |
| Ví dụ | `pgdata:/var/lib/postgresql/data` | `./db/init:/docker-entrypoint-initdb.d:ro` |
| Dùng cho | dữ liệu DB | mã nguồn, cấu hình |
| Trên Windows/macOS | nhanh | chậm vì qua lớp chia sẻ file |

| Lệnh | Container | Network | Volume |
| :--- | :---: | :---: | :---: |
| `stop` | dừng | giữ | giữ |
| `down` | xóa | xóa | **giữ** |
| `down -v` | xóa | xóa | **xóa** |

Script trong `/docker-entrypoint-initdb.d` chỉ chạy khi thư mục dữ liệu **trống**. "Tôi sửa init.sql mà không có gì đổi" là vì vậy. Cách bền hơn: init chỉ tạo database/user, schema do Flyway quản lý ([CICD-10](../../ci-cd-pipelines/10-db-migration-expand-contract/README.md)).

Reset có kiểm soát: `docker compose down -v && docker compose up -d --wait`. Chỉ reset DB: `docker compose rm -sf postgres && docker volume rm shop_pgdata`. Muốn quay lại một trạng thái dữ liệu: `pg_dump` thành file, đừng giữ volume như báu vật. Đổi phiên bản lớn của PostgreSQL trên volume cũ: container không khởi động (`database files are incompatible`).

### 3.5 Profiles, env, override
- **Profiles:** `profiles: [observability]` chỉ chạy khi `docker compose --profile observability up`. Giữ mặc định nhẹ.
- **`.env`** cạnh compose: thay biến `${VAR:-mặc định}` *trong file compose*. **`env_file:`** nạp biến *vào container*. Hai thứ khác nhau, tên gần giống.
- **`compose.override.yaml`** được gộp tự động: chỗ cho cổng, bind mount riêng của dev. Commit `.env.example`, bỏ qua `.env`.
- `docker compose config`: in kết quả sau khi gộp và thay biến. Chạy đầu tiên khi có gì khó hiểu.

## 4. Code minh họa

### 4.1 Compose cho Project 1
```yaml
name: shop
services:
  postgres:
    image: postgres:16-alpine
    environment: { POSTGRES_DB: shop, POSTGRES_USER: shop, POSTGRES_PASSWORD: "${DB_PASSWORD:-dev-only}" }
    volumes: ["pgdata:/var/lib/postgresql/data"]
    ports: ["127.0.0.1:${DB_PORT:-5432}:5432"]
    healthcheck: { test: ["CMD-SHELL", "pg_isready -h 127.0.0.1 -U shop -d shop"], interval: 3s, timeout: 3s, retries: 20 }

  redis:
    image: redis:7-alpine
    command: ["redis-server", "--maxmemory", "128mb", "--maxmemory-policy", "allkeys-lru"]
    healthcheck: { test: ["CMD", "redis-cli", "ping"], interval: 3s, timeout: 3s, retries: 10 }

  kafka:
    image: apache/kafka:3.8.0
    environment:
      KAFKA_NODE_ID: 1
      KAFKA_PROCESS_ROLES: broker,controller
      KAFKA_CONTROLLER_QUORUM_VOTERS: 1@kafka:9093
      KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
      KAFKA_LISTENERS: INTERNAL://:19092,EXTERNAL://:9092,CONTROLLER://:9093
      KAFKA_ADVERTISED_LISTENERS: INTERNAL://kafka:19092,EXTERNAL://localhost:9092
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: INTERNAL:PLAINTEXT,EXTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT
      KAFKA_INTER_BROKER_LISTENER_NAME: INTERNAL
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
    ports: ["127.0.0.1:9092:9092"]
    healthcheck:
      test: ["CMD-SHELL", "/opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:19092 >/dev/null 2>&1"]
      interval: 10s
      timeout: 10s
      retries: 12

  api:
    build: .
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/shop
      SPRING_DATASOURCE_USERNAME: shop
      SPRING_DATASOURCE_PASSWORD: "${DB_PASSWORD:-dev-only}"
      SPRING_DATA_REDIS_HOST: redis
      SPRING_KAFKA_BOOTSTRAP_SERVERS: kafka:19092
    ports: ["127.0.0.1:8080:8080"]
    depends_on:
      postgres: { condition: service_healthy }
      redis:    { condition: service_healthy }
      kafka:    { condition: service_healthy }

  kafka-ui:
    image: provectuslabs/kafka-ui:v0.7.2
    profiles: [tools]
    environment: { KAFKA_CLUSTERS_0_NAME: local, KAFKA_CLUSTERS_0_BOOTSTRAPSERVERS: kafka:19092 }
    ports: ["127.0.0.1:8090:8080"]
volumes:
  pgdata:
```
**Vì sao Kafka cần hai listener?** Client nối tới bootstrap server, rồi broker trả về *địa chỉ quảng bá* để nối tiếp. Quảng bá `localhost:9092` thì `api` trong container sẽ gọi chính nó; quảng bá `kafka:19092` thì IDE trên host không hiểu tên `kafka`. Hai nhóm client, hai địa chỉ.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Ghim phiên bản = production | lỗi khác phiên bản lộ ở máy dev, không phải ở khách | hành vi planner, driver khác nhau |
| `--wait` + healthcheck | người mới làm được việc ngay ngày đầu | loại bỏ thứ tự khởi động may rủi |
| Mật khẩu có mặc định `dev-only` | chạy ngay không cần hỏi ai | tên tự nói rằng không dùng cho nơi khác |

### 4.2 Chạy app ở IDE, hạ tầng ở Compose
Cách làm việc hằng ngày hay nhất: `docker compose up -d --wait postgres redis kafka` rồi chạy app trong IDE để debug. Spring Boot 3.1+ có `spring-boot-docker-compose`: tự chạy compose và tự lấy thông tin kết nối.

### 4.3 Legacy corner
Oracle/JBoss: `gvenzl/oracle-free` có sẵn script healthcheck, khởi động lâu (đặt `start_period` tính bằng phút). JBoss: healthcheck qua cổng quản trị hoặc một URL nghiệp vụ. Máy không ra internet: `docker compose pull` ở máy có mạng, `docker save` từng image.

## 5. Quan sát & đo đạc
`docker compose ps` (cột STATUS có `healthy`), `docker compose logs -f --tail=50 api`, `docker compose events`, `docker inspect -f '{{json .State.Health}}' shop-postgres-1`. Đo: thời gian `up --wait` từ máy sạch và từ máy đã có image; tổng RAM bằng `docker stats --no-stream`.

## 6. Trade-offs & khi nào KHÔNG dùng
- Test tự động: Testcontainers ([CQ-08](../../../01-software-engineering/code-quality/08-testcontainers/README.md)) tốt hơn vì mỗi lần chạy một DB sạch, không đụng cổng.
- Production nhiều máy: Compose không tự phục hồi sang máy khác, không rolling update đúng nghĩa. Một máy, hệ nội bộ nhỏ: dùng được, nếu có sao lưu và giám sát.
- Quá 10–12 service trên laptop: dùng profile, hoặc giả lập bớt.

## 7. Cạm bẫy production
1. **`down -v` theo thói quen** — mất dữ liệu đang dùng để tái hiện bug → đặt tên lệnh `reset` riêng trong Makefile.
2. **`latest` trong compose** — hôm nay Postgres 16, mai 17, volume không mở được → ghim.
3. **Healthcheck dùng `curl` trong image không có** — mãi unhealthy, `depends_on` treo → xem log của health.
4. **`restart: always` ở máy dev** — bật máy là 9 container chạy, chiếm cổng.
5. **Commit `.env` có mật khẩu thật** — vào lịch sử git mãi mãi → `.env.example`.

## 8. Liên hệ thực tế công việc
- Nhờ người chưa từng chạy dự án clone và bật lên; bạn chỉ quan sát, không nói. Ghi lại từng chỗ họ dừng.

## 9. Self-check — Explain-back
1. Ba điều kiện của `depends_on` khác nhau thế nào?
2. Vì sao app vẫn phải tự kết nối lại dù đã có `service_healthy`?
3. `stop`, `down`, `down -v`: cái nào mất dữ liệu?
4. Sửa `init.sql` không có tác dụng: vì sao, làm gì?
5. Vì sao Kafka trong Compose cần hai listener?

## 10. Cheatsheet 1 trang
- `up -d --wait` · `ps` · `logs -f` · `config` · `down` (giữ dữ liệu) · `down -v` (xóa).
- Healthcheck + `condition`; migration dùng `service_completed_successfully`.
- `name:` cố định, phiên bản ghim, cổng bind `127.0.0.1`.
- `.env` cho compose, `env_file` cho container.

## 11. Tài liệu tham khảo
- [Compose — Control startup order](https://docs.docker.com/compose/how-tos/startup-order/), [Profiles](https://docs.docker.com/compose/how-tos/profiles/), [Environment variables](https://docs.docker.com/compose/how-tos/environment-variables/).
- [Compose file reference](https://docs.docker.com/reference/compose-file/).
- [Spring Boot — Docker Compose support](https://docs.spring.io/spring-boot/reference/features/dev-services.html).
- [postgres image](https://hub.docker.com/_/postgres).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
