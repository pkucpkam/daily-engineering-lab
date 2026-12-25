---
id: IAC-08
title: "Secrets: Vault & AWS Secrets Manager"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-08 · Secrets: Vault & AWS Secrets Manager

> **TL;DR** — Bí mật tĩnh sống mãi cho tới khi lộ. Bí mật động sinh ra cho *một* app, sống một giờ, tự chết. Câu hỏi không phải "giấu ở đâu" mà "lộ rồi thì mất gì, trong bao lâu".
> - Bí mật đi qua `variable` hay `resource` của Terraform thường nằm **dạng rõ trong state**, dù có `sensitive`.
> - Cách tránh: để AWS tự sinh (`manage_master_user_password`), hoặc tham số write-only + ephemeral (Terraform ≥ 1.11).
> - Vault dynamic: `CREATE ROLE … VALID UNTIL`, trả về user/mật khẩu kèm *lease*; hết hạn thì xóa.
> - Connection pool phải biết xoay: mật khẩu mới chỉ có tác dụng với connection *mở mới*.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-07](../07-provisioning-vs-config/README.md) |

**Phạm vi bắt buộc**
- static vs dynamic secrets
- Vault KV, database secrets engine
- rotation
- secret trong Terraform state

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Secret nằm trong Terraform state thì sao? → §3.3
- Dynamic DB credentials hoạt động thế nào? → §3.4

**Ý tưởng lab / demo**
- Vault dynamic PostgreSQL credentials cho app

