# AWS Cloud cơ bản

AWS cơ bản đủ để deploy Project 1 bằng tay ở Năm 1 — hiểu rõ thứ sẽ tự động hóa bằng Terraform ở Năm 2.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** dựng một ứng dụng ba tầng trên AWS, giải thích từng luồng mạng và quyền, và biết hóa đơn cuối tháng từ đâu ra.

### Bản đồ
```mermaid
flowchart LR
    U[Người dùng] --> R["Route 53"] --> L["ALB: public subnet"]
    L --> E["EC2/ASG: private subnet"] --> D["RDS: private subnet"]
    E --> S["S3"]
    I["IAM: ai được làm gì"] -.-> E & S & D
    C["CloudWatch"] -.-> L & E & D
```
Hai thứ chặn mọi kết nối và phải học đầu tiên: **IAM** (có được phép không?) và **mạng** (có đường đi không?). Lỗi của người mới gần như luôn thuộc một trong hai.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Role | danh tính tạm mượn, không có mật khẩu dài hạn | đừng đặt access key vào server |
| Public subnet | subnet có route tới Internet Gateway | không phải do cái tên |
| Security group | tường lửa có nhớ trạng thái, chỉ có luật cho phép | NACL mới có luật cấm và không nhớ |
| AZ, region | trung tâm dữ liệu tách nhau; vùng địa lý | Multi-AZ không thay thế backup |
| NAT Gateway | cho private subnet đi ra | tính tiền theo giờ **và** theo GB |

### An toàn trước khi bắt đầu
1. Bật MFA cho tài khoản root rồi không dùng nó nữa.
2. Tạo **budget alert** 5–10 USD, làm trước khi tạo bất cứ tài nguyên nào.
3. Mỗi buổi kết thúc bằng teardown. Thứ hay quên: NAT Gateway, Elastic IP, RDS (tự bật lại sau 7 ngày nếu chỉ *stop*), snapshot.

### Thứ tự học
1. [AWS-01](./01-iam-least-privilege/README.md) → [AWS-02](./02-vpc-networking/README.md): học kỹ, vẽ lại được bằng tay.
2. [AWS-03](./03-ec2-autoscaling/README.md) → [AWS-04](./04-rds/README.md) → [AWS-05](./05-s3/README.md) → [AWS-06](./06-alb-route53/README.md) → [AWS-07](./07-cloudwatch/README.md).
3. [AWS-08](./08-clickops-deploy/README.md) tự làm bằng tay một lần, [AWS-09](./09-cost-awareness/README.md), rồi chuyển sang Terraform.

### Tự thí nghiệm
- Cố tình làm hỏng: bỏ một luật security group, một route, một quyền IAM. Ghi lại *mỗi lỗi trông thế nào*. Bảng này quý hơn mọi khóa học.

### Kiểm tra cả chủ đề
<details><summary>EC2 trong private subnet không gọi được API ngoài. Kiểm tra theo thứ tự nào?</summary>

Route của subnet tới NAT → NAT nằm ở *public* subnet và có route tới IGW → security group chiều ra → NACL cả hai chiều → DNS của VPC. Treo rồi timeout nghĩa là mạng; `AccessDenied` nghĩa là IAM.
</details>
<details><summary>Vì sao dùng role thay cho access key?</summary>

Key dài hạn lộ ra là dùng được mãi. Role phát thông tin tạm, tự hết hạn, tự xoay, và gắn với nơi chạy.
</details>

**Bẫy khi học:** học hết 200 dịch vụ. Nắm chắc khoảng 10 dịch vụ trên bản đồ là đủ cho phần lớn hệ thống.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| AWS-01 | [IAM & least privilege](01-iam-least-privilege/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-02 | [VPC, subnet, route table, SG, NACL](02-vpc-networking/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-03 | [EC2 & Auto Scaling](03-ec2-autoscaling/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-04 | [RDS PostgreSQL](04-rds/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-05 | [S3](05-s3/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-06 | [ALB & Route 53](06-alb-route53/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-07 | [CloudWatch: metrics, logs, alarms](07-cloudwatch/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-08 | [Deploy Project 1 lên AWS bằng tay (ClickOps)](08-clickops-deploy/README.md) | Năm 1 · Q4 | ✍️ |
| AWS-09 | [Cost awareness](09-cost-awareness/README.md) | Năm 2 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** AWS Well-Architected Framework · AWS docs · AWS Skill Builder · Adrian Cantrill courses

<!-- CURRICULUM:END -->
