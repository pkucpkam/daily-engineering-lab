# Incident Labs (tái hiện sự cố có chủ đích)

Sự cố được **tái hiện có chủ đích** để luyện điều tra: đề bài như ticket thật, có lab chạy được, đáp án ẩn. Sau mỗi lab, người học tự viết bug-case vào `../bug-cases/content/`.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** giữ bình tĩnh trước một hệ đang cháy, đi từ triệu chứng tới nguyên nhân bằng bằng chứng, và viết lại để đội không gặp lần hai.

### Vòng điều tra
```mermaid
flowchart LR
    S["Triệu chứng: ai, từ lúc nào, bao nhiêu"] --> M["Cầm máu trước"]
    M --> H["≥ 3 giả thuyết"] --> P["Mỗi cái dự đoán điều gì?"]
    P --> T["Phép thử rẻ nhất loại được nhiều nhất"]
    T -->|sai| H
    T -->|đúng| R["Nguyên nhân gốc"] --> F["Sửa, thêm test và alert"]
```
Lỗi lớn nhất của người mới là tìm bằng chứng *ủng hộ* giả thuyết đầu tiên. Hãy tìm thứ *bác bỏ* nó.

### Cách làm một lab (2,5 giờ)
1. **20 phút** đọc ticket và `evidence/`. Viết dòng thời gian. **Không mở `BRIEF.md`**: file đó lộ nguyên nhân.
2. **10 phút** viết ít nhất ba giả thuyết. Với mỗi cái: "nếu đúng thì tôi sẽ thấy …, nếu sai thì thấy …".
3. **60 phút** tái hiện và loại dần. Bí quá 20 phút mới mở *một* tầng của `hints.md`.
4. **30 phút** sửa, rồi chứng minh bằng cùng phép đo đã cho thấy lỗi.
5. **30 phút** đọc `solution.md`, viết bug-case bằng lời của bạn.

### Đọc triệu chứng
| Thấy | Nghĩ tới trước | Lab |
| :-- | :-- | :-- |
| Rất nhiều câu SQL nhỏ | N+1 | [INC-01](./01-n-plus-1-latency-spike/README.md) |
| Chậm nhưng CPU thấp | đang chờ: pool, khóa, dịch vụ ngoài | [INC-02](./02-db-pool-exhaustion/README.md), [INC-05](./05-thread-pool-starvation/README.md) |
| Chậm đột ngột, không deploy | dữ liệu hoặc plan đổi | [INC-06](./06-slow-query-stale-stats/README.md) |
| Số liệu lệch, không có lỗi | race, trùng message, transaction không chạy | [INC-04](./04-lost-update-race/README.md), [INC-09](./09-transactional-self-invocation/README.md), [INC-15](./15-duplicate-message-processing/README.md) |
| Job báo thành công nhưng thiếu dữ liệu | lật trang trên tập đang đổi, lỗi bị nuốt | [INC-20](./20-batch-skips-half/README.md), [INC-19](./19-backup-cannot-restore/README.md) |
| Bộ nhớ tăng đều | rò: heap, metaspace, socket | [INC-07](./07-memory-leak-heap/README.md), [INC-08](./08-metaspace-leak-redeploy/README.md), [INC-12](./12-close-wait-leak/README.md) |
| Hỏng lan từ dịch vụ này sang dịch vụ khác | retry, thiếu timeout | [INC-11](./11-retry-storm/README.md) |
| Pod khởi động lại liên tục | probe, OOM | [INC-13](./13-container-oomkilled/README.md), [INC-16](./16-k8s-crashloop-probes/README.md) |
| p99 xấu, trung bình vẫn đẹp | CPU bị bóp, DNS, GC | [INC-17](./17-k8s-dns-latency/README.md), [INC-18](./18-cpu-throttling-latency/README.md) |

### Thứ tự
Làm lab ngay sau bài học liên quan, theo [STUDY-PLAN](../../STUDY-PLAN.md). Ba tháng sau **làm lại** mà không đọc ghi chú và so thời gian.

### Kiểm tra cả chủ đề
<details><summary>Khởi động lại thì hết lỗi. Ghi "đã xử lý" được chưa?</summary>

