---
id: IAC-09
title: "Kiến trúc tham chiếu AWS Multi-AZ bằng Terraform"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-09 · Kiến trúc tham chiếu AWS Multi-AZ bằng Terraform

> **TL;DR** — Ba tầng (public, app, data) × hai AZ trở lên. Mỗi thành phần phải trả lời được: "AZ này mất thì sao, ai chuyển, mất bao lâu?"
> - Multi-AZ chịu được *một AZ hỏng*. Nó không chịu được: xóa nhầm, deploy lỗi, region hỏng, app không chịu được mất kết nối.
> - SPOF hay sót: một NAT cho cả vùng, một DB không ai thử failover, và *chính pipeline/state*.
> - Phần dư phải đủ gánh: còn một nửa số máy thì mỗi máy phải chạy dưới 50% tải.
> - Khoảng $200/tháng để chạy suốt; dưới $1 để dựng, thử, rồi `destroy`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-08](../08-secrets-vault/README.md) |

**Phạm vi bắt buộc**
- VPC 3-tier
- NAT
- RDS Multi-AZ
- ASG
- ALB
- Route 53
- tổng hợp toàn khối

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Single point of failure còn sót ở đâu? → §3.5
- Chi phí của kiến trúc này? → §3.6

**Ý tưởng lab / demo**
- Project 2 Milestone 1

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

