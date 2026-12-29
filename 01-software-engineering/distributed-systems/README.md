# Distributed Systems

Replication, partitioning, consensus, thời gian, Kafka và các pattern giao dịch phân tán.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** với bất kỳ luồng nào qua mạng, chỉ ra chỗ có thể mất, trùng, đảo thứ tự, và thiết kế để kết quả vẫn đúng.

### Bản đồ
```mermaid
flowchart LR
    F["Mạng hỏng, đồng hồ lệch"] --> R["Sao chép dữ liệu"] --> C["Nhất quán: CAP, lag"]
    R --> X["Đồng thuận: Raft"]
    F --> K["Kafka"] --> D["Giao trùng → lũy đẳng"]
    D --> O["Outbox"] --> S["Saga"]
    K --> H["Hợp đồng dữ liệu"]
    X --> L["Khóa phân tán, fencing"]
```
Mọi khó khăn đến từ một sự thật: gửi đi mà không thấy trả lời, bạn **không biết** việc đó đã xảy ra hay chưa.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Partial failure | một phần hỏng, phần còn lại vẫn chạy | timeout không có nghĩa là thất bại |
| CAP | khi mạng đứt, chọn trả lời (có thể cũ) hay từ chối | không phải "chọn 2 trong 3" lúc bình thường |
| Quorum | đa số đồng ý; hai đa số luôn giao nhau | 4 node không chịu lỗi tốt hơn 3 |
| Lũy đẳng | làm lại không đổi kết quả | phải thiết kế, không tự có |
| Fencing token | số tăng dần để kho dữ liệu từ chối người giữ khóa cũ | khóa có TTL một mình là chưa đủ |

### Thứ tự học
1. **Vì sao khó:** [DIST-01](./01-fallacies/README.md) → [DIST-02](./02-cap-pacelc/README.md) → [DIST-03](./03-replication-models/README.md) → [DIST-04](./04-replication-lag/README.md).
2. **Phần dùng hằng ngày:** [DIST-08](./08-kafka-architecture/README.md) → [DIST-09](./09-kafka-consumer-groups/README.md) → [DIST-10](./10-delivery-semantics/README.md) → [DIST-15](./15-data-contracts-schema-evolution/README.md) → [DIST-11](./11-outbox-pattern/README.md) → [DIST-12](./12-saga-pattern/README.md), làm [INC-14](../../03-production-troubleshooting/incident-labs/14-kafka-rebalance-loop/README.md), [INC-15](../../03-production-troubleshooting/incident-labs/15-duplicate-message-processing/README.md).
3. **Nền sâu:** [DIST-14](./14-distributed-lock-fencing/README.md), [DIST-07](./07-time-clocks-ordering/README.md), [DIST-05](./05-partitioning-consistent-hashing/README.md), [DIST-06](./06-raft-consensus/README.md), [DIST-13](./13-cqrs-event-sourcing/README.md).
4. **Khi cần tìm kiếm:** [DIST-16](./16-search-index-sync/README.md), sau [DIST-11](./11-outbox-pattern/README.md).

### Tự thí nghiệm
- Vẽ luồng của bạn, đặt dấu ✂️ vào từng khe giữa hai bước, rồi `kill -9` đúng ở đó.
- Chạy [mô phỏng Raft](https://raft.github.io/), tắt leader và đoán node nào thắng.

### Kiểm tra cả chủ đề
<details><summary>Ghi đơn vào DB rồi gửi Kafka. Vì sao đổi thứ tự cũng không cứu được?</summary>

DB trước: chết ở giữa thì mất event. Kafka trước: DB rollback thì có event cho đơn không tồn tại. Hai hệ không chung transaction. Outbox biến nó thành *một* lần ghi DB, rồi phát lại tới khi thành công, kèm bên nhận lũy đẳng.
</details>
<details><summary>Thanh toán bị timeout. Làm gì tiếp?</summary>

Không báo thất bại, không trừ lại bằng yêu cầu mới. Gửi lại với **cùng idempotency key**, hoặc hỏi trạng thái theo mã giao dịch. Đơn nằm ở trạng thái "đang xác minh", có đối soát cuối ngày.
</details>

**Bẫy khi học:** đọc về Raft trước khi hiểu lũy đẳng. Phần lớn công việc thật nằm ở lượt 2.
**Đọc thêm:** *Designing Data-Intensive Applications* chương 5, 7, 8, 9, 11.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| DIST-01 | [8 Fallacies of Distributed Computing](01-fallacies/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-02 | [CAP & PACELC](02-cap-pacelc/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-03 | [Replication: leader-follower, multi-leader, leaderless](03-replication-models/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-04 | [Replication lag & read-your-writes](04-replication-lag/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-05 | [Partitioning & Consistent hashing](05-partitioning-consistent-hashing/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-06 | [Consensus & Raft](06-raft-consensus/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-07 | [Thời gian, đồng hồ & thứ tự](07-time-clocks-ordering/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-08 | [Kafka architecture](08-kafka-architecture/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-09 | [Kafka consumer groups & rebalancing](09-kafka-consumer-groups/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-10 | [At-most/at-least/exactly-once & idempotent consumer](10-delivery-semantics/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-11 | [Transactional Outbox & CDC](11-outbox-pattern/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-12 | [Saga: orchestration vs choreography](12-saga-pattern/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-13 | [CQRS & Event Sourcing](13-cqrs-event-sourcing/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-14 | [Distributed lock & fencing token](14-distributed-lock-fencing/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-15 | [Hợp đồng dữ liệu: Avro/Protobuf, Schema Registry, tiến hóa schema](15-data-contracts-schema-evolution/README.md) | Năm 1 · Q4 | ✍️ |
| DIST-16 | [Tìm kiếm với Elasticsearch và đồng bộ từ database](16-search-index-sync/README.md) | Năm 1 · Q4 | ✍️ |

**Tài liệu gốc của chủ đề:** Designing Data-Intensive Applications · Kafka: The Definitive Guide · Raft paper (raft.github.io) · Jepsen analyses · microservices.io

<!-- CURRICULUM:END -->