Mới cầm máu. Restart xóa luôn bằng chứng: lần sau lấy thread dump, heap dump và log *trước* khi restart (mất khoảng một phút). Nguyên nhân gốc phải giải thích được cả *vì sao lúc đó* và *vì sao restart lại hết*.
</details>
<details><summary>Có một deploy lúc 14:00, lỗi bắt đầu lúc 14:10. Kết luận được gì?</summary>

Đó là giả thuyết mạnh, chưa phải kết luận. Rollback vừa cầm máu vừa là phép thử. Lỗi vẫn còn sau rollback thì tìm thứ khác cùng lúc: tải, job định kỳ, chứng chỉ, dịch vụ ngoài.
</details>
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Incident lab** · Template: [incident-lab-template.md](../../docs/templates/incident-lab-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| INC-01 | [N+1 query gây latency spike](01-n-plus-1-latency-spike) | Năm 1 · Q2 | ✍️ |
| INC-02 | [Cạn connection pool](02-db-pool-exhaustion) | Năm 1 · Q2 | ✍️ |
| INC-03 | [Deadlock trong database](03-db-deadlock) | Năm 1 · Q2 | ✍️ |
| INC-04 | [Lost update do race condition](04-lost-update-race) | Năm 1 · Q2 | ✍️ |
| INC-05 | [Thread pool starvation](05-thread-pool-starvation) | Năm 1 · Q2 | ✍️ |
| INC-06 | [Query chậm đột ngột do statistics cũ / plan đổi](06-slow-query-stale-stats) | Năm 1 · Q2 | ✍️ |
| INC-07 | [Memory leak trên heap](07-memory-leak-heap) | Năm 1 · Q1 | ✍️ |
| INC-08 | [OOM Metaspace sau nhiều lần redeploy](08-metaspace-leak-redeploy) | Năm 1 · Q1 | ✍️ |
| INC-09 | [@Transactional không có tác dụng (self-invocation)](09-transactional-self-invocation) | Năm 1 · Q3 | ✍️ |
| INC-10 | [Cache stampede làm sập DB](10-cache-stampede) | Năm 1 · Q3 | ✍️ |
| INC-11 | [Retry storm gây cascading failure](11-retry-storm) | Năm 1 · Q3 | ✍️ |
| INC-12 | [CLOSE_WAIT tích tụ do không đóng connection](12-close-wait-leak) | Năm 1 · Q3 | ✍️ |
| INC-13 | [Container OOMKilled dù heap còn trống](13-container-oomkilled) | Năm 1 · Q3 | ✍️ |
| INC-14 | [Kafka consumer rebalance liên tục](14-kafka-rebalance-loop) | Năm 1 · Q4 | ✍️ |
| INC-15 | [Xử lý trùng message (trừ tiền 2 lần)](15-duplicate-message-processing) | Năm 1 · Q4 | ✍️ |
| INC-16 | [CrashLoopBackOff do liveness probe sai](16-k8s-crashloop-probes) | Năm 2 · Q3 | ✍️ |
| INC-17 | [Latency cao do DNS trong Kubernetes (ndots)](17-k8s-dns-latency) | Năm 2 · Q3 | ✍️ |
| INC-18 | [p99 latency cao do CPU throttling](18-cpu-throttling-latency) | Năm 2 · Q3 | ✍️ |
| INC-19 | [Backup không khôi phục được](19-backup-cannot-restore) | Năm 1 · Q2 | ✍️ |
| INC-20 | [Job đêm bỏ sót một nửa dữ liệu](20-batch-skips-half) | Năm 1 · Q3 | ✍️ |
| INC-21 | [Cổng thanh toán từ chối mọi kết nối lúc nửa đêm](21-expired-certificate) | Năm 1 · Q4 | ✍️ |
| INC-22 | [Ổ đĩa của database đầy dần rồi dừng hẳn](22-wal-disk-full) | Năm 1 · Q2 | ✍️ |
| INC-23 | [Trang đơn hàng treo ngay sau khi deploy](23-migration-freezes-table) | Năm 1 · Q3 | ✍️ |
| INC-24 | [Báo cáo doanh thu lệch với kế toán](24-revenue-wrong-day) | Năm 1 · Q3 | ✍️ |

**Tài liệu gốc của chủ đề:** Release It! · Google SRE book · danluu/post-mortems (GitHub)

<!-- CURRICULUM:END -->
