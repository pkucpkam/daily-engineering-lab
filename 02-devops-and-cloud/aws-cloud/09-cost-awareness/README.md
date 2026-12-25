---
id: AWS-09
title: "Cost awareness"
domain: 02-devops-and-cloud/aws-cloud
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [AWS-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-09 · Cost awareness

> **TL;DR** — Hóa đơn cloud là một *metric của kiến trúc*, không phải chuyện của kế toán. Ai thiết kế thì người đó ước tính được.
> - Tiền đến từ ba nguồn: **giờ chạy**, **GB lưu**, **GB di chuyển**. Nguồn thứ ba hay bị quên nhất.
> - NAT gateway tính tiền *hai lần*: theo giờ và theo từng GB đi qua. Traffic tới S3 đi qua NAT là khoản lãng phí kinh điển.
> - Thứ tự tối ưu: **tắt thứ không dùng → chỉnh đúng cỡ → rồi mới mua cam kết**. Làm ngược là khóa lãng phí lại 1–3 năm.
> - Budget alert chỉ *báo*, không *chặn*, và dữ liệu trễ nhiều giờ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-08](../08-clickops-deploy/README.md) |

**Phạm vi bắt buộc**
- đọc billing
- Cost Explorer
- tagging
- rightsizing
- NAT gateway & data transfer — các khoản bất ngờ
- budget alert

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao NAT gateway hay làm hóa đơn tăng vọt? → §3.3
- Ước tính chi phí hạ tầng Project 2? → §3.6

