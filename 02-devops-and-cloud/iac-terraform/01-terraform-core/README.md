---
id: IAC-01
title: "Terraform core: provider, resource, lifecycle"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-01 · Terraform core: provider, resource, lifecycle

> **TL;DR** — Terraform so ba thứ: **code** (điều bạn muốn), **state** (điều nó nhớ), **thực tế** (điều API trả về). `plan` là danh sách việc để thực tế khớp code.
> - Thứ tự tạo suy ra từ *tham chiếu* giữa các resource, không phải thứ tự dòng.
> - Trong plan, tìm `-/+` và `must be replaced` trước tiên. Đó là chỗ mất dữ liệu.
> - `count` định danh bằng **số thứ tự**, `for_each` bằng **khóa**. Xóa phần tử giữa của `count` làm mọi thứ sau nó xê dịch.
> - Plan sạch không đảm bảo apply thành công, và apply **không có rollback**.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |

**Phạm vi bắt buộc**
- HCL
- provider
- resource, data source
- dependency graph
- plan/apply
- lifecycle (create_before_destroy, prevent_destroy)
- count vs for_each

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- count và for_each khác nhau gây hậu quả gì khi xóa phần tử giữa? → §3.5
- plan an toàn mà apply vẫn lỗi vì sao? → §3.6

