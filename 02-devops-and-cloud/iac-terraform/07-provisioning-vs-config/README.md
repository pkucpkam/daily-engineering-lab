---
id: IAC-07
title: "Provisioning vs Configuration management vs Immutable image"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-07 · Provisioning vs Configuration management vs Immutable image

> **TL;DR** — Có ba thời điểm để đưa phần mềm lên máy: **lúc build image**, **lúc máy khởi động**, **khi máy đang chạy**. Càng dời về trước càng dễ đoán và càng nhanh lúc cần co giãn.
> - *Immutable*: không sửa máy đang chạy; dựng image mới và thay máy. Lùi bản = chạy image cũ.
> - Image chứa thứ *giống nhau ở mọi nơi*. Cấu hình môi trường và bí mật vào lúc khởi động.
> - Immutable không xóa được state: DB vẫn cần đường riêng.
> - Đã dùng Kubernetes thì Ansible lùi xuống lớp dưới: dựng node, thiết bị mạng, hệ không container hóa được.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-06](../06-ansible-fundamentals/README.md) |

**Phạm vi bắt buộc**
- mutable vs immutable infrastructure
- Packer
- cloud-init
- khi nào cần Ansible trong thế giới container

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Immutable infrastructure giải quyết vấn đề gì? → §3.2
- Còn cần Ansible khi đã dùng K8s? → §3.5