**Ý tưởng lab / demo**
- Thiết lập budget alert + bảng ước tính chi phí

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | nhìn sơ đồ kiến trúc, chỉ ra được từng chỗ "đồng hồ tính tiền" đang quay |
| 2 (60') | §3.5–§6 | E4, E5, E6 | có bảng ước tính Project 2 với ba kịch bản |
| 3 (45') | §7–§10 | [lab/](./lab/README.md), E7, E8 | nhận được email thử từ budget alert |

**Hướng tiếp cận:** với mỗi mũi tên và mỗi hộp trong sơ đồ, hỏi: *đứng yên có mất tiền không? có traffic thì mất thêm bao nhiêu?* Hai cột đó là toàn bộ bài toán.

## 1. Vấn đề: tại sao phải biết cái này?

Tháng trước hóa đơn $400, tháng này $2.900. Không có tính năng mới, traffic không tăng. Ba ngày sau mới tìm ra: một job đồng bộ ảnh chạy trong private subnet đọc 45 TB từ S3 *qua NAT gateway*. Sửa bằng một dòng route, miễn phí. Cái đắt là 30 ngày không ai nhìn.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** một tòa nhà với ba đồng hồ. Đồng hồ điện (giờ chạy) quay cả khi phòng trống. Tiền thuê kho (GB lưu) tăng dần, không ai dọn. Phí vận chuyển (GB di chuyển) tính theo *đoạn đường*: trong cùng tòa miễn phí, sang tòa bên trả một ít, ra khỏi khu trả nhiều.

```mermaid
flowchart LR
    U((Internet)) -->|"vào: $0"| ALB
    ALB -->|"ra internet: ~$0,09/GB"| U
    subgraph AZa["AZ a"]
      ALB[ALB] --> A1[App]
      NAT[NAT gateway]
    end
    subgraph AZb["AZ b"]
      A2[App]
    end
    A1 <-->|"chéo AZ: ~$0,01/GB MỖI chiều"| A2
    A2 -->|"~$0,045/GB xử lý + chéo AZ"| NAT
    NAT --> S3[(S3)]
    A1 -->|"gateway endpoint: $0"| S3
```
**Chỗ ẩn dụ không còn đúng:** hóa đơn điện đến cuối tháng và không đổi được. Ở đây có dữ liệu mỗi ngày và bạn sửa được ngay hôm nay.

## 3. Cơ chế bên trong

> Đơn giá trong bài là giá tham khảo us-east-1, chỉ để thấy *tỉ lệ*. Giá đổi theo vùng và thời gian: tra [Pricing Calculator](https://calculator.aws/) trước khi báo cho ai.

### 3.1 Đọc hóa đơn
Một dòng hóa đơn có bốn trường quan trọng: **service** (EC2), **usage type** (`NatGateway-Bytes`, `BoxUsage:t3.small`, `DataTransfer-Regional-Bytes`), **số lượng**, **đơn giá**. Nhìn theo *service* gây hiểu nhầm: NAT gateway, EBS và data transfer đều hiện trong nhóm "EC2 – Other". Hãy nhóm theo **usage type**.

### 3.2 Cost Explorer: ba câu hỏi, ba cách nhóm
| Câu hỏi | Nhóm theo |
| :--- | :--- |
| Cái gì tăng? | Usage type, theo ngày, so hai tuần |
| Của ai? | Tag `project`, `env`, `owner` |
| Ở đâu? | Linked account, region |

Dữ liệu chậm tới khoảng 24 giờ. Xem bằng giao diện thì miễn phí; mỗi lệnh gọi *API* Cost Explorer mất $0,01, đừng đặt trong vòng lặp.

### 3.3 Vì sao NAT gateway hay làm hóa đơn tăng vọt?
Ba lý do cộng lại:
1. **Phí xử lý theo GB** (~$0,045) áp cho *mọi* byte đi qua, cả chiều vào lẫn chiều ra, kể cả khi đích là dịch vụ AWS cùng vùng.
2. **Nó vô hình.** Developer viết `s3.getObject()`; không có gì trong code nhắc rằng byte đang đi qua NAT.
3. **Traffic máy–máy lớn hơn traffic người dùng nhiều lần:** kéo image, đọc S3, gửi log, sao lưu.

Con số: 45 TB × 1.000 GB × $0,045 = **$2.025**. Cùng traffic đó qua S3 gateway endpoint: **$0**.

Cách tìm: metric `BytesOutToSource` (tải về) và `BytesOutToDestination` (gửi đi) của NAT cho biết *khi nào*; VPC Flow Logs cho biết *máy nào, tới đâu*.

Cách sửa, theo thứ tự: gateway endpoint cho S3/DynamoDB (miễn phí) → cache image, dùng ECR kèm interface endpoint nếu khối lượng đủ lớn → NAT trong từng AZ để không trả thêm phí chéo AZ.

**Khi nào interface endpoint rẻ hơn NAT?** Endpoint ~$0,01/giờ/AZ + $0,01/GB. Hai AZ ≈ $14,6/tháng. Mỗi GB tiết kiệm $0,035 → hòa vốn ở khoảng 420 GB/tháng. Dưới mức đó, thêm endpoint làm *tăng* chi phí.

### 3.4 Các khoản bất ngờ khác
| Khoản | Vì sao bất ngờ | Kiểm tra |
| :--- | :--- | :--- |
| Chéo AZ | $0,01/GB mỗi chiều, tức $0,02 cho một GB đi qua | `DataTransfer-Regional-Bytes` |
| IPv4 công khai | ~$3,65/tháng mỗi địa chỉ, kể cả đang dùng | `PublicIPv4` |
| CloudWatch Logs | nạp ~$0,50/GB; log mức DEBUG 50 GB/ngày = $750/tháng | `DataProcessing-Bytes` |
| Log group không hạn | mặc định giữ mãi | cột Retention |
| Snapshot, volume mồ côi | máy xóa rồi, đĩa còn | volume trạng thái `available` |
| S3 multipart dở dang | không hiện khi `ls` | lifecycle `AbortIncompleteMultipartUpload` |
| RDS tắt | tự bật lại sau 7 ngày | lịch |

### 3.5 Thứ tự tối ưu
1. **Tắt.** Dev chạy 10 giờ × 5 ngày = 50/168 giờ: bớt khoảng 70% tiền *giờ chạy* của dev.
2. **Rightsizing.** CPU p95 dưới 20% *và* bộ nhớ còn dư trong 2 tuần → giảm một cỡ. Nhìn cả hai: CloudWatch không có metric bộ nhớ EC2 nếu không cài agent. Đổi sang Graviton thường rẻ hơn ~20%, app Java cần image arm64.
3. **Spot** cho việc chịu được ngắt (CI, batch).
4. **Cam kết** (Savings Plans, Reserved) cho phần nền *còn lại sau* ba bước trên.

Làm bước 4 trước bước 2: bạn đã trả trước ba năm cho cỡ máy sai.

### 3.6 Ước tính chi phí hạ tầng Project 2?
Project 2 dựng dev/staging/prod ([IAC-09](../../iac-terraform/09-aws-multi-az-architecture/README.md)). Giá us-east-1, 730 giờ, prod tối thiểu:

| Khoản | dev (Single-AZ, 50 giờ/tuần) | staging (thu nhỏ của prod) | prod (Multi-AZ) |
| :--- | ---: | ---: | ---: |
| NAT gateway | 0 (dùng NAT instance ~1) | 33 (× 1) | 66 (× 2) |
| ALB | 5 | 16 | 18 (kèm LCU) |
| EC2 t3.small | 5 (× 1) | 30 (× 2) | 30 (× 2) |
| RDS db.t4g | micro Single-AZ 4 + đĩa 2 | micro Multi-AZ 28 | small Multi-AZ 52 |
| IPv4, EBS | 3 | 11 | 20 |
| Log, metric, secret | 1 | 5 | 15 |
| Data transfer | 0 | 2 | 10 |
| **Cộng, làm tròn** | **≈ 21** | **≈ 125** | **≈ 211** |

Tổng khoảng **$360/tháng nếu để chạy suốt**. Bạn không cần thế: dựng prod 3 giờ để demo rồi `destroy` tốn dưới $1. Đây là lý do thực tế nhất để có Terraform khi học.

Ước tính đúng cần **khoảng**, không phải một số: kịch bản thấp / kỳ vọng / cao, kèm giả định (request/giây, KB mỗi response, GB log mỗi ngày). Người đọc cãi với giả định, không cãi với tổng.

### 3.7 Tag và budget
Tag phải được **kích hoạt** trong Billing làm *cost allocation tag* thì mới hiện trong báo cáo, và chỉ có tác dụng từ lúc kích hoạt, không tính ngược. Đặt bằng `default_tags` của Terraform để không ai quên.

Budget: đặt ngưỡng theo **thực tế** (50%, 80%, 100%) và theo **dự báo** (100%). Budget *không dừng* tài nguyên. Budget actions có thể gắn policy cấm tạo thêm, nhưng thứ đang chạy vẫn chạy. Bật thêm Cost Anomaly Detection: nó bắt được trường hợp "tăng bất thường nhưng vẫn dưới ngân sách".

## 4. Code minh họa

### 4.1 Sai: private subnet đọc S3 qua NAT
```hcl
resource "aws_route" "private_out" {
  route_table_id         = aws_route_table.private.id
  destination_cidr_block = "0.0.0.0/0"
  nat_gateway_id         = aws_nat_gateway.main.id   # S3 cũng đi đường này: $0,045/GB
}
```

### 4.2 Đúng: thêm gateway endpoint
```hcl
resource "aws_vpc_endpoint" "s3" {
  vpc_id            = aws_vpc.main.id
  service_name      = "com.amazonaws.${var.region}.s3"
  vpc_endpoint_type = "Gateway"
  route_table_ids   = [aws_route_table.private.id]   # thêm route cụ thể hơn 0.0.0.0/0 nên được chọn trước
}
```

### 4.3 Budget bằng code
```hcl
resource "aws_budgets_budget" "monthly" {
  name         = "lab-monthly"
  budget_type  = "COST"
  limit_amount = "20"
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 80
    threshold_type             = "PERCENTAGE"
    notification_type          = "FORECASTED"
    subscriber_email_addresses = [var.alertEmail]
  }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Cảnh báo theo dự báo | biết trước khi tiền mất | số thực tế chạm 100% thì đã muộn |
| Gateway endpoint mặc định trong module VPC | không ai phải nhớ | miễn phí, không có lý do để tắt |
| Tag bằng `default_tags` | chia được tiền theo đội | một chỗ, áp cho mọi tài nguyên hỗ trợ tag |

### 4.4 Legacy corner
Hệ on-premise trả tiền *trước* (mua máy), cloud trả tiền *theo dùng*. Bê nguyên JBoss 16 GB heap chạy 24/7 lên EC2 cùng cỡ thường **đắt hơn** máy cũ đã khấu hao. Khi trình bày phương án chuyển đổi, tính cả: license, điện, người trực, và chi phí *của việc không co giãn được*.

## 5. Quan sát & đo đạc
- **Chi phí đơn vị:** $/1.000 đơn hàng. Tổng tăng mà đơn vị giảm là tăng trưởng lành mạnh.
- Tỉ lệ chi phí không có tag: mục tiêu dưới 5%.
- Chi phí mỗi ngày trên dashboard cạnh latency, không nằm trong email của kế toán.

## 6. Trade-offs & khi nào KHÔNG dùng
Một NAT thay vì ba bớt $66/tháng, đổi lại mất đường ra khi AZ đó hỏng. Dev: đồng ý. Prod: thường là không.

Đừng tối ưu khi khoản tiết kiệm nhỏ hơn công bỏ ra: hai ngày công để bớt $15/tháng thì nhiều năm mới hòa.

## 7. Cạm bẫy production
1. **Mua cam kết trước khi rightsizing.**
2. **Tin budget sẽ chặn** — nó chỉ gửi email, vào hộp thư không ai đọc.
3. **Khóa AWS lộ** → máy đào coin ở vùng bạn không bao giờ mở. Xem hóa đơn *mọi vùng*; chặn vùng không dùng bằng SCP.
4. **Tắt log để tiết kiệm** rồi mù khi có sự cố. Giảm mức log và thời gian giữ trước.
5. **Kafka/Cassandra trải ba AZ** mà quên phí nhân bản chéo AZ: có thể lớn hơn tiền máy. Bật đọc từ replica cùng AZ.

## 8. Liên hệ thực tế công việc
- Bạn có biết hệ mình đang làm tốn bao nhiêu mỗi tháng, và *trên mỗi giao dịch* không? Nếu không ai trong đội biết, đó là phát hiện đầu tiên.

## 9. Self-check — Explain-back
1. Ba nguồn chi phí và một ví dụ cho mỗi nguồn?
2. Vì sao đọc S3 từ private subnet có thể mất tiền?
3. Khi nào interface endpoint *đắt hơn* NAT?
4. Vì sao rightsizing phải đứng trước cam kết?
5. Budget alert không làm được điều gì?

## 10. Cheatsheet 1 trang
- Nhóm theo **usage type**, theo ngày.
- NAT: giờ + GB. S3/DynamoDB → gateway endpoint, $0.
- Tắt → đúng cỡ → Spot → cam kết.
- Ước tính = giả định + ba kịch bản.
- Tag phải kích hoạt; budget theo dự báo; anomaly detection bật.

## 11. Tài liệu tham khảo
- [AWS Well-Architected — Cost Optimization](https://docs.aws.amazon.com/wellarchitected/latest/cost-optimization-pillar/welcome.html).
- [NAT gateway pricing](https://aws.amazon.com/vpc/pricing/) · [EC2 data transfer](https://aws.amazon.com/ec2/pricing/on-demand/) · [Gateway endpoints](https://docs.aws.amazon.com/vpc/latest/privatelink/gateway-endpoints.html).
- [AWS Budgets](https://docs.aws.amazon.com/cost-management/latest/userguide/budgets-managing-costs.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