**Tài liệu gốc gợi ý**
- Terraform: Up & Running
- developer.hashicorp.com/terraform
- Ansible docs
- HashiCorp Vault docs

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | chỉ ra mọi nơi một mật khẩu RDS để lại dấu vết |
| 2 (60') | §3.4–§6 | E4, E5 | vẽ được vòng đời một credential động |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | tự thấy user PostgreSQL xuất hiện rồi biến mất |

**Hướng tiếp cận:** đi theo *dấu vết* của một mật khẩu từ lúc sinh ra: biến môi trường CI, tfvars, state, plan, log, file trên máy, bộ nhớ tiến trình. Mỗi chỗ hỏi: ai đọc được? Nền tảng phía app: [SEC-05](../../../01-software-engineering/security/05-secret-handling/README.md).

## 1. Vấn đề: tại sao phải biết cái này?

Mật khẩu DB production đặt năm 2021, nằm trong 6 repo, 3 pipeline, 1 trang wiki, và đầu của 4 người đã nghỉ việc. Ai cũng biết phải đổi, không ai dám đổi vì không biết ai đang dùng. Khi nó lộ, bạn không phân biệt được truy vấn của app với của kẻ trộm: cùng một user.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** chìa khóa nhà và thẻ khách sạn. Chìa khóa: đánh ra bao nhiêu bản không ai biết, mất là phải thay ổ. Thẻ: mỗi khách một cái, hết hạn lúc 12 giờ trưa, lễ tân biết thẻ nào mở cửa nào.

```mermaid
sequenceDiagram
    participant App
    participant V as Vault
    participant PG as PostgreSQL
    App->>V: đăng nhập bằng danh tính của mình (IAM role / K8s SA)
    V-->>App: token, policy "orders-app"
    App->>V: GET database/creds/orders-app
    V->>PG: CREATE ROLE "v-orders-x7…" PASSWORD … VALID UNTIL …
    V-->>App: username, password, lease 1h
    App->>PG: kết nối
    App->>V: gia hạn lease (tới max_ttl)
    Note over V,PG: hết hạn → REVOKE, DROP ROLE
```
**Chỗ ẩn dụ không còn đúng:** thẻ hết hạn thì cửa không mở, nhưng người đang trong phòng vẫn ở đó. Connection PostgreSQL đã mở cũng vậy: xóa user không tự cắt phiên đang chạy.

## 3. Cơ chế bên trong

### 3.1 Static và dynamic
| | Static | Static có rotation | Dynamic |
| :--- | :--- | :--- | :--- |
| Sống | mãi | 30–90 ngày | phút tới giờ |
| Dùng chung | có | có | mỗi instance một cái |
| Lộ thì | tới khi có người phát hiện | tới lần xoay sau | tới hết lease |
| Truy vết | không biết ai | không biết ai | biết đúng instance |
| Phụ thuộc lúc chạy | không | thấp | **kho bí mật phải sống** |

**Bí mật số không:** app cần bí mật để lấy bí mật? Giải bằng *danh tính của nền tảng*: EC2 instance role, IRSA/Pod Identity, Kubernetes ServiceAccount. Không có chuỗi nào phải cất.

### 3.2 AWS Secrets Manager và SSM Parameter Store
| | Secrets Manager | SSM SecureString (standard) |
| :--- | :--- | :--- |
| Giá (tham khảo) | ~$0,40/bí mật/tháng + $0,05/10.000 lần gọi | miễn phí lưu |
| Tự xoay vòng | có, bằng Lambda hoặc do dịch vụ quản lý | không |
| Cỡ | 64 KB | 4 KB |
| Hợp | mật khẩu DB cần xoay | cấu hình, khóa ít đổi |

Xoay vòng kiểu **một user**: đổi mật khẩu, có khoảnh khắc bản cũ trong app bị từ chối. Kiểu **hai user luân phiên**: `app_a` và `app_b`; đổi mật khẩu cái *không* đang dùng rồi chuyển nhãn `AWSCURRENT`. App đang cầm bản cũ vẫn chạy tới vòng sau.

### 3.3 Secret nằm trong Terraform state thì sao?
Thì **mọi người đọc được state đều có nó**, ở dạng rõ, trong *mọi version cũ* của object S3, và trong file plan. `sensitive = true` chỉ che màn hình. Xóa resource khỏi code không xóa khỏi các version cũ.

Từ tốt nhất tới tạm được:
1. **Terraform không bao giờ thấy giá trị.** `manage_master_user_password = true`: RDS sinh, cất trong Secrets Manager, tự xoay. State chỉ có ARN.
2. **Ephemeral + write-only** (Terraform ≥ 1.11): giá trị tồn tại trong lúc chạy, không ghi vào state lẫn plan.
```hcl
ephemeral "random_password" "api" {
  length  = 32
  special = false
}

resource "aws_secretsmanager_secret_version" "api" {
  secret_id                = aws_secretsmanager_secret.api.id
  secret_string_wo         = ephemeral.random_password.api.result
  secret_string_wo_version = 1          # tăng số này để ghi giá trị mới
}
```
3. **Terraform tạo cái vỏ**, người hoặc quy trình khác ghi giá trị.
4. **Chấp nhận trong state** và khóa state thật chặt. Đôi khi không tránh được.

Đã lỡ có trong state: coi như đã lộ với tất cả người từng có quyền đọc. **Xoay bí mật** trước, dọn version cũ sau. Không làm ngược.

`data "aws_secretsmanager_secret_version"` cũng ghi giá trị đọc được vào state. Nhiều người bất ngờ ở chỗ này.

### 3.4 Dynamic DB credentials hoạt động thế nào?
1. Quản trị viên cho Vault một user PostgreSQL có quyền `CREATEROLE`, rồi cho Vault *xoay luôn* mật khẩu đó: từ đây chỉ Vault biết.
2. Định nghĩa *role* trong Vault: câu SQL tạo user, `default_ttl` 1h, `max_ttl` 24h.
3. App đăng nhập, gọi `database/creds/orders-app`. Vault sinh tên và mật khẩu ngẫu nhiên, chạy SQL, trả về kèm `lease_id`.
4. App **gia hạn** lease định kỳ. Tới `max_ttl` thì không gia hạn được nữa: phải xin cặp mới.
5. Lease hết hoặc bị thu hồi: Vault xóa user. Thu hồi hàng loạt: `vault lease revoke -prefix database/creds/orders-app`, một lệnh cho cả sự cố.

**Ba điểm hay sai trong app Java:**
- **HikariCP** giữ connection cũ. Đặt `maxLifetime` ngắn hơn hẳn thời gian còn lại của user, và cập nhật username/password của pool khi có cặp mới. Spring Cloud Vault gia hạn lease, nhưng khi chạm `max_ttl` bạn phải xử lý việc đổi pool, hoặc khởi động lại có kiểm soát trước đó.
- **Quyền sở hữu:** bảng do user động tạo ra thuộc về user đó → không `DROP ROLE` được. Cho mọi user động `IN ROLE orders_app`, migration chạy bằng user riêng với `SET ROLE`.
- **Phiên đang mở** không bị cắt khi xóa user. Thêm `pg_terminate_backend` vào câu SQL thu hồi nếu cần cắt ngay.

### 3.5 Vault vận hành thế nào
Dữ liệu mã hóa bằng khóa gốc; khóa gốc bị "niêm phong" khi khởi động. **Unseal** bằng nhiều mảnh khóa (Shamir) hoặc tự động qua KMS. Cụm 3–5 node dùng Raft ([DIST-06](../../../01-software-engineering/distributed-systems/06-raft-consensus/README.md)). Mọi truy cập ghi audit log; và nếu *không ghi được audit log, Vault từ chối phục vụ*.

Nghĩa là: bạn vừa thêm một hệ phân tán mà cả công ty phụ thuộc. Tính cả chi phí đó. (Vault theo giấy phép BUSL; OpenBao là nhánh mã nguồn mở.)

## 4. Code minh họa

### 4.1 Sai
```hcl
variable "dbPassword" {
  type      = string
  sensitive = true                     # che màn hình, KHÔNG che state
}

resource "aws_db_instance" "main" {
  password = var.dbPassword            # state: "password": "s3cret"
}
```

### 4.2 Đúng: để RDS lo
```hcl
resource "aws_db_instance" "main" {
  identifier                  = "orders"
  engine                      = "postgres"
  instance_class              = "db.t4g.micro"
  allocated_storage           = 20
  username                    = "dbadmin"
  manage_master_user_password = true
}

data "aws_iam_policy_document" "readDbSecret" {
  statement {
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [aws_db_instance.main.master_user_secret[0].secret_arn]    # đúng một bí mật
  }
}
```

### 4.3 Java: đọc bí mật, có cache, chịu được xoay
```java
public final class RotatingCredentials {
    private static final Duration MAX_AGE = Duration.ofMinutes(5);
    private final Supplier<DbCredentials> source;
    private final Clock clock;
    private volatile Snapshot current;

    record Snapshot(DbCredentials credentials, Instant loadedAt) {}

    public RotatingCredentials(Supplier<DbCredentials> source, Clock clock) {
        this.source = source;
        this.clock = clock;
        this.current = new Snapshot(source.get(), clock.instant());
    }

    /** Nơi tạo connection gọi hàm này mỗi lần mở connection MỚI. */
    public DbCredentials get() {
        Snapshot snapshot = current;
        if (Duration.between(snapshot.loadedAt(), clock.instant()).compareTo(MAX_AGE) < 0) return snapshot.credentials();
        try {
            current = new Snapshot(source.get(), clock.instant());
        } catch (RuntimeException storeUnavailable) {
            // Kho hỏng: dùng tiếp bản cũ còn hơn sập. Phải có metric cho nhánh này.
        }
        return current.credentials();
    }

    /** Gọi khi DB trả 28P01 (sai mật khẩu): có thể vừa bị xoay. */
    public void invalidate() {
        current = new Snapshot(current.credentials(), Instant.EPOCH);
    }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| RDS tự giữ mật khẩu | không ai phải biết nó | không đi qua state, plan, CI |
| Cache 5 phút | kho chậm không làm chậm đơn hàng | giảm số lần gọi và tiền |
| Dùng bản cũ khi kho hỏng | kho bí mật không thành điểm chết chung | mật khẩu cũ thường còn dùng được |

### 4.4 Legacy corner
JBoss lưu datasource trong `standalone.xml`. Bước một: password vault của JBoss/Elytron credential store, ít nhất không còn chữ rõ. Bước hai: script khởi động lấy bí mật rồi đặt vào system property, XML tham chiếu `${db.password}`. App cũ chỉ đọc cấu hình lúc khởi động: dùng *hai user luân phiên* và khởi động lại lần lượt, đừng dùng credential một giờ.

## 5. Quan sát & đo đạc
- Tuổi của mỗi bí mật; số bí mật quá 90 ngày.
- `vault.expire.num_leases`: tăng không ngừng nghĩa là app xin mới mà không gia hạn hay trả lại (mỗi lần là một user PostgreSQL).
- CloudTrail `GetSecretValue`: role lạ, giờ lạ.
- Diễn tập: từ lúc phát hiện lộ tới lúc xoay xong mất bao lâu?

## 6. Trade-offs & khi nào KHÔNG dùng
| Tình huống | Chọn |
| :--- | :--- |
| App trên AWS, vài chục bí mật | Secrets Manager/SSM; RDS có thể dùng IAM authentication |
| Nhiều cloud, on-premise, cần dynamic + PKI | Vault/OpenBao |
| 1–2 người, một app | SSM Parameter Store |
| Chỉ có K8s | External Secrets đọc từ một trong các kho trên |

Đừng dựng Vault chỉ để làm kho key–value: gánh vận hành lớn hơn lợi ích.

## 7. Cạm bẫy production
1. **Xoay mật khẩu mà không biết ai dùng** → sập dây chuyền. Đo trước bằng `pg_stat_activity` theo user và `application_name`.
2. **TTL ngắn hơn thời gian Vault có thể ngừng** → Vault bảo trì 40 phút, credential 30 phút, mọi app chết cùng lúc.
3. **Mọi lease hết hạn cùng lúc** sau một đợt deploy → thêm jitter.
4. **Ghi bí mật vào log** khi in cấu hình lúc khởi động.
5. **Mất khóa unseal/khóa KMS** → mất toàn bộ Vault, không có cửa sau.
6. **`data` source đọc bí mật** → vào state.

## 8. Liên hệ thực tế công việc
- Chọn một mật khẩu ở chỗ bạn. Liệt kê mọi nơi nó nằm. Nếu lộ lúc này, cần bao lâu để đổi xong *mà không gián đoạn*?

## 9. Self-check — Explain-back
1. `sensitive` che được gì, không che được gì?
2. Ba cách để mật khẩu không vào state?
3. Vòng đời một credential động?
4. Vì sao connection đang mở vẫn sống sau khi user bị xóa?
5. Phát hiện bí mật trong state: việc đầu tiên là gì?

## 10. Cheatsheet 1 trang
- Danh tính nền tảng > bí mật để lấy bí mật.
- RDS: `manage_master_user_password`.
- `ephemeral` + `_wo`.
- Lộ → xoay trước, dọn sau.
- `maxLifetime` < thời gian sống của user động.

## 11. Tài liệu tham khảo
- [Vault database secrets engine](https://developer.hashicorp.com/vault/docs/secrets/databases) · [PostgreSQL plugin](https://developer.hashicorp.com/vault/docs/secrets/databases/postgresql) · [Leases](https://developer.hashicorp.com/vault/docs/concepts/lease).
- [Terraform ephemeral values](https://developer.hashicorp.com/terraform/language/manage-sensitive-data/ephemeral) · [RDS + Secrets Manager](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/rds-secrets-manager.html) · [Rotation strategies](https://docs.aws.amazon.com/secretsmanager/latest/userguide/rotation-strategy.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-09](../09-aws-multi-az-architecture/README.md)
