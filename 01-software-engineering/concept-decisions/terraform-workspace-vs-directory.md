---
id: CD-09
title: "Terraform: Workspace vs Directory-per-env"
domain: 01-software-engineering/concept-decisions
phase: Y2Q1
kind: decision
status: draft
prerequisites: []
related_lessons: [IAC-04]
related_existing: []
last_updated: 2026-12-25
---

# CD-09 · Terraform: Workspace vs Directory-per-env

> **TL;DR** — Môi trường *lâu dài và khác quyền* (dev/staging/prod) → **mỗi môi trường một thư mục**, state riêng, tốt nhất là account AWS riêng.
> - **Workspace** hợp cho các bản sao *giống nhau, sống ngắn*: môi trường cho mỗi pull request.
> - Tiêu chí số một là *gõ nhầm thì hỏng cái gì*, không phải số dòng code lặp.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [IAC-04](../../02-devops-and-cloud/iac-terraform/04-multi-env-layout/README.md) |

**Phạm vi bắt buộc**
- cô lập state
- khác biệt giữa env
- rủi ro thao tác nhầm

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Context
Cùng một hạ tầng phải dựng ba lần. Terraform cho hai cách giữ state tách nhau. Cả hai đều chạy được; khác nhau ở chỗ *một lệnh nhầm* gây hại tới đâu. Nền tảng: [IAC-02 State](../../02-devops-and-cloud/iac-terraform/02-state-backend-locking/README.md), [IAC-04 Multi-env](../../02-devops-and-cloud/iac-terraform/04-multi-env-layout/README.md).

## 2. Options
- **A. Workspace:** một thư mục, `terraform workspace select prod`, khác nhau bằng `terraform.workspace` hoặc file tfvars.
- **B. Thư mục cho mỗi môi trường:** `envs/dev`, `envs/prod`, mỗi thư mục có backend riêng và gọi chung module.
- **C. Một thư mục, backend cấu hình lúc init:** `terraform init -backend-config=prod.hcl`. Nằm giữa A và B.

## 3. Key Differences
| Tiêu chí | A. Workspace | B. Thư mục | C. Backend config |
| :--- | :--- | :--- | :--- |
| Backend/bucket state | **chung** | riêng | riêng |
| Quyền theo môi trường | khó tách | dễ: mỗi backend một role | dễ |
| Thấy mình đang ở đâu | phải gõ lệnh hỏi | nhìn đường dẫn | phải nhớ lần init cuối |
| Khác biệt giữa môi trường | `if` trong code | file riêng, đọc diff được | tfvars |
| Nâng phiên bản module từng nơi | không | **có** | không |
| Code lặp | ít nhất | một ít phần gọi module | ít |
| Thêm môi trường | một lệnh | chép một thư mục | thêm một file |

## 4. Real-world Trade-offs
**Gõ nhầm.** Workspace là trạng thái *ẩn* trong thư mục `.terraform`. Terminal mở từ hôm qua vẫn ở `prod`; `terraform destroy` trông y hệt lúc ở dev. Với B, phải `cd envs/prod`, và role của bạn có thể không có quyền ở đó.

**Khác biệt tích tụ.** Prod cần Multi-AZ, WAF, máy lớn. Với A, code đầy `terraform.workspace == "prod" ? … : …`: nhánh prod không bao giờ được chạy thử ở dev.

**Promote.** B cho phép dev dùng module `v1.5`, prod còn `v1.4`: thay đổi đi từng bước. Với A, mọi môi trường luôn dùng cùng một commit; apply lúc nào là chuyện trí nhớ.

**Code lặp của B** nên chỉ là lời gọi module và giá trị. Nếu thư mục có tài nguyên thật bị chép, module đang thiếu.

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| dev/staging/prod | B | khác quyền, khác kích thước, promote từng bước |
| Môi trường cho mỗi PR | A | giống hệt nhau, sống vài giờ |
| 40 khách, mỗi khách một bộ giống hệt | C hoặc Terragrunt | B thành 40 thư mục |
| Một người, một dự án học | B với hai thư mục | tập thói quen đúng, tốn 5 phút |

## 6. Common Mistakes
1. Workspace cho prod và dev trong cùng account, cùng role admin.
2. Quên đang ở workspace nào; không in tên ra trước khi apply.
3. Chép nguyên tài nguyên giữa các thư mục thay vì tách module.
4. Sửa tay một thư mục "cho kịp" rồi quên hai thư mục kia.
5. Tin rằng thư mục riêng là đủ khi cả ba dùng chung một khóa AWS.

## 7. Final Decision Rule
```text
1. Các môi trường có quyền truy cập hoặc độ quan trọng khác nhau? → B, kèm account riêng.
2. Bản sao giống hệt, sống dưới vài ngày?                         → A.
3. Trên ~10 bản lâu dài, cùng cấu trúc?                           → C hoặc Terragrunt.
4. Còn phân vân                                                    → B.
```
Dù chọn gì: apply production chỉ chạy trong CI, có người duyệt plan.

## 8. Lesson Learned
Vài chục dòng lặp là giá rẻ để không thể xóa nhầm production.

**Tự kiểm tra:** với layout của bạn, liệt kê những gì đứng giữa một terminal mở sẵn và `destroy` ở prod. Ít hơn hai lớp là chưa đủ.
