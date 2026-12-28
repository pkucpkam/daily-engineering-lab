# CI/CD & Delivery Pipelines

Khu vực thiết kế quy trình tích hợp liên tục (Continuous Integration) và phân phối liên tục (Continuous Delivery / Deployment).

---

## 🎯 Nội dung trọng tâm

1. **Continuous Integration (CI)**:
   * Automated linting, code formatting, static code analysis (SonarQube).
   * Unit test & Integration test execution với database testcontainers.
   * Container image build, vulnerability scanning (Trivy), push lên Container Registry (ECR / DockerHub).

2. **Continuous Delivery (CD)**:
   * Phân biệt Continuous Delivery vs Continuous Deployment.
   * Deployment Strategies: Recreate, Rolling Update, Blue/Green, Canary.
   * Automated rollback khi health check thất bại.

3. **GitOps with ArgoCD**:
   * Nguyên lý GitOps: Git là Single Source of Truth cho trạng thái cụm K8s.
   * Sync policies, automated self-healing, application sets.

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** đưa một dòng code từ laptop lên production trong vài phút, và đưa nó *trở lại* còn nhanh hơn.

### Bản đồ
```mermaid
flowchart LR
    C[Commit] --> B["Build một lần"] --> T["Test, scan"] --> I["Image có chữ ký"]
    I --> S[Staging] --> P["Canary"] --> F["100%"]
    P -->|SLO xấu| R["Rollback tự động"]
    D["DB migration: expand-contract"] -.-> P
```
Ý chính: **lô nhỏ, phản hồi nhanh, quay lại được**. Deploy thường xuyên an toàn hơn vì mỗi lần thay đổi ít.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Build once | cùng một artifact đi qua mọi môi trường | build lại cho production là chạy thứ chưa từng test |
| Deploy, release | đưa code lên; bật cho người dùng | feature flag tách hai việc này |
| Expand–contract | thêm mới → chuyển → bỏ cũ | bản cũ và mới luôn chạy cùng lúc với một DB |
| OIDC | CI xin quyền tạm thay vì giữ key | |
| GitOps | Git là trạng thái mong muốn, cluster tự kéo về | sửa tay sẽ bị ghi đè |

### Thứ tự học
1. [CICD-01](./01-ci-github-actions/README.md) → [CICD-10](./10-db-migration-expand-contract/README.md): có CI và migration an toàn từ Project 1.
2. [CICD-03](./03-gha-advanced/README.md) → [CICD-04](./04-oidc-to-aws/README.md) → [CICD-05](./05-quality-gates/README.md) → [CICD-06](./06-supply-chain-security/README.md).
3. [CICD-07](./07-deployment-strategies/README.md) → [CICD-09](./09-automated-rollback/README.md) → [CICD-08](./08-feature-flags/README.md) → [CICD-11](./11-gitops-argocd/README.md). [CICD-02](./02-jenkins-pipeline/README.md) khi công ty dùng Jenkins.

### Tự thí nghiệm
- Đo thời gian từ `git push` tới khi biết kết quả. Trên 10 phút: tìm bước lâu nhất, thêm cache hoặc chạy song song.
- Cố tình deploy một bản lỗi 5% request. Bao lâu thì hệ tự phát hiện và quay lại?

### Kiểm tra cả chủ đề
<details><summary>Rollback code được, nhưng ứng dụng vẫn lỗi. Vì sao?</summary>

Thay đổi không nằm trong code: migration đã xóa cột, event sai đã phát, cache chứa định dạng mới, cấu hình đổi riêng. Vì vậy mọi migration phải chạy được với *cả* bản trước.
</details>
<details><summary>Đo xem quy trình giao hàng có tốt không bằng gì?</summary>

DORA: tần suất deploy, thời gian từ commit tới production, tỷ lệ deploy gây lỗi, thời gian khôi phục. Hai chỉ số đầu là tốc độ, hai chỉ số sau là ổn định; đội giỏi tốt cả hai phía.
</details>

**Bẫy khi học:** chép pipeline 300 dòng. Bắt đầu với build và test, chỉ thêm bước khi nói được nó chặn lỗi nào.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| CICD-01 | [CI cơ bản với GitHub Actions](01-ci-github-actions/README.md) | Năm 1 · Q3 | ✍️ |
| CICD-02 | [Jenkins pipeline-as-code](02-jenkins-pipeline/README.md) | Năm 1 · Q3 | ✍️ |
| CICD-03 | [GitHub Actions nâng cao](03-gha-advanced/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-04 | [OIDC từ CI tới AWS](04-oidc-to-aws/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-05 | [Quality gates: lint, SAST, dependency scan](05-quality-gates/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-06 | [Supply chain: SBOM, image signing](06-supply-chain-security/README.md) | Năm 2 · Q4 | ✍️ |
| CICD-07 | [Deployment strategies](07-deployment-strategies/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-08 | [Feature flags](08-feature-flags/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-09 | [Automated rollback](09-automated-rollback/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-10 | [Database migration an toàn (Flyway, expand-contract)](10-db-migration-expand-contract/README.md) | Năm 2 · Q2 | ✍️ |
| CICD-11 | [GitOps với Argo CD](11-gitops-argocd/README.md) | Năm 2 · Q3 | ✍️ |

**Tài liệu gốc của chủ đề:** Continuous Delivery (Humble, Farley) · GitHub Actions docs · Jenkins docs · Argo CD docs · DORA research (dora.dev)

<!-- CURRICULUM:END -->
