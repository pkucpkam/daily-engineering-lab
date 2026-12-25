---
id: IAC-02
title: "State, remote backend & locking"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-02 · State, remote backend & locking

> **TL;DR** — State là bảng nối giữa *tên trong code* và *ID thật*. Mất nó, Terraform không biết mình sở hữu gì.
> - State chứa **toàn bộ thuộc tính ở dạng rõ**, gồm cả mật khẩu. Đối xử như một kho bí mật.
> - Để ở backend chung có **khóa** và **versioning**. S3 khóa được bằng chính nó (`use_lockfile = true`), không cần DynamoDB nữa.
> - Khóa ngăn hai người ghi cùng lúc. Nó *không* ngăn bạn apply một plan đã cũ; việc đó do số `serial` lo.
> - Không bao giờ sửa file state bằng tay. Có `state mv`, `state rm`, `import`, và các khối `moved`/`removed`/`import`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-01](../01-terraform-core/README.md) |

**Phạm vi bắt buộc**
- state là gì và vì sao nhạy cảm
- S3 backend + locking
- state mv/rm
- import

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Hai người apply cùng lúc thì sao? → §3.4
- State bị lệch thực tế xử lý thế nào? → §3.5

**Ý tưởng lab / demo**
- Remote state S3 + lock, thử apply đồng thời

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | mở một file state và chỉ ra được địa chỉ, ID, serial, lineage |
| 2 (60') | §3.5–§5 | E4, E5 | nói được việc cần làm cho từng kiểu "lệch" |
| 3 (90') | §6–§10 | [lab/](./lab/README.md), E6–E8 | tự thấy hai apply tranh khóa, và khôi phục được state từ version cũ |

**Hướng tiếp cận:** làm hỏng state *của lab* có chủ đích, nhiều lần. Người chưa từng khôi phục state sẽ làm điều tệ nhất vào lần đầu gặp sự cố thật.

## 1. Vấn đề: tại sao phải biết cái này?

State nằm trên laptop của một người. Người đó nghỉ phép. Đồng nghiệp clone repo, `apply`: Terraform thấy state trống nên lên kế hoạch tạo *mọi thứ từ đầu*, cạnh hệ đang chạy. Tình huống thứ hai: hai pipeline chạy cùng lúc, cái ghi sau đè lên cái ghi trước, ba máy EC2 biến khỏi state và tính tiền bốn tháng.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** sổ đỏ. Ngôi nhà vẫn đứng đó dù sổ cháy, nhưng bạn không còn chứng minh được nó là của mình, và người giữ sổ biết mọi thứ trong nhà.

```mermaid
sequenceDiagram
    participant A as Người A
    participant B as Người B
    participant L as Lock (S3)
    participant S as State (S3)
    A->>L: ghi file .tflock nếu chưa có → OK
    B->>L: ghi file .tflock nếu chưa có → 412, đã tồn tại
    Note over B: Error acquiring the state lock
    A->>S: đọc serial 41
    A->>A: apply
    A->>S: ghi serial 42
    A->>L: xóa .tflock
    B->>L: thử lại → OK
    B->>S: đọc serial 42 (thấy việc A đã làm)
```
**Chỗ ẩn dụ không còn đúng:** sổ đỏ chỉ ghi quyền sở hữu; state còn ghi *giá trị cuối cùng* của từng thuộc tính, nên nó cũ đi mỗi khi ai đó sửa ngoài.

## 3. Cơ chế bên trong

### 3.1 Trong state có gì
```json
{
  "version": 4, "terraform_version": "1.11.0", "serial": 42, "lineage": "8d2c…",
  "resources": [{
    "type": "aws_instance", "name": "web",
    "instances": [{ "attributes": { "id": "i-0abc", "instance_type": "t3.micro" } }]
  }]
}
```
- **Địa chỉ → ID**: `aws_instance.web` là `i-0abc`. Phần quan trọng nhất.
- **`serial`**: tăng mỗi lần ghi. **`lineage`**: mã sinh lúc tạo state; khác nhau nghĩa là hai state không cùng gốc, Terraform từ chối ghi đè.
- **Thuộc tính và phụ thuộc**: để biết cách xóa khi code không còn khối đó.

### 3.2 Vì sao nhạy cảm
`sensitive = true` chỉ che trên *màn hình*. Trong file, `password` của `aws_db_instance` nằm ở dạng rõ. Ai đọc được state là đọc được bí mật. Vì vậy: mã hóa, quyền đọc tối thiểu, không commit, không dán vào chat khi hỏi. Cách tránh để bí mật lọt vào state (ephemeral, write-only): [IAC-08](../08-secrets-vault/README.md).

### 3.3 Backend S3
```hcl
terraform {
  backend "s3" {
    bucket       = "acme-tfstate-123456789012"
    key          = "prod/network/terraform.tfstate"
    region       = "ap-southeast-1"
    encrypt      = true
    use_lockfile = true
  }
}
```
`use_lockfile` tạo object `<key>.tflock` bằng *ghi có điều kiện* của S3 (chỉ thành công khi chưa tồn tại). Có từ Terraform 1.10, chính thức từ 1.11; `dynamodb_table` cách cũ đã bị đánh dấu ngừng dùng nhưng còn gặp nhiều. Khi chuyển đổi, bật *cả hai* một thời gian để người dùng bản Terraform cũ vẫn bị khóa.

Khối `backend` không nhận biến. Cần thay đổi thì dùng `-backend-config`.

**Con gà và quả trứng:** bucket chứa state do ai tạo? Tạo bằng một thư mục `bootstrap/` nhỏ với state cục bộ, rồi chuyển state đó vào chính bucket; hoặc một script. Bucket cần: versioning, chặn public, mã hóa, `prevent_destroy`.

### 3.4 Hai người apply cùng lúc thì sao?
- **Không có khóa:** cả hai đọc serial 41, cùng tạo tài nguyên, cùng ghi 42. Người ghi sau thắng; thứ người trước vừa tạo thành *mồ côi*: chạy thật, tính tiền thật, không có trong state.
- **Có khóa:** người thứ hai nhận `Error acquiring the state lock` kèm `Who`, `Operation`, `Created`. Dùng `-lock-timeout=5m` để chờ thay vì lỗi ngay.
- **Plan cũ:** A lưu plan lúc 9:00, B apply lúc 9:30, A apply plan lúc 10:00. Khóa đang trống, nhưng plan ghi serial cũ → `Saved plan is stale`. Phải plan lại.

**Khóa mồ côi:** CI bị kill giữa chừng, khóa còn đó. `terraform force-unlock <ID>` *chỉ sau khi* xác nhận tiến trình đó đã chết thật. Mở khóa khi người ta còn chạy là tự tạo ra trường hợp "không có khóa".

### 3.5 State bị lệch thực tế xử lý thế nào?
Trước hết xác định *lệch kiểu nào*:

| Kiểu lệch | Dấu hiệu trong plan | Cách xử lý |
| :--- | :--- | :--- |
| Ai đó sửa tay thuộc tính | `~` về lại giá trị trong code | giữ code: `apply`; giữ thực tế: sửa code cho khớp |
| Ai đó xóa tay | `+` tạo lại | `apply`, hoặc bỏ khỏi code |
| Tạo tay, muốn quản lý | không thấy gì | khối `import` |
| Đổi tên trong code | `-` và `+` cùng loại | khối `moved` |
| Muốn thôi quản lý, giữ tài nguyên | `-` | khối `removed { lifecycle { destroy = false } }` |
| State hỏng, mất | tạo lại mọi thứ | **dừng**, khôi phục version cũ trong S3 |

`terraform plan -refresh-only` chỉ hiện chênh lệch giữa state và thực tế, không trộn với thay đổi của code. `apply -refresh-only` cập nhật state theo thực tế mà không đổi hạ tầng.

Quyết định "code hay thực tế đúng" là câu hỏi *nghiệp vụ*: có thể người trực đã tăng cỡ DB lúc 3 giờ sáng để cứu hệ, và `apply` của bạn sẽ hạ nó xuống.

### 3.6 Lệnh phẫu thuật
```bash
terraform state list
terraform state show aws_instance.web
terraform state mv aws_instance.web module.app.aws_instance.web
terraform state rm aws_instance.web          # quên, KHÔNG xóa máy
terraform state pull > backup.tfstate        # luôn làm trước khi mổ
```
Các lệnh này có hiệu lực ngay, không qua review. Ưu tiên bản *khai báo* (`moved`, `removed`, `import`): chúng nằm trong PR, hiện trong plan, và chạy được ở mọi môi trường.

## 4. Code minh họa

### 4.1 Sai
```hcl
terraform {
  backend "s3" {
    bucket = "acme-tfstate"
    key    = "terraform.tfstate"      # một state cho mọi môi trường
    region = "ap-southeast-1"         # không khóa, không mã hóa tường minh
  }
}
```

### 4.2 Đúng: bootstrap
```hcl
resource "aws_s3_bucket" "state" {
  bucket = "acme-tfstate-${data.aws_caller_identity.current.account_id}"
  lifecycle { prevent_destroy = true }
}

resource "aws_s3_bucket_versioning" "state" {
  bucket = aws_s3_bucket.state.id
  versioning_configuration { status = "Enabled" }
}

resource "aws_s3_bucket_public_access_block" "state" {
  bucket                  = aws_s3_bucket.state.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

data "aws_caller_identity" "current" {}
```

### 4.3 Đọc output của state khác
```hcl
data "terraform_remote_state" "network" {
  backend = "s3"
  config  = { bucket = "acme-tfstate-123456789012", key = "prod/network/terraform.tfstate", region = "ap-southeast-1" }
}
```
Tiện, nhưng người đọc output phải có quyền đọc **cả file state**, gồm mọi bí mật trong đó. Thay bằng SSM Parameter: tầng mạng ghi `vpcId` ra, tầng app đọc đúng giá trị đó.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Versioning cho bucket | lỡ tay thì quay lại được trong vài phút | mỗi lần ghi là một version |
| Khóa bật mặc định | hai đội không phá nhau | ghi có điều kiện là nguyên tử |
| Truyền giá trị qua SSM | đội app không thấy mật khẩu DB | quyền theo từng tham số |

### 4.4 Legacy corner
Repo cũ hay có `dynamodb_table = "tf-locks"`, hoặc tệ hơn, `terraform.tfstate` đã commit. Với trường hợp sau: chuyển lên S3 bằng `terraform init -migrate-state`, rồi coi *mọi bí mật trong lịch sử git là đã lộ* và xoay vòng ([GIT-04](../../../00-foundations/git-workflow/README.md) cho việc dọn lịch sử).

## 5. Quan sát & đo đạc
- Số resource mỗi state và thời gian `plan`: vài trăm resource là bắt đầu chậm.
- CloudTrail data event trên bucket state: ai đọc?
- Cảnh báo khi object `.tflock` tồn tại quá 1 giờ.

## 6. Trade-offs & khi nào KHÔNG dùng
| Backend | Hợp khi |
| :--- | :--- |
| local | học, thử một mình |
| S3 + lockfile | đội dùng AWS, muốn ít thành phần |
| HCP Terraform, Spacelift… | cần giao diện duyệt, policy, chạy tập trung; trả tiền |
| GitLab HTTP, PostgreSQL | đã có sẵn hạ tầng đó |

## 7. Cạm bẫy production
1. **`force-unlock` theo phản xạ** khi thấy lỗi khóa.
2. **Khôi phục state cũ quá xa:** thứ tạo sau đó thành mồ côi. Phải `plan` và import bù.
3. **`state rm` rồi `apply`** khi khối resource vẫn còn trong code → tạo bản thứ hai.
4. **Một state cho tất cả** → một lỗi là khóa cả công ty, và ai cũng cần quyền admin.
5. **Dán state vào issue** để hỏi.
6. **`-lock=false`** trong CI "vì hay bị kẹt".

## 8. Liên hệ thực tế công việc
- State ở chỗ bạn nằm đâu, ai đọc được? Lần cuối ai đó thử khôi phục nó là khi nào?

## 9. Self-check — Explain-back
1. Xóa state thì hạ tầng có mất không? Chuyện gì xảy ra ở lần apply sau?
2. Khóa và `serial` bảo vệ khỏi hai loại lỗi khác nhau nào?
3. Vì sao `sensitive = true` không đủ?
4. Phân biệt `state rm` và xóa khối resource.
5. Khi nào `force-unlock` là đúng?

## 10. Cheatsheet 1 trang
- S3 + versioning + encrypt + `use_lockfile`.
- Trước khi mổ: `state pull > backup`.
- `-refresh-only` để xem drift thuần.
- Đổi tên → `moved`. Nhận nuôi → `import`. Buông → `removed`.
- State = kho bí mật.

## 11. Tài liệu tham khảo
- [Backend S3 & state locking](https://developer.hashicorp.com/terraform/language/backend/s3) · [State](https://developer.hashicorp.com/terraform/language/state) · [Sensitive data in state](https://developer.hashicorp.com/terraform/language/state/sensitive-data).
- Brikman, *Terraform: Up & Running*, ch. 3.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-03](../03-modules-design/README.md)
