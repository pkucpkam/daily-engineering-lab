---
id: AWS-03
title: "EC2 & Auto Scaling"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-03 · EC2 & Auto Scaling

> **TL;DR** — EC2 là một máy; **Auto Scaling group** là lời hứa "luôn có N máy khỏe". Giá trị lớn nhất của ASG không phải co giãn, mà là *tự thay máy hỏng*.
> - Máy là gia súc, không phải thú cưng: mọi thứ cần để chạy nằm trong AMI + user data. SSH vào sửa tay là mất khi bị thay.
> - Java: bắt đầu với họ `m` (4 GB/vCPU) trên Graviton. Tránh họ `t` cho tải CPU đều: hết credit là chậm.
> - Scale theo **target tracking**; kéo ra nhanh, thu vào chậm.
> - Spot rẻ tới ~70–90% nhưng bị thu hồi sau 2 phút báo trước.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-02](../02-vpc-networking/README.md) |

**Phạm vi bắt buộc**
- instance types
- AMI
- user data
- launch template
- ASG
- scaling policy
- spot

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Chọn instance type cho app Java? → §3.2
- ASG thay instance hỏng thế nào? → §3.4

**Ý tưởng lab / demo**
- ASG 2 instance chạy app, terminate 1 quan sát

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
| 1 (60') | §1–§3.3 | E1, E2 | đọc được tên `m7g.large` và nói nó hợp việc gì |
| 2 (60') | §3.4–§4 | E3, E4 | kể được từng bước từ "máy chết" tới "máy mới nhận traffic" |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | giết một máy và đo được bao lâu thì hồi phục |

**Hướng tiếp cận:** câu kiểm tra cho mọi thiết lập: *nếu máy này biến mất ngay bây giờ thì mất gì?* Đáp án đúng là "không gì cả".

## 1. Vấn đề: tại sao phải biết cái này?

Một máy EC2, app chạy bằng `nohup java -jar`. Ba năm qua mọi người SSH vào chỉnh: tăng heap, cài font, thêm cron. Máy hỏng. Không ai dựng lại được trong một ngày, vì cấu hình thật nằm trong trí nhớ của người đã nghỉ việc.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** ASG như quản lý ca ở quán ăn: luôn cần 3 người. Ai ngất thì gọi người khác thay. Đông thì gọi thêm. Người mới có *sổ tay* (launch template) nên vào việc ngay.

```mermaid
flowchart LR
    LT["Launch template<br/>AMI + loại máy + SG + role + user data"] --> ASG
    ASG["ASG: min 2, mong muốn 2, max 6"] --> A["AZ-a: i-1"]
    ASG --> B["AZ-b: i-2"]
    ALB -->|health check| A & B
    ALB -.->|"báo unhealthy"| ASG
    CW["CPU 60% / số request"] -.-> ASG
```
**Chỗ ẩn dụ không còn đúng:** nhân viên mới vào việc ngay. JVM mới cần 30–90 giây khởi động và vài phút JIT để đạt tốc độ. Kéo thêm máy *sau khi* đã quá tải là muộn.

## 3. Cơ chế bên trong

### 3.1 Tên instance
`m7g.large`: `m` = họ, `7` = thế hệ, `g` = Graviton (ARM), `large` = cỡ (2 vCPU). Chữ khác: `a` = AMD, `i` = Intel, `d` = có đĩa NVMe tại chỗ, `n` = mạng mạnh.

| Họ | GB/vCPU | Dùng cho |
| :--- | :---: | :--- |
| `t` | tùy cỡ | dev, tải thấp ngắt quãng (credit CPU) |
| `m` | 4 | **mặc định** |
| `c` | 2 | tính toán, gateway |
| `r` | 8 | cache, heap lớn, DB |

vCPU là một *hyperthread* trên phần lớn máy Intel/AMD, và là một lõi thật trên Graviton.

### 3.2 Chọn instance type cho app Java?
1. **Đo bộ nhớ thật:** heap + metaspace + stack + direct + hệ điều hành ([CTR-04](../../containers-k8s/04-jvm-in-containers/README.md)). Heap 2,5 GB → tổng khoảng 4 GB → máy 8 GB (`m7g.large`).
2. **CPU:** API chờ I/O cần ít; ≥ 2 vCPU để GC và JIT không giành CPU với request. JVM coi máy dưới 2 CPU hoặc dưới ~1,8 GB là "client class" và chọn SerialGC.
3. **Graviton trước:** giá thấp hơn, JDK 21 chạy ARM tốt; phải kiểm tra thư viện native và build image đa kiến trúc.
4. **Nhiều máy nhỏ hay ít máy lớn?** 2 máy: mất một là mất 50%. 6 máy: mất 17%. Nhưng JVM có phần nền cố định, máy quá nhỏ thì lãng phí. Thường 3–6 máy `large`/`xlarge`.
5. **Load test** trên ứng viên, tính *request mỗi đô la*.

**Họ `t`:** `t3.micro` có mức nền 10% mỗi vCPU, tích credit khi rảnh. Chế độ `unlimited` (mặc định của t3/t4g) không chậm đi mà *tính thêm tiền*. Load test trên máy `t` cho kết quả không lặp lại được.

### 3.3 AMI và user data
| | Nướng sẵn (golden AMI) | User data lúc khởi động |
| :--- | :--- | :--- |
| Máy mới sẵn sàng | nhanh (~1 phút) | chậm (cài JDK, tải jar: 3–5 phút) |
| Rủi ro lúc co giãn | thấp | kho package chết → máy không lên được |
| Công sức | Packer, pipeline | script |

Khuyên: nướng JDK + agent + app vào AMI; user data chỉ đặt cấu hình theo môi trường. User data chạy một lần ở lần boot đầu, bằng root, log ở `/var/log/cloud-init-output.log`. **Không đặt secret** vào đó: ai có quyền mô tả instance, và mọi tiến trình đọc được metadata, đều thấy.

### 3.4 ASG thay instance hỏng thế nào?
1. ASG đọc **EC2 status check** (mặc định), và **ELB health check** nếu bật (*phải tự bật*).
2. Không bật ELB: JVM treo, port chết, máy vẫn "khỏe" với ASG, mãi mãi.
3. Unhealthy → terminate → chạy máy mới theo launch template, cân bằng giữa AZ.
4. **Grace period:** chờ từng này giây sau khi máy lên rồi mới xét. Ngắn hơn thời gian khởi động → máy bị giết *trước khi kịp sống*, lặp vô tận.
5. ALB cho máy cũ thời gian **deregistration delay** (mặc định 300 giây) để xong request dở.

Tổng thời gian hồi phục = phát hiện (interval × số lần) + boot + khởi động app + qua health check. Thường 3–6 phút: vì vậy phải chạy *dư* máy, không phải *vừa đủ*.

### 3.5 Scaling policy
- **Target tracking:** "giữ CPU trung bình 60%" hoặc "500 request/máy/phút". Dùng cái này trước.
- **Step:** bậc thang theo mức vượt.
- **Scheduled:** biết trước 9 giờ sáng đông.
- **Predictive:** học theo chu kỳ.

App I/O-bound: CPU thấp dù đã quá tải → dùng `ALBRequestCountPerTarget`. Thu vào phải chậm hơn kéo ra để không dao động. Nhớ nhân connection DB: 6 máy × pool 20 = 120 ([AWS-04](../04-rds/README.md)).

### 3.6 Spot
Dung lượng thừa, giảm giá sâu, có thể bị đòi lại với **2 phút** báo trước. Dùng cho worker lũy đẳng, CI, batch. Mixed instances policy: nền On-Demand + phần co giãn Spot, *nhiều loại máy* để tránh bị thu hồi cùng lúc. Không đặt DB trên Spot.

## 4. Code minh họa

### 4.1 User data tối thiểu
```bash
#!/bin/bash
set -euo pipefail
dnf install -y java-21-amazon-corretto-headless
aws s3 cp s3://shop-artifacts/app-1.4.2.jar /opt/app/app.jar      # quyền từ instance profile, không có khóa
cat > /etc/systemd/system/app.service <<'UNIT'
[Service]
User=app
ExecStart=/usr/bin/java -XX:MaxRAMPercentage=60 -jar /opt/app/app.jar
Restart=always
SuccessExitStatus=143
TimeoutStopSec=40
[Install]
WantedBy=multi-user.target
UNIT
useradd -r app || true
systemctl enable --now app
```
`systemd` chạy lại app khi *tiến trình* chết (giây); ASG thay máy khi *máy* chết (phút). Cần cả hai.

### 4.2 ASG
```bash
aws autoscaling create-auto-scaling-group --auto-scaling-group-name shop \
  --launch-template LaunchTemplateName=shop,Version='$Latest' --min-size 2 --desired-capacity 2 --max-size 6 \
  --vpc-zone-identifier "$APP_A,$APP_B" --target-group-arns $TG \
  --health-check-type ELB --health-check-grace-period 180
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `min 2` ở 2 AZ | mất một AZ vẫn bán | ASG cân bằng AZ |
| `health-check-type ELB` | app treo cũng được thay | EC2 check chỉ biết máy còn điện |
| `MaxRAMPercentage=60` | không bị OOM giữa giờ cao điểm | chừa chỗ cho phần ngoài heap và agent |

### 4.3 Legacy corner
WAR trên Tomcat 7, session trong RAM: ASG thay máy là khách mất giỏ hàng. Từng bước: đưa session ra Redis/DB; tạm dùng sticky session; nướng AMI từ máy đang chạy *một lần* để có bản dự phòng ngay hôm nay.

## 5. Quan sát & đo đạc
- EC2 *không* gửi metric bộ nhớ và đĩa; cần CloudWatch agent.
- `CPUCreditBalance` cho họ `t`.
- ASG → *Activity history*: vì sao máy bị thay. Đây là nơi đầu tiên nhìn khi "máy cứ bị xóa".
- Thời gian từ `launch` tới `InService`: đo và giảm.

## 6. Trade-offs & khi nào KHÔNG dùng
EC2 + ASG: toàn quyền, phải tự vá hệ điều hành. ECS Fargate: không quản máy, đắt hơn mỗi vCPU. EKS: khi đã cần Kubernetes. Lambda: ngắt quãng, dưới 15 phút. App nhỏ mới: thử Fargate trước.

## 7. Cạm bẫy production
1. **Grace period ngắn** → vòng lặp giết máy.
2. **Log trên đĩa máy** → mất cùng máy; đẩy ra ngoài.
3. **Version `$Latest`** trong launch template: sửa thử là production dùng luôn khi có máy mới. Production nên ghim số.
4. **Scale-in giết máy đang chạy job dài** → lifecycle hook hoặc instance protection.
5. **Quota vCPU** của tài khoản mới rất thấp: `VcpuLimitExceeded` đúng ngày sale.

## 8. Liên hệ thực tế công việc
- Chọn một máy chủ đang chạy. Liệt kê những gì chỉ tồn tại trên đĩa của nó. Danh sách đó là rủi ro.

## 9. Self-check — Explain-back
1. Đọc `r7g.xlarge`.
2. Vì sao họ `t` làm kết quả load test không tin được?
3. EC2 health check và ELB health check khác nhau ở tình huống nào?
4. Các bước và thời gian khi một máy chết.
5. Workload nào hợp Spot?

## 10. Cheatsheet 1 trang
- Java: `m`, Graviton, ≥ 2 vCPU, heap ≤ 60% RAM.
- AMI nướng sẵn; user data mỏng; không secret.
- ASG: ≥ 2 AZ, ELB check, grace > thời gian khởi động.
- Target tracking; ra nhanh, vào chậm.
- Hỏi "máy này mất thì mất gì?".

## 11. Tài liệu tham khảo
- [EC2 instance types](https://aws.amazon.com/ec2/instance-types/) · [Burstable performance](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/burstable-performance-instances.html).
- [Auto Scaling health checks](https://docs.aws.amazon.com/autoscaling/ec2/userguide/ec2-auto-scaling-health-checks.html).
- [Spot best practices](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/spot-best-practices.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
