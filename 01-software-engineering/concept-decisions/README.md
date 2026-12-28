# Concept Decisions

Phân tích đánh đổi A vs B có số liệu, kết thúc bằng *Final Decision Rule*. Bài đã có: [excel-import-validation-strategies](./excel-import-validation-strategies.md), [pagination-cursor-vs-offset](./pagination-cursor-vs-offset.md), [pessimistic-vs-optimistic-lock](./pessimistic-vs-optimistic-lock.md), [polling-vs-websocket](./polling-vs-websocket.md), [redirect-vs-forward](./redirect-vs-forward.md), [rest-vs-graphql](./rest-vs-graphql.md), [session-vs-cookie-vs-token](./session-vs-cookie-vs-token.md), [sql-vs-nosql](./sql-vs-nosql.md), [sync-vs-async-batch-processing](./sync-vs-async-batch-processing.md), [validate-client-vs-server](./validate-client-vs-server.md).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** chọn giữa hai phương án đều hợp lý, bằng tiêu chí và số đo, và ghi lại để sau này không phải cãi lại.

### Cách đọc một bài so sánh
```mermaid
flowchart LR
    C["Bối cảnh, con số"] --> G["Tự chọn trước, viết lý do"]
    G --> R["Đọc phân tích"] --> F["Final Decision Rule"]
    F --> X["Đổi một con số: quyết định có lật không?"]
```
Giá trị không nằm ở đáp án mà ở **điểm lật**: tới mức nào thì phương án kia thắng.

### Bốn câu hỏi cho mọi quyết định
1. **Khó quay lại đến đâu?** Dễ đổi thì chọn nhanh, đừng họp.
2. **Ràng buộc thật là gì?** Số người, hạn chót, thứ đang vận hành được thường nặng hơn tính năng.
3. **Phương án nào hỏng êm hơn?** Chậm đi tốt hơn sai âm thầm.
4. **Đo được không?** Đo được trong hai ngày thì đừng tranh luận hai tuần.

### Ghép với bài học
| Quyết định | Đọc sau khi học |
| :-- | :-- |
| [CD-01](./isolation-level-choice.md) | [DB-10](../database/10-isolation-levels-anomalies/README.md), [DB-11](../database/11-write-skew-serializable/README.md) |
| [CD-02](./connection-pool-sizing.md) | [DB-14](../database/14-connection-pool-sizing/README.md), [PERF-03](../performance/03-littles-law-queueing/README.md) |
| [CD-03](./virtual-vs-platform-threads.md) | [CONC-08](../concurrency/08-virtual-threads/README.md) |
| [CD-04](./redis-lock-vs-db-lock.md) | [DIST-14](../distributed-systems/14-distributed-lock-fencing/README.md) |
| [CD-05](./kafka-vs-rabbitmq.md) | [DIST-08](../distributed-systems/08-kafka-architecture/README.md) |
| [CD-06](./saga-orchestration-vs-choreography.md) | [DIST-12](../distributed-systems/12-saga-pattern/README.md) |
| [CD-07](./monolith-vs-microservices.md) | [ARCH-11](../backend-architecture/11-modular-monolith-vs-microservices/README.md) |
| [CD-08](./jenkins-vs-github-actions.md) | [CICD-02](../../02-devops-and-cloud/ci-cd-pipelines/02-jenkins-pipeline/README.md) |
| [CD-09](./terraform-workspace-vs-directory.md) | [IAC-04](../../02-devops-and-cloud/iac-terraform/04-multi-env-layout/README.md) |
| [CD-10](./helm-vs-kustomize.md) | [CTR-15](../../02-devops-and-cloud/containers-k8s/15-helm/README.md), [CTR-16](../../02-devops-and-cloud/containers-k8s/16-kustomize/README.md) |
| [CD-11](./deployment-strategy-choice.md) | [CICD-07](../../02-devops-and-cloud/ci-cd-pipelines/07-deployment-strategies/README.md) |

### Kiểm tra cả chủ đề
<details><summary>Đồng nghiệp nói "X là best practice". Phản hồi thế nào?</summary>

"Tốt nhất với bối cảnh nào?" Hỏi vấn đề nó giải quyết, ta có vấn đề đó không, và cái giá. Best practice là điểm bắt đầu tốt khi thiếu thông tin, không phải lý do để ngừng nghĩ.
</details>

**Việc của bạn:** mỗi chặng tự viết một quyết định có số đo của chính mình. Cách viết: [CQ-09](../code-quality/09-design-docs-adr/README.md).
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Concept decision** · Template: [concept-decision-template.md](templates/concept-decision-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| CD-01 | [Chọn Isolation Level: READ COMMITTED vs REPEATABLE READ vs SERIALIZABLE](isolation-level-choice.md) | Năm 1 · Q2 | ✍️ |
| CD-02 | [Pool sizing: nhỏ vs lớn](connection-pool-sizing.md) | Năm 1 · Q2 | ✍️ |
| CD-03 | [Virtual Threads vs Platform Thread Pool](virtual-vs-platform-threads.md) | Năm 1 · Q2 | ✍️ |
| CD-04 | [Distributed lock: Redis vs Database vs etcd](redis-lock-vs-db-lock.md) | Năm 1 · Q4 | ✍️ |
| CD-05 | [Kafka vs RabbitMQ](kafka-vs-rabbitmq.md) | Năm 1 · Q4 | ✍️ |
| CD-06 | [Saga: Orchestration vs Choreography](saga-orchestration-vs-choreography.md) | Năm 1 · Q4 | ✍️ |
| CD-07 | [Modular Monolith vs Microservices](monolith-vs-microservices.md) | Năm 1 · Q3 | ✍️ |
| CD-08 | [Jenkins vs GitHub Actions](jenkins-vs-github-actions.md) | Năm 1 · Q3 | ✍️ |
| CD-09 | [Terraform: Workspace vs Directory-per-env](terraform-workspace-vs-directory.md) | Năm 2 · Q1 | ✍️ |
| CD-10 | [Helm vs Kustomize](helm-vs-kustomize.md) | Năm 2 · Q3 | ✍️ |
| CD-11 | [Rolling vs Blue-Green vs Canary](deployment-strategy-choice.md) | Năm 2 · Q2 | ✍️ |

**Tài liệu gốc của chủ đề:** DDIA · PostgreSQL docs · HikariCP wiki "About Pool Sizing"

<!-- CURRICULUM:END -->
