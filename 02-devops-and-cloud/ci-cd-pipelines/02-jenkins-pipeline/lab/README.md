# CICD-02 · Lab — Jenkins dựng từ file

> **Mục tiêu:** một Jenkins mà xóa đi dựng lại được, build cùng dự án với CICD-01.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker, khoảng 2 GB RAM. Chỉ dùng ở máy cá nhân: cấu hình dưới đây mount `docker.sock`, tương đương quyền root.

## 1. File
`plugins.txt` (lấy phiên bản hiện hành tại [plugins.jenkins.io](https://plugins.jenkins.io) rồi **ghi cụ thể**, ví dụ `git:5.x.y`):
```text
configuration-as-code
job-dsl
workflow-aggregator
git
docker-workflow
credentials-binding
timestamper
ws-cleanup
```
`Dockerfile`: như README §4.2, thêm Docker CLI:
```dockerfile
USER root
RUN apt-get update && apt-get install -y docker.io && rm -rf /var/lib/apt/lists/*
```
(Lab để user root cho đơn giản; đừng làm vậy ở nơi thật.)

`jenkins.yaml`:
```yaml
jenkins:
  numExecutors: 2            # chỉ trong lab một máy; hệ thật là 0 và dùng agent
  labelString: docker
  securityRealm: { local: { allowsSignup: false, users: [{ id: admin, password: "${ADMIN_PASSWORD}" }] } }
  authorizationStrategy: { loggedInUsersCanDoAnything: { allowAnonymousRead: false } }
jobs:
  - script: |
      pipelineJob('shop') {
        definition { cpsScm { scm { git { remote { url('https://github.com/<ban>/<repo>.git') }; branch('main') } }; scriptPath('Jenkinsfile') } }
      }
```
`compose.yaml`:
```yaml
services:
  jenkins:
    build: .
    ports: ["127.0.0.1:8085:8080"]
    environment: { ADMIN_PASSWORD: "${ADMIN_PASSWORD:?đặt biến này trước}" }
    volumes: ["jenkins_home:/var/jenkins_home", "/var/run/docker.sock:/var/run/docker.sock"]
volumes: { jenkins_home: }
```

## 2. Các bước
1. `ADMIN_PASSWORD=… docker compose up -d --build`, mở `localhost:8085`. Job `shop` đã có sẵn chưa?
2. Thêm Jenkinsfile vào repo (bắt đầu chỉ với stage build). Chạy.
3. So với GitHub Actions: thời gian lần đầu, lần hai; số dòng cấu hình; số thứ phải cài.
4. **Phá:** `docker compose down -v`, dựng lại. Mất gì? (Lịch sử build.) Còn gì?
5. Chỉnh cấu hình bằng tay trong giao diện, restart. JCasC có ghi đè không? Đó là *drift*.

## 3. Kết quả của bạn
| | GitHub Actions | Jenkins |
| :--- | ---: | ---: |
| Thời gian lần đầu / lần hai | | |
| Thời gian dựng từ số không | | |
| Số file cấu hình | | |

## 4. Dọn dẹp
`docker compose down -v`

## 5. Khi gặp lỗi
- Bước `docker { image … }` lỗi không thấy workspace: Jenkins trong container dùng Docker của *host*, nên đường dẫn mount là của host. Plugin tự dùng `--volumes-from` khi nhận ra mình ở trong container; nếu không, dùng agent riêng.
- `Scripts not permitted to use method …`: sandbox chặn; viết lại bằng step có sẵn thay vì bấm duyệt.
- Plugin không cài được khi build: thiếu mạng hoặc phiên bản không hợp với core; đọc dòng đầu tiên của lỗi, không phải dòng cuối.
