---
id: CD-02
title: "Pool sizing: nhỏ vs lớn"
domain: 01-software-engineering/concept-decisions
phase: Y1Q2
kind: decision
status: draft
prerequisites: []
related_lessons: [DB-14]
related_existing: []
last_updated: 2026-12-07
---

# CD-02 · Pool sizing: nhỏ vs lớn

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md) và [concept-decision-template](templates/concept-decision-template.md). Danh mục: [CURRICULUM](../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [DB-14](../database/14-connection-pool-sizing/README.md) |

**Phạm vi bắt buộc**
- công thức
- số đo throughput/p99 theo pool size

**Ý tưởng lab / demo**
- Dùng kết quả lab DB-14

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

> **TL;DR** — Pool nhỏ (≈ `core_DB × 2 + spindles`, tính cho **toàn hệ thống**) là mặc định đúng cho OLTP: khi DB đã bão hòa CPU, thêm connection không tăng thông lượng mà chỉ làm từng query chậm đi. Lab DB-14 (12 logical core): truy vấn CPU-bound đạt trần **136 req/s ở pool 12**; pool 200 còn **130 req/s** nhưng p50 tăng từ **86ms lên 1.491ms**. Pool lớn chỉ đáng khi query chủ yếu **chờ** thứ không tốn CPU của DB (lab: `pg_sleep` tăng tuyến tính 192 → 6.356 req/s từ pool 6 → 200) — và khi đó phải chắc rằng "chờ" là chờ đĩa/mạng, không phải chờ khóa hay transaction giữ connection trong lúc gọi HTTP. Kiểm bằng Little's Law: `connections = throughput × thời gian giữ connection`.

## 1. Problem Context

Câu hỏi xuất hiện ở ba thời điểm:
- **Cấu hình ban đầu:** `maximumPoolSize` bao nhiêu? (Hikari mặc định 10; Tomcat JDBC 100; IronJacamar tùy cấu hình.)
- **Sự cố pool cạn:** `Connection is not available, request timed out after 30000ms (total=20, active=20, idle=0, waiting=143)` — phản xạ đầu tiên của nhiều đội là tăng pool.
- **Scale out:** 4 pod → 20 pod, mỗi pod pool 20 → 400 connection tới DB có `max_connections = 200`.

Mỗi connection PostgreSQL là một **process** ở server (lab: mở mới `26,3ms`, mượn từ pool `3,4µs`). Pool vừa để tránh chi phí mở connection, vừa là **van giới hạn đồng thời** cho DB. Quyết định "nhỏ hay lớn" thực chất là: muốn công việc chờ **ở app** (hàng đợi của pool, rẻ, quan sát được, có timeout) hay chờ **trong DB** (tranh CPU, LWLock, I/O, bộ nhớ).

---

## 2. Options

### Option A: Pool nhỏ, cố định (≈ số core DB × 2 + spindles, chia theo instance)
- **Cơ chế:** giới hạn số query chạy đồng thời ở gần điểm DB bão hòa; request thừa xếp hàng ở pool, quá `connectionTimeout` thì fail fast.
- **Ưu:** mỗi query chạy nhanh nhất có thể (ít context switch, ít tranh LWLock, cache CPU nóng); DB ổn định dưới quá tải; hàng chờ nằm ở chỗ có metric (`hikaricp_connections_pending`).
- **Nhược:** request phải chờ pool khi tải đỉnh; nếu workload thực sự chờ I/O nhiều, CPU DB bị bỏ phí; nhạy với bug "giữ connection lâu" (pool cạn sớm — nhưng đó là tín hiệu tốt).

### Option B: Pool lớn (hàng trăm connection mỗi instance, "cho chắc")
- **Cơ chế:** gần như không ai phải chờ ở pool; mọi request đẩy thẳng xuống DB.
- **Ưu:** không xếp hàng ở app; chịu được workload chờ I/O/mạng; che được (tạm thời) bug giữ connection lâu.
- **Nhược:** khi DB bão hòa, mỗi query chậm theo tỉ lệ số query đồng thời; bộ nhớ `work_mem × N`; rủi ro vượt `max_connections` khi scale; sự cố "pool cạn" biến thành "DB 100% CPU" — khó chẩn đoán hơn và ảnh hưởng mọi app dùng chung DB.

### Option C (biến thể): Pool nhỏ ở DB qua PgBouncer, pool app vừa phải
- Hikari giữ connection rẻ tới PgBouncer; PgBouncer (`transaction` mode) dồn vào `default_pool_size` connection thật. Số "nhỏ" áp dụng cho PgBouncer → PG. Đánh đổi: mất tính năng phiên (`SET`, session advisory lock, prepared statement ở bản cũ) — xem [DB-14 §3.7](../database/14-connection-pool-sizing/README.md).

---

## 3. Key Differences

**Số đo lab DB-14** — 200 client thread, 3.000 request, PostgreSQL 14.15 và client **cùng một máy** 12 logical core (số tuyệt đối không đại diện cho server thật; xu hướng thì có):

| Pool | CPU-bound req/s | p50 | p99 | Wait-bound (`pg_sleep 20ms`) req/s | p99 |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 47 | 51ms | 30.101ms (382 timeout) | — | — |
| 6 | 106 | 58ms | 28.104ms | 192 | 15.357ms |
| **12** | **136** | **86ms** | 21.892ms | — | — |
| 24 | 136 | 175ms | 21.798ms | 768 | 3.872ms |
| 48 | 131 | 335ms | 22.700ms | — | — |
| 100 | 132 | 770ms | 22.506ms | 3.188 | 921ms |
| 200 | 130 | 1.491ms | 3.145ms | 6.356 | 36ms |

Đọc bảng:
- **CPU-bound:** thông lượng tăng tới pool ≈ số core rồi **đứng yên, giảm nhẹ**; p50 tăng tuyến tính với pool — CPU được chia cho nhiều query hơn, không có thêm sức. Trên DB thật, mức giảm thông lượng lớn hơn nhiều do tranh LWLock, I/O, bộ nhớ (HikariCP wiki dẫn thí nghiệm Oracle RWP: giảm pool từ 2048 → 96 làm thời gian đáp ứng giảm từ ~100ms xuống ~2ms).
- **Wait-bound:** tuyến tính — backend ngủ không dùng CPU. Đây là lý do công thức có hạng tử `spindles` và pool tối ưu thường lớn hơn số core một chút.
- **p99 với 200 client** rất xấu ở mọi pool < 200 vì hệ đang **quá tải** (200 query × 30ms trên 12 core); không pool size nào chữa được quá tải — chỉ dời chỗ chờ. Giải pháp là giới hạn đồng thời ở cửa vào và fail fast.

| Tiêu chí | Pool nhỏ | Pool lớn |
| :--- | :--- | :--- |
| Thông lượng CPU-bound | Tối đa ở ≈ core | Bằng hoặc thấp hơn |
| Latency từng query | Thấp, ổn định | Tăng tuyến tính với số query đồng thời |
| Workload chờ I/O/mạng | Có thể thiếu | Tốt hơn |
| Hành vi khi quá tải | Fail fast ở app, DB khỏe | DB chậm cho mọi client |
| Khả năng chẩn đoán | Hàng chờ nằm ở metric pool | Hàng chờ ẩn trong DB |
| Rủi ro `max_connections` khi scale | Thấp | Cao |
| Che giấu bug giữ connection lâu | Không — lộ sớm | Có — lộ muộn và nặng hơn |

---

## 4. Real-world Trade-offs

**Chọn pool nhỏ khi:** OLTP thông thường (query ngắn, dữ liệu nằm trong RAM); nhiều instance dùng chung một DB; DB là tài nguyên chung của nhiều hệ thống; muốn hành vi quá tải dễ đoán.

**Chọn pool lớn hơn (vẫn có trần tính toán) khi:** query chủ yếu chờ I/O đĩa (dữ liệu lớn hơn RAM, nhiều đĩa/SSD với độ sâu hàng đợi cao) hoặc độ trễ mạng app–DB đáng kể (khác region/AZ) — đo được qua `hikaricp_connections_usage` lớn hơn nhiều so với thời gian thực thi trên DB (`pg_stat_statements`).

**Không bao giờ tăng pool để chữa:** transaction gọi HTTP bên trong, query chậm do thiếu index, chờ khóa, rò connection. Đo `hikaricp_connections_usage_seconds` và `pg_stat_activity` (`idle in transaction`, `wait_event_type = Lock`) trước.

**Quy trình sizing:**
1. Khởi điểm: `core_DB × 2 + effective_spindles` cho **tổng** mọi client (8 core, SSD → ~16–20).
2. Little's Law cho từng app: `throughput mục tiêu × thời gian giữ connection trung bình` (2.000 req/s × 5ms = 10).
3. Tổng = `Σ(instances × maximumPoolSize) + jobs + BI + reserved ≤ max_connections` (có biên cho autoscale).
4. Tránh pool-locking: `pool ≥ T_n × (C_m − 1) + 1` nếu một thread giữ nhiều connection.
5. Load test (PERF-05) tìm "đầu gối" như bảng trên; chọn pool ở đầu gối.

---

## 5. Production Scenarios

| Bối cảnh | Lựa chọn | Lý do |
| :--- | :--- | :--- |
| API OLTP, 6 pod, DB 16 core | Hikari 5–8/pod (tổng 30–48), `connectionTimeout` 1–2s | Tổng ≈ core × 2–3; fail fast |
| 50+ pod autoscale, hoặc serverless | PgBouncer transaction mode `default_pool_size` ≈ 30–40; Hikari 10/pod | Số instance biến động, tổng connection thật phải cố định |
| Báo cáo/batch chung DB với API | **Bulkhead**: pool báo cáo 3 + pool API 7 thay vì chung 10 | Lời giải DB-14 E8: chung → 234/500 request API timeout; tách → 0 |
| App ở region khác DB (RTT 30ms) | Pool lớn hơn theo Little's Law (thời gian giữ gồm cả RTT) | Connection "chờ mạng", DB không bận |
| JBoss AS 7 cluster 4 node, IronJacamar | `max-pool-size` mỗi node = tổng mục tiêu / 4, `blocking-timeout-millis` 2000, `prefill=true` | Cùng nguyên tắc, khác cú pháp |

---

## 6. Common Mistakes

1. **Tăng pool khi pool cạn mà DB rảnh** — nguyên nhân là connection bị giữ lâu ([DB-14 §3.5](../database/14-connection-pool-sizing/README.md): pool cạn, DB chỉ thấy 5 phiên ngủ). Pool lớn hơn chỉ làm sự cố đến muộn hơn.
2. **Tính pool theo instance mà quên nhân** — 20 pod × 20 = 400 > `max_connections`; lỗi `FATAL: sorry, too many clients already` xuất hiện đúng lúc scale out vì tải cao.
3. **Đếm hyper-thread là core** khi áp công thức — công thức gốc dùng core vật lý; lab trên máy 6C/12T bão hòa ở 12 vì client và DB chung máy, không nên tổng quát hóa.
4. **`minimumIdle` nhỏ** "để tiết kiệm" — khi tải tăng đột ngột, pool phải mở connection (hàng chục ms mỗi cái + xác thực) đúng lúc cần nhanh nhất.
5. **`connectionTimeout` 30s mặc định** — request treo 30s khi pool cạn, thread web cạn theo ([DB-15](../database/15-timeout-chain/README.md)).
6. **Benchmark với 1 client** rồi chọn pool — không thấy tranh chấp; phải load test với độ đồng thời thật.
7. **Chung một pool cho mọi loại tải** — báo cáo chậm chiếm hết connection của API.

---

## 7. Final Decision Rule (IMPORTANT)

👉 Mặc định (OLTP, query ngắn) → **pool nhỏ, cố định**: tổng toàn hệ thống ≈ `core_DB × 2 + spindles`, chia theo instance; `connectionTimeout` 1–2s.
👉 `hikaricp_connections_usage` ≫ thời gian thực thi trên DB vì **chờ I/O/mạng hợp lệ** → tăng pool theo **Little's Law**, xác nhận bằng load test.
👉 Pool cạn mà **DB rảnh** → **không tăng pool**; tìm thứ giữ connection (HTTP trong transaction, khóa, query chậm, rò).
👉 Số instance lớn/biến động hoặc tổng vượt `max_connections` → **PgBouncer transaction mode**, số "nhỏ" áp cho PgBouncer → PG.
👉 Có tải chậm (báo cáo, batch) chung DB với API → **tách pool (bulkhead)** hoặc replica.
👉 Một thread giữ nhiều connection cùng lúc → `pool ≥ T_n × (C_m − 1) + 1`.

---

## 8. Lesson Learned

- "Pool lớn cho chắc" là trực giác sai phổ biến nhất về hiệu năng DB: tài nguyên thật là **CPU, đĩa, khóa của DB**, không phải số connection.
- Pool là nơi tốt nhất để **xếp hàng**: rẻ, có timeout, có metric. Đẩy hàng đợi vào DB là chuyển nó tới chỗ đắt nhất và khó thấy nhất.
- Số liệu quyết định: đo `usage` (thời gian giữ connection), `pending`, và thời gian thực thi trên DB; áp Little's Law; load test tìm đầu gối.
- Bài liên quan: [DB-14](../database/14-connection-pool-sizing/README.md) (lab đầy đủ), [DB-15](../database/15-timeout-chain/README.md) (timeout), [CD-03](virtual-vs-platform-threads.md) (virtual thread không bỏ được giới hạn pool), PERF-03 (Little's Law).

**Tài liệu:** HikariCP Wiki — *About Pool Sizing*; PostgreSQL Wiki — *Number Of Database Connections*; PostgreSQL Docs — `max_connections`, `work_mem`; PgBouncer docs — pool modes; Kleppmann, *DDIA* ch. 1 (load parameters, percentiles).
