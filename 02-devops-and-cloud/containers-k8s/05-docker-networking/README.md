---
id: CTR-05
title: "Docker networking"
domain: 02-devops-and-cloud/containers-k8s
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CTR-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# CTR-05 · Docker networking

> **TL;DR** — Mỗi container có network namespace riêng, nên **`localhost` là chính nó**, không phải máy host và không phải container khác.
> - Gọi container khác bằng **tên service** trên cùng một network do bạn tạo; Docker có DNS nội bộ ở `127.0.0.11`.
> - `-p 8080:80` chỉ dành cho người gọi *từ ngoài*. Container gọi nhau dùng cổng **bên trong**.
> - App phải nghe ở `0.0.0.0`; nghe ở `127.0.0.1` thì publish port cũng vô ích.
> - `-p` mặc định mở ra mọi card mạng và **đi vòng qua ufw**. Ở máy dev, dùng `127.0.0.1:5432:5432`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-04](../04-jvm-in-containers/README.md) |

**Phạm vi bắt buộc**
- bridge, host, none, overlay
- DNS nội bộ Compose
- publish port
- network giữa các compose project

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Container A gọi container B qua localhost được không? → §3.2
- Overlay network dùng khi nào? → §3.5

**Ý tưởng lab / demo**
- Compose 3 service, debug kết nối giữa chúng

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
| 1 (60') | §1–§3.4 | E1–E3 | nhìn một địa chỉ kết nối là đoán được có chạy không |
| 2 (60') | §3.5–§5 | E4, [lab/](./lab/README.md) | gỡ lỗi kết nối theo thứ tự DNS → route → port → app |
| 3 | §6–§8 | E5–E8 | vẽ được đường đi của một gói tin từ trình duyệt tới DB |

**Hướng tiếp cận:** với mọi lỗi kết nối, hỏi hai câu: *lời gọi xuất phát từ namespace nào?* và *tên/địa chỉ đó nghĩa là gì trong namespace ấy?* Hai câu này giải quyết khoảng 80% trường hợp.

## 1. Vấn đề: tại sao phải biết cái này?

App chạy ở IDE kết nối `localhost:5432` ngon lành. Đóng vào container: `Connection to localhost:5432 refused`. Đổi thành `db:5433` (cổng đã publish): vẫn refused. Đổi thành IP container: chạy, tới lần khởi động sau. Ba lần sửa, ba hiểu lầm khác nhau.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** mỗi container là một *căn hộ* có số điện thoại nội bộ. `localhost` là gọi chính mình. Bridge là *tổng đài của tòa nhà*: gọi theo tên. Publish port là *lễ tân*: người ngoài gọi số 8080, lễ tân nối vào phòng 80.

```mermaid
flowchart LR
    B[Trình duyệt] -->|"host:8080"| H["Host: DNAT"]
    subgraph net["bridge shop_default 172.20.0.0/16"]
      A["api 172.20.0.3:80"]
      D["db 172.20.0.2:5432"]
      A -->|"db:5432"| D
    end
    H --> A
```
**Chỗ ẩn dụ không còn đúng:** số phòng cố định, còn IP container đổi mỗi lần tạo lại. Chỉ tên là ổn định.

## 3. Cơ chế bên trong

### 3.1 Bridge hoạt động thế nào?
Docker tạo một switch ảo (`docker0`, hoặc `br-…` cho mỗi network bạn tạo). Mỗi container được một cặp **veth**: một đầu là `eth0` trong container, đầu kia cắm vào switch.
- Container → container cùng bridge: đi thẳng qua switch.
- Container → internet: NAT (masquerade), ra bằng IP của host.
- Ngoài → container: chỉ khi publish port, bằng luật DNAT.

### 3.2 Container A gọi container B qua localhost được không?
**Không.** Mỗi container có `lo` riêng. Cách đúng theo từng trường hợp:

| Từ → tới | Địa chỉ |
| :--- | :--- |
| container → container, cùng network | `tên-service:cổng-bên-trong` |
| container → tiến trình trên host | `host.docker.internal` (Linux: thêm `extra_hosts: ["host.docker.internal:host-gateway"]`) |
| host → container | `localhost:cổng-đã-publish` |
| container → chính nó | `localhost` |
| hai container trong cùng Pod Kubernetes | `localhost` **được**, vì chung network namespace |

### 3.3 DNS nội bộ
Trên network *do bạn tạo*, `/etc/resolv.conf` trỏ tới `127.0.0.11`: DNS của Docker. Nó trả lời tên container, tên service, alias; tên lạ thì chuyển ra DNS của host. Trên `docker0` mặc định **không có** phân giải theo tên. Đó là lý do luôn tạo network riêng; Compose làm sẵn.

Một service có nhiều bản sao: DNS trả nhiều IP. JVM giữ kết quả DNS (mặc định 30 giây khi không có security manager) và connection pool giữ kết nối cũ: container được tạo lại với IP mới, app có thể lỗi một lúc.

### 3.4 Publish port và địa chỉ nghe
`-p 127.0.0.1:8080:80` = `[địa chỉ host]:[cổng host]:[cổng container]`. Bỏ phần đầu là `0.0.0.0`: mở ra mọi card mạng.

Hai chuyện quan trọng:
1. Tiến trình trong container phải nghe `0.0.0.0`. Nghe `127.0.0.1` thì gói tin tới `eth0` không ai nhận.
2. Docker tự thêm luật iptables, xử lý *trước* luật của `ufw`. `ufw deny 5432` **không** chặn cổng đã publish. Nhiều Redis/PostgreSQL lộ ra internet vì điều này. Đặt luật ở chain `DOCKER-USER`, hoặc chỉ bind vào `127.0.0.1`.

`EXPOSE` trong Dockerfile chỉ là ghi chú, không mở gì cả.

### 3.5 Overlay network dùng khi nào?

| Driver | Là gì | Dùng khi |
| :--- | :--- | :--- |
| `bridge` | switch ảo trong một máy | mặc định, một máy |
| `host` | dùng thẳng mạng của host, không NAT | cần hiệu năng mạng tối đa; mất cô lập cổng |
| `none` | chỉ có `lo` | job không được chạm mạng |
| `overlay` | mạng ảo trải qua **nhiều máy** | Docker Swarm, cụm nhiều node |
| `macvlan` | container có MAC/IP riêng trên LAN | thiết bị cũ đòi IP thật |

Overlay đóng gói khung Ethernet của container vào gói UDP (VXLAN, cổng 4789) gửi giữa các máy. Mỗi gói thêm khoảng 50 byte, nên MTU bên trong là 1.450 thay vì 1.500. **MTU sai** cho triệu chứng rất lạ: kết nối được, request nhỏ chạy, response lớn treo mãi. Kubernetes có mạng riêng (CNI) nhưng cùng ý tưởng ([CTR-11](../11-services-ingress-cni/README.md)).

### 3.6 Mạng giữa các dự án Compose
Mỗi dự án Compose có network `<tên-dự-án>_default`. Hai dự án không thấy nhau. Nối bằng network ngoài:
```yaml
networks:
  shared: { external: true }       # docker network create shared
```
Cẩn thận: hai dự án đều có service `db` trên cùng network `shared` thì tên `db` trả về *cả hai*. Kết nối lúc đúng lúc sai. Đặt alias riêng.

## 4. Code minh họa

### 4.1 Sai
```yaml
services:
  api:
    environment: { DB_URL: "jdbc:postgresql://localhost:5433/shop" }   # ❌ localhost, ❌ cổng của host
  db:
    image: postgres:16
    ports: ["5433:5432"]                                              # ❌ mở cho cả mạng LAN
```

### 4.2 Đúng
```yaml
services:
  api:
    build: .
    environment: { DB_URL: "jdbc:postgresql://db:5432/shop" }
    ports: ["127.0.0.1:8080:8080"]
    networks: [front, back]
  db:
    image: postgres:16
    ports: ["127.0.0.1:5433:5432"]      # chỉ để dùng psql/IDE từ máy mình
    networks: [back]
  proxy:
    image: nginx:1.27
    networks: [front]                    # không có đường tới db
networks:
  front:
  back: { internal: true }               # không có đường ra internet
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Tách `front`/`back` | proxy bị chiếm thì dữ liệu khách vẫn còn một lớp | không chung bridge thì không có đường đi |
| Bind `127.0.0.1` | DB dev thường chứa dữ liệu giống thật | tránh luật iptables đi vòng ufw |
| Dùng tên, không dùng IP | môi trường dựng lại không phải sửa cấu hình | IP cấp phát động |

Lưu ý: `internal: true` trên `back` chặn publish port hoạt động như mong đợi với service *chỉ* nằm ở mạng đó trong nhiều cấu hình; cần `psql` từ host thì cho `db` thêm một network thường ở file override của dev.

### 4.3 Legacy corner
JBoss trong container mặc định bind `127.0.0.1`: chạy `standalone.sh -b 0.0.0.0`; cổng quản trị 9990 không publish ra ngoài. Datasource JNDI trỏ `localhost` trong `standalone.xml` là nguồn lỗi số một khi đóng gói.

## 5. Quan sát & đo đạc
Đi từng tầng, đừng nhảy cóc:

| Bước | Lệnh | Kết luận nếu hỏng |
| :---: | :--- | :--- |
| 1. Chung network? | `docker inspect -f '{{json .NetworkSettings.Networks}}' api` | nối thêm network |
| 2. Tên ra IP? | `getent hosts db` | sai tên, hoặc đang ở bridge mặc định |
| 3. Cổng mở? | `nc -vz db 5432` | xem bảng dưới |
| 4. App nghe ở đâu? | `ss -ltn` *trong* container đích | đang nghe `127.0.0.1` |
| 5. Giao thức? | `curl -v`, `psql` | lỗi ở tầng ứng dụng |

- **Connection refused:** tới được máy, không ai nghe cổng đó.
- **Timeout:** gói tin bị bỏ: tường lửa, sai network, sai IP.
- **Unknown host:** DNS.

Image không có công cụ: `docker run --rm -it --network container:api nicolaka/netshoot`.

## 6. Trade-offs & khi nào KHÔNG dùng
- `host`: nhanh hơn một chút, đổi lấy đụng cổng và mất cô lập. Hiếm khi đáng.
- Tự dựng overlay cho sản phẩm nhiều máy: nếu đã cần tới mức đó, cân nhắc Kubernetes hoặc ECS.
- NAT của bridge có chi phí nhỏ; chỉ đáng quan tâm ở hàng trăm nghìn gói/giây.

## 7. Cạm bẫy production
1. **DB publish ra `0.0.0.0`** — bị quét trong vài giờ → bind `127.0.0.1` hoặc không publish.
2. **Dải IP của Docker trùng mạng công ty/VPN** — bật Docker là mất đường vào một hệ thống nội bộ → đặt `default-address-pools` trong `daemon.json`.
3. **MTU trong VPN/overlay** — gói lớn treo → giảm MTU của network.
4. **IP cũ trong pool/DNS cache** — sau khi tạo lại container → TTL DNS ngắn, `maxLifetime` cho pool.
5. **Alias trùng trên network dùng chung** — kết nối ngẫu nhiên vào DB của dự án khác.

## 8. Liên hệ thực tế công việc
- Chạy `docker ps --format '{{.Names}} {{.Ports}}'` trên một máy chung. Có `0.0.0.0:` nào trước cổng DB/Redis không?

## 9. Self-check — Explain-back
1. `localhost` trong container là ai? Trong Pod thì sao?
2. Vì sao `db:5433` không chạy dù đã `-p 5433:5432`?
3. Phân biệt refused, timeout, unknown host.
4. Vì sao `ufw` không chặn được cổng Docker?
5. Overlay giải quyết gì, và triệu chứng của MTU sai?

## 10. Cheatsheet 1 trang
- Container ↔ container: tên + cổng trong. Host → container: localhost + cổng ngoài.
- App nghe `0.0.0.0`; publish bind `127.0.0.1`.
- Network riêng luôn có DNS; bridge mặc định thì không.
- Gỡ lỗi: network → DNS → port → địa chỉ nghe → giao thức.

## 11. Tài liệu tham khảo
- [Docker — Networking overview](https://docs.docker.com/engine/network/), [Bridge](https://docs.docker.com/engine/network/drivers/bridge/), [Overlay](https://docs.docker.com/engine/network/drivers/overlay/).
- [Docker — Packet filtering and firewalls](https://docs.docker.com/engine/network/packet-filtering-firewalls/).
- [Compose — Networking](https://docs.docker.com/compose/how-tos/networking/).
- [netshoot](https://github.com/nicolaka/netshoot).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
