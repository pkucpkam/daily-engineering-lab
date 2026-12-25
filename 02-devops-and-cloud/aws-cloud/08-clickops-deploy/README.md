---
id: AWS-08
title: "Deploy Project 1 lên AWS bằng tay (ClickOps)"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-08 · Deploy Project 1 lên AWS bằng tay (ClickOps)

> **TL;DR** — Dựng toàn bộ bằng tay *một lần*, ghi lại từng bước. Mục tiêu không phải hệ thống chạy được, mà là **bản runbook** và **danh sách nỗi đau** để hiểu Terraform giải quyết điều gì.
> - Dựng theo chiều phụ thuộc: mạng → SG → DB → máy → ALB → DNS. Xóa theo chiều *ngược lại*.
> - Dễ sai nhất: SG, subnet/route, role, biến môi trường, health check.
> - Tốn nhất khi để quên: ALB, NAT gateway, RDS, IP công khai.
> - Gắn tag `project=lab` cho *mọi thứ*: đó là cách duy nhất để tìm lại mà xóa.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-07](../07-cloudwatch/README.md) |

**Phạm vi bắt buộc**
- ghi lại từng bước thủ công
- danh sách tài nguyên
- điểm đau sẽ tự động hóa ở Năm 2

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Những bước nào dễ sai nhất khi làm tay? → §3.2
- Tài nguyên nào tốn tiền nhất? → §3.3

**Ý tưởng lab / demo**
- Runbook ClickOps đầy đủ + danh sách tài nguyên + teardown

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

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3 | E1, E2, viết bảng tài nguyên dự kiến | có thứ tự dựng và ước tính tiền trên giấy |
| 2 (3 giờ) | §4 | [lab/](./lab/README.md), ghi runbook | app trả lời qua ALB, đọc ghi được DB |
| 3 (2 giờ) | §5–§8 | dựng lại *chỉ theo runbook*, teardown, E5–E8 | lần hai nhanh hơn, và biết chỗ runbook thiếu |

**Hướng tiếp cận:** buổi 3 quan trọng hơn buổi 2. Runbook chỉ được coi là đúng khi người khác, hoặc chính bạn sau một tuần, làm theo mà không phải đoán.

## 1. Vấn đề: tại sao phải biết cái này?

Staging được dựng bằng tay 8 tháng trước. Cần thêm một môi trường giống hệt cho khách lớn. Không ai nhớ đã bấm gì; hai tuần sau, môi trường mới "gần giống", và lỗi chỉ xảy ra ở một bên. Làm tay một lần có chủ đích để cảm nhận đúng cái giá này, rồi không bao giờ làm tay cho production nữa.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nấu một món không có công thức. Lần đầu ngon là may. Runbook là công thức viết tay. Terraform ([IAC-01](../../iac-terraform/01-terraform-core/README.md)) là cái máy nấu đọc công thức.

```mermaid
flowchart LR
    N["1. VPC, subnet, route"] --> SG["2. Security group"]
    SG --> DB["3. RDS"] --> SEC["4. Secret, role"]
    SEC --> LT["5. Launch template"] --> TG["6. Target group, ALB"]
    TG --> ASG["7. ASG"] --> DNS["8. DNS, TLS"] --> AL["9. Alarm, budget"]
```
**Chỗ ẩn dụ không còn đúng:** món hỏng thì đổ đi. Tài nguyên bỏ quên vẫn tính tiền mỗi giờ.

## 3. Cơ chế bên trong

### 3.1 Phạm vi
Bản *thu gọn* của Project 1: một service Spring Boot + PostgreSQL. Redis và Kafka quản lý sẵn (ElastiCache, MSK) đắt hơn phần còn lại cộng lại; ở bài này chạy chúng bằng container trên một máy, hoặc bỏ qua.

### 3.2 Bước nào dễ sai nhất khi làm tay?
| Bước | Lỗi hay gặp | Triệu chứng | Kiểm tra ngay sau bước đó |
| :--- | :--- | :--- | :--- |
| Subnet | gắn nhầm route table | máy không ra internet | xem route của *từng* subnet |
| SG | nguồn là IP thay vì SG; sai cổng | timeout | `nc -zv` từ máy app |
| RDS | sai VPC hoặc subnet group, public = yes | không kết nối được, hoặc lộ | endpoint phân giải ra IP riêng |
| Role | quên gắn instance profile | `Unable to load credentials` | `aws sts get-caller-identity` trên máy |
| Biến môi trường | gõ sai một ký tự | app chết lúc khởi động | log app trước khi gắn ALB |
| Target group | sai đường dẫn, sai cổng | 503 | target `healthy` |
| Vùng | Console tự nhảy sang vùng khác | "tài nguyên biến mất" | góc phải trên Console |

Mẫu chung: lỗi được *gây ra* ở bước 2, *lộ ra* ở bước 7. Vì vậy kiểm tra sau **mỗi** bước.

