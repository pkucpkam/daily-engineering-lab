# STUDY-PLAN: lịch học theo tuần

> **Mỗi tuần mở file này.** [ROADMAP](./ROADMAP.md) nói học gì và vì sao, [CURRICULUM](./CURRICULUM.md) là danh mục đủ 271 mục, còn file này nói **tuần này làm gì**.
> Khi thứ tự ở đây khác thứ tự trong CURRICULUM thì đi theo file này. Trường `prerequisites` trong các bài hiện chỉ ghi "bài liền trước cùng chủ đề", không phải phụ thuộc bắt buộc.

## 1. Vì sao không học tuần tự 271 mục

Quý 0 và Năm 1 trong CURRICULUM có 207 mục. Với nhịp khoảng 2 bài học và 1 lab mỗi tuần, phần đó không thể xong trong một năm, chưa kể Project 1. Vì vậy các mục được chia ba mức:

| Mức | Số mục | Cách học | Ước tính mỗi mục |
| :-- | --: | :-- | :-- |
| **Học kỹ** | 84 | Lý thuyết, bài tập L1–L2, lab, `my-notes.md`, explain-back | 3,5 giờ |
| **Đọc nhanh** | 123 | Đọc TL;DR và phần cơ chế, làm self-check; bỏ lab | 0,4–1 giờ |
| **Incident lab** | 19 | Tự điều tra trước, hết cách mới mở `hints.md` | 2,5 giờ |
| **Khi cần** | 45 | Để dành, xem [mục 5](#5-học-khi-cần) | — |

Tổng cộng 109 tuần, khoảng 679 giờ, trung bình 6.7 giờ mỗi tuần có bài; phần còn lại của quỹ 8–10 giờ/tuần là để bù trễ. Số giờ là **ước tính**: sau 4 tuần, so với cột "Minutes spent" trong weekly-log của bạn rồi chỉnh lại.

## 2. Toàn cảnh

| Chặng | Tuần | Bắt đầu | Giờ | Kết quả |
| :-- | :-- | :-- | --: | :-- |
| Chặng 0 · Khởi động | 1–4 | 04/01/2027 | 24 | Dựng nhịp học, máy chạy được lab, đọc và sửa code lạ không cần AI. |
| Chặng 1 · Java, chất lượng code, Linux nền | 5–14 | 01/02/2027 | 51 | Test và refactor được code legacy; hiểu bộ nhớ JVM, process và TCP. |
| Chặng 2 · Concurrency, PostgreSQL, hiệu năng | 15–30 | 12/04/2027 | 89 | Trả lời được: 10.000 request đổ vào thread pool 200 và DB pool 20 thì xếp hàng ở đâu. |
| Chặng 3 · Backend, Docker, CI + Project 1 M1 | 31–46 | 02/08/2027 | 111 | Dựng API đặt hàng flash sale chạy bằng một lệnh Compose, có CI và số đo. |
| Chặng 4 · Hệ phân tán + Project 1 M2 | 47–60 | 22/11/2027 | 89 | Kafka, outbox, saga chịu được kill consumer và broker chết. |
| Chặng 5 · System design, security, AWS | 61–71 | 28/02/2028 | 60 | Thiết kế có ước lượng số; đưa Project 1 lên AWS bằng tay để biết thứ sẽ tự động hóa. |
| Chặng 6 · Terraform, delivery + Project 2 | 72–84 | 15/05/2028 | 88 | Dựng một môi trường bằng một lệnh; bản lỗi tự rollback. |
| Chặng 7 · Kubernetes, observability + Project 1 M3 | 85–96 | 14/08/2028 | 78 | Đưa Project 1 lên K8s qua GitOps, có SLO và alert. |
| Chặng 8 · AI Engineering | 97–100 | 06/11/2028 | 28 | Xây RAG trên chính tài liệu repo này, đo được chất lượng retrieval, chi phí và latency. |
| Chặng 9 · Internal Developer Platform | 101–109 | 04/12/2028 | 62 | Người khác deploy được service mới mà không cần hỏi bạn. |

Trễ thì **dời ngày, không học dồn**. Sau tuần 109, đi theo một nhánh ở ROADMAP §5 (Năm 3): Platform, SRE hoặc Architect.

## 3. Trước tuần 1

> **Chưa vững Java hoặc SQL cơ bản?** Làm [bài kiểm 10 câu](./00-foundations/programming-basics/README.md). Dưới 9 câu thì học các bài `BASE` còn hổng **trước** tuần 1 rồi dời cả lịch đi chừng ấy tuần; học đủ tám bài mất khoảng 8–10 tuần. Số tuần đó chưa nằm trong 109 tuần dưới đây.

- [ ] `java -version` ra 21, `mvn -v` chạy được từ terminal (thêm thư mục `bin` của Maven vào `PATH`).
- [ ] Docker Desktop bật được, `docker run --rm hello-world` chạy.
- [ ] Có một shell Linux (WSL2) cho các bài LNX và CTR.
- [ ] Chạy thử một lab: `mvn test` trong [lab JVM-01](./01-software-engineering/java-jvm/01-java-8-to-21-bridge/lab/README.md).
- [ ] Điền cột "Hiện tại" của Skill Matrix (ROADMAP §4).

### Nhịp một tuần

| Ngày | Việc |
| :-- | :-- |
| T2–T3 | Đọc bài "học kỹ", ghi dự đoán trước khi chạy lab |
| T4–T5 | Bài tập L1–L2, đọc các bài "đọc nhanh" |
| T6 | Nghỉ hoặc bù |
| T7 | Lab, incident hoặc project (3–4 giờ) |
| CN | Explain-back 5 phút mỗi bài, viết `weekly-log`, đổi ⬜ thành ✅ |

**Ôn lại:** explain-back mỗi bài "học kỹ" thêm lần nữa sau 1 tuần và sau 1 tháng. Trượt thì đọc lại đúng phần bị hổng.

**Một bài "học kỹ" được tính là xong khi** explain-back không nhìn tài liệu và làm xong bài tập L2. Khi đó mới đổi status sang ✅ trong CURRICULUM. Bài "đọc nhanh" dừng ở 👀.

**Khi lab lỗi:** nhiều lab chưa được chạy kiểm chứng. Tự sửa trong 45 phút; nếu lỗi nằm ở bài thì sửa luôn bài đó và ghi số đo của máy bạn.

## 4. Lịch từng tuần

### Chặng 0 · Khởi động

**Mục tiêu:** Dựng nhịp học, máy chạy được lab, đọc và sửa code lạ không cần AI.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 1 | 04/01/2027 | [GIT-01](00-foundations/git-workflow/01-git-internals/README.md) Git Internals: objects, refs, index | — | Dựng máy (mục 3) và điền cột "Hiện tại" của Skill Matrix | 5.5 | ⬜ |
| 2 | 11/01/2027 | [GIT-02](00-foundations/git-workflow/02-rebase-cherry-pick-reflog/README.md) Rebase, Cherry-pick, Reflog | [GIT-03](00-foundations/git-workflow/03-git-bisect/README.md) Tìm bug bằng git bisect<br>[GIT-04](00-foundations/git-workflow/04-branching-conventional-commits/README.md) Branching strategy & Conventional Commits | Lab của bài học kỹ | 5.5 | ⬜ |
| 3 | 18/01/2027 | [JVM-01](01-software-engineering/java-jvm/01-java-8-to-21-bridge/README.md) Java 7 → 21: Bridge Cheatsheet | [JVM-02](01-software-engineering/java-jvm/02-records-sealed-pattern-matching/README.md) Records, Sealed classes, Pattern matching<br>[AI-01](01-software-engineering/ai-engineering/01-ai-assisted-dev-playbook/README.md) AI-assisted development playbook | Lab của bài học kỹ | 5.5 | ⬜ |
| 4 | 25/01/2027 | [READ-01](00-foundations/code-reading/01-code-reading-method/README.md) Phương pháp đọc code lạ<br>[READ-02](00-foundations/code-reading/02-hikaricp-walkthrough/README.md) Đọc source HikariCP | — | Lab của bài học kỹ | 7 | ⬜ |

**Qua chặng khi:** Viết lại một module kiểu Java 7 bằng Java 21 và giải thích được từng khác biệt; dùng `git bisect` tìm ra một bug.

### Chặng 1 · Java, chất lượng code, Linux nền

**Mục tiêu:** Test và refactor được code legacy; hiểu bộ nhớ JVM, process và TCP.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 5 | 01/02/2027 | [CQ-06](01-software-engineering/code-quality/06-junit5-mockito/README.md) JUnit 5 & Mockito | [CQ-07](01-software-engineering/code-quality/07-test-pyramid-mocking/README.md) Test pyramid & khi nào KHÔNG mock<br>[DSA-01](00-foundations/dsa/01-complexity-analysis/README.md) Độ phức tạp & Big-O thực dụng<br>[CQ-01](01-software-engineering/code-quality/01-solid-in-practice/README.md) SOLID áp dụng thực tế | Lab của bài học kỹ | 6.5 | ⬜ |
| 6 | 08/02/2027 | [CQ-04](01-software-engineering/code-quality/04-legacy-characterization-tests/README.md) Legacy code & Characterization tests | [CQ-02](01-software-engineering/code-quality/02-cohesion-coupling-deep-modules/README.md) Cohesion, Coupling, Deep modules<br>[CQ-03](01-software-engineering/code-quality/03-refactoring-catalog/README.md) Refactoring catalog & code smells | Lab của bài học kỹ | 5.5 | ⬜ |
| 7 | 15/02/2027 | [CQ-05](01-software-engineering/code-quality/05-seams-strangler/README.md) Seams & Strangler Fig | [DSA-02](00-foundations/dsa/02-hash-map-internals/README.md) HashMap internals<br>[LNX-06](02-devops-and-cloud/linux-networking/06-shell-scripting/README.md) Shell scripting tự động hóa | Lab của bài học kỹ | 5.5 | ⬜ |
| 8 | 22/02/2027 | [CQ-08](01-software-engineering/code-quality/08-testcontainers/README.md) Integration test với Testcontainers | [DSA-06](00-foundations/dsa/06-lru-cache/README.md) LRU Cache<br>[JVM-03](01-software-engineering/java-jvm/03-class-loading/README.md) Class loading & ClassLoader hierarchy | Lab của bài học kỹ | 5.5 | ⬜ |
| 9 | 01/03/2027 | [JVM-04](01-software-engineering/java-jvm/04-jvm-memory-areas/README.md) JVM Memory: Heap, Stack, Metaspace, Direct memory | [JVM-05](01-software-engineering/java-jvm/05-jit-compilation/README.md) JIT: Interpreter, C1, C2, tiered compilation | Lab của bài học kỹ | 4.5 | ⬜ |
| 10 | 08/03/2027 | [JVM-06](01-software-engineering/java-jvm/06-gc-fundamentals-g1/README.md) GC cơ bản & G1 | [JVM-08](01-software-engineering/java-jvm/08-gc-log-analysis/README.md) Đọc GC log | Lab của bài học kỹ | 4.5 | ⬜ |
| 11 | 15/03/2027 | [JVM-09](01-software-engineering/java-jvm/09-heap-dump-mat-jfr/README.md) Heap dump, Eclipse MAT, JFR | — | [INC-07](03-production-troubleshooting/incident-labs/07-memory-leak-heap/README.md) Memory leak trên heap | 6 | ⬜ |
| 12 | 22/03/2027 | [LNX-01](02-devops-and-cloud/linux-networking/01-processes-signals/README.md) Process, thread & signal | [LNX-02](02-devops-and-cloud/linux-networking/02-file-descriptors-io/README.md) File descriptor & I/O<br>[LNX-03](02-devops-and-cloud/linux-networking/03-memory-pagecache-oom/README.md) Virtual memory, page cache, swap & OOM killer<br>[LNX-05](02-devops-and-cloud/linux-networking/05-linux-perf-tools/README.md) Công cụ hiệu năng Linux | Lab của bài học kỹ | 6.5 | ⬜ |
| 13 | 29/03/2027 | [LNX-08](02-devops-and-cloud/linux-networking/08-tcp-handshake-states/README.md) TCP: handshake, state machine, backlog | [LNX-09](02-devops-and-cloud/linux-networking/09-time-wait-close-wait/README.md) TIME_WAIT, CLOSE_WAIT & socket exhaustion<br>[LNX-10](02-devops-and-cloud/linux-networking/10-http-versions/README.md) HTTP/1.1 vs HTTP/2 vs HTTP/3<br>[LNX-11](02-devops-and-cloud/linux-networking/11-dns-resolution/README.md) DNS resolution & troubleshooting | Lab của bài học kỹ | 6.5 | ⬜ |
| 14 | 05/04/2027 | **Tuần đệm** | — | Làm lại bài explain-back trượt, chạy Exit Criteria chặng 1 | — | ⬜ |

**Qua chặng khi:** Phân tích được một heap dump; refactor một class không có test bằng characterization test trước.

### Chặng 2 · Concurrency, PostgreSQL, hiệu năng

**Mục tiêu:** Trả lời được: 10.000 request đổ vào thread pool 200 và DB pool 20 thì xếp hàng ở đâu.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 15 | 12/04/2027 | [CONC-01](01-software-engineering/concurrency/01-jmm-happens-before/README.md) Java Memory Model & happens-before | [CONC-02](01-software-engineering/concurrency/02-volatile-synchronized/README.md) volatile, synchronized & monitor<br>[CONC-03](01-software-engineering/concurrency/03-cas-atomics/README.md) CAS, Atomic* & LongAdder | Lab của bài học kỹ | 5.5 | ⬜ |
| 16 | 19/04/2027 | [CONC-04](01-software-engineering/concurrency/04-thread-pool-internals/README.md) Thread Pool Internals | [CONC-05](01-software-engineering/concurrency/05-completablefuture/README.md) CompletableFuture & async composition | [INC-05](03-production-troubleshooting/incident-labs/05-thread-pool-starvation/README.md) Thread pool starvation | 7 | ⬜ |
| 17 | 26/04/2027 | [CONC-10](01-software-engineering/concurrency/10-thread-dump-analysis/README.md) Đọc Thread dump | [CONC-09](01-software-engineering/concurrency/09-deadlock-livelock-starvation/README.md) Deadlock, Livelock, Starvation<br>[CONC-06](01-software-engineering/concurrency/06-concurrenthashmap-internals/README.md) ConcurrentHashMap internals | Lab của bài học kỹ | 5.5 | ⬜ |
| 18 | 03/05/2027 | [CONC-08](01-software-engineering/concurrency/08-virtual-threads/README.md) Virtual Threads vs Platform Threads | [CD-03](01-software-engineering/concept-decisions/virtual-vs-platform-threads.md) Virtual Threads vs Platform Thread Pool<br>[CONC-07](01-software-engineering/concurrency/07-locks-reentrant-stamped/README.md) ReentrantLock, ReadWriteLock, StampedLock | Lab của bài học kỹ | 5.1 | ⬜ |
| 19 | 10/05/2027 | [DB-03](01-software-engineering/database/03-btree-index-internals/README.md) B-tree index internals | [DSA-03](00-foundations/dsa/03-trees-btree/README.md) Cây, BST, B-tree<br>[DB-01](01-software-engineering/database/01-storage-page-heap-toast/README.md) Storage: page, heap tuple, TOAST<br>[DB-04](01-software-engineering/database/04-index-types/README.md) Hash, GIN, GiST, BRIN, partial & expression index | Lab của bài học kỹ | 6.5 | ⬜ |
| 20 | 17/05/2027 | [DB-06](01-software-engineering/database/06-explain-analyze-planner/README.md) EXPLAIN ANALYZE & Query planner | [DB-05](01-software-engineering/database/05-composite-covering-index/README.md) Composite & covering index<br>[DB-07](01-software-engineering/database/07-statistics-bad-plans/README.md) Statistics & bad plans | Lab của bài học kỹ | 5.5 | ⬜ |
| 21 | 24/05/2027 | — | [DB-02](01-software-engineering/database/02-wal-durability/README.md) WAL, checkpoint & durability | [INC-01](03-production-troubleshooting/incident-labs/01-n-plus-1-latency-spike/README.md) N+1 query gây latency spike<br>[INC-06](03-production-troubleshooting/incident-labs/06-slow-query-stale-stats/README.md) Query chậm đột ngột do statistics cũ / plan đổi | 6 | ⬜ |
| 22 | 31/05/2027 | [DB-08](01-software-engineering/database/08-mvcc/README.md) MVCC: xmin, xmax, snapshot | [DB-09](01-software-engineering/database/09-vacuum-bloat/README.md) VACUUM, autovacuum & bloat | Lab của bài học kỹ | 4.5 | ⬜ |
| 23 | 07/06/2027 | [DB-10](01-software-engineering/database/10-isolation-levels-anomalies/README.md) Isolation levels & anomalies | [DB-11](01-software-engineering/database/11-write-skew-serializable/README.md) Write skew & SERIALIZABLE (SSI)<br>[CD-01](01-software-engineering/concept-decisions/isolation-level-choice.md) Chọn Isolation Level: READ COMMITTED vs REPEATABLE READ vs SERIALIZABLE | Lab của bài học kỹ | 5.1 | ⬜ |
| 24 | 14/06/2027 | [DB-12](01-software-engineering/database/12-row-locks-skip-locked/README.md) Row locks, FOR UPDATE, SKIP LOCKED | — | [INC-03](03-production-troubleshooting/incident-labs/03-db-deadlock/README.md) Deadlock trong database<br>[INC-04](03-production-troubleshooting/incident-labs/04-lost-update-race/README.md) Lost update do race condition | 8.5 | ⬜ |
| 25 | 21/06/2027 | [PERF-02](01-software-engineering/performance/02-latency-percentiles/README.md) Latency percentiles & coordinated omission | [PERF-01](01-software-engineering/performance/01-measure-first/README.md) Phương pháp: đo trước, tối ưu sau<br>[PERF-03](01-software-engineering/performance/03-littles-law-queueing/README.md) Little's Law & queueing theory cơ bản | Lab của bài học kỹ | 5.5 | ⬜ |
| 26 | 28/06/2027 | [DB-14](01-software-engineering/database/14-connection-pool-sizing/README.md) Connection pool: HikariCP sizing & exhaustion | [CD-02](01-software-engineering/concept-decisions/connection-pool-sizing.md) Pool sizing: nhỏ vs lớn | [INC-02](03-production-troubleshooting/incident-labs/02-db-pool-exhaustion/README.md) Cạn connection pool | 6.6 | ⬜ |
| 27 | 05/07/2027 | [DB-15](01-software-engineering/database/15-timeout-chain/README.md) Timeout chain: client → app → pool → DB | [PERF-06](01-software-engineering/performance/06-profiling-flame-graph/README.md) Profiling: async-profiler & flame graph | Lab của bài học kỹ | 4.5 | ⬜ |
| 28 | 12/07/2027 | [DB-16](01-software-engineering/database/16-backup-pitr/README.md) Backup, PITR và khôi phục sau thảm họa | — | [INC-19](03-production-troubleshooting/incident-labs/19-backup-cannot-restore/README.md) Backup không khôi phục được | 6 | ⬜ |
| 29 | 19/07/2027 | [PERF-05](01-software-engineering/performance/05-load-testing/README.md) Load testing với k6 / Gatling | — | Benchmark đặt vé: optimistic, pessimistic, `SKIP LOCKED` | 7.5 | ⬜ |
| 30 | 26/07/2027 | **Tuần đệm** | — | Chạy Exit Criteria chặng 2; viết 1 concept-decision bằng số đo của bạn | — | ⬜ |

**Qua chặng khi:** Bảng số đo của chính bạn: đặt vé với 3 chiến lược khóa (throughput, p99); giải thích được vì sao pool 200 có thể chậm hơn pool 20.

### Chặng 3 · Backend, Docker, CI + Project 1 M1

**Mục tiêu:** Dựng API đặt hàng flash sale chạy bằng một lệnh Compose, có CI và số đo.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 31 | 02/08/2027 | [ARCH-03](01-software-engineering/backend-architecture/03-transactional-pitfalls/README.md) @Transactional: proxy & cạm bẫy | [ARCH-01](01-software-engineering/backend-architecture/01-spring-boot-autoconfiguration/README.md) Spring Boot auto-configuration<br>[ARCH-02](01-software-engineering/backend-architecture/02-bean-lifecycle-proxies/README.md) Bean lifecycle & proxies (JDK vs CGLIB) | [INC-09](03-production-troubleshooting/incident-labs/09-transactional-self-invocation/README.md) @Transactional không có tác dụng (self-invocation) | 8 | ⬜ |
| 32 | 09/08/2027 | [ARCH-12](01-software-engineering/backend-architecture/12-jpa-hibernate-internals/README.md) JPA/Hibernate internals: persistence context, flush, fetch, batch | [CQ-09](01-software-engineering/code-quality/09-design-docs-adr/README.md) Viết design doc và ADR | Lab của bài học kỹ | 4.5 | ⬜ |
| 33 | 16/08/2027 | [ARCH-04](01-software-engineering/backend-architecture/04-rest-api-design/README.md) REST API design | [ARCH-05](01-software-engineering/backend-architecture/05-error-model-versioning/README.md) Error model, validation & versioning<br>[ARCH-10](01-software-engineering/backend-architecture/10-layered-hexagonal-clean/README.md) Layered, Hexagonal, Clean Architecture<br>[ARCH-11](01-software-engineering/backend-architecture/11-modular-monolith-vs-microservices/README.md) Modular monolith vs Microservices<br>[CD-07](01-software-engineering/concept-decisions/monolith-vs-microservices.md) Modular Monolith vs Microservices | Lab của bài học kỹ | 7.1 | ⬜ |
| 34 | 23/08/2027 | [ARCH-13](01-software-engineering/backend-architecture/13-ddd-tactical-essentials/README.md) DDD vừa đủ: bounded context, aggregate, ranh giới transaction | [CICD-10](02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md) Database migration an toàn (Flyway, expand-contract) | P1 · 1.1 khung modular monolith, vẽ aggregate | 8.5 | ⬜ |
| 35 | 30/08/2027 | — | — | P1 · 1.2–1.3 schema, API idempotent, cursor pagination | 8 | ⬜ |
| 36 | 06/09/2027 | [CTR-01](02-devops-and-cloud/containers-k8s/01-namespaces-cgroups/README.md) Container internals: namespaces & cgroups | [CTR-02](02-devops-and-cloud/containers-k8s/02-overlayfs-image-layers/README.md) Image layers & OverlayFS | P1 · 1.2–1.3 (tiếp) | 7.5 | ⬜ |
| 37 | 13/09/2027 | [CTR-03](02-devops-and-cloud/containers-k8s/03-dockerfile-best-practices/README.md) Dockerfile: multi-stage, distroless, jlink, non-root | [CTR-05](02-devops-and-cloud/containers-k8s/05-docker-networking/README.md) Docker networking<br>[CTR-06](02-devops-and-cloud/containers-k8s/06-docker-compose-dev/README.md) Docker Compose cho môi trường dev | P1 · 1.7 Dockerfile và Compose | 8 | ⬜ |
| 38 | 20/09/2027 | [CTR-04](02-devops-and-cloud/containers-k8s/04-jvm-in-containers/README.md) JVM trong container | — | [INC-13](03-production-troubleshooting/incident-labs/13-container-oomkilled/README.md) Container OOMKilled dù heap còn trống<br>P1 · 1.7 giới hạn bộ nhớ container | 7.5 | ⬜ |
| 39 | 27/09/2027 | [ARCH-06](01-software-engineering/backend-architecture/06-redis-caching-strategies/README.md) Redis & caching strategies | [ARCH-07](01-software-engineering/backend-architecture/07-cache-stampede-hot-key/README.md) Cache stampede, hot key, penetration, avalanche<br>[PAT-11](01-software-engineering/patterns/cache-aside.md) Cache-Aside | [INC-10](03-production-troubleshooting/incident-labs/10-cache-stampede/README.md) Cache stampede làm sập DB | 7.4 | ⬜ |
| 40 | 04/10/2027 | — | [PAT-12](01-software-engineering/patterns/write-through-cache.md) Write-Through Cache<br>[PAT-13](01-software-engineering/patterns/write-behind-cache.md) Write-Behind Cache | P1 · 1.4–1.5 trừ tồn kho 3 cách, cache-aside (đọc trước mục khóa Redis của DIST-14) | 7.8 | ⬜ |
| 41 | 11/10/2027 | [ARCH-08](01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md) Timeout, Retry, Backoff & Jitter | [PAT-02](01-software-engineering/patterns/retry-exponential-backoff.md) Retry with Exponential Backoff & Jitter<br>[PAT-04](01-software-engineering/patterns/timeout.md) Timeout | [INC-11](03-production-troubleshooting/incident-labs/11-retry-storm/README.md) Retry storm gây cascading failure | 6.8 | ⬜ |
| 42 | 18/10/2027 | [ARCH-09](01-software-engineering/backend-architecture/09-circuit-breaker-bulkhead/README.md) Circuit Breaker, Bulkhead, Rate limiter (Resilience4j) | [PAT-01](01-software-engineering/patterns/circuit-breaker.md) Circuit Breaker<br>[PAT-03](01-software-engineering/patterns/bulkhead.md) Bulkhead<br>[PAT-05](01-software-engineering/patterns/fallback-graceful-degradation.md) Fallback & Graceful Degradation | [INC-12](03-production-troubleshooting/incident-labs/12-close-wait-leak/README.md) CLOSE_WAIT tích tụ do không đóng connection | 7.2 | ⬜ |
| 43 | 25/10/2027 | [ARCH-14](01-software-engineering/backend-architecture/14-batch-reconciliation/README.md) Xử lý theo lô và đối soát: chunk, chạy lại an toàn, Spring Batch | — | [INC-20](03-production-troubleshooting/incident-labs/20-batch-skips-half/README.md) Job đêm bỏ sót một nửa dữ liệu<br>P1 · 1.10 job hủy đơn quá hạn, đối soát | 8 | ⬜ |
| 44 | 01/11/2027 | [CICD-01](02-devops-and-cloud/ci-cd-pipelines/01-ci-github-actions/README.md) CI cơ bản với GitHub Actions | [PAT-20](01-software-engineering/patterns/rate-limiter.md) Rate Limiter<br>[SD-03](01-software-engineering/system-design/rate-limiter.md) Rate Limiter | P1 · 1.6 và 1.8 rate limiter, CI | 7.9 | ⬜ |
| 45 | 08/11/2027 | — | — | P1 · 1.9 load test baseline, viết README có số đo | 7 | ⬜ |
| 46 | 15/11/2027 | **Tuần đệm** | — | Trả nợ Project 1 M1; viết 1 bài chia sẻ ngắn | — | ⬜ |

**Qua chặng khi:** Project 1 M1 đạt đủ cột "Done khi".

### Chặng 4 · Hệ phân tán + Project 1 M2

**Mục tiêu:** Kafka, outbox, saga chịu được kill consumer và broker chết.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 47 | 22/11/2027 | [DIST-03](01-software-engineering/distributed-systems/03-replication-models/README.md) Replication: leader-follower, multi-leader, leaderless | [DIST-01](01-software-engineering/distributed-systems/01-fallacies/README.md) 8 Fallacies of Distributed Computing<br>[DIST-02](01-software-engineering/distributed-systems/02-cap-pacelc/README.md) CAP & PACELC<br>[DIST-04](01-software-engineering/distributed-systems/04-replication-lag/README.md) Replication lag & read-your-writes | Lab của bài học kỹ | 6.5 | ⬜ |
| 48 | 29/11/2027 | [DIST-08](01-software-engineering/distributed-systems/08-kafka-architecture/README.md) Kafka architecture | [PAT-06](01-software-engineering/patterns/read-replicas.md) Read Replicas<br>[CD-05](01-software-engineering/concept-decisions/kafka-vs-rabbitmq.md) Kafka vs RabbitMQ | Lab của bài học kỹ | 4.5 | ⬜ |
| 49 | 06/12/2027 | [DIST-09](01-software-engineering/distributed-systems/09-kafka-consumer-groups/README.md) Kafka consumer groups & rebalancing | [PAT-16](01-software-engineering/patterns/competing-consumers.md) Competing Consumers | [INC-14](03-production-troubleshooting/incident-labs/14-kafka-rebalance-loop/README.md) Kafka consumer rebalance liên tục | 6.4 | ⬜ |
| 50 | 13/12/2027 | [DIST-10](01-software-engineering/distributed-systems/10-delivery-semantics/README.md) At-most/at-least/exactly-once & idempotent consumer | [PAT-17](01-software-engineering/patterns/dead-letter-queue.md) Dead Letter Queue<br>[PAT-18](01-software-engineering/patterns/idempotent-consumer.md) Idempotent Consumer & Message Deduplication | [INC-15](03-production-troubleshooting/incident-labs/15-duplicate-message-processing/README.md) Xử lý trùng message (trừ tiền 2 lần) | 6.8 | ⬜ |
| 51 | 20/12/2027 | [DIST-15](01-software-engineering/distributed-systems/15-data-contracts-schema-evolution/README.md) Hợp đồng dữ liệu: Avro/Protobuf, Schema Registry, tiến hóa schema | — | P1 · 2.1 và 2.8 Kafka trong Compose, ADR partition key, schema event | 7.5 | ⬜ |
| 52 | 27/12/2027 | [DIST-11](01-software-engineering/distributed-systems/11-outbox-pattern/README.md) Transactional Outbox & CDC | [PAT-15](01-software-engineering/patterns/outbox.md) Transactional Outbox | P1 · 2.2 thiết kế bảng outbox | 5.9 | ⬜ |
| 53 | 03/01/2028 | — | — | P1 · 2.2 transactional outbox | 8 | ⬜ |
| 54 | 10/01/2028 | [DIST-12](01-software-engineering/distributed-systems/12-saga-pattern/README.md) Saga: orchestration vs choreography | [PAT-14](01-software-engineering/patterns/saga.md) Saga<br>[CD-06](01-software-engineering/concept-decisions/saga-orchestration-vs-choreography.md) Saga: Orchestration vs Choreography | P1 · 2.3 thiết kế saga | 7.5 | ⬜ |
| 55 | 17/01/2028 | — | — | P1 · 2.3–2.4 saga, compensation, consumer idempotent, DLQ | 8 | ⬜ |
| 56 | 24/01/2028 | [DIST-14](01-software-engineering/distributed-systems/14-distributed-lock-fencing/README.md) Distributed lock & fencing token | [CD-04](01-software-engineering/concept-decisions/redis-lock-vs-db-lock.md) Distributed lock: Redis vs Database vs etcd<br>[DIST-07](01-software-engineering/distributed-systems/07-time-clocks-ordering/README.md) Thời gian, đồng hồ & thứ tự | P1 · 2.5 resilience | 8.1 | ⬜ |
| 57 | 31/01/2028 | — | [OBS-01](02-devops-and-cloud/observability-sre/01-three-pillars/README.md) Observability vs Monitoring & 3 trụ cột<br>[OBS-05](02-devops-and-cloud/observability-sre/05-structured-logging-loki/README.md) Structured logging & Loki<br>[OBS-06](02-devops-and-cloud/observability-sre/06-opentelemetry-tracing/README.md) Distributed tracing với OpenTelemetry | P1 · 2.7 trace xuyên HTTP và Kafka | 7 | ⬜ |
| 58 | 07/02/2028 | — | — | P1 · 2.6 fault scenarios, viết báo cáo số đo | 8 | ⬜ |
| 59 | 14/02/2028 | [DIST-05](01-software-engineering/distributed-systems/05-partitioning-consistent-hashing/README.md) Partitioning & Consistent hashing | [DIST-06](01-software-engineering/distributed-systems/06-raft-consensus/README.md) Consensus & Raft<br>[PAT-09](01-software-engineering/patterns/sharding.md) Sharding / Partitioning | Lab của bài học kỹ | 4.9 | ⬜ |
| 60 | 21/02/2028 | **Tuần đệm** | — | Trả nợ Project 1 M2, chạy Exit Criteria | — | ⬜ |

**Qua chặng khi:** Kill app giữa chừng không mất event, gửi trùng message không trừ tiền 2 lần, có báo cáo fault scenario kèm số đo.

### Chặng 5 · System design, security, AWS

**Mục tiêu:** Thiết kế có ước lượng số; đưa Project 1 lên AWS bằng tay để biết thứ sẽ tự động hóa.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 61 | 28/02/2028 | [SD-01](01-software-engineering/system-design/framework-estimation.md) Framework & Back-of-envelope estimation<br>[SD-02](01-software-engineering/system-design/url-shortener.md) URL Shortener | — | Lab của bài học kỹ | 7 | ⬜ |
| 62 | 06/03/2028 | [SD-05](01-software-engineering/system-design/ticket-booking.md) Ticket Booking | [SD-04](01-software-engineering/system-design/notification-system.md) Notification System<br>[DIST-13](01-software-engineering/distributed-systems/13-cqrs-event-sourcing/README.md) CQRS & Event Sourcing<br>[PAT-07](01-software-engineering/patterns/cqrs.md) CQRS | Lab của bài học kỹ | 5.9 | ⬜ |
| 63 | 13/03/2028 | [SD-07](01-software-engineering/system-design/payment-system.md) Payment System | [SD-06](01-software-engineering/system-design/news-feed.md) News Feed<br>[PAT-08](01-software-engineering/patterns/event-sourcing.md) Event Sourcing<br>[PAT-10](01-software-engineering/patterns/fan-out-write-vs-read.md) Fan-out on Write vs on Read | Lab của bài học kỹ | 5.3 | ⬜ |
| 64 | 20/03/2028 | [SEC-01](01-software-engineering/security/01-owasp-top10-backend/README.md) OWASP Top 10 cho backend | [SEC-04](01-software-engineering/security/04-injection-xss-csrf/README.md) Injection, XSS, CSRF<br>[SEC-05](01-software-engineering/security/05-secret-handling/README.md) Quản lý secret & cấu hình an toàn | Lab của bài học kỹ | 5.5 | ⬜ |
| 65 | 27/03/2028 | [SEC-02](01-software-engineering/security/02-authn-authz-oauth2-oidc/README.md) AuthN/AuthZ: OAuth2 & OIDC | [SEC-03](01-software-engineering/security/03-jwt-pitfalls/README.md) JWT pitfalls<br>[LNX-12](02-devops-and-cloud/linux-networking/12-tls-handshake/README.md) TLS handshake & certificate chain | Lab của bài học kỹ | 5.5 | ⬜ |
| 66 | 03/04/2028 | [SEC-07](01-software-engineering/security/07-spring-security-in-practice/README.md) Spring Security thực hành: filter chain, resource server, phân quyền | — | P1 · 2.9 đăng nhập và phân quyền theo bản ghi | 7.5 | ⬜ |
| 67 | 10/04/2028 | [AWS-01](02-devops-and-cloud/aws-cloud/01-iam-least-privilege/README.md) IAM & least privilege | [LNX-13](02-devops-and-cloud/linux-networking/13-load-balancer-nginx/README.md) Load balancer L4 vs L7 & Nginx reverse proxy<br>[AWS-05](02-devops-and-cloud/aws-cloud/05-s3/README.md) S3 | Lab của bài học kỹ | 5.5 | ⬜ |
| 68 | 17/04/2028 | [AWS-02](02-devops-and-cloud/aws-cloud/02-vpc-networking/README.md) VPC, subnet, route table, SG, NACL | [AWS-03](02-devops-and-cloud/aws-cloud/03-ec2-autoscaling/README.md) EC2 & Auto Scaling | Lab của bài học kỹ | 4.5 | ⬜ |
| 69 | 24/04/2028 | [AWS-04](02-devops-and-cloud/aws-cloud/04-rds/README.md) RDS PostgreSQL | [AWS-06](02-devops-and-cloud/aws-cloud/06-alb-route53/README.md) ALB & Route 53<br>[AWS-07](02-devops-and-cloud/aws-cloud/07-cloudwatch/README.md) CloudWatch: metrics, logs, alarms | Lab của bài học kỹ | 5.5 | ⬜ |
| 70 | 01/05/2028 | [AWS-08](02-devops-and-cloud/aws-cloud/08-clickops-deploy/README.md) Deploy Project 1 lên AWS bằng tay (ClickOps) | [AWS-09](02-devops-and-cloud/aws-cloud/09-cost-awareness/README.md) Cost awareness | Teardown và đọc hóa đơn AWS | 7.5 | ⬜ |
| 71 | 08/05/2028 | **Tuần đệm** | — | Tổng kết giữa lộ trình: chấm lại Skill Matrix, cắt phạm vi nếu trễ | — | ⬜ |

**Qua chặng khi:** Tự trình bày 3 bài design trong 45 phút không nhìn tài liệu; Project 1 truy cập được trên AWS rồi teardown sạch.

### Chặng 6 · Terraform, delivery + Project 2

**Mục tiêu:** Dựng một môi trường bằng một lệnh; bản lỗi tự rollback.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 72 | 15/05/2028 | [IAC-01](02-devops-and-cloud/iac-terraform/01-terraform-core/README.md) Terraform core: provider, resource, lifecycle | [CD-09](01-software-engineering/concept-decisions/terraform-workspace-vs-directory.md) Terraform: Workspace vs Directory-per-env | Dựng tay lại 1 tài nguyên AWS cũ bằng Terraform | 6.1 | ⬜ |
| 73 | 22/05/2028 | [IAC-02](02-devops-and-cloud/iac-terraform/02-state-backend-locking/README.md) State, remote backend & locking | — | P2 · chuẩn bị bootstrap stack | 5.5 | ⬜ |
| 74 | 29/05/2028 | [IAC-03](02-devops-and-cloud/iac-terraform/03-modules-design/README.md) Thiết kế module | [IAC-04](02-devops-and-cloud/iac-terraform/04-multi-env-layout/README.md) Tổ chức multi-environment<br>[IAC-05](02-devops-and-cloud/iac-terraform/05-drift-import-refactor/README.md) Drift, import & refactor | P2 · 1.1 remote state | 8.5 | ⬜ |
| 75 | 05/06/2028 | [IAC-09](02-devops-and-cloud/iac-terraform/09-aws-multi-az-architecture/README.md) Kiến trúc tham chiếu AWS Multi-AZ bằng Terraform | — | P2 · 1.2 module VPC | 7.5 | ⬜ |
| 76 | 12/06/2028 | — | [IAC-06](02-devops-and-cloud/iac-terraform/06-ansible-fundamentals/README.md) Ansible fundamentals<br>[IAC-07](02-devops-and-cloud/iac-terraform/07-provisioning-vs-config/README.md) Provisioning vs Configuration management vs Immutable image | P2 · 1.3–1.4 RDS, ALB, ASG, 3 env | 8 | ⬜ |
| 77 | 19/06/2028 | [IAC-08](02-devops-and-cloud/iac-terraform/08-secrets-vault/README.md) Secrets: Vault & AWS Secrets Manager | — | P2 · 1.5–1.6 import ClickOps, secrets | 7.5 | ⬜ |
| 78 | 26/06/2028 | — | — | P2 · 1.7–1.8 cấu hình máy, budget alert, bảng chi phí | 7 | ⬜ |
| 79 | 03/07/2028 | [CICD-03](02-devops-and-cloud/ci-cd-pipelines/03-gha-advanced/README.md) GitHub Actions nâng cao | [CICD-04](02-devops-and-cloud/ci-cd-pipelines/04-oidc-to-aws/README.md) OIDC từ CI tới AWS<br>[CICD-05](02-devops-and-cloud/ci-cd-pipelines/05-quality-gates/README.md) Quality gates: lint, SAST, dependency scan | P2 · 2.1 OIDC | 8 | ⬜ |
| 80 | 10/07/2028 | [CICD-06](02-devops-and-cloud/ci-cd-pipelines/06-supply-chain-security/README.md) Supply chain: SBOM, image signing | — | P2 · 2.2–2.3 pipeline, plan trên PR | 7.5 | ⬜ |
| 81 | 17/07/2028 | [CICD-07](02-devops-and-cloud/ci-cd-pipelines/07-deployment-strategies/README.md) Deployment strategies | [CD-11](01-software-engineering/concept-decisions/deployment-strategy-choice.md) Rolling vs Blue-Green vs Canary<br>[CICD-08](02-devops-and-cloud/ci-cd-pipelines/08-feature-flags/README.md) Feature flags | P2 · 2.4 canary hoặc blue-green | 8.1 | ⬜ |
| 82 | 24/07/2028 | [CICD-09](02-devops-and-cloud/ci-cd-pipelines/09-automated-rollback/README.md) Automated rollback | — | P2 · 2.5 rollback tự động | 7.5 | ⬜ |
| 83 | 31/07/2028 | — | — | P2 · 2.6 expand-contract, quay demo, README | 7 | ⬜ |
| 84 | 07/08/2028 | **Tuần đệm** | — | Trả nợ Project 2 | — | ⬜ |

**Qua chặng khi:** `make up ENV=dev` và `make down ENV=dev` chạy được; demo canary và rollback dưới 5 phút.

### Chặng 7 · Kubernetes, observability + Project 1 M3

**Mục tiêu:** Đưa Project 1 lên K8s qua GitOps, có SLO và alert.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 85 | 14/08/2028 | [CTR-07](02-devops-and-cloud/containers-k8s/07-k8s-architecture/README.md) Kiến trúc Kubernetes | [CTR-09](02-devops-and-cloud/containers-k8s/09-workloads/README.md) Deployment, StatefulSet, DaemonSet, Job | Lab của bài học kỹ | 4.5 | ⬜ |
| 86 | 21/08/2028 | [CTR-08](02-devops-and-cloud/containers-k8s/08-pod-lifecycle-probes/README.md) Pod lifecycle & probes | [CTR-14](02-devops-and-cloud/containers-k8s/14-config-secrets-rbac/README.md) ConfigMap, Secret, RBAC, ServiceAccount | [INC-16](03-production-troubleshooting/incident-labs/16-k8s-crashloop-probes/README.md) CrashLoopBackOff do liveness probe sai | 7 | ⬜ |
| 87 | 28/08/2028 | [CTR-10](02-devops-and-cloud/containers-k8s/10-requests-limits-qos/README.md) Requests, Limits & QoS | [CTR-17](02-devops-and-cloud/containers-k8s/17-hpa-autoscaling/README.md) HPA, VPA & Cluster Autoscaler | [INC-18](03-production-troubleshooting/incident-labs/18-cpu-throttling-latency/README.md) p99 latency cao do CPU throttling | 7 | ⬜ |
| 88 | 04/09/2028 | [CTR-11](02-devops-and-cloud/containers-k8s/11-services-ingress-cni/README.md) Service, Ingress & CNI | [CTR-12](02-devops-and-cloud/containers-k8s/12-networkpolicy/README.md) NetworkPolicy | [INC-17](03-production-troubleshooting/incident-labs/17-k8s-dns-latency/README.md) Latency cao do DNS trong Kubernetes (ndots) | 7 | ⬜ |
| 89 | 11/09/2028 | [CTR-18](02-devops-and-cloud/containers-k8s/18-debugging-k8s/README.md) Debug Kubernetes | [CTR-13](02-devops-and-cloud/containers-k8s/13-storage-pv-pvc/README.md) Storage: PV, PVC, StorageClass | Lab của bài học kỹ | 4.5 | ⬜ |
| 90 | 18/09/2028 | [CTR-15](02-devops-and-cloud/containers-k8s/15-helm/README.md) Helm charts | [CTR-16](02-devops-and-cloud/containers-k8s/16-kustomize/README.md) Kustomize<br>[CD-10](01-software-engineering/concept-decisions/helm-vs-kustomize.md) Helm vs Kustomize | P1 · 3.1 Helm chart | 8.1 | ⬜ |
| 91 | 25/09/2028 | [CICD-11](02-devops-and-cloud/ci-cd-pipelines/11-gitops-argocd/README.md) GitOps với Argo CD | — | P1 · 3.2 Argo CD | 7.5 | ⬜ |
| 92 | 02/10/2028 | [OBS-02](02-devops-and-cloud/observability-sre/02-prometheus-promql/README.md) Prometheus: pull model & PromQL | [OBS-03](02-devops-and-cloud/observability-sre/03-cardinality/README.md) Cardinality & chi phí metric<br>[OBS-04](02-devops-and-cloud/observability-sre/04-grafana-red-use/README.md) Grafana dashboards: RED & USE | P1 · 3.3 dashboard RED | 8 | ⬜ |
| 93 | 09/10/2028 | [OBS-07](02-devops-and-cloud/observability-sre/07-sli-slo-error-budget/README.md) SLI, SLO, SLA & Error budget | [OBS-08](02-devops-and-cloud/observability-sre/08-symptom-based-alerting/README.md) Alerting theo triệu chứng & burn rate<br>[OBS-09](02-devops-and-cloud/observability-sre/09-runbooks-oncall/README.md) Runbook & on-call | P1 · 3.4 SLO, alert, runbook | 8.5 | ⬜ |
| 94 | 16/10/2028 | [OBS-11](02-devops-and-cloud/observability-sre/11-chaos-engineering/README.md) Chaos engineering & game day | [OBS-10](02-devops-and-cloud/observability-sre/10-incident-management/README.md) Incident management & blameless post-mortem | P1 · 3.5 game day, post-mortem | 8.5 | ⬜ |
| 95 | 23/10/2028 | — | [OBS-12](02-devops-and-cloud/observability-sre/12-capacity-planning/README.md) Capacity planning & load test quy mô lớn | P1 · 3.5 game day lần 2, hoàn thiện README | 7 | ⬜ |
| 96 | 30/10/2028 | **Tuần đệm** | — | Trả nợ Project 1; **chọn nhánh chuyên môn** (ROADMAP §5, Năm 3) | — | ⬜ |

**Qua chặng khi:** Rolling update không lỗi request; alert kích hoạt đúng trong game day; 2 post-mortem tự viết.

### Chặng 8 · AI Engineering

**Mục tiêu:** Xây RAG trên chính tài liệu repo này, đo được chất lượng retrieval, chi phí và latency.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 97 | 06/11/2028 | [AI-04](01-software-engineering/ai-engineering/04-vector-search-pgvector/README.md) Vector search với pgvector | [AI-02](01-software-engineering/ai-engineering/02-embeddings-fundamentals/README.md) Embeddings cơ bản<br>[AI-03](01-software-engineering/ai-engineering/03-chunking-strategies/README.md) Chunking strategies | Lab của bài học kỹ | 5.5 | ⬜ |
| 98 | 13/11/2028 | [AI-06](01-software-engineering/ai-engineering/06-reranking-retrieval-eval/README.md) Reranking & đánh giá retrieval | [AI-05](01-software-engineering/ai-engineering/05-hybrid-search-bm25/README.md) Hybrid search: BM25 + vector | RAG: hybrid search trên repo | 7.5 | ⬜ |
| 99 | 20/11/2028 | [AI-07](01-software-engineering/ai-engineering/07-llm-production/README.md) LLM trong production: latency, cost, caching | [AI-08](01-software-engineering/ai-engineering/08-prompt-injection-guardrails/README.md) Prompt injection & guardrails | RAG: metric, trace, guardrail | 7.5 | ⬜ |
| 100 | 27/11/2028 | [AI-09](01-software-engineering/ai-engineering/09-tool-calling-agents-mcp/README.md) Tool calling, Agents & MCP | — | Agent nhỏ đọc metric qua MCP | 7.5 | ⬜ |

**Qua chặng khi:** RAG trả lời kèm trích dẫn; có bảng recall@k trước và sau rerank; có số chi phí và p95 mỗi câu hỏi.

### Chặng 9 · Internal Developer Platform

**Mục tiêu:** Người khác deploy được service mới mà không cần hỏi bạn.

| Tuần | Bắt đầu | Học kỹ | Đọc nhanh | Thực hành | Giờ | Xong |
| :-- | :-- | :-- | :-- | :-- | --: | :-: |
| 101 | 04/12/2028 | — | — | P3 · 1.1–1.2 cluster bằng code, Ingress, cert-manager | 8 | ⬜ |
| 102 | 11/12/2028 | — | — | P3 · 1.3 Argo CD ApplicationSet | 8 | ⬜ |
| 103 | 18/12/2028 | — | — | P3 · 1.4 metrics, logs, traces | 8 | ⬜ |
| 104 | 25/12/2028 | [SEC-06](01-software-engineering/security/06-threat-modeling/README.md) Threat modeling (STRIDE) | — | P3 · 1.5–1.6 NetworkPolicy, RBAC, policy | 7.5 | ⬜ |
| 105 | 01/01/2029 | — | — | P3 · 2.5 design doc (viết **trước** khi làm self-service) | 7 | ⬜ |
| 106 | 08/01/2029 | — | — | P3 · 2.1 golden path | 8 | ⬜ |
| 107 | 15/01/2029 | — | — | P3 · 2.2 portal tối giản | 8 | ⬜ |
| 108 | 22/01/2029 | — | — | P3 · thử với một người thật, sửa theo góp ý, quay demo | 7 | ⬜ |
| 109 | 29/01/2029 | **Tuần đệm** | — | Tổng kết; từ đây đi theo nhánh đã chọn | — | ⬜ |

**Qua chặng khi:** Service mới lên trong dưới 15 phút; có design doc đủ alternatives và rollout.


## 5. Học khi cần

Không có trong lịch. Bỏ qua các bài này không chặn bài nào ở trên.

| Bài | Học khi |
| :-- | :-- |
| [READ-03](00-foundations/code-reading/03-guava-cache-walkthrough/README.md) Đọc source Guava Cache / Caffeine | Khi cần tự viết hoặc chỉnh cache trong JVM |
| [DSA-04](00-foundations/dsa/04-heap-priority-queue/README.md) Heap & Priority Queue | Khi ôn phỏng vấn, hoặc cần top-K, scheduler |
| [DSA-05](00-foundations/dsa/05-graph-bfs-dfs/README.md) Graph, BFS, DFS, Topological sort | Khi ôn phỏng vấn, hoặc cần giải quyết phụ thuộc |
| [DSA-07](00-foundations/dsa/07-sorting-searching/README.md) Sorting & Binary search thực dụng | Khi ôn phỏng vấn |
| [JVM-07](01-software-engineering/java-jvm/07-zgc-low-latency/README.md) ZGC / Shenandoah & low-latency GC | Khi GC pause làm vỡ mục tiêu p99 |
| [JVM-10](01-software-engineering/java-jvm/10-metaspace-classloader-leak/README.md) Metaspace & ClassLoader leak | Khi vận hành app server redeploy nóng (JBoss); học cùng INC-08 |
| [INC-08](03-production-troubleshooting/incident-labs/08-metaspace-leak-redeploy/README.md) OOM Metaspace sau nhiều lần redeploy | Cùng JVM-10 |
| [LNX-04](02-devops-and-cloud/linux-networking/04-systemd-services/README.md) systemd & quản lý service | Khi chạy service trực tiếp trên VM |
| [LNX-07](02-devops-and-cloud/linux-networking/07-epoll-io-multiplexing/README.md) select, poll, epoll & event loop | Khi đọc Netty, Redis hoặc Nginx |
| [LNX-14](02-devops-and-cloud/linux-networking/14-tcpdump-wireshark/README.md) Bắt gói tin: tcpdump & Wireshark | Khi nghi lỗi nằm ở mạng |
| [LNX-15](02-devops-and-cloud/linux-networking/15-iptables-netns/README.md) iptables/nftables & network namespace | Trước CTR-11 nếu muốn hiểu kube-proxy tận gốc |
| [DB-13](01-software-engineering/database/13-advisory-locks-contention/README.md) Advisory locks & lock contention | Khi cần job chỉ chạy một nơi |
| [PERF-04](01-software-engineering/performance/04-jmh-microbenchmark/README.md) Micro-benchmark với JMH | Khi cần so sánh hai đoạn code nhỏ |
| [PAT-19](01-software-engineering/patterns/strangler-fig.md) Strangler Fig | Khi tách dần hệ legacy (đọc lại cùng CQ-05) |
| [CICD-02](02-devops-and-cloud/ci-cd-pipelines/02-jenkins-pipeline/README.md) Jenkins pipeline-as-code | Khi công ty dùng Jenkins |
| [CD-08](01-software-engineering/concept-decisions/jenkins-vs-github-actions.md) Jenkins vs GitHub Actions | Cùng CICD-02 |
| [CTR-19](02-devops-and-cloud/containers-k8s/19-operators-crd/README.md) Operators & CRD | Khi chọn nhánh Platform |
| [DB-17](01-software-engineering/database/17-table-partitioning-archiving/README.md) Partition bảng lớn và lưu trữ dữ liệu cũ | Khi một bảng cần xóa dữ liệu cũ định kỳ; trước task 2.10 của Project 1 |
| [JVM-11](01-software-engineering/java-jvm/11-legacy-upgrade/README.md) Nâng cấp hệ thống legacy: Java 7/8 → 21, javax → jakarta | Khi hệ ở công ty sắp nâng JDK hoặc app server |
| [ARCH-15](01-software-engineering/backend-architecture/15-external-integration/README.md) Tích hợp hệ thống ngoài: webhook, API đối tác, trao đổi file | Trước khi nối với cổng thanh toán, ngân hàng hoặc nhận webhook |
| [ARCH-16](01-software-engineering/backend-architecture/16-multi-tenancy/README.md) Multi-tenancy: một hệ thống, nhiều khách hàng | Khi một hệ phục vụ nhiều công ty hoặc nhiều chi nhánh |
| [SEC-08](01-software-engineering/security/08-audit-log-data-protection/README.md) Audit log và bảo vệ dữ liệu cá nhân | Khi hệ giữ tiền hoặc dữ liệu cá nhân |
| [DIST-16](01-software-engineering/distributed-systems/16-search-index-sync/README.md) Tìm kiếm với Elasticsearch và đồng bộ từ database | Khi tìm kiếm của PostgreSQL không còn đủ |
| [SD-08](01-software-engineering/system-design/chat-system.md) Hệ thống chat realtime | Khi ôn phỏng vấn, hoặc cần đẩy dữ liệu realtime |
| [SD-09](01-software-engineering/system-design/ledger-system.md) Sổ cái kế toán kép (ledger) | Sau SD-07, khi làm hệ có ví, điểm thưởng hoặc công nợ |
| [INC-21](03-production-troubleshooting/incident-labs/21-expired-certificate/README.md) Cổng thanh toán từ chối mọi kết nối lúc nửa đêm | Cùng ARCH-15 hoặc sau LNX-12 |
| [INC-22](03-production-troubleshooting/incident-labs/22-wal-disk-full/README.md) Ổ đĩa của database đầy dần rồi dừng hẳn | Sau DB-02; làm trước khi dùng CDC |
| [INC-23](03-production-troubleshooting/incident-labs/23-migration-freezes-table/README.md) Trang đơn hàng treo ngay sau khi deploy | Sau CICD-10 hoặc DB-12 |
| [INC-24](03-production-troubleshooting/incident-labs/24-revenue-wrong-day/README.md) Báo cáo doanh thu lệch với kế toán | Sau DIST-07, hoặc khi chuyển job sang container |
| [BASE-01](00-foundations/programming-basics/01-first-java-program/README.md) Chương trình Java đầu tiên: biến, kiểu, điều kiện, vòng lặp, hàm | Chưa lập trình bao giờ, hoặc sai câu 1–2 của bài kiểm |
| [BASE-02](00-foundations/programming-basics/02-classes-and-objects/README.md) Lập trình hướng đối tượng: class, đóng gói, interface | Sau BASE-01, hoặc sai câu 3–4 |
| [BASE-03](00-foundations/programming-basics/03-collections/README.md) Collections và Stream: List, Set, Map | Sau BASE-02, hoặc sai câu 5 |
| [BASE-04](00-foundations/programming-basics/04-exceptions-files-debugging/README.md) Exception, đọc ghi file và debugger | Sau BASE-03, hoặc sai câu 6 |
| [BASE-05](00-foundations/programming-basics/05-maven-and-first-tests/README.md) Maven và bài test đầu tiên | Sau BASE-04, hoặc chưa từng tự viết test |
| [BASE-06](00-foundations/programming-basics/06-sql-queries/README.md) SQL cơ bản: SELECT, JOIN, GROUP BY | Sau BASE-03, hoặc sai câu 7 |
| [BASE-07](00-foundations/programming-basics/07-tables-transactions-jdbc/README.md) Thiết kế bảng, transaction và JDBC | Sau BASE-05 và BASE-06, hoặc sai câu 8–9 |
| [BASE-08](00-foundations/programming-basics/08-http-and-spring-boot/README.md) HTTP và ứng dụng Spring Boot đầu tiên | Sau BASE-07, hoặc sai câu 10 |
| [LEAD-01](01-software-engineering/tech-leadership/01-architecture-from-quality-attributes/README.md) Kiến trúc bắt đầu từ thuộc tính chất lượng | Khi thiết kế hệ cho nhiều đội, hoặc bị hỏi về SLA |
| [LEAD-02](01-software-engineering/tech-leadership/02-estimation-and-risk/README.md) Ước lượng, dự báo và quản lý rủi ro dự án | Khi bắt đầu phải trả lời "bao lâu?" cho cả một dự án |
| [LEAD-03](01-software-engineering/tech-leadership/03-technical-consensus/README.md) Tạo đồng thuận kỹ thuật và ảnh hưởng không cần chức danh | Khi một đề xuất của bạn cần đội khác đồng ý |
| [LEAD-04](01-software-engineering/tech-leadership/04-code-review-and-mentoring/README.md) Code review có chiều sâu và kèm người khác | Khi bắt đầu review code hoặc kèm người mới; đọc được từ Năm 1 |
| [LEAD-05](01-software-engineering/tech-leadership/05-tech-debt-and-large-migrations/README.md) Nợ kỹ thuật và di trú hệ thống lớn | Khi đội bàn chuyện viết lại hoặc di trú hệ lớn |
| [LEAD-06](01-software-engineering/tech-leadership/06-cost-and-build-vs-buy/README.md) Chi phí, ROI và quyết định tự làm hay mua | Khi phải chọn tự làm hay mua, hoặc xin ngân sách |
| [LEAD-07](01-software-engineering/tech-leadership/07-org-design-and-technical-strategy/README.md) Tổ chức, Conway và chiến lược kỹ thuật | Khi vấn đề nằm giữa các đội, không nằm trong code |
| [SD-10](01-software-engineering/system-design/multi-region-system.md) Hệ thống nhiều region: dự phòng thảm họa và active-active | Khi có yêu cầu dự phòng khác region hoặc người dùng ở châu lục khác |

## 6. Khi học xong một chủ đề

Mỗi chủ đề có phần **Hướng học** trong README của nó: bản đồ khái niệm, thứ tự học ba lượt, thí nghiệm tự làm và câu hỏi kiểm tra cả chủ đề. Mở nó **trước** bài đầu tiên của chủ đề và quay lại **sau** bài cuối cùng. Phương pháp học chung: [docs/HOW-TO-LEARN.md](./docs/HOW-TO-LEARN.md).