**Ý tưởng lab / demo**
- Dựng VPC + EC2 đơn giản bằng Terraform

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
| 1 (75') | §1–§3.4 | E1, E2, E3 | đọc một plan và nói được *từng dòng* sẽ gây ra gì |
| 2 (60') | §3.5–§5 | [lab phần A](./lab/README.md) (không cần AWS), E4, E5 | tự gây ra và giải thích được bẫy `count` |
| 3 (90') | §6–§10 | lab phần B, E6–E8 | dựng và xóa VPC + EC2 bằng hai lệnh |

**Hướng tiếp cận:** đừng học thuộc resource, tài liệu provider luôn ở đó. Học *vòng lặp*: sửa code → đọc plan → đoán → apply → so với đoán.

## 1. Vấn đề: tại sao phải biết cái này?

Ở [AWS-08](../../aws-cloud/08-clickops-deploy/README.md) bạn dựng tay mất vài giờ và lần hai vẫn khác lần một. Script `aws ec2 create-…` thì chạy lại lần hai sẽ tạo thêm một bộ nữa. Cái cần là mô tả **trạng thái mong muốn**, để máy tự tính ra việc phải làm.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** bản vẽ nhà (code), sổ của thầu (state), và ngôi nhà thật. Mỗi lần gọi, thầu đi xem nhà, đối chiếu với sổ và bản vẽ, rồi đưa bạn danh sách việc. Bạn ký thì mới làm.

```mermaid
flowchart LR
    C["Code .tf<br/>mong muốn"] --> D{"plan:<br/>so sánh"}
    S["State<br/>đã biết"] --> D
    R["API AWS<br/>thực tế"] -->|refresh| S
    D --> P["+ tạo · ~ sửa tại chỗ<br/>-/+ thay · - xóa"]
    P -->|"apply (người duyệt)"| R
    R -->|"ghi ID, thuộc tính"| S
```
**Chỗ ẩn dụ không còn đúng:** thầu thật thấy căn phòng lạ sẽ hỏi. Terraform *không nhìn thấy* thứ không có trong state: máy bạn tạo tay nằm ngay cạnh, plan vẫn báo "No changes".

## 3. Cơ chế bên trong

### 3.1 Các mảnh ghép
| Khối | Vai trò |
| :--- | :--- |
| `terraform` | phiên bản Terraform, provider, backend |
| `provider` | plugin dịch resource thành lời gọi API |
| `resource` | thứ Terraform *sở hữu*: tạo, sửa, xóa |
| `data` | chỉ *đọc* thứ đã có |
| `variable`, `locals`, `output` | vào, tính trung gian, ra |

`terraform init` tải provider và ghi `.terraform.lock.hcl` (phiên bản + hash). **Commit file lock**: không có nó, CI có thể dùng provider mới hơn máy bạn và ra plan khác. **Không commit** thư mục `.terraform/`, file state, và tfvars có bí mật.

### 3.2 Đồ thị phụ thuộc
`subnet_id = aws_subnet.app.id` vừa lấy giá trị vừa tạo cạnh: subnet trước, máy sau. Không liên quan thì chạy song song (mặc định 10). Xóa đi ngược đồ thị.

`depends_on` dành cho phụ thuộc *không thấy trong giá trị*, ví dụ máy khởi động cần policy đã gắn vào role. Lạm dụng nó làm plan bi quan (nhiều giá trị thành "known after apply") và chậm.

### 3.3 Đọc plan
| Ký hiệu | Nghĩa | Phản xạ |
| :---: | :--- | :--- |
| `+` | tạo | kiểm tra số lượng |
| `~` | sửa tại chỗ | có khởi động lại không? |
| `-/+` | **xóa rồi tạo** | **dừng lại**, tìm dòng `# forces replacement` |
| `+/-` | tạo rồi xóa | có đủ chỗ/quota, tên có trùng không? |
| `-` | xóa | có dữ liệu không? |

Thuộc tính nào buộc thay thế do API quyết định: đổi `ami` của EC2 → thay; đổi `instance_type` → sửa tại chỗ, nhưng phải dừng máy; đổi AZ của subnet → thay, kéo theo mọi thứ bên trong.

### 3.4 `lifecycle`
- **`create_before_destroy`**: tạo cái mới trước. Cần khi có thứ khác đang trỏ vào (launch template, SG, chứng chỉ TLS). Tên phải không trùng → dùng `name_prefix`.
- **`prevent_destroy`**: plan nào định xóa đều *lỗi*. Đặt cho DB, bucket. Hạn chế: xóa luôn khối resource khỏi code thì dòng này cũng biến mất theo. Vì vậy bật thêm bảo vệ phía AWS (`deletion_protection`).
- **`ignore_changes`**: bỏ qua thuộc tính do *thứ khác* quản lý (ASG đổi `desired_capacity`). Dùng cho thứ mình không hiểu vì sao đổi là giấu drift.

### 3.5 `count` và `for_each` khác nhau gây hậu quả gì khi xóa phần tử giữa?
Terraform nhận ra một resource bằng **địa chỉ**. Với `count`, địa chỉ là chỉ số:

```text
names = ["a","b","c"]            names = ["a","c"]        (bỏ b)
queue[0] = a                     queue[0] = a             giữ
queue[1] = b                     queue[1] = c             ← b phải "biến thành" c: thay thế!
queue[2] = c                                              ← c bị xóa
```
Bạn muốn xóa *một*, plan ra: thay 1, xóa 1. `c` thật bị xóa rồi tạo lại. Nếu đó là đĩa hoặc DB thì dữ liệu của `c`, thứ bạn không hề đụng tới, mất. Còn có thể *lỗi trùng tên*: `queue[1]` mới tên `c` được tạo khi `queue[2]` cũ tên `c` chưa xóa xong.

Với `for_each`, địa chỉ là khóa: `queue["a"]`, `queue["b"]`, `queue["c"]`. Bỏ `b` → plan: xóa đúng 1.

Quy tắc: **`count` chỉ cho 0 hoặc 1** (`count = var.enabled ? 1 : 0`) hoặc các bản giống hệt nhau. Còn lại dùng `for_each` với khóa *có nghĩa và không đổi*. Khóa phải biết được lúc plan: không dùng ID vừa sinh ra. Đổi từ `count` sang `for_each` mà không mất gì: khối `moved` ([IAC-05](../05-drift-import-refactor/README.md)).

### 3.6 Plan an toàn mà apply vẫn lỗi vì sao?
Plan so sánh *dữ liệu*, không thử thực hiện. Những thứ chỉ API biết lúc làm thật:

| Nguyên nhân | Ví dụ |
| :--- | :--- |
| Quyền | đọc được nhưng không có `ec2:RunInstances` |
| Hạn mức | quá số vCPU, số EIP |
| Hết chỗ | `InsufficientInstanceCapacity` ở AZ đó |
| Trùng tên | tên bucket S3 đã có người dùng *toàn cầu* |
| Thực tế đổi giữa plan và apply | đồng nghiệp sửa tay |
| Luật nghiệp vụ của API | CIDR chồng nhau, subnet không cùng VPC |
| Chưa lan truyền | role vừa tạo, dịch vụ khác chưa thấy |

**Khi lỗi giữa chừng:** không có rollback. Thứ đã tạo thì *đã tạo* và được ghi vào state. Resource tạo dở có thể bị đánh dấu **tainted**, lần sau sẽ được thay. Việc cần làm: đọc lỗi, sửa, `plan` lại, `apply` tiếp. Đừng xóa state để "làm lại từ đầu": bạn sẽ có một bộ tài nguyên mồ côi.

Giảm rủi ro: `apply` đúng file plan đã duyệt; chia nhỏ thay đổi; apply ở môi trường giống hệt trước.

## 4. Code minh họa

### 4.1 Sai
```hcl
variable "queueNames" { default = ["orders", "emails", "audit"] }

resource "aws_sqs_queue" "work" {
  count = length(var.queueNames)          # bỏ "emails" → "audit" bị xóa rồi tạo lại, mất message
  name  = var.queueNames[count.index]
}
```

### 4.2 Đúng
```hcl
terraform {
  required_version = ">= 1.11"
  required_providers {
    aws = { source = "hashicorp/aws", version = "~> 6.0" }   # nhận 6.x, không nhận 7.0
  }
}

provider "aws" {
  region = var.region
  default_tags { tags = { project = "lab", managedBy = "terraform" } }
}

variable "queues" {
  type = map(object({ retentionSeconds = number }))
  default = {
    orders = { retentionSeconds = 1209600 }
    emails = { retentionSeconds = 86400 }
  }
}

resource "aws_sqs_queue" "work" {
  for_each                  = var.queues
  name                      = each.key
  message_retention_seconds = each.value.retentionSeconds
}

output "queueUrls" { value = { for name, queue in aws_sqs_queue.work : name => queue.url } }
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `for_each` theo tên | thêm/bớt một hàng đợi không đụng cái khác | địa chỉ ổn định |
| Khóa phiên bản provider | tuần sau chạy lại vẫn ra kết quả này | bản major đổi mặc định và tên thuộc tính |
| Tag mặc định | chia tiền, dọn dẹp | một chỗ duy nhất |

Tên biến trong repo viết camelCase cho đồng nhất với code; cộng đồng Terraform thường dùng `snake_case`. Ở công ty, theo quy ước của đội.

### 4.3 Lệnh hằng ngày
```bash
terraform fmt -recursive && terraform validate
terraform plan -out=tfplan        # lưu đúng thứ sẽ chạy
terraform show tfplan             # đọc lại, hoặc -json cho máy đọc
terraform apply tfplan            # chỉ làm đúng những gì đã duyệt
```

### 4.4 Legacy corner
Terraform không chỉ cho cloud: có provider cho PostgreSQL, vSphere, GitHub, Keycloak. Hệ cũ chạy trên vSphere vẫn dựng VM bằng code được; phần *bên trong* VM (JBoss, datasource) là việc của Ansible ([IAC-06](../06-ansible-fundamentals/README.md)).

## 5. Quan sát & đo đạc
- `terraform graph` để nhìn đồ thị; `TF_LOG=DEBUG` để thấy từng lời gọi API (log *có thể chứa bí mật*).
- Thời gian plan. Vượt 2–3 phút nghĩa là state quá lớn: tách ([IAC-04](../04-multi-env-layout/README.md)).
- `plan -detailed-exitcode`: 0 không đổi, 1 lỗi, 2 có thay đổi. Dùng trong CI.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Terraform / OpenTofu | CloudFormation | Pulumi, CDK |
| :--- | :--- | :--- | :--- |
| Phạm vi | nhiều nhà cung cấp | AWS | nhiều / AWS |
| State | bạn giữ | AWS giữ | dịch vụ hoặc bạn / AWS |
| Lỗi giữa chừng | dừng tại chỗ | tự rollback | tùy công cụ |
| Ngôn ngữ | HCL | YAML/JSON | ngôn ngữ lập trình |

Terraform đổi giấy phép sang BUSL từ 1.6; OpenTofu là nhánh mã nguồn mở. Kiến thức bài này dùng được cho cả hai, một số tính năng mới bắt đầu khác nhau.

Không dùng Terraform để: deploy app mỗi 10 phút, chạy migration DB, cấu hình bên trong máy.

## 7. Cạm bẫy production
1. **Đọc lướt plan** vì nó dài 400 dòng. Tìm `destroy` và `replaced` trước.
2. **`-auto-approve`** từ laptop vào production.
3. **`-target`** như thói quen: bỏ qua phụ thuộc, state lệch dần. Chỉ dùng để cứu sự cố.
4. **`count` trên danh sách** có thể đổi.
5. **`data "aws_ami"` với `most_recent = true`**: hôm nào có AMI mới, plan muốn thay toàn bộ máy.
6. **`provisioner "remote-exec"`**: không nằm trong plan, lỗi thì tainted. HashiCorp gọi là "giải pháp cuối cùng".

## 8. Liên hệ thực tế công việc
- Lấy một thay đổi hạ tầng gần nhất ở chỗ bạn. Nếu nó là một plan trong PR, reviewer có bắt được lỗi không?

## 9. Self-check — Explain-back
1. Ba thứ Terraform so sánh, và mỗi thứ lấy từ đâu?
2. Vì sao thứ tự file không quan trọng?
3. Xóa phần tử giữa: `count` làm gì, `for_each` làm gì, vì sao?
4. Kể ba lý do apply lỗi dù plan sạch.
5. `prevent_destroy` không bảo vệ được trường hợp nào?

## 10. Cheatsheet 1 trang
- init → fmt → validate → plan -out → đọc → apply file plan.
- `-/+` = dừng lại đọc.
- `for_each` mặc định; `count` chỉ 0/1.
- Commit `.terraform.lock.hcl`, không commit state.
- Lỗi giữa chừng: sửa rồi apply tiếp, đừng xóa state.

## 11. Tài liệu tham khảo
- [Resource behavior & lifecycle](https://developer.hashicorp.com/terraform/language/meta-arguments/lifecycle) · [for_each](https://developer.hashicorp.com/terraform/language/meta-arguments/for_each) · [Dependency lock file](https://developer.hashicorp.com/terraform/language/files/dependency-lock).
- Yevgeniy Brikman, *Terraform: Up & Running* (3rd ed.), ch. 1–2, 5.
- [OpenTofu docs](https://opentofu.org/docs/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-02](../02-state-backend-locking/README.md)
