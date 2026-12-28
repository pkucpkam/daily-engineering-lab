# Performance Optimization

Phương pháp đo và tối ưu hiệu năng: percentiles, queueing, benchmark, load test, profiling.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** nói "chậm" bằng con số, tìm nút thắt bằng công cụ thay vì linh cảm, và chứng minh bản sửa có tác dụng.

### Bản đồ
```mermaid
flowchart LR
    G["Mục tiêu có số"] --> M["Đo: percentile, throughput"]
    M --> Q["Mô hình: Little's Law"]
    Q --> P["Profile: thời gian ở đâu"]
    P --> F["Sửa MỘT thứ"] --> M
```
Có hai loại chậm: **đang chạy** (CPU, xem flame graph) và **đang chờ** (khóa, mạng, hàng đợi, xem thread dump và metric). Backend phần lớn là loại hai.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| p99 | 1% request chậm hơn mức này | không lấy trung bình các p99 được |
| Little's Law | số việc trong hệ = tốc độ đến × thời gian ở lại | dùng được cho pool, hàng đợi, cả đội người |
| Utilization | càng gần 100%, thời gian chờ tăng vọt | chạy 95% CPU không phải là "tiết kiệm" |
| Coordinated omission | công cụ đo chờ cùng hệ thống nên bỏ sót lúc tệ nhất | p99 đẹp giả tạo |

### Thứ tự học
1. [PERF-02](./02-latency-percentiles/README.md) → [PERF-01](./01-measure-first/README.md) → [PERF-03](./03-littles-law-queueing/README.md): cách nghĩ.
2. [PERF-05](./05-load-testing/README.md) → [PERF-06](./06-profiling-flame-graph/README.md): công cụ chính.
3. Khi cần: [PERF-04](./04-jmh-microbenchmark/README.md) (so hai đoạn code nhỏ).

### Tự thí nghiệm
- Bắn tải tăng dần tới khi vỡ, vẽ throughput và p99. Tìm điểm gãy.
- Trước mỗi lần tối ưu, viết: "tôi đoán nhanh lên X% vì …". So với kết quả.

### Kiểm tra cả chủ đề
<details><summary>200 req/s, mỗi request giữ connection 50 ms. Cần bao nhiêu connection?</summary>

Trung bình 200 × 0,05 = 10. Cộng dự phòng cho dao động, khoảng 15–20. Nếu cần 100 thì vấn đề là thời gian giữ, không phải cỡ pool.
</details>
<details><summary>Tối ưu một hàm nhanh gấp 10 lần mà tổng thời gian chỉ giảm 5%?</summary>

Amdahl: hàm đó chỉ chiếm khoảng 5–6% thời gian. Phải profile trước khi sửa.
</details>

**Bẫy khi học:** benchmark trên laptop đang cắm Zoom. Ghi lại cấu hình máy, chạy nhiều lần, báo cả độ dao động.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| PERF-01 | [Phương pháp: đo trước, tối ưu sau](01-measure-first/README.md) | Năm 1 · Q2 | ✍️ |
| PERF-02 | [Latency percentiles & coordinated omission](02-latency-percentiles/README.md) | Năm 1 · Q2 | ✍️ |
| PERF-03 | [Little's Law & queueing theory cơ bản](03-littles-law-queueing/README.md) | Năm 1 · Q2 | ✍️ |
| PERF-04 | [Micro-benchmark với JMH](04-jmh-microbenchmark/README.md) | Năm 1 · Q2 | ✍️ |
| PERF-05 | [Load testing với k6 / Gatling](05-load-testing/README.md) | Năm 1 · Q2 | ✍️ |
| PERF-06 | [Profiling: async-profiler & flame graph](06-profiling-flame-graph/README.md) | Năm 1 · Q2 | ✍️ |

**Tài liệu gốc của chủ đề:** Systems Performance (Gregg) · brendangregg.com · JMH samples · k6 docs

<!-- CURRICULUM:END -->