### 3.3 Tài nguyên nào tốn tiền nhất?
Đơn giá tham khảo us-east-1 (Singapore cao hơn khoảng 10–30%; tra [Pricing Calculator](https://calculator.aws/)), 730 giờ:

| Tài nguyên | Cách tính | $/tháng |
| :--- | :--- | ---: |
| NAT gateway × 1 | 0,045 × 730, chưa tính GB | 33 |
| RDS db.t4g.micro Multi-AZ + 20 GB | 0,032 × 730 + 4,6 | 28 |
| ALB | 0,0225 × 730, chưa tính LCU | 16 |
| EC2 t3.small × 2 | 0,0208 × 730 × 2 | 30 |
| IPv4 công khai × 3 | 0,005 × 730 × 3 | 11 |
| EBS 2 × 20 GB gp3 | 40 × 0,08 | 3 |
| **Tổng** | | **≈ 121** |

Bất ngờ: máy chạy app chỉ chiếm một phần tư. Bỏ NAT (máy ở public subnet, SG chặt, chỉ cho lab) và Single-AZ: còn khoảng $75. Ba giờ lab: khoảng **$0,50**.

### 3.4 Ghi runbook thế nào?
Mỗi bước năm dòng: **mục đích**, **giá trị nhập**, **ID tạo ra**, **lệnh kiểm tra và kết quả mong đợi**, **cách xóa**. Ảnh chụp Console cũ đi sau vài tháng; giá trị và lệnh kiểm tra thì không.

## 4. Code minh họa

### 4.1 Mẫu một bước
```text
Bước 3 — RDS
Mục đích : PostgreSQL cho app, chỉ app vào được
Nhập     : db.t4g.micro, 20 GB gp3, subnet group lab-db (2 AZ private), SG sg-db, public = No, tag project=lab
Tạo ra   : endpoint = ______________   thời gian chờ thực tế = ____ phút
Kiểm tra : từ máy app: nc -zv <endpoint> 5432  → succeeded;  từ laptop → timeout (đúng!)
Xóa      : tắt deletion protection → delete, không final snapshot → xóa subnet group
```

### 4.2 Danh sách tài nguyên từ tag
```bash
aws resourcegroupstaggingapi get-resources --tag-filters Key=project,Values=lab \
  --query 'ResourceTagMappingList[].ResourceARN' --output text | tr '\t' '\n' | sort
```
Lệnh này chỉ thấy thứ *đã gắn tag* (và đôi khi còn hiện thứ vừa xóa): bảng ghi tay vẫn cần.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Kiểm tra sau mỗi bước | không mất nửa ngày truy ngược | khoanh lỗi về một thay đổi |
| Secret trong Secrets Manager/SSM | runbook chia sẻ được | không có mật khẩu trong tài liệu |
| Tag từ đầu | biết tiền thuộc về ai | tìm và xóa được |

### 4.3 Legacy corner
Hệ đang chạy được dựng tay từ lâu: làm bài này *ngược*. Dùng CLI `describe-*` để viết ra trạng thái hiện có, rồi import vào Terraform ([IAC-05](../../iac-terraform/05-drift-import-refactor/README.md)).

## 5. Quan sát & đo đạc
Đo ba con số: thời gian dựng lần 1, lần 2; số lần phải sửa runbook ở lần 2; số khác biệt giữa hai lần dựng (so `describe-*`). Sang bài Terraform, đo lại đúng ba con số này.

## 6. Trade-offs & khi nào KHÔNG dùng
ClickOps hợp lý khi *khám phá* dịch vụ mới, hoặc lúc sự cố (rồi đưa về code trong 24 giờ). Không hợp cho bất cứ thứ gì phải dựng lần thứ hai.

## 7. Cạm bẫy production
1. **Sửa tay "một chút"** trên môi trường quản lý bằng code → drift.
2. **Mật khẩu trong runbook hoặc ảnh chụp.**
3. **Teardown thiếu:** snapshot, EIP, volume, log group còn lại.
4. **Dựng bằng quyền admin** → không biết app *thật sự* cần quyền gì.

## 8. Liên hệ thực tế công việc
- Môi trường nào ở chỗ bạn không ai dám xóa vì không biết dựng lại? Viết runbook cho nó trước.

## 9. Self-check — Explain-back
1. Vì sao lỗi ở bước 2 lộ ra ở bước 7?
2. Ba tài nguyên tốn nhất khi để quên?
3. Năm dòng của một bước runbook?
4. Vì sao phải dựng lần hai?
5. Năm nỗi đau của bạn, và công cụ nào giải quyết từng cái?

## 10. Cheatsheet 1 trang
- Mạng → SG → DB → role → máy → ALB → DNS → alarm. Xóa ngược.
- Tag, vùng, budget alert trước bước 1.
- Kiểm tra cả điều *phải bị chặn*.
- Runbook chưa ai làm theo là bản nháp.

## 11. Tài liệu tham khảo
- [AWS Well-Architected — Operational Excellence](https://docs.aws.amazon.com/wellarchitected/latest/operational-excellence-pillar/welcome.html).
- [AWS Pricing Calculator](https://calculator.aws/) · [Tagging best practices](https://docs.aws.amazon.com/whitepapers/latest/tagging-best-practices/tagging-best-practices.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
