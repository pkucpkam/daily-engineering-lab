# Concurrency

Java Memory Model, thread pool, lock, virtual threads và cách chẩn đoán lỗi đồng thời.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** giải thích một race condition bằng thứ tự sự kiện, định cỡ thread pool bằng phép tính, và đọc thread dump để biết hệ đang kẹt ở đâu.

### Bản đồ
```mermaid
flowchart LR
    J["Java Memory Model: ai thấy gì, khi nào"] --> V["volatile, synchronized"]
    J --> A["CAS, Atomic"]
    V --> L["Lock"]
    A --> C["ConcurrentHashMap"]
    L --> P["Thread pool"] --> F["CompletableFuture"]
    P --> VT["Virtual thread"]
    L --> D["Deadlock"] --> TD["Đọc thread dump"]
```
Có ba câu hỏi khác nhau, đừng trộn: **nhìn thấy** (thread khác thấy giá trị mới chưa?), **nguyên tử** (có bị chen giữa không?), **tiến triển** (có ai kẹt mãi không?).

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Happens-before | luật bảo đảm việc ghi ở đây được thấy ở kia | không phải "chạy trước theo đồng hồ" |
| `volatile` | bảo đảm nhìn thấy và thứ tự | `count++` vẫn không nguyên tử |
| CAS | "nếu vẫn là X thì đổi thành Y" bằng một lệnh CPU | tranh chấp cao thì thử lại nhiều |
| Hàng đợi của pool | nơi việc chờ khi hết thread | hàng đợi vô hạn chỉ dời sự cố sang OOM |
| Virtual thread | thread rẻ, hợp với việc *chờ* | không làm CPU nhanh hơn |

### Thứ tự học
1. **Nền:** [CONC-01](./01-jmm-happens-before/README.md) (khó, đọc hai lần) → [CONC-02](./02-volatile-synchronized/README.md) → [CONC-03](./03-cas-atomics/README.md).
2. **Dùng hằng ngày:** [CONC-04](./04-thread-pool-internals/README.md) → [CONC-05](./05-completablefuture/README.md) → [INC-05](../../03-production-troubleshooting/incident-labs/05-thread-pool-starvation/README.md) → [CONC-10](./10-thread-dump-analysis/README.md) → [CONC-09](./09-deadlock-livelock-starvation/README.md).
3. **Mở rộng:** [CONC-08](./08-virtual-threads/README.md), [CONC-06](./06-concurrenthashmap-internals/README.md), [CONC-07](./07-locks-reentrant-stamped/README.md), [CD-03](../concept-decisions/virtual-vs-platform-threads.md).

### Tự thí nghiệm
- Hai thread cùng `count++` một triệu lần. Đoán kết quả, rồi chạy 10 lần.
- Tạo deadlock, lấy `jcmd <pid> Thread.print`, tìm dòng `Found one Java-level deadlock`.

### Kiểm tra cả chủ đề
<details><summary>10.000 request đổ vào pool 200 thread và DB pool 20. Request cuối chờ ở đâu?</summary>

Lần lượt: backlog của TCP → hàng đợi kết nối của server → hàng đợi thread pool → hàng đợi xin connection (180 thread đứng ở đây) → khóa trong DB. Mỗi hàng đợi cần có giới hạn và timeout, timeout ngoài dài hơn trong ([DB-15](../database/15-timeout-chain/README.md)).
</details>
<details><summary>Test đồng thời chạy xanh 1.000 lần. Code đúng chưa?</summary>

Chưa chắc. Test chỉ chứng minh có lỗi, không chứng minh hết lỗi. Phải lập luận bằng happens-before; công cụ như jcstress tăng khả năng bắt được.
</details>

**Bẫy khi học:** thử thêm `synchronized` tới khi hết lỗi. Hãy vẽ hai cột (hai thread) và ghi từng bước.
**Đọc thêm:** *Java Concurrency in Practice* chương 2, 3, 8; [JEP 444](https://openjdk.org/jeps/444).
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| CONC-01 | [Java Memory Model & happens-before](01-jmm-happens-before/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-02 | [volatile, synchronized & monitor](02-volatile-synchronized/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-03 | [CAS, Atomic* & LongAdder](03-cas-atomics/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-04 | [Thread Pool Internals](04-thread-pool-internals/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-05 | [CompletableFuture & async composition](05-completablefuture/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-06 | [ConcurrentHashMap internals](06-concurrenthashmap-internals/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-07 | [ReentrantLock, ReadWriteLock, StampedLock](07-locks-reentrant-stamped/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-08 | [Virtual Threads vs Platform Threads](08-virtual-threads/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-09 | [Deadlock, Livelock, Starvation](09-deadlock-livelock-starvation/README.md) | Năm 1 · Q2 | ✍️ |
| CONC-10 | [Đọc Thread dump](10-thread-dump-analysis/README.md) | Năm 1 · Q2 | ✍️ |

**Tài liệu gốc của chủ đề:** Java Concurrency in Practice · JSR-133 FAQ · JEP 444 Virtual Threads · Doug Lea's concurrency papers

<!-- CURRICULUM:END -->
