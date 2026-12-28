# 02 — Cloud-Native & DevOps

Trục kỹ thuật hạ tầng và vận hành, xây dựng tư duy **Infrastructure as Code**, container hóa, điều phối cụm (orchestration) và độ tin cậy hệ thống (SRE).

---

## 🧭 Bản đồ trục DevOps

```mermaid
flowchart LR
    L["Linux, mạng"] --> C["Container"] --> K["Kubernetes"]
    L --> A["AWS"] --> T["Terraform"]
    C --> P["CI/CD"]
    T --> P
    K --> P --> O["Observability, SRE"]
    O -->|học từ sự cố| P
```

DevOps không phải danh sách công cụ. Nó là một vòng: **đưa thay đổi ra → quan sát → học → thay đổi tiếp**, nhanh và quay lại được. Mỗi công cụ phục vụ một đoạn của vòng đó.

| Bước | Câu hỏi | Học bằng tay trước, rồi mới tự động |
| :--- | :--- | :--- |
| 1. Linux, mạng | process và gói tin đi đâu? | `strace`, `ss`, `curl -v` |
| 2. Container | đóng gói thế nào cho giống nhau mọi nơi? | tự tạo namespace trước khi dùng Docker |
| 3. Cloud | mạng và quyền ghép ra sao? | bấm tay một lần, rồi Terraform |
| 4. CI/CD | giao hàng nhỏ, nhanh, quay lại được? | pipeline 10 dòng, thêm dần |
| 5. Kubernetes | ai giữ cho nó chạy? | viết YAML tay trước khi dùng Helm |
| 6. SRE | đủ tốt là bao nhiêu? | SLO trước, dashboard sau |

Người có nền backend có lợi thế: bạn biết ứng dụng cần gì. Dùng Project 1 làm ứng dụng cho cả sáu bước. Mỗi thư mục có phần **Hướng học** riêng; phương pháp chung ở [HOW-TO-LEARN](../docs/HOW-TO-LEARN.md).

---

## 📂 Danh mục chuyên đề

| Thư mục | Chủ đề trọng tâm | Công nghệ / Khái niệm |
| :--- | :--- | :--- |
| [linux-networking/](./linux-networking/README.md) | OS & Network Internals | Linux processes, memory, file descriptors, sockets, TCP/IP, iptables, DNS |
| [containers-k8s/](./containers-k8s/README.md) | Containers & Orchestration | Docker internals (cgroups, namespaces), Kubernetes architecture, Helm, CRD |
| [aws-cloud/](./aws-cloud/README.md) | AWS Fundamentals | IAM, VPC, EC2, RDS, S3, ALB, Route 53, CloudWatch, cost awareness |
| [iac-terraform/](./iac-terraform/README.md) | Infrastructure as Code | Terraform modules, state management, remote backends, AWS multi-tier infra |
| [ci-cd-pipelines/](./ci-cd-pipelines/README.md) | Automated Delivery | GitHub Actions, Jenkins, automated testing, container image scanning, ArgoCD GitOps |
| [observability-sre/](./observability-sre/README.md) | SRE & Observability | Prometheus metrics, Grafana dashboards, OpenTelemetry distributed tracing, SLI/SLO |

Danh mục bài học chi tiết có ID & status: [CURRICULUM.md](../CURRICULUM.md).
