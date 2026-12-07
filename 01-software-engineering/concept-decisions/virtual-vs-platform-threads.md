---
id: CD-03
title: "Virtual Threads vs Platform Thread Pool"
domain: 01-software-engineering/concept-decisions
phase: Y1Q2
kind: decision
status: draft
prerequisites: []
related_lessons: [CONC-08]
related_existing: []
last_updated: 2026-12-07
---

# CD-03 · Virtual Threads vs Platform Thread Pool

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md) và [concept-decision-template](templates/concept-decision-template.md). Danh mục: [CURRICULUM](../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [CONC-08](../concurrency/08-virtual-threads/README.md) |

**Phạm vi bắt buộc**
- IO-bound vs CPU-bound
- pinning
- tài nguyên downstream

**Ý tưởng lab / demo**
- Dùng kết quả lab CONC-08

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

> **TL;DR** — Virtual thread (JDK 21) giải quyết đúng một vấn đề: **số request đồng thời bị giới hạn bởi số OS thread** khi phần lớn thời gian là *chờ* (I/O, mạng). Lab CONC-08: 2.000 request × 40ms chờ — platform pool 200 mất **432ms**, virtual thread **59ms** (~7,3×). Nhưng nó **không** tạo thêm CPU (CPU-bound vẫn bị chặn ở số core) và **không** tạo thêm tài nguyên downstream: cùng 1.000 request qua DB pool 20, platform **1.035ms** vs virtual **1.049ms** — như nhau. Trên JDK 21, `synchronized` quanh thao tác chặn gây **pinning** (lab: 12 VT pinned làm tác vụ khác trễ **118ms**). Quy tắc: I/O-bound + đồng thời cao → virtual thread **kèm giới hạn tường minh** (Semaphore/pool) cho mọi tài nguyên downstream; CPU-bound → platform pool cỡ `N_cpu`.

## 1. Problem Context

Mô hình thread-per-request (Servlet, JDBC) bị giới hạn bởi platform thread: mỗi thread ~1MB stack (vùng nhớ ảo dành sẵn), tạo/huỷ và context switch qua OS. Tomcat mặc định 200 thread. Khi mỗi request chủ yếu **chờ** (gọi HTTP 200ms, DB 20ms), 200 thread nghĩa là tối đa 200 request đang xử lý — request thứ 201 xếp hàng dù CPU rảnh 95%.

Trước JDK 21, lối thoát là lập trình reactive/async (WebFlux, `CompletableFuture`) — hiệu quả nhưng code khó đọc, stack trace vụn, khó debug. Virtual thread hứa hẹn: viết code chặn (blocking) bình thường mà vẫn có hàng chục nghìn request đồng thời.

Quyết định thực tế: **khi nào bật** (`spring.threads.virtual.enabled=true`, `Executors.newVirtualThreadPerTaskExecutor()`) và **khi nào giữ** platform thread pool.

---

## 2. Options

### Option A: Platform thread pool (`ThreadPoolExecutor`, Tomcat thread pool)
- **Cơ chế:** mỗi task chạy trên một OS thread; pool giới hạn số thread và có hàng đợi.
- **Ưu:** hành vi quen thuộc, công cụ trưởng thành (thread dump, profiler, `ThreadLocal`); **pool chính là backpressure** — giới hạn tự nhiên số việc đồng thời; tốt cho CPU-bound; không có pinning.
- **Nhược:** số thread bị giới hạn (vài trăm–vài nghìn) → giới hạn đồng thời cho tải I/O-bound; mỗi thread tốn bộ nhớ stack và chi phí lập lịch OS.

### Option B: Virtual threads
- **Cơ chế:** thread nhẹ do JVM lập lịch trên một nhóm nhỏ **carrier thread** (ForkJoinPool, mặc định = số core). Khi gặp thao tác chặn được hỗ trợ (socket I/O, `LockSupport.park`, `Thread.sleep`, `BlockingQueue`), VT **unmount** khỏi carrier, stack được lưu trên heap; carrier chạy VT khác.
- **Ưu:** hàng triệu thread khả thi; code chặn thẳng thắn; stack trace đầy đủ; mỗi request một thread → `ThreadLocal`/MDC hoạt động như cũ (nhưng xem nhược).
- **Nhược:**
  - **Pinning** (JDK 21–23): VT chặn bên trong `synchronized` hoặc native frame thì **không unmount** được → chiếm carrier. JDK 24 (JEP 491) gỡ pinning với `synchronized`; native/JNI vẫn pin.
  - **Không có backpressure tự nhiên** — 10.000 VT cùng gọi DB sẽ cùng xếp hàng ở pool DB (hoặc làm sập service downstream không có pool).
  - `ThreadLocal` cache đắt (mỗi VT một bản → hàng nghìn bản), không pool VT.
  - CPU-bound không nhanh hơn; có thể gây "đói" carrier nếu chạy vòng tính toán dài.

---

## 3. Key Differences

**Số đo lab CONC-08** (Windows 11, i5-11400H 6C/12T, JDK 21.0.10):

| Kịch bản | Platform | Virtual | Nhận xét |
| :--- | ---: | ---: | :--- |
| 2.000 request × 40ms chờ, không giới hạn downstream | Pool 200: **432ms**, 200 thread | **59ms**, 2.000 thread | ~7,3× — đúng bài toán VT giải quyết |
| 1.000 request × 20ms SQL qua **DB pool 20** | Pool 200: **1.035ms** | **1.049ms** | Như nhau: trần là pool DB (`1.000 × 20ms / 20 = 1.000ms`) |
| 12 VT chặn trong `synchronized` (120ms) | — | Tác vụ khác trễ **118ms**; log `reason:MONITOR` | Pinning chiếm hết carrier |
| Như trên với `ReentrantLock` | — | Không pinning | Đổi khóa gỡ được pinning (JDK 21) |
| 200 VT + `Semaphore(20)` trước DB | — | **176ms**, không vượt giới hạn | Backpressure tường minh |
| CPU-bound (36 tác vụ hash) | Pool 12 | VT | Không nhanh hơn ở trạng thái ổn định (số đo lab bị ảnh hưởng JIT warm-up — xem CONC-08) |

| Tiêu chí | Platform pool | Virtual threads |
| :--- | :--- | :--- |
| Đồng thời I/O-bound | Giới hạn bởi số thread | Rất cao |
| CPU-bound | Tốt (pool = N_cpu) | Không lợi, có thể làm đói carrier |
| Backpressure | Có sẵn (kích thước pool + hàng đợi) | **Phải tự thêm** (Semaphore, bulkhead, pool) |
| Bộ nhớ mỗi thread | Stack OS ~1MB (dành sẵn) | Vài trăm byte – vài KB trên heap, theo độ sâu stack |
| Pinning | Không | `synchronized` (JDK 21–23), native |
| `ThreadLocal` | Rẻ (ít thread, tái sử dụng) | Đắt nếu dùng làm cache |
| Quan sát | Thread dump quen thuộc | `jcmd <pid> Thread.dump_to_file -format=json`, JFR `jdk.VirtualThreadPinned` |
| Độ phức tạp code | Thấp | Thấp (giống blocking) — thấp hơn reactive nhiều |

---

## 4. Real-world Trade-offs

**Chọn virtual thread khi:**
- Request chủ yếu chờ I/O (gọi HTTP service khác, DB, file, message broker) và số request đồng thời **vượt** số thread hợp lý.
- Muốn bỏ code reactive/callback để quay về code chặn dễ đọc mà không mất khả năng mở rộng.
- Fan-out nhiều lời gọi song song trong một request (gọi 5 service cùng lúc) — kết hợp structured concurrency (preview ở JDK 21).
- Thư viện/driver đã tương thích (JDBC driver mới, HTTP client JDK, không `synchronized` quanh I/O ở hot path) — hoặc chạy JDK 24+.

**Giữ platform thread pool khi:**
- CPU-bound (mã hóa, nén, xử lý ảnh, tính toán) → pool cỡ `N_cpu` (hoặc `N_cpu + 1`).
- Tài nguyên downstream là trần thật (DB pool 20, API đối tác rate limit) và đồng thời hiện tại chưa vượt số thread — VT không mang lại gì (lab: 1.035 vs 1.049ms).
- Codebase/thư viện có nhiều `synchronized` quanh I/O hoặc native call trên JDK 21–23 và chưa thể nâng JDK.
- Cần pool như cơ chế backpressure đơn giản và đội chưa sẵn sàng thêm giới hạn tường minh.

**Điều không đổi:** tài nguyên downstream vẫn hữu hạn. Với VT, giới hạn phải **chuyển từ thread pool sang tài nguyên**: `Semaphore` trước mỗi downstream, Hikari pool vừa phải ([CD-02](connection-pool-sizing.md)), timeout chain ([DB-15](../database/15-timeout-chain/README.md)).

---

## 5. Production Scenarios

| Bối cảnh | Lựa chọn | Lý do |
| :--- | :--- | :--- |
| API gateway/BFF gọi 3–5 service, mỗi lời gọi 50–300ms | **Virtual thread** + timeout + bulkhead theo service | I/O-bound, đồng thời cao |
| Service CRUD, 200 thread Tomcat chưa bao giờ đầy, DB pool 10 | **Giữ nguyên** platform | Trần là DB pool; VT không thêm gì |
| Worker nén ảnh/tạo PDF | Platform pool `N_cpu` | CPU-bound |
| Consumer Kafka xử lý message gọi HTTP chậm | VT mỗi message + `Semaphore` theo partner | Đồng thời cao, cần giới hạn downstream |
| Legacy JBoss AS 7 / Java 7 | Không áp dụng — tối ưu bằng pool và async servlet (Servlet 3.0) | JDK < 21 |
| App Spring Boot 3.2+ dùng thư viện cũ có `synchronized` quanh socket | Nâng JDK 24+ hoặc chạy `-Djdk.tracePinnedThreads` / JFR trước khi bật | Tránh pinning trên hot path |

---

## 6. Common Mistakes

1. **Bật VT rồi kỳ vọng DB nhanh hơn.** Trần là DB pool/DB CPU — lab: 1.035 vs 1.049ms. Tệ hơn: 10.000 VT xếp hàng ở Hikari, `connectionTimeout` hàng loạt.
2. **Pool virtual thread** (`Executors.newFixedThreadPool(100, Thread.ofVirtual().factory())`) — VT rẻ, không cần pool; muốn giới hạn thì dùng `Semaphore`.
3. **Bỏ backpressure** — trước đây pool 200 thread vô tình bảo vệ downstream; chuyển sang VT không giới hạn → downstream bị dội hàng nghìn request.
4. **Không kiểm tra pinning** — `synchronized` quanh I/O trong code của mình hoặc thư viện (JDK 21–23). Dùng `-Djdk.tracePinnedThreads=short` (JDK 21–23) hoặc JFR `jdk.VirtualThreadPinned`; đổi sang `ReentrantLock` hoặc nâng JDK 24+.
5. **`ThreadLocal` làm cache** (ví dụ `SimpleDateFormat`, buffer lớn) — mỗi VT một bản → bùng bộ nhớ. Dùng đối tượng thread-safe hoặc truyền tường minh; cân nhắc `ScopedValue` (preview ở JDK 21).
6. **Chạy CPU-bound trên VT** — vòng tính toán dài chiếm carrier, các VT I/O khác bị trễ.
7. **Đo bằng micro-benchmark không warm-up** — số liệu sai do JIT (chính lab CONC-08 có ghi chú này); dùng JMH (PERF-04).

---

## 7. Final Decision Rule (IMPORTANT)

👉 Request chủ yếu **chờ I/O** và đồng thời cần > số thread hợp lý (vài trăm) → **Virtual threads**, kèm **Semaphore/bulkhead + timeout cho mỗi downstream**.
👉 Tác vụ **CPU-bound** → **Platform pool cỡ `N_cpu`**.
👉 Trần thật là **tài nguyên downstream** (DB pool, rate limit) và thread pool hiện tại chưa đầy → **giữ nguyên**, tối ưu downstream (CD-02, DB-14).
👉 Code/thư viện có `synchronized`/native quanh I/O trên **JDK 21–23** → đo pinning trước; sửa (`ReentrantLock`) hoặc **nâng JDK 24+** rồi mới bật.
👉 JDK < 21 (legacy) → không có lựa chọn này; dùng pool + async servlet/`CompletableFuture`.

---

## 8. Lesson Learned

- Virtual thread làm **thread** rẻ, không làm **tài nguyên** rẻ. Nút thắt dời từ thread pool sang DB pool, API đối tác, CPU — phải có giới hạn tường minh ở đó.
- Lợi ích lớn nhất không phải hiệu năng thuần mà là **đơn giản hóa code**: giữ mô hình blocking dễ đọc thay vì reactive.
- Trước khi bật trong production: đo (load test với đồng thời thật), kiểm tra pinning, rà `ThreadLocal`, đặt Semaphore cho downstream.
- Bài liên quan: [CONC-08](../concurrency/08-virtual-threads/README.md) (lab), [CONC-04](../concurrency/04-thread-pool-internals/README.md) (thread pool), [CD-02](connection-pool-sizing.md), [DB-14](../database/14-connection-pool-sizing/README.md).

**Tài liệu:** JEP 444 — Virtual Threads (JDK 21); JEP 491 — Synchronize Virtual Threads without Pinning (JDK 24); Oracle — *Virtual Threads* guide (Java SE 21 docs); JEP 453/462 — Structured Concurrency (preview); JEP 446 — Scoped Values (preview).
