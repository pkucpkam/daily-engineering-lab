# CTR-10 · Đáp án — Requests, limits & QoS

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Guaranteed. (b) Burstable. (c) BestEffort. (d) Burstable: phải *mọi* container đủ mới Guaranteed.
</details>

### E2
<details><summary>Xem đáp án</summary>

Đề nói node *còn cấp phát được* tổng cộng 3,6 core, 14 GB cho pod; đã đặt 2 core, 8 GB. Còn 1,6 core, 6 GB → theo CPU được 3 pod, theo bộ nhớ được 3 → **3**. Mức dùng thật không liên quan.
</details>

### E3
<details><summary>Xem đáp án</summary>

Tổng 240 ms CPU. Limit 1: 100 ms quota mỗi khung, 4 thread đốt hết sau 25 ms. Khung 1: 100, khung 2: 100, khung 3: 40 → xong ở 200 + 10 = **210 ms**. Limit 2: 200 ms mỗi khung (hết sau 50 ms), còn 40 → 100 + 10 = **110 ms**. Không limit: **60 ms**.
</details>

### E4
<details><summary>Xem đáp án</summary>

B và C đều vượt request (C có request 0). Trong nhóm vượt, cùng ưu tiên, xếp theo lượng vượt: B vượt 300Mi, C vượt 200Mi → **B trước**, rồi C. A sau cùng. "BestEffort luôn chết đầu tiên" là cách nói gọn, không chính xác với eviction.
</details>

### E5
<details><summary>Xem đáp án</summary>

p50 ít đổi, p99 nhảy theo bội của khung ~100 ms: dấu hiệu nhận dạng của throttling.
</details>

### E6
<details><summary>Xem đáp án</summary>

Lỗi hay gặp: đo khi JVM chưa nóng (CPU cao giả) hoặc đo bằng tải thấp hơn thật.
</details>

### E7
<details><summary>Xem đáp án</summary>

`kubectl describe rs` → `FailedCreate … exceeded quota`. API server từ chối *tạo* pod nên không có pod để hiện.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Chia theo *request*, không chia đều. orders 200m và report 100m: tỉ lệ 2:1 chỉ khi cả hai cùng đòi hết. Nhưng node có nhiều pod khác; phần đảm bảo của orders khi tranh chấp đầy đủ chỉ khoảng 200m × (hệ số node/tổng request), thấp hơn nhiều so với 1.400m nó cần. Ngoài ra ít thread hơn thì khó giành hết phần của mình, cache CPU và băng thông bộ nhớ cũng bị chia.
2. Không sai. Limit cũ đã *che* việc request sai. orders đang sống nhờ CPU rảnh.
3. Gốc: sửa request của orders lên ~1.400m (p95). Kèm theo: job report có limit hoặc `priorityClass` thấp và node riêng.
4. Tỉ số dùng/request: `sum by (pod)(rate(container_cpu_usage_seconds_total{container!=""}[1d])) / sum by (pod)(kube_pod_container_resource_requests{resource="cpu"}) > 1.5`.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Scheduler: request; kernel: limit (và trọng số từ request).
2. Quota tính theo khung 100 ms; nhiều thread đốt hết trong vài ms.
3. Bỏ: dùng CPU rảnh, khởi động nhanh. Giữ: đoán trước được, nhiều khách thuê.
4. Kernel/kubelet; limit của container/node cạn; chạy lại tại chỗ/tạo nơi khác.
5. Bộ nhớ JVM phẳng ở mức cao; phần vượt request là phần không ai đảm bảo.
</details>
