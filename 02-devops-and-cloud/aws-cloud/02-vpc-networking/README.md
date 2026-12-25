---
id: AWS-02
title: "VPC, subnet, route table, SG, NACL"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-02 · VPC, subnet, route table, SG, NACL

> **TL;DR** — VPC là mạng riêng của bạn. **Public subnet** chỉ khác private ở *một dòng route*: `0.0.0.0/0 → Internet Gateway`.
> - App và DB ở private. Chỉ load balancer ở public.
> - Private ra internet qua **NAT gateway** (đắt), hoặc tới S3/DynamoDB qua **gateway endpoint** (miễn phí).
> - **Security group** nhớ kết nối (stateful), chỉ có Allow. **NACL** không nhớ (stateless), có Deny, theo số thứ tự.
> - Tham chiếu SG bằng SG, đừng bằng IP.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-01](../01-iam-least-privilege/README.md) |

**Phạm vi bắt buộc**
- CIDR
- public vs private subnet
- IGW, NAT gateway
- security group (stateful) vs NACL (stateless)
- VPC endpoint

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- EC2 trong private subnet ra internet thế nào? → §3.3
- SG vs NACL khác nhau ra sao? → §3.4

**Ý tưởng lab / demo**
- Dựng VPC 2 tầng bằng console, vẽ sơ đồ

