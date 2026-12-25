---
id: SEC-05
title: "Quản lý secret & cấu hình an toàn"
domain: 01-software-engineering/security
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [SEC-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# SEC-05 · Quản lý secret & cấu hình an toàn

> **TL;DR** — Secret là thứ mà ai *có* thì *làm được*. Ba câu phải trả lời được cho mỗi cái: ở đâu, ai đọc được, **đổi mất bao lâu**.
> - Đã commit lên Git = **đã lộ**. Việc đầu tiên là *thu hồi và đổi*, không phải xóa lịch sử.
> - Env var tốt hơn file trong repo nhưng lộ qua `/proc`, crash dump, log, tiến trình con; không xoay được, không biết ai đã đọc.
> - Tốt nhất là **không có secret dài hạn**: IAM role, OIDC, credential sinh theo phiên.
> - Chặn ở ba chốt: pre-commit, CI, và push protection phía server.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Application Security |
| **Tiên quyết** | [SEC-04](../04-injection-xss-csrf/README.md) |

**Phạm vi bắt buộc**
- không commit secret
- env var vs secret manager
- rotation
- git-secrets/gitleaks
- log không lộ dữ liệu nhạy cảm

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Lỡ commit secret lên GitHub phải làm gì? → §3.2
- Vì sao env var chưa đủ an toàn? → §3.3

**Ý tưởng lab / demo**
- Cài gitleaks pre-commit, quét repo có secret giả

**Tài liệu gốc gợi ý**
- OWASP Top 10
- OWASP Cheat Sheet Series
- RFC 6749, OIDC Core
- Threat Modeling (Shostack)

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
| 1 (60') | §1–§3.3 | E1, E2 | viết được 6 bước xử lý khi lộ secret, đúng thứ tự |
| 2 (60') | §3.4–§4 | E3, E4 | xoay được mật khẩu DB không dừng dịch vụ (trên giấy) |
| 3 | §5–§8 | [lab/](./lab/README.md) gitleaks, E5–E8 | hook chặn được commit có secret, CI cũng chặn |

**Hướng tiếp cận:** đo mức trưởng thành bằng một câu: "đổi mật khẩu DB production *ngay bây giờ* mất bao lâu và ai phải thức?". Mọi kỹ thuật trong bài nhằm rút ngắn câu trả lời.

## 1. Vấn đề: tại sao phải biết cái này?

Người mới commit `application-prod.yml` có access key AWS, 3 phút sau nhận ra, xóa file, commit lại. Repo công khai. Bot quét GitHub liên tục; thời gian từ lúc push tới lúc key bị dùng thường tính bằng *phút*. Sáng hôm sau: 60 máy GPU đang đào coin, hóa đơn 14.000 USD. File đã xóa vẫn nằm trong lịch sử, trong fork, trong cache.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** chìa khóa nhà. Câu hỏi không chỉ "cất ở đâu" mà còn "bao nhiêu người có bản sao" và "thay ổ mất bao lâu". Chìa rơi ngoài đường thì *thay ổ*, đừng chỉ đi nhặt.

```mermaid
flowchart LR
    A["Hardcode trong code"] --> B["File ngoài repo"] --> C["Env var"] --> D["Secret manager"] --> E["Credential ngắn hạn<br/>(role, OIDC, dynamic)"]
    A -.->|"mỗi bước: ít bản sao hơn, sống ngắn hơn, biết ai đọc"| E
```
**Chỗ ẩn dụ không còn đúng:** mất chìa khóa thì bạn biết là mất. Secret bị sao chép thì bản gốc vẫn còn nguyên, và không ai báo bạn.

## 3. Cơ chế bên trong

### 3.1 Cái gì là secret?
Mật khẩu, API key, khóa riêng, token, chuỗi kết nối có mật khẩu, khóa ký JWT, webhook secret, cookie phiên. **Không** phải secret: khóa công khai, `client_id`, tên bucket, URL nội bộ (nhạy cảm nhưng không phải chìa khóa).

### 3.2 Lỡ commit secret lên GitHub phải làm gì?
Đúng thứ tự:
1. **Thu hồi / đổi ngay** tại nơi cấp. Tính từ giây phút push, nó đã lộ. Repo riêng tư cũng vậy: mọi người có quyền đọc, mọi CI, mọi laptop đều có bản sao.
2. **Xem nó đã bị dùng chưa:** CloudTrail, log đăng nhập DB, log của nhà cung cấp, từ lúc push.
3. **Dọn hậu quả** nếu có: tài nguyên lạ, user mới, quyền mới, key khác được tạo thêm.
4. Đưa secret mới vào đúng chỗ (§3.4), triển khai.
5. Dọn lịch sử *nếu cần*: `git filter-repo`, force push, mọi người clone lại, yêu cầu GitHub xóa cache. Việc này làm sạch, **không** làm an toàn trở lại.
6. Ghi lại sự cố, thêm chốt chặn.

Sai lầm phổ biến: làm bước 5 trước, tốn 3 giờ, và *quên* bước 1.

### 3.3 Vì sao env var chưa đủ an toàn?
Env var là chuẩn Twelve-Factor và tốt hơn hẳn file trong repo. Giới hạn:
1. **Dễ rò:** `/proc/<pid>/environ` cho cùng user; tiến trình con thừa kế hết; `docker inspect`, `kubectl describe pod`; `/actuator/env`; công cụ báo lỗi gửi kèm môi trường; `env` trong log CI.
2. **Không xoay được khi đang chạy:** phải restart.
3. **Không biết ai đã đọc**, không có phiên bản, không phân quyền theo từng secret.
4. Nó phải *đến từ đâu đó*: thường là một file `.env` trên server mà không ai quản lý.

Khá hơn: mount thành **file** trong tmpfs (Kubernetes Secret volume, Docker secrets), app đọc lại khi file đổi. Tốt hơn: secret manager với danh tính máy.

Kubernetes Secret chỉ là base64, và mặc định *không mã hóa trong etcd*: bật encryption at rest, siết RBAC ([CTR-14](../../../02-devops-and-cloud/containers-k8s/14-config-secrets-rbac/README.md)).

### 3.4 Secret manager và bài toán "secret số 0"
AWS Secrets Manager, SSM Parameter Store, Vault, Doppler: mã hóa, phân quyền, nhật ký truy cập, phiên bản, xoay.

Nhưng app lấy gì để đăng nhập *vào* secret manager? Nếu lại là một mật khẩu thì chỉ dời vấn đề. Lời giải là **danh tính do nền tảng cấp**: IAM role của EC2/ECS/EKS, OIDC của GitHub Actions ([CICD-04](../../../02-devops-and-cloud/ci-cd-pipelines/04-oidc-to-aws/README.md)), ServiceAccount của Kubernetes. Không có gì để lộ.

### 3.5 Xoay (rotation)
Đổi trong một bước là có gián đoạn: app cũ đang dùng mật khẩu cũ. Dùng **hai credential chồng nhau**:
```mermaid
sequenceDiagram
    participant S as Secret manager
    participant D as DB
    participant A as App
    Note over A,D: app đang dùng user shop_a
    S->>D: đặt mật khẩu mới cho shop_b
    S->>S: secret hiện hành = shop_b
    A->>S: đọc lại (định kỳ hoặc khi lỗi xác thực)
    A->>D: kết nối MỚI dùng shop_b, kết nối cũ chết dần theo maxLifetime
    Note over D: sau khi không còn phiên shop_a → sẵn sàng cho lần sau
```
Chỉ xoay được khi không ai hardcode. Xoay thường xuyên có giá trị lớn nhất là *chứng minh bạn xoay được* khi khẩn cấp.

**Dynamic secrets** (Vault): mỗi instance xin một user DB riêng, sống 1 giờ. Lộ thì biết lộ từ đâu và tự hết ([IAC-08](../../../02-devops-and-cloud/iac-terraform/08-secrets-vault/README.md)).

### 3.6 Log không lộ dữ liệu nhạy cảm
Đường rò hay gặp: log nguyên request/response, header `Authorization`, `toString()` của record có mật khẩu, URL có token, exception của JDBC chứa chuỗi kết nối, heap dump gửi cho nhà cung cấp.

Phòng: kiểu dữ liệu tự che; log theo *danh sách cho phép* các trường; bộ lọc ở logback là lưới cuối; hạn chế ai đọc log.

## 4. Code minh họa

### 4.1 Kiểu tự che
```java
public final class Secret {
    private final String value;
    public Secret(String value) { this.value = Objects.requireNonNull(value); }
    public String reveal() { return value; }              // tìm "reveal(" là ra mọi chỗ dùng
    @Override public String toString() { return "****"; }
}

record DbCredentials(String username, Secret password) {}   // log nhầm cũng chỉ thấy ****
```

### 4.2 App đọc từ secret manager
```yaml
spring:
  config.import: "aws-secretsmanager:/prod/shop/db"        # Spring Cloud AWS, xác thực bằng IAM role
  datasource:
    username: ${username}
    password: ${password}
    hikari.max-lifetime: 600000                            # kết nối cũ tự thay trong 10 phút
```
Nạp lúc khởi động, nên xoay cần restart cuốn chiếu hoặc cơ chế đọc lại (`HikariConfigMXBean.setPassword` áp dụng cho kết nối *mới*).

### 4.3 Ba chốt
```yaml
# .pre-commit-config.yaml
repos:
  - repo: https://github.com/gitleaks/gitleaks
    rev: v8.21.2
    hooks: [{ id: gitleaks }]
```
Pre-commit ai cũng bỏ qua được bằng `--no-verify`, nên cần CI (quét cả lịch sử, `fetch-depth: 0`) và **push protection** phía GitHub.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Role thay access key | không còn key để lộ | credential tự hết hạn, tự đổi |
| `Secret` với `reveal()` | log không thành nguồn rò dữ liệu | chỗ dùng tìm được bằng grep |
| Hai user DB luân phiên | xoay giữa giờ bán hàng | không có khoảnh khắc mật khẩu sai |

### 4.4 Legacy corner
JBoss AS 7: mật khẩu trong `standalone.xml` → Vault của JBoss (`${VAULT::…}`; che, không mạnh vì khóa ở cùng máy), hoặc credential store ở bản mới. Bước thực tế: tách mật khẩu ra file ngoài, quyền 600, chủ là user chạy JBoss, file mẫu trong repo. Tìm mật khẩu trong script deploy, `web.xml`, file `.bat`, và **wiki nội bộ**.

## 5. Quan sát & đo đạc
- Tuổi của từng secret; ngày xoay cuối; số người/máy đọc được.
- Alert: secret được đọc từ danh tính lạ, access key dùng từ IP lạ.
- *Canary token*: một key giả đặt trong repo/wiki; ai dùng nó là có báo động.
- Diễn tập: xoay một secret production trong giờ hành chính, bấm giờ.

## 6. Trade-offs & khi nào KHÔNG dùng
Dự án cá nhân một server: file `.env` quyền 600 ngoài repo là đủ. Vault tự vận hành là một hệ thống *quan trọng hơn* DB: nó chết là không app nào khởi động được. Trên AWS, Secrets Manager/Parameter Store rẻ và ít việc hơn.

Khi secret manager không truy cập được: app đang chạy dùng bản trong bộ nhớ; app mới không khởi động. Hãy tính trước điều đó cho lúc autoscale.

## 7. Cạm bẫy production
1. **Secret trong image Docker** — `ENV`, `ARG`, `COPY .env`: `docker history` đọc được ([CTR-02](../../../02-devops-and-cloud/containers-k8s/02-overlayfs-image-layers/README.md)).
2. **Dùng chung secret giữa dev và prod.**
3. **Secret trong biến frontend** (`VITE_*`, `NEXT_PUBLIC_*`) — nằm trong JS gửi cho mọi người.
4. **Mã hóa secret rồi để khóa cạnh bên.**
5. **`set -x` trong script CI** in mọi lệnh kèm giá trị.

## 8. Liên hệ thực tế công việc
- Lập bảng cho 5 secret quan trọng nhất: ở đâu, ai đọc được, xoay lần cuối, đổi mất bao lâu. Ô "không biết" là việc cần làm. *Không ghi giá trị secret vào bảng.*

## 9. Self-check — Explain-back
1. Vì sao xóa commit không đủ?
2. Bốn hạn chế của env var.
3. "Secret số 0" là gì, giải bằng gì?
4. Xoay mật khẩu DB không gián đoạn thế nào?
5. Vì sao cần cả ba chốt quét?

## 10. Cheatsheet 1 trang
- Lộ → **đổi** → điều tra → dọn → chặn.
- Không secret dài hạn > secret manager > file tmpfs > env > repo ❌.
- Quét: pre-commit + CI + push protection.
- `Secret.toString()` = `****`; log theo allowlist.
- Bấm giờ một lần xoay thật.

## 11. Tài liệu tham khảo
- [OWASP — Secrets Management Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Secrets_Management_Cheat_Sheet.html).
- [GitHub — Removing sensitive data from a repository](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository).
- [gitleaks](https://github.com/gitleaks/gitleaks).
- [AWS — Rotate secrets](https://docs.aws.amazon.com/secretsmanager/latest/userguide/rotating-secrets.html).
- [The Twelve-Factor App — Config](https://12factor.net/config).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
