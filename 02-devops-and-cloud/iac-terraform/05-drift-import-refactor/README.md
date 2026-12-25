---
id: IAC-05
title: "Drift, import & refactor"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-05 · Drift, import & refactor

> **TL;DR** — Drift là khi thực tế đi khác code. Import là đưa thực tế *vào* state. Refactor là đổi code mà *không* đổi thực tế. Cả ba dùng chung một tiêu chuẩn nghiệm thu: **plan rỗng**.
> - Import chỉ ghi state, không sửa máy. Nguy hiểm nằm ở lần `apply` kế tiếp nếu code chưa khớp.
> - `moved` nói với Terraform "vẫn là nó, chỉ đổi tên". Không có nó: xóa rồi tạo lại.
> - Dùng khối khai báo (`import`, `moved`, `removed`): qua review, hiện trong plan, chạy được ở mọi môi trường.
> - Drift lặp lại nghĩa là quy trình có lỗ: ai đó *cần* sửa tay. Hỏi vì sao trước khi khóa quyền.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-04](../04-multi-env-layout/README.md) |

**Phạm vi bắt buộc**
- drift detection
- import tài nguyên tạo tay (từ ClickOps)
- moved block
- refactor không phá hủy

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Import tài nguyên ClickOps năm 1 vào Terraform? → §3.3
- moved block tránh destroy thế nào? → §3.4