**Ý tưởng lab / demo**
- Build AMI bằng Packer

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | xếp được 10 việc cài đặt vào đúng thời điểm |
| 2 (45') | §3.4–§6 | E4, E5 | tính được "từ lúc cần máy tới lúc phục vụ" cho ba cách |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | build AMI, đo thời gian khởi động, lùi bản |

**Hướng tiếp cận:** với mỗi thứ cần có trên máy, hỏi hai câu: *nó khác nhau giữa các môi trường không? mất bao lâu để cài?* Hai câu đó quyết định chỗ đặt.

## 1. Vấn đề: tại sao phải biết cái này?

Traffic tăng, ASG bật máy mới. User data chạy `dnf update`, tải JDK, tải jar: 6 phút. Tới lúc máy sẵn sàng thì đợt cao điểm đã qua. Tệ hơn: hôm đó kho gói bị lỗi, *mọi* máy mới đều không lên được. Và máy tạo hôm nay có bản vá khác máy tạo tháng trước: "chỉ web-7 bị lỗi".

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** cơm hộp và nấu tại bàn. Cơm hộp (image) nấu sẵn, kiểm tra một lần, mang ra ăn ngay. Nấu tại bàn (user data) linh hoạt, nhưng chờ lâu và mỗi bàn một vị. Sửa món khi khách đang ăn (Ansible trên máy sống) thì có lúc cần, không nên là thói quen.

```mermaid
flowchart LR
    subgraph B["Build (CI, một lần)"]
      P["Packer + Ansible<br/>OS, vá, JDK, agent, app"] --> AMI["AMI v42"]
    end
    subgraph S["Boot (mỗi máy, giây)"]
      AMI --> CI2["cloud-init<br/>env, đọc secret"] --> UP["phục vụ"]
    end
    subgraph R["Run (tránh)"]
      UP -.->|"sửa tay / Ansible"| D["drift"]
    end
    AMI2["AMI v43"] ==>|"thay máy"| UP
```
**Chỗ ẩn dụ không còn đúng:** cơm hộp để lâu thì hỏng thấy rõ. Image cũ vẫn chạy tốt, chỉ là đầy lỗ hổng chưa vá.

## 3. Cơ chế bên trong

### 3.1 Ba khái niệm
| | Trả lời câu hỏi | Công cụ |
| :--- | :--- | :--- |
| Provisioning | có những tài nguyên nào? | Terraform |
| Configuration management | bên trong máy đang sống có gì? | Ansible, Puppet |
| Image building | máy *sinh ra* đã có gì? | Packer, Docker, EC2 Image Builder |

Chúng ghép với nhau: Packer gọi Ansible để build AMI, Terraform dùng AMI đó để tạo ASG.

### 3.2 Immutable infrastructure giải quyết vấn đề gì?
1. **Drift trong máy.** Không ai sửa máy đang chạy thì không có gì để lệch. Máy sống tối đa vài tuần.
2. **"Chạy ở staging mà prod thì không".** Cùng một AMI ID đi qua các môi trường: bit giống hệt.
3. **Lùi bản.** Trỏ lại AMI cũ. Không có "gỡ cài đặt", vốn hiếm khi gỡ sạch.
4. **Khởi động nhanh và ít phụ thuộc.** Lúc co giãn không cần kho gói, không cần internet.
5. **Điều tra.** Tách máy lỗi ra để xem, máy mới thay chỗ.

Cái giá: đổi một dòng cấu hình cũng phải build (5–15 phút) và thay máy; cần pipeline tốt; cần dọn image cũ.

Điều nó *không* giải quyết: dữ liệu. DB, file tải lên, phiên trong bộ nhớ phải nằm ngoài máy, nếu không "thay máy" nghĩa là "mất dữ liệu". Muốn immutable, trước hết app phải stateless.

### 3.3 Đặt gì ở đâu?
| Thứ | Build | Boot | Run |
| :--- | :---: | :---: | :---: |
| OS, bản vá, JDK, agent | ✔ | | |
| Jar của app | ✔ (nhanh nhất) | được nếu đổi rất thường xuyên | |
| URL của DB, tên môi trường | | ✔ | |
| Bí mật | **không bao giờ** | đọc từ kho | ✔ xoay vòng |
| Cờ tính năng, mức log | | | ✔ |

Ghi URL của DB vào image là mất tính chất "cùng image qua mọi môi trường". Ghi bí mật vào image là phát nó cho mọi ai đọc được AMI hoặc snapshot.

**Mức độ nấu sẵn:** AMI đầy đủ (app bên trong), AMI nền (OS + JDK, app tải lúc boot), AMI gốc (cài hết lúc boot). Thời gian khởi động giảm dần theo mức nấu sẵn, thời gian build tăng dần.

### 3.4 cloud-init
Chương trình chạy trong máy ở lần khởi động đầu, đọc *user data*. Script bắt đầu bằng `#!` hoặc `#cloud-config`. Mặc định chỉ chạy **lần đầu**, không chạy lại khi reboot. Log: `/var/log/cloud-init-output.log`. User data đọc được từ trong máy và qua API (`describe-instance-attribute`): không chứa bí mật.

Lỗi trong user data không làm máy "hỏng" trong mắt EC2: máy vẫn `running`. Phải có health check ở ALB thì ASG mới biết mà thay.

### 3.5 Còn cần Ansible khi đã dùng K8s?
Container chính là immutable image ở cỡ nhỏ: Dockerfile thay Packer + role, kubelet thay systemd, Deployment thay `serial: 1`. Phần *app* không cần Ansible nữa. Vẫn còn chỗ:

1. **Lớp dưới K8s** nếu tự dựng cluster: chuẩn bị node, kernel, containerd (kubespray viết bằng Ansible). EKS managed node group: gần như không.
2. **Thứ không vào container:** DB trên máy riêng, thiết bị mạng, hệ cũ, máy Windows.
3. **Build image nền** cho node (chạy bên trong Packer).
4. **Việc vận hành theo lượt:** thu thập chẩn đoán trên 50 máy.

Đừng dùng Ansible để `kubectl apply` hàng loạt nếu đã có GitOps: hai nguồn sự thật.

### 3.6 Packer
Bật một máy tạm từ image gốc → chạy provisioner (shell, Ansible) → tạo snapshot/AMI → xóa máy tạm. Kết quả là một ID. Gắn tag commit SHA để truy ngược được "máy này chạy code nào".

## 4. Code minh họa

### 4.1 Sai
```bash
#!/bin/bash
dnf update -y                                         # mỗi máy một bộ phiên bản khác nhau
dnf install -y java-21-amazon-corretto-headless       # phụ thuộc kho gói lúc co giãn
aws s3 cp s3://artifacts/app-latest.jar /opt/app.jar  # "latest": không lùi được, không truy được
echo "DB_PASSWORD=s3cret" >> /etc/app.env             # ai có DescribeInstanceAttribute là đọc được
```

### 4.2 Đúng: Packer
```hcl
packer {
  required_plugins {
    amazon  = { source = "github.com/hashicorp/amazon", version = "~> 1.3" }
    ansible = { source = "github.com/hashicorp/ansible", version = "~> 1.1" }
  }
}

variable "gitSha" { type = string }

source "amazon-ebs" "app" {
  region        = "ap-southeast-1"
  instance_type = "t3.small"
  ssh_username  = "ec2-user"
  ami_name      = "orders-${var.gitSha}-${formatdate("YYYYMMDDhhmm", timestamp())}"
  source_ami_filter {
    filters     = { name = "al2023-ami-2023.*-x86_64", virtualization-type = "hvm" }
    owners      = ["amazon"]            # thiếu owners → có thể lấy phải AMI giả của người lạ
    most_recent = true
  }
  tags = { gitSha = var.gitSha, project = "lab" }
}

build {
  sources = ["source.amazon-ebs.app"]
  provisioner "ansible" { playbook_file = "image.yml" }
  provisioner "shell" {
    inline = [
      "java -version",
      "test -f /opt/app/current.jar",             # kiểm tra trước khi đóng gói
      "sudo cloud-init clean --logs",
      "sudo rm -f /etc/ssh/ssh_host_* /home/ec2-user/.ssh/authorized_keys"
    ]
  }
  post-processor "manifest" { output = "manifest.json" }
}
```
User data còn lại rất ngắn:
```bash
#!/bin/bash
set -euo pipefail
echo "APP_ENV=prod" > /etc/app.env
echo "DB_SECRET_ID=prod/orders/db" >> /etc/app.env    # TÊN bí mật; app tự đọc bằng role của máy
systemctl enable --now app
```

### 4.3 Terraform thay máy
```hcl
resource "aws_launch_template" "app" {
  name_prefix   = "orders-"
  image_id      = var.amiId                 # truyền vào tường minh, không most_recent
  instance_type = "t3.small"
  user_data     = base64encode(file("${path.module}/boot.sh"))
}

resource "aws_autoscaling_group" "app" {
  min_size            = 2
  max_size            = 6
  vpc_zone_identifier = var.subnetIds
  health_check_type   = "ELB"
  launch_template {
    id      = aws_launch_template.app.id
    version = aws_launch_template.app.latest_version
  }
  instance_refresh {
    strategy = "Rolling"
    preferences {
      min_healthy_percentage = 100
      max_healthy_percentage = 150
      auto_rollback          = true
    }
  }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| App nằm trong AMI | kịp đợt tăng tải | boot không tải gì |
| `amiId` là biến | lùi bản bằng một dòng | plan không đổi khi có AMI mới |
| Xóa host key trước khi đóng gói | — | nếu không, mọi máy dùng chung khóa SSH máy chủ |

### 4.4 Legacy corner
Máy JBoss 6 năm tuổi, uptime 900 ngày. Bước đi: (1) Ansible chỉ đọc để kiểm kê; (2) viết role dựng được máy *tương đương*; (3) dùng role đó để build image; (4) chạy máy mới song song, chuyển traffic. Bước 2 là chỗ lộ ra mọi thứ không ai ghi lại. Nếu chưa bỏ được máy cũ, ít nhất hãy khởi động lại nó định kỳ: máy 900 ngày chưa reboot là máy không ai biết có lên lại được không.

## 5. Quan sát & đo đạc
- **Thời gian tới sẵn sàng:** từ ASG quyết định tới target healthy. Tách: boot OS, cloud-init (`cloud-init analyze blame`), JVM.
- **Tuổi máy** lớn nhất và **tuổi AMI**: mục tiêu dưới 30 ngày để bản vá đi theo.
- Tỉ lệ máy sinh ra lỗi.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Sửa tại chỗ (Ansible) | AMI immutable | Container |
| :--- | :--- | :--- | :--- |
| Đưa một thay đổi nhỏ | phút | 10–20 phút | phút |
| Lùi | chạy lại bản cũ, không chắc sạch | chắc chắn | chắc chắn |
| Drift | có | không | không |
| Khởi động | — | chục giây tới phút | giây |
| Cần | SSH | pipeline image | registry, orchestrator |

Vài máy on-premise, không có API tạo máy: Ansible là lựa chọn đúng, đừng ép immutable.

## 7. Cạm bẫy production
1. **Bí mật trong AMI** hoặc trong user data.
2. **`most_recent = true`** trong Terraform → plan bất ngờ thay cả đội máy.
3. **AMI không ai build lại** → "immutable" thành "không bao giờ vá". Đặt lịch build hằng tuần.
4. **Snapshot tích lại:** xóa AMI không tự xóa snapshot của nó.
5. **SSH vào sửa "một lần thôi"** trên máy immutable: máy bị thay, bản sửa biến mất, lỗi quay lại.
6. **Log chỉ nằm trên máy** → thay máy là mất chứng cứ.

## 8. Liên hệ thực tế công việc
- Nếu máy chủ quan trọng nhất ở chỗ bạn cháy hôm nay, dựng lại mất bao lâu? Con số đó là thước đo thật của bài này.

## 9. Self-check — Explain-back
1. Ba thời điểm đưa phần mềm lên máy, và quy tắc chọn?
2. Immutable giải quyết drift bằng cách nào?
3. Vì sao app phải stateless trước?
4. Đã có K8s, Ansible còn làm gì?
5. Vì sao không đặt URL của DB vào image?

## 10. Cheatsheet 1 trang
- Giống nhau + chậm → build. Khác nhau + nhanh → boot.
- Bí mật: chỉ *tên* của nó.
- AMI ID truyền tường minh, tag git SHA.
- Build lại theo lịch để vá.
- Không SSH để sửa; sửa image.

## 11. Tài liệu tham khảo
- [Packer docs](https://developer.hashicorp.com/packer/docs) · [cloud-init docs](https://cloudinit.readthedocs.io/) · [ASG instance refresh](https://docs.aws.amazon.com/autoscaling/ec2/userguide/asg-instance-refresh.html).
- Kief Morris, *Infrastructure as Code* (O'Reilly).
- Martin Fowler, [ImmutableServer](https://martinfowler.com/bliki/ImmutableServer.html) · [PhoenixServer](https://martinfowler.com/bliki/PhoenixServer.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-08](../08-secrets-vault/README.md)