**Tài liệu gốc gợi ý**
- AWS Well-Architected Framework
- AWS docs
- AWS Skill Builder
- Adrian Cantrill courses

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
| 1 (75') | §1–§3.3 | E1, E2 | chia được `/16` thành 6 subnet trên giấy |
| 2 (60') | §3.4–§4 | E3, E4 | theo được đường đi của một gói tin qua mọi lớp |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | dựng VPC 2 tầng, và *phá* rồi tìm ra lỗi trong 10 phút |

**Hướng tiếp cận:** với mỗi kết nối, viết ra bốn câu hỏi theo thứ tự: *có route không? NACL cho không (cả hai chiều)? SG cho không? có ai lắng nghe không?* 95% lỗi mạng AWS nằm trong bốn câu này.

## 1. Vấn đề: tại sao phải biết cái này?

DB có IP công khai "để dev tiện kết nối", SG mở `0.0.0.0/0` cổng 5432. Vài phút sau đã có máy lạ dò mật khẩu. Hoặc ngược lại: app trong private subnet treo 30 giây khi gọi API ngoài, không lỗi, không log, vì không có đường ra.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** VPC là khu nhà có tường. Subnet là dãy nhà. Route table là biển chỉ đường. Internet gateway là cổng chính. NAT là người đưa thư: nhà bên trong gửi ra được, người ngoài không tự tới. SG là bảo vệ ở *từng cửa nhà*, NACL là chốt ở *đầu dãy*.

```mermaid
flowchart TB
    I((Internet)) --> IGW[Internet Gateway]
    subgraph VPC["VPC 10.0.0.0/16"]
      IGW --> ALB["ALB<br/>public 10.0.0.0/24, 10.0.1.0/24"]
      ALB -->|":8080, SG app cho phép SG alb"| APP["App<br/>private 10.0.10.0/24, 10.0.11.0/24"]
      APP -->|":5432, SG db cho phép SG app"| DB["RDS<br/>private 10.0.20.0/24, 10.0.21.0/24"]
      APP --> NAT["NAT gateway (ở public)"] --> IGW
      APP --> EP["Gateway endpoint"]
    end
    EP --> S3[(S3)]
```
**Chỗ ẩn dụ không còn đúng:** bảo vệ (SG) *nhớ mặt*: ai đã được cho ra thì tự do quay vào. Chốt đầu dãy (NACL) thì không nhớ ai cả.

## 3. Cơ chế bên trong

### 3.1 CIDR
`10.0.0.0/16`: 16 bit đầu cố định, còn 2¹⁶ = 65.536 địa chỉ. `/24` = 256. AWS giữ 5 địa chỉ mỗi subnet → còn 251.

Lập kế hoạch: VPC `/16`, không trùng với công ty, VPC khác, hay mạng Docker mặc định `172.17.0.0/16`: *trùng thì không peering được và không sửa được sau này*. EKS dùng một IP mỗi pod: subnet `/24` cạn nhanh, chọn `/20`.

### 3.2 Public hay private là do route table
| Đích | Public | Private |
| :--- | :--- | :--- |
| `10.0.0.0/16` | local | local |
| `0.0.0.0/0` | **igw-…** | nat-… hoặc không có |

Subnet nằm trọn trong một AZ. Để có IP công khai *và* route tới IGW mới ra internet trực tiếp được; thiếu một là không. Chọn route theo tiền tố dài nhất.

### 3.3 EC2 trong private subnet ra internet thế nào?
1. **NAT gateway** đặt ở *public* subnet, route private `0.0.0.0/0 → nat`. Kết nối chỉ khởi tạo từ trong ra. Mỗi AZ một cái nếu cần chịu lỗi AZ.
2. **VPC endpoint** cho dịch vụ AWS, không cần internet. *Gateway endpoint* (S3, DynamoDB): miễn phí, là một dòng route. *Interface endpoint* (ECR, Secrets Manager, SSM…): một card mạng, tính tiền theo giờ × AZ + GB.
3. **NAT instance**: EC2 nhỏ tự quản (như `fck-nat`): rẻ cho lab, tự lo khi hỏng.
4. **IPv6 + egress-only gateway**: không tốn tiền NAT, nếu đích có IPv6.
5. **Không ra gì cả**: đáp án tốt nhất cho DB.

NAT tính tiền theo giờ *và* theo GB. Kéo image/đọc S3 qua NAT là khoản lãng phí hay gặp nhất ([AWS-09](../09-cost-awareness/README.md)).

### 3.4 SG và NACL khác nhau ra sao?
| | Security group | NACL |
| :--- | :--- | :--- |
| Gắn vào | card mạng (instance, ALB, RDS) | subnet |
| Trạng thái | **stateful**: trả lời tự được qua | **stateless**: phải mở cả chiều về |
| Luật | chỉ Allow; hợp của tất cả | Allow và Deny; theo số thứ tự, khớp đầu tiên thắng |
| Tham chiếu | IP hoặc **SG khác** | chỉ CIDR |
| Mặc định | vào: cấm; ra: cho hết | NACL mặc định cho hết; NACL *tự tạo* cấm hết |

Bẫy stateless: mở cổng 443 vào mà quên cho phép **ra** cổng tạm 1024–65535 → client thấy treo.

Dùng SG cho 99% việc. NACL: chặn một dải IP cụ thể, hoặc lớp phòng thủ thêm theo yêu cầu kiểm toán.

**SG tham chiếu SG:** "db cho phép 5432 từ sg-app". Thêm 20 instance app không phải sửa gì, và máy khác cùng subnet vẫn không vào được.

### 3.5 Vào máy private để gỡ lỗi
**SSM Session Manager**: không mở cổng 22, không khóa SSH, có log. Cần role `AmazonSSMManagedInstanceCore` và đường tới SSM (NAT hoặc interface endpoint). Không dựng bastion nếu không bắt buộc.

### 3.6 Nối VPC
Peering: từng cặp, không bắc cầu (A–B, B–C không cho A–C). Transit Gateway: trung tâm, tính tiền theo kết nối. PrivateLink: chỉ mở *một dịch vụ*, không quan tâm trùng CIDR.

## 4. Code minh họa

### 4.1 Bằng CLI, để thấy từng mảnh
```bash
VPC=$(aws ec2 create-vpc --cidr-block 10.0.0.0/16 --query Vpc.VpcId --output text)
PUB=$(aws ec2 create-subnet --vpc-id $VPC --cidr-block 10.0.0.0/24 --availability-zone ap-southeast-1a --query Subnet.SubnetId --output text)
APP=$(aws ec2 create-subnet --vpc-id $VPC --cidr-block 10.0.10.0/24 --availability-zone ap-southeast-1a --query Subnet.SubnetId --output text)
IGW=$(aws ec2 create-internet-gateway --query InternetGateway.InternetGatewayId --output text)
aws ec2 attach-internet-gateway --vpc-id $VPC --internet-gateway-id $IGW
RT=$(aws ec2 create-route-table --vpc-id $VPC --query RouteTable.RouteTableId --output text)
aws ec2 create-route --route-table-id $RT --destination-cidr-block 0.0.0.0/0 --gateway-id $IGW   # dòng này làm nên "public"
aws ec2 associate-route-table --route-table-id $RT --subnet-id $PUB
```

### 4.2 Security group nối chuỗi
```bash
aws ec2 authorize-security-group-ingress --group-id $SG_ALB --protocol tcp --port 443  --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id $SG_APP --protocol tcp --port 8080 --source-group $SG_ALB
aws ec2 authorize-security-group-ingress --group-id $SG_DB  --protocol tcp --port 5432 --source-group $SG_APP
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| DB không có route ra ngoài | dữ liệu khách không ra được kể cả khi app bị chiếm | không có đường thì không cần luật |
| Hai AZ từ đầu | một AZ hỏng vẫn bán hàng | ALB và RDS đòi ≥ 2 AZ |
| Gateway endpoint cho S3 | giảm hóa đơn | miễn phí, một dòng route |

### 4.3 Legacy corner
Nối trung tâm dữ liệu: Site-to-Site VPN (nhanh có, qua internet) hoặc Direct Connect (đường riêng, chờ hàng tuần). Firewall công ty chỉ cho phép IP cố định: NAT gateway có Elastic IP để đăng ký.

## 5. Quan sát & đo đạc
- **Reachability Analyzer:** hỏi "A tới B được không", trả lời *chặn ở đâu* (có phí mỗi lần phân tích).
- **VPC Flow Logs:** `ACCEPT/REJECT` từng luồng; không có nội dung gói. Có dòng ACCEPT chiều vào, REJECT chiều ra → NACL.
- Triệu chứng: **timeout** = bị chặn hoặc không có route; **connection refused** = tới nơi rồi, không ai lắng nghe.
- Metric NAT: `BytesOutToDestination`, `ErrorPortAllocation` (cạn cổng, 55.000 kết nối đồng thời tới một đích).

## 6. Trade-offs & khi nào KHÔNG dùng
Một NAT chung cho mọi AZ: rẻ hơn, mất AZ đó thì cả hệ mất đường ra, và tốn phí chéo AZ. Môi trường dev: một NAT hoặc NAT instance là đủ. App nhỏ hoàn toàn serverless (Lambda + DynamoDB) có thể không cần VPC.

## 7. Cạm bẫy production
1. **CIDR trùng** với văn phòng → VPN không dùng được.
2. **Chỉ một AZ** "để tiết kiệm" → ALB không tạo được, sau này chuyển rất đau.
3. **Quên DNS:** `enableDnsHostnames` tắt làm interface endpoint private DNS không chạy.
4. **SG `0.0.0.0/0` tạm thời** cho cổng 22/5432.
5. **NAT ở private subnet** → không ra được, và rất khó nhìn ra.

## 8. Liên hệ thực tế công việc
- Xin sơ đồ mạng của hệ bạn đang làm. Đánh dấu cổng nào mở cho `0.0.0.0/0`. Mỗi cái phải có lý do viết ra được.

## 9. Self-check — Explain-back
1. Điều gì làm một subnet thành public?
2. Bốn cách private subnet tới được S3; cách nào rẻ nhất?
3. Stateful và stateless khác nhau trong thực tế ra sao?
4. Timeout và connection refused chỉ tới hai lớp nào?
5. Vì sao tham chiếu SG tốt hơn CIDR?

## 10. Cheatsheet 1 trang
- Route → NACL (hai chiều) → SG → tiến trình.
- 3 tầng × 2 AZ; chỉ ALB ở public.
- S3/DynamoDB: gateway endpoint, luôn luôn.
- SSM thay SSH.
- CIDR: không trùng, chừa rộng.

## 11. Tài liệu tham khảo
- [VPC User Guide](https://docs.aws.amazon.com/vpc/latest/userguide/what-is-amazon-vpc.html) · [NAT gateways](https://docs.aws.amazon.com/vpc/latest/userguide/vpc-nat-gateway.html).
- [Security groups và NACL](https://docs.aws.amazon.com/vpc/latest/userguide/infrastructure-security.html).
- [Gateway endpoints](https://docs.aws.amazon.com/vpc/latest/privatelink/gateway-endpoints.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