**Ý tưởng lab / demo**
- Import hạ tầng đã tạo tay ở AWS-08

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | đọc plan sau import và phân loại được từng dòng `~` |
| 2 (45') | §3.4–§6 | [lab phần A](./lab/README.md), E4, E5 | đổi tên, tách module mà plan "0 to destroy" |
| 3 (2 giờ) | §7–§10 | lab phần B, E6–E8 | hạ tầng AWS-08 nằm trong code, plan rỗng |

**Hướng tiếp cận:** đặt "No changes" làm bài test. Giống refactor code có test: đổi một bước nhỏ, chạy plan, rồi mới đổi tiếp.

## 1. Vấn đề: tại sao phải biết cái này?

Hầu hết hạ tầng thật *đã tồn tại* trước khi có Terraform. Viết lại từ đầu thì phải di chuyển dữ liệu và chịu gián đoạn. Còn hệ đã có Terraform thì mỗi lần cứu sự cố lúc nửa đêm để lại một thay đổi tay; ba tháng sau, không ai dám chạy `apply` nữa.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** kiểm kê kho. Drift: số trên sổ khác số trên kệ. Import: ghi vào sổ món đã nằm trên kệ. `moved`: đổi *nhãn kệ*, không đụng món hàng.

```mermaid
flowchart LR
    subgraph T["Ba thao tác, ba thứ thay đổi"]
      I["import"] -->|đổi| ST["state"]
      MV["moved"] -->|"đổi địa chỉ trong"| ST
      AP["apply"] -->|đổi| RL["thực tế"]
      ED["sửa .tf"] -->|đổi| CD["code"]
    end
    ST & RL & CD --> P{"plan rỗng?"}
    P -->|có| OK["xong bước này"]
    P -->|không| FIX["sửa CODE cho khớp,<br/>chưa apply"]
    FIX --> P
```
**Chỗ ẩn dụ không còn đúng:** ghi sai sổ kho thì hàng vẫn nguyên. Ở đây, ghi xong mà code sai thì lần `apply` sau sẽ *sửa hàng theo sổ*.

## 3. Cơ chế bên trong

### 3.1 Drift: ba nguồn
1. **Người:** sửa trên Console lúc sự cố.
2. **Hệ khác:** autoscaling đổi `desired_capacity`, AWS tự nâng bản vá RDS, công cụ gắn tag.
3. **Provider:** mặc định đổi giữa các phiên bản.

Phát hiện: `terraform plan -refresh-only -detailed-exitcode` chạy theo lịch, mã 2 thì báo. Giới hạn: chỉ thấy drift của thứ **trong state** và của thuộc tính **có khai báo hoặc được provider đọc**. Máy EC2 ai đó tạo tay hoàn toàn vô hình; bắt nó bằng cách khác: AWS Config, hoặc liệt kê tài nguyên không có tag `managedBy=terraform`.

### 3.2 Xử lý drift
| Loại | Làm gì |
| :--- | :--- |
| Thay đổi tay đúng và cần giữ | sửa code cho khớp, plan rỗng, merge |
| Thay đổi tay sai hoặc tạm | `apply` để quay lại, báo trước cho người đã sửa |
| Hệ khác được *phép* sở hữu thuộc tính đó | `ignore_changes = [desired_capacity]`, kèm comment lý do |
| Không biết ai, vì sao | CloudTrail trước, chưa apply |

Quy trình cứu hỏa: cho phép sửa tay khi sự cố, với điều kiện mở issue, và đưa về code trong 24 giờ.

### 3.3 Import tài nguyên ClickOps năm 1 vào Terraform?
Khối `import` (từ 1.5):
```hcl
import {
  to = aws_security_group.app
  id = "sg-0ab12cd34"
}
```
Quy trình cho hạ tầng của [AWS-08](../../aws-cloud/08-clickops-deploy/README.md):

1. **Kiểm kê** từ bảng tài nguyên và tag. Sắp theo phụ thuộc: VPC → subnet → route → SG → RDS → ALB → ASG.
2. **Từng nhóm nhỏ** (5–10 cái), không làm một lần tất cả.
3. Viết khối `import`, để Terraform sinh nháp: `terraform plan -generate-config-out=generated.tf`.
4. **Dọn bản nháp.** Nó chứa mọi thuộc tính, ID ghi cứng, đôi khi các thuộc tính xung đột nhau. Thay ID bằng tham chiếu, bỏ giá trị bằng mặc định, đặt tên có nghĩa.
5. `plan` tới khi chỉ còn `N to import, 0 to add, 0 to change, 0 to destroy`. Còn `~` → sửa **code**, không phải apply cho qua.
6. `apply` (chỉ ghi state). Xóa khối `import`. Commit.
7. Gắn `prevent_destroy` cho DB.

Mỗi loại có định dạng ID riêng (SG là `sg-…`, route table association là `subnet-id/rtb-id`, ASG là tên): cuối trang tài liệu của từng resource có mục *Import*.

Ngoại lệ được phép: `~` chỉ thêm tag, vì `default_tags`. Đọc kỹ rồi cho qua.

Khi nào *không* import: tài nguyên không giữ dữ liệu và dựng lại rẻ (ASG, launch template). Tạo mới bằng code, chuyển traffic, xóa cái cũ: sạch hơn.

### 3.4 `moved` block tránh destroy thế nào?
Lúc plan, Terraform đọc `moved` *trước khi* so sánh: tìm địa chỉ `from` trong state, coi như nó đang ở `to`. Sau đó mới đối chiếu với code. Vì địa chỉ khớp và ID giữ nguyên, không có gì để xóa hay tạo.

```hcl
moved {
  from = aws_instance.web
  to   = module.app.aws_instance.server
}

moved {                               # từ count sang for_each
  from = aws_sqs_queue.work[0]
  to   = aws_sqs_queue.work["orders"]
}
```
Plan in `# aws_instance.web has moved to module.app.aws_instance.server`.

Giới hạn:
- Chỉ đổi *địa chỉ*. Nếu bạn vừa đổi địa chỉ vừa đổi thuộc tính buộc thay thế, máy vẫn bị thay. **Mỗi PR một việc.**
- Trong cùng một state. Chuyển sang state khác: `removed { destroy = false }` bên cũ + `import` bên mới, làm liền nhau và không ai apply xen vào.
- Giữ khối `moved` lại đủ lâu để mọi môi trường đã chạy qua; với module dùng chung, giữ tới bản major kế tiếp.

So với `terraform state mv`: lệnh đó tác động ngay, không review, phải chạy lại tay cho từng môi trường.

### 3.5 Trình tự refactor không phá hủy
1. Bắt đầu từ plan **rỗng**. Có drift thì xử lý trước, commit riêng.
2. Một bước: đổi tên *hoặc* tách module *hoặc* đổi `count`→`for_each`.
3. Thêm `moved`. Plan phải `0 to add, 0 to change, 0 to destroy`.
4. Apply, commit, bước tiếp.

## 4. Code minh họa

### 4.1 Sai
```bash
terraform import aws_db_instance.main orders-db     # đã ghi state
terraform apply -auto-approve                       # code ghi db.t3.micro, máy thật db.r6g.large → hạ cỡ DB prod
```

### 4.2 Đúng: import nhiều subnet
```hcl
locals {
  existingSubnets = {
    "app-a" = { id = "subnet-0aaa", cidr = "10.0.10.0/24", az = "ap-southeast-1a" }
    "app-b" = { id = "subnet-0bbb", cidr = "10.0.11.0/24", az = "ap-southeast-1b" }
  }
}

import {
  for_each = local.existingSubnets          # từ Terraform 1.7
  to       = aws_subnet.app[each.key]
  id       = each.value.id
}

resource "aws_subnet" "app" {
  for_each          = local.existingSubnets
  vpc_id            = aws_vpc.main.id
  cidr_block        = each.value.cidr
  availability_zone = each.value.az
  tags              = { Name = "lab-${each.key}" }
}
```

### 4.3 Buông tài nguyên mà không xóa
```hcl
removed {
  from = aws_s3_bucket.legacyReports
  lifecycle { destroy = false }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Import thay vì dựng lại DB | không gián đoạn, không chuyển dữ liệu | chỉ ghi state |
| `moved` trong PR | reviewer thấy "không xóa gì" | áp dụng cho mọi môi trường |
| Drift chạy hằng ngày | lệch một ngày dễ truy, lệch ba tháng thì không | CloudTrail tra trực tiếp được 90 ngày |

### 4.4 Legacy corner
Hệ 5 năm tuổi, hàng trăm tài nguyên: đừng đặt mục tiêu "import hết". Ưu tiên theo *rủi ro × tần suất đổi*: IAM và SG trước (bảo mật, đổi luôn), rồi DB; thứ sắp bỏ thì để yên và ghi vào danh sách. Công cụ quét như `terraformer` cho ra code đồ sộ, khó bảo trì; dùng để tham khảo.

## 5. Quan sát & đo đạc
- Số tài nguyên không có tag `managedBy` theo tuần: phải giảm.
- Số lần drift mỗi tháng, theo *nguyên nhân*.
- Tuổi của drift lâu nhất.

## 6. Trade-offs & khi nào KHÔNG dùng
Tự động `apply` để sửa drift (như GitOps, [CICD-11](../../ci-cd-pipelines/11-gitops-argocd/README.md)) hợp với Kubernetes; với hạ tầng có dữ liệu thì chỉ nên *báo*. Hoàn tác tự động một thay đổi cứu hệ lúc nửa đêm là tạo ra sự cố thứ hai.

## 7. Cạm bẫy production
1. **Import xong apply ngay** khi plan còn `~`.
2. **Import một tài nguyên vào hai state** → hai nơi giằng nhau.
3. **`ignore_changes = all`** để plan sạch → code thành đồ trang trí.
4. **Refactor kèm thay đổi thật trong một PR** → không ai phân biệt được.
5. **Xóa `moved` sớm** khi prod chưa apply.
6. **Quên phụ kiện:** import ASG mà quên policy, lifecycle hook, notification; chúng tiếp tục sống ngoài code.

## 8. Liên hệ thực tế công việc
- Chọn một tài nguyên "không ai dám đụng". Viết khối `import` và chạy *chỉ plan* (cần quyền đọc). Code khác thực tế bao nhiêu dòng?

## 9. Self-check — Explain-back
1. Import đổi cái gì, không đổi cái gì?
2. `plan` sau import còn `~ instance_class`. Bạn sửa bên nào?
3. `moved` hoạt động ở thời điểm nào của plan?
4. Vì sao drift detection không thấy máy tạo tay?
5. Khi nào nên dựng mới thay vì import?

## 10. Cheatsheet 1 trang
- Nghiệm thu: plan rỗng.
- import → sửa code → plan → apply → xóa khối import.
- Đổi tên/tách/`count`→`for_each`: `moved`, mỗi PR một việc.
- Khác state: `removed` + `import`.
- Drift: hỏi *ai, vì sao* trước.

## 11. Tài liệu tham khảo
- [Import](https://developer.hashicorp.com/terraform/language/import) · [Refactoring: moved](https://developer.hashicorp.com/terraform/language/modules/develop/refactoring) · [Removing resources](https://developer.hashicorp.com/terraform/language/resources/syntax#removing-resources).
- [Manage resource drift](https://developer.hashicorp.com/terraform/tutorials/state/resource-drift).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-06](../06-ansible-fundamentals/README.md)
