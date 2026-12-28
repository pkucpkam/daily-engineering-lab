# Infrastructure as Code (Terraform)

Khu vực thực hành tự động hóa hạ tầng (IaC) sử dụng HashiCorp Terraform và Cloud Providers (AWS).

---

## 🎯 Nội dung trọng tâm

1. **Terraform Core Fundamentals**:
   * HCL (HashiCorp Configuration Language), Providers, Resources, Data Sources.
   * Terraform lifecycle: `init`, `plan`, `apply`, `destroy`.
   * Quản lý State: Local state vs Remote state (AWS S3 + DynamoDB State Locking).
   * Variables, Outputs, Local values.

2. **Modular Architecture**:
   * Thiết kế reusable modules (VPC module, EKS module, RDS module).
   * Phân tách môi trường (Environments: dev, staging, prod) bằng Directory structure hoặc Workspaces.

3. **Production Best Practices**:
   * Quản lý Secret an toàn (AWS Secrets Manager, KMS, HashiCorp Vault).
   * Drift detection và Terraform CI/CD integration.

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** dựng và xóa cả môi trường bằng một lệnh, đọc plan và biết dòng nào nguy hiểm, làm việc nhóm mà không phá state.

### Bản đồ
```mermaid
flowchart LR
    C["Code .tf: mong muốn"] --> P["plan: so ba bên"]
    S["State: lần trước đã tạo gì"] --> P
    R["Thực tế trên cloud"] --> P
    P --> A["apply"] --> R & S
    M["Module"] --> C
    V["Vault, Secrets Manager"] -.-> C
```
Terraform là phép **so sánh ba bên**: code, state, thực tế. Hầu hết sự cố là do ba bên lệch nhau.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| State | bảng ghép tên trong code với id thật | chứa cả secret dạng thô: phải mã hóa, giới hạn quyền |
| Drift | có người sửa tay trên console | plan sẽ đòi *đưa về như cũ* |
| `forces replacement` | phải xóa rồi tạo lại | với DB nghĩa là mất dữ liệu |
| Idempotent | chạy lần hai không đổi gì | script shell thường không như vậy |
| Provisioning, configuration | tạo máy; cài đặt trong máy | Terraform giỏi việc đầu, Ansible việc sau |

### Thứ tự học
1. [IAC-01](./01-terraform-core/README.md) → [IAC-02](./02-state-backend-locking/README.md): đừng đi tiếp khi chưa hiểu state.
2. [IAC-03](./03-modules-design/README.md) → [IAC-04](./04-multi-env-layout/README.md) → [IAC-05](./05-drift-import-refactor/README.md) → [IAC-08](./08-secrets-vault/README.md) → [IAC-09](./09-aws-multi-az-architecture/README.md).
3. [IAC-06](./06-ansible-fundamentals/README.md) → [IAC-07](./07-provisioning-vs-config/README.md).

### Tự thí nghiệm
- Dùng LocalStack hoặc provider `docker`, `local` để không tốn tiền.
- Tạo tài nguyên bằng code, sửa tay, chạy `plan`. Rồi xóa nó khỏi state và chạy lại `plan`. Hai kết quả khác nhau ra sao?
- Đổi tên một resource: plan đòi xóa và tạo lại. Sửa bằng block `moved`.

### Kiểm tra cả chủ đề
<details><summary>Plan ghi <code>1 to add, 1 to destroy</code> trên RDS. Làm gì?</summary>

Dừng. Tìm thuộc tính có `# forces replacement`. Tránh bằng `moved`, bỏ thay đổi đó, hoặc lập kế hoạch chuyển dữ liệu. Phòng xa: `prevent_destroy` và `deletion_protection`.
</details>
<details><summary>Hai người cùng <code>apply</code>. Điều gì bảo vệ?</summary>

Khóa của remote backend. Tốt hơn nữa: chỉ CI được apply, từ nhánh chính, với plan đã được duyệt trên pull request.
</details>

**Bẫy khi học:** viết module cho mọi thứ từ ngày đầu. Viết thẳng trước, lặp lại lần thứ ba mới tách module.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| IAC-01 | [Terraform core: provider, resource, lifecycle](01-terraform-core/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-02 | [State, remote backend & locking](02-state-backend-locking/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-03 | [Thiết kế module](03-modules-design/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-04 | [Tổ chức multi-environment](04-multi-env-layout/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-05 | [Drift, import & refactor](05-drift-import-refactor/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-06 | [Ansible fundamentals](06-ansible-fundamentals/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-07 | [Provisioning vs Configuration management vs Immutable image](07-provisioning-vs-config/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-08 | [Secrets: Vault & AWS Secrets Manager](08-secrets-vault/README.md) | Năm 2 · Q1 | ✍️ |
| IAC-09 | [Kiến trúc tham chiếu AWS Multi-AZ bằng Terraform](09-aws-multi-az-architecture/README.md) | Năm 2 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** Terraform: Up & Running · developer.hashicorp.com/terraform · Ansible docs · HashiCorp Vault docs

<!-- CURRICULUM:END -->