## 🗓️ Lộ trình học bài này (3 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.4 | E1, E2, E3 | vẽ lại toàn bộ sơ đồ không nhìn, kể cả SG |
| 2 (60') | §3.5–§6 | E4, E5 | có bảng "mất X thì sao" với thời gian phục hồi |
| 3 (3–4 giờ) | §7–§10 | [lab/](./lab/README.md), E6–E8 | tắt một AZ và app vẫn trả lời |

**Hướng tiếp cận:** đây là bài *ghép*, gần như không có khái niệm mới. Giá trị nằm ở chỗ nối giữa các mảnh và ở việc *phá thử*. Đây cũng là [Project 2, Milestone 1](../../../04-projects/02-infrastructure-automation/README.md).

## 1. Vấn đề: tại sao phải biết cái này?

"Hệ chúng tôi chạy Multi-AZ." Rồi một AZ gặp sự cố. App ở AZ còn lại vẫn sống nhưng không gọi được cổng thanh toán, vì NAT duy nhất nằm trong AZ đã mất. DB failover xong sau 60–120 giây, còn app thì 15 phút sau mới lên, vì JVM giữ địa chỉ DNS cũ. Hai mảnh Multi-AZ, một mảnh không, tổng lại là *không*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** máy bay hai động cơ. Hai động cơ dùng chung một bơm nhiên liệu thì vẫn là máy bay một động cơ. Độ bền của hệ là độ bền của thứ dùng chung.

```mermaid
flowchart TB
    U((Người dùng)) --> R53["Route 53"] --> ALB["ALB (mỗi AZ một node)"]
    subgraph A["AZ a"]
      direction TB
      NA["public: NAT a"]
      AA["app: EC2 (ASG)"]
      DA[("data: RDS primary")]
    end
    subgraph B["AZ b"]
      direction TB
      NB["public: NAT b"]
      AB["app: EC2 (ASG)"]
      DB[("data: RDS standby")]
    end
    ALB --> AA & AB
    AA --> DA
    AB --> DA
    DA ==>|"nhân bản đồng bộ"| DB
    AA --> NA
    AB --> NB
```
**Chỗ ẩn dụ không còn đúng:** phi công tập bay một động cơ hằng năm. Phần lớn đội vận hành chưa từng thử tắt một AZ.

## 3. Cơ chế bên trong

### 3.1 Ba tầng mạng
| Tầng | Chứa | Route mặc định | SG cho vào từ |
| :--- | :--- | :--- | :--- |
| public | ALB, NAT | internet gateway | internet: 443, 80 |
| app | EC2/ECS | NAT *cùng AZ* | SG của ALB: 8080 |
| data | RDS, Redis | **không có** | SG của app: 5432, 6379 |

Mỗi AZ có route table riêng cho tầng app, trỏ tới NAT của chính nó. Một route table chung là cách dễ nhất để vô tình phụ thuộc chéo AZ. Chi tiết: [AWS-02](../../aws-cloud/02-vpc-networking/README.md).

### 3.2 Khi một AZ mất, từng mảnh phản ứng thế nào
| Mảnh | Ai chuyển | Thời gian điển hình |
| :--- | :--- | :--- |
| ALB | health check loại target chết; AWS rút node ALB khỏi DNS | chục giây tới vài phút |
| ASG | phát hiện máy chết, bật bù ở AZ còn lại | phút (tùy AMI, [IAC-07](../07-provisioning-vs-config/README.md)) |
| RDS Multi-AZ instance | AWS nâng standby, đổi CNAME | thường 60–120 giây |
| App ↔ DB | **code của bạn**: DNS cache, timeout, retry | 0 tới *vô hạn* |

RDS nhân bản đồng bộ: giao dịch đã commit không mất (RPO ≈ 0). Standby kiểu này *không* đọc được.

### 3.3 App phải làm phần của mình
- **DNS:** JVM cache tra cứu thành công 30 giây mặc định; một số cấu hình cũ (có SecurityManager) cache *mãi mãi*. Đặt `networkaddress.cache.ttl=5`.
- **Timeout:** không có `socketTimeout`, thread treo tới khi TCP bỏ cuộc, có thể hơn 15 phút. Đặt `connectTimeout=3&socketTimeout=30`, `tcpKeepAlive=true`.
- **Pool:** Hikari kiểm tra connection lúc mượn; `maxLifetime` 5–10 phút.
- **Retry** có giới hạn và chỉ cho thao tác idempotent ([ARCH-08](../../../01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md)).

### 3.4 Sức chứa khi mất một nửa
N AZ, chịu mất một: mỗi AZ phải gánh được `tải / (N−1)`. Với 2 AZ: chạy bình thường ở ≤ 50%; 3 AZ: ≤ 67%. Đừng trông chờ co giãn bù kịp: lúc AZ hỏng, *mọi khách hàng khác* cũng đang xin máy ở AZ còn lại. Phần đã chạy sẵn mới chắc chắn có; đó gọi là *static stability*.

### 3.5 Single point of failure còn sót ở đâu?
| SPOF | Vì sao hay bị bỏ qua | Xử lý |
| :--- | :--- | :--- |
| Một NAT | để tiết kiệm $33 | mỗi AZ một NAT ở prod |
| **Region** | "AWS không hỏng cả region" | chấp nhận có văn bản, hoặc sao lưu chéo region + diễn tập |
| **Tài khoản AWS / quyền admin** | không phải máy | account riêng cho backup, khóa xóa |
| Bản deploy lỗi | tới cả hai AZ cùng lúc | rolling, canary, auto rollback |
| Migration DB sai | chép đồng bộ sang standby ngay lập tức | PITR, [expand–contract](../../ci-cd-pipelines/10-db-migration-expand-contract/README.md) |
| Redis/Kafka một node | nằm ngoài sơ đồ chính | Multi-AZ, hoặc app chạy được khi mất |
| Dịch vụ thứ ba | không ở trong Terraform | circuit breaker, hàng đợi |
| Chứng chỉ TLS, domain hết hạn | hỏng theo lịch | ACM tự gia hạn, cảnh báo 30 ngày |
| Terraform state, CI | cần đúng lúc sự cố | versioning, runbook làm tay |
| Một người biết hệ thống | — | runbook, trực luân phiên |

**Multi-AZ không phải backup.** `DELETE` không có `WHERE` được nhân bản hoàn hảo.

### 3.6 Chi phí của kiến trúc này?
Giá tham khảo us-east-1, 730 giờ, bản tối thiểu ([AWS-09 §3.6](../../aws-cloud/09-cost-awareness/README.md)):

| Khoản | $/tháng | Bớt được bằng |
| :--- | ---: | :--- |
| NAT × 2 | 66 | 1 NAT (staging), endpoint |
| RDS db.t4g.small Multi-AZ + 20 GB | 52 | Single-AZ ở dev; Reserved ở prod |
| EC2 t3.small × 2 | 30 | Graviton, Savings Plan |
| ALB | 18 | dùng chung giữa các service |
| IPv4, EBS, log, secret, truyền dữ liệu | 45 | IPv6, giữ log ngắn |
| **Cộng** | **≈ 211** | |

"Độ sẵn sàng" mua bằng: NAT thứ hai (+33), standby RDS (+26), máy thứ hai (+15) ≈ **$74/tháng**, khoảng 35% hóa đơn. Đặt cạnh câu hỏi nghiệp vụ: một giờ ngừng mất bao nhiêu?

Buổi lab 3 giờ: ≈ $0,9. Phần lớn thời gian lab là *chờ* RDS và NAT.

### 3.7 Chia state
`network` (VPC, NAT, endpoint) → `data` (RDS) → `app` (ALB, ASG, DNS), mỗi môi trường ba state ([IAC-04](../04-multi-env-layout/README.md)). Lab gộp hai tầng cuối cho gọn; bản Project 2 thì tách.

## 4. Code minh họa

### 4.1 Sai
```hcl
resource "aws_nat_gateway" "main" {                      # một NAT cho hai AZ
  subnet_id     = aws_subnet.public["a"].id
  allocation_id = aws_eip.nat.id
}

resource "aws_autoscaling_group" "app" {
  min_size          = 1                                  # một máy: "Multi-AZ" trên giấy
  health_check_type = "EC2"                              # app treo nhưng OS sống → không thay
}
```

### 4.2 Đúng: NAT và route theo AZ
```hcl
variable "natPerAz" {
  type        = bool
  description = "true ở prod. false: một NAT, mất AZ đó là mất đường ra."
}

locals {
  azs    = slice(data.aws_availability_zones.available.names, 0, 2)
  natAzs = var.natPerAz ? local.azs : [local.azs[0]]
}

resource "aws_eip" "nat" {
  for_each = toset(local.natAzs)
  domain   = "vpc"
}

resource "aws_nat_gateway" "main" {
  for_each      = toset(local.natAzs)
  allocation_id = aws_eip.nat[each.key].id
  subnet_id     = aws_subnet.public[each.key].id
}

resource "aws_route_table" "app" {
  for_each = toset(local.azs)
  vpc_id   = aws_vpc.main.id
  route {
    cidr_block     = "0.0.0.0/0"
    nat_gateway_id = aws_nat_gateway.main[var.natPerAz ? each.key : local.azs[0]].id
  }
}
```

### 4.3 ASG và target group
```hcl
resource "aws_lb_target_group" "app" {
  name_prefix          = "orders"
  port                 = 8080
  protocol             = "HTTP"
  vpc_id               = aws_vpc.main.id
  deregistration_delay = 30
  health_check {
    path                = "/actuator/health/readiness"
    interval            = 10
    healthy_threshold   = 2
    unhealthy_threshold = 2
  }
}

resource "aws_autoscaling_group" "app" {
  name_prefix               = "orders-"
  min_size                  = 2
  max_size                  = 6
  vpc_zone_identifier       = [for az in local.azs : aws_subnet.app[az].id]
  target_group_arns         = [aws_lb_target_group.app.arn]
  health_check_type         = "ELB"
  health_check_grace_period = 90
  launch_template {
    id      = aws_launch_template.app.id
    version = aws_launch_template.app.latest_version
  }
  instance_refresh { strategy = "Rolling" }
}
```
Readiness **không** nên kiểm tra DB: DB failover 90 giây sẽ làm *mọi* target thành unhealthy, ASG giết sạch máy khỏe, và sự cố 90 giây thành 10 phút.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `natPerAz` là biến | staging rẻ, prod bền; khác biệt nhìn thấy được | cùng module |
| Health check không đụng DB | failover DB không kéo sập tầng app | tránh lỗi tương quan |
| `min_size = 2` | mất một máy không ngừng | co giãn không kịp cho lỗi AZ |

### 4.4 Legacy corner
Đưa một app JBoss một-node lên kiến trúc này: chặn lớn nhất là *phiên đăng nhập trong bộ nhớ* và *file trên đĩa*. Lối đi tạm: sticky session ở ALB + S3 cho file; mất máy thì người dùng trên máy đó phải đăng nhập lại. Đó là đánh đổi chấp nhận được trong lúc chuyển phiên ra Redis.

## 5. Quan sát & đo đạc
- Khi diễn tập: chạy tải đều 20 req/s, ghi số lỗi và thời gian tới khi hết lỗi. Đó là RTO *thật*.
- `HealthyHostCount` theo AZ, `HTTPCode_ELB_5XX`, `DatabaseConnections`.
- Diễn tập khôi phục từ snapshot mỗi quý, đo thời gian.

## 6. Trade-offs & khi nào KHÔNG dùng
| Mức | Chịu được | Chi phí tương đối |
| :--- | :--- | :---: |
| Single-AZ + backup | không gì tức thời; khôi phục hàng giờ | 1× |
| Multi-AZ (bài này) | một máy, một AZ | ~1,5× |
| Multi-region dự phòng | một region, RTO chục phút tới giờ | ~2× |
| Multi-region chủ động | một region, gần như tức thời | > 2×, và khó về nhất quán dữ liệu |

App nội bộ 20 người dùng trong giờ hành chính: Single-AZ + backup đã thử khôi phục là câu trả lời đúng.

## 7. Cạm bẫy production
1. **Chưa từng thử failover** → coi như chưa có.
2. **Health check sâu** gọi DB và dịch vụ ngoài.
3. **Traffic chéo AZ** giữa app và DB: ~$0,01/GB mỗi chiều; không tránh hẳn được, nhưng phải biết.
4. **`prevent_destroy` cho DB ở lab** → quên gỡ, destroy lỗi, tiền chạy tiếp.
5. **Hai AZ ở hai account** không cùng tên vật lý: `ap-southeast-1a` của bạn có thể là `1b` của người khác. So bằng *AZ ID* (`apse1-az1`).

## 8. Liên hệ thực tế công việc
- Vẽ hệ bạn đang làm trong 10 phút. Che từng hộp một: hệ còn chạy không? Hộp nào che vào là hết?

## 9. Self-check — Explain-back
1. Ba tầng, và route mặc định của từng tầng?
2. Kể bốn SPOF *không phải máy chủ*.
3. Vì sao 2 AZ thì mỗi máy nên dưới 50% tải?
4. RDS failover xong mà app vẫn lỗi: ba nguyên nhân?
5. Multi-AZ khác backup thế nào?

## 10. Cheatsheet 1 trang
- public / app / data; NAT và route table theo AZ.
- `min_size ≥ 2`, health check ELB, readiness nông.
- JVM: DNS TTL 5s, connect 3s, socket 30s.
- Mất một AZ: tải / (N−1).
- Dựng → phá thử → destroy.

## 11. Tài liệu tham khảo
- [AWS Well-Architected — Reliability](https://docs.aws.amazon.com/wellarchitected/latest/reliability-pillar/welcome.html) · [Static stability using AZs](https://aws.amazon.com/builders-library/static-stability-using-availability-zones/).
- [RDS Multi-AZ failover](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/Concepts.MultiAZ.Failover.html) · [JVM TTL for DNS lookups](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/jvm-ttl-dns.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
