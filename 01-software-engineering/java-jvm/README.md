# Java hiện đại & JVM Internals

Java hiện đại (7 → 21) và cơ chế bên trong JVM: class loading, bộ nhớ, JIT, GC, công cụ chẩn đoán.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** nhận một ứng dụng Java chậm hoặc hết bộ nhớ, chọn đúng công cụ, và chỉ ra nguyên nhân thay vì tăng `-Xmx`.

### Bản đồ
```mermaid
flowchart LR
    S[".java"] -->|javac| B[bytecode] -->|ClassLoader| M["Metaspace"]
    B --> X["Interpreter → C1 → C2"]
    X --> H["Heap: young, old"]
    H --> G["GC: G1, ZGC"]
    X --> T["Stack mỗi thread"]
```
JVM làm ba việc lớn: **nạp class**, **biên dịch lúc chạy**, **dọn bộ nhớ**. Mọi lỗi lạ thuộc về một trong ba, hoặc về bộ nhớ nằm *ngoài* heap.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Khi nào bạn gặp |
| :-- | :-- | :-- |
| Young/old | đa số object chết sớm nên dọn vùng mới thường xuyên, vùng cũ thưa hơn | đọc GC log |
| GC root | điểm bắt đầu để biết object còn sống: stack, static, JNI | tìm rò bộ nhớ |
| Safepoint | nơi mọi thread dừng được để JVM làm việc | khoảng dừng lạ không phải do GC |
| Warm-up | code nhanh dần khi C2 biên dịch | benchmark sai, p99 xấu sau deploy |
| Off-heap | metaspace, stack, direct buffer, code cache | container bị kill dù heap còn trống |

### Thứ tự học
1. **Ngôn ngữ:** [JVM-01](./01-java-8-to-21-bridge/README.md) → [JVM-02](./02-records-sealed-pattern-matching/README.md).
2. **Bộ nhớ, học kỹ:** [JVM-04](./04-jvm-memory-areas/README.md) → [JVM-06](./06-gc-fundamentals-g1/README.md) → [JVM-08](./08-gc-log-analysis/README.md) → [JVM-09](./09-heap-dump-mat-jfr/README.md), rồi làm [INC-07](../../03-production-troubleshooting/incident-labs/07-memory-leak-heap/README.md).
3. **Bổ sung:** [JVM-03](./03-class-loading/README.md), [JVM-05](./05-jit-compilation/README.md). Khi cần: [JVM-07](./07-zgc-low-latency/README.md), [JVM-10](./10-metaspace-classloader-leak/README.md).
4. **Đưa hệ cũ lên (khi cần):** [JVM-11](./11-legacy-upgrade/README.md), sau [CQ-04](../code-quality/04-legacy-characterization-tests/README.md) và [CQ-05](../code-quality/05-seams-strangler/README.md).

### Tự thí nghiệm
- Viết chương trình rò bộ nhớ 20 dòng, chạy `-Xmx64m -XX:+HeapDumpOnOutOfMemoryError`, mở dump bằng MAT.
- Chạy `jcmd <pid> VM.native_memory summary` (cần `-XX:NativeMemoryTracking=summary`) và cộng các vùng lại.

### Kiểm tra cả chủ đề
<details><summary>RSS của process là 1,5 GB trong khi <code>-Xmx1g</code>. 500 MB kia ở đâu?</summary>

Metaspace, code cache, stack (số thread × tối đa khoảng 1 MB), direct buffer, cấu trúc nội bộ của GC, thư viện native. Đo bằng Native Memory Tracking, đừng đoán.
</details>
<details><summary>Heap sau mỗi lần GC cứ cao dần. Rò bộ nhớ hay tải tăng?</summary>

Nhìn mức heap *ngay sau full/mixed GC*: rò thì tiếp tục tăng khi tải đứng yên. Lấy hai heap dump cách nhau một giờ, so số lượng theo class, rồi tìm đường tới GC root.
</details>

**Bẫy khi học:** thuộc lòng cờ JVM. Học cách *đọc* log và dump trước; cờ thì tra được.
**Đọc thêm:** [HotSpot GC Tuning Guide](https://docs.oracle.com/en/java/javase/21/gctuning/).
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| JVM-01 | [Java 7 → 21: Bridge Cheatsheet](01-java-8-to-21-bridge/README.md) | Quý 0 · Bridge | ✍️ |
| JVM-02 | [Records, Sealed classes, Pattern matching](02-records-sealed-pattern-matching/README.md) | Quý 0 · Bridge | ✍️ |
| JVM-03 | [Class loading & ClassLoader hierarchy](03-class-loading/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-04 | [JVM Memory: Heap, Stack, Metaspace, Direct memory](04-jvm-memory-areas/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-05 | [JIT: Interpreter, C1, C2, tiered compilation](05-jit-compilation/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-06 | [GC cơ bản & G1](06-gc-fundamentals-g1/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-07 | [ZGC / Shenandoah & low-latency GC](07-zgc-low-latency/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-08 | [Đọc GC log](08-gc-log-analysis/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-09 | [Heap dump, Eclipse MAT, JFR](09-heap-dump-mat-jfr/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-10 | [Metaspace & ClassLoader leak](10-metaspace-classloader-leak/README.md) | Năm 1 · Q1 | ✍️ |
| JVM-11 | [Nâng cấp hệ thống legacy: Java 7/8 → 21, javax → jakarta](11-legacy-upgrade/README.md) | Năm 1 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** JVM Specification · Effective Java 3rd · Oracle GC Tuning Guide · JEP index (openjdk.org/jeps)

<!-- CURRICULUM:END -->
