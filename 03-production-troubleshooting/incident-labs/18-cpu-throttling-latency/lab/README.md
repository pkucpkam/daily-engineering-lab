# INC-18 · Lab

> **Thời lượng:** 35 phút · **Cấp:** L3 · Chỉ cần JDK 21, mỗi lần chạy khoảng 21 giây; máy nên rảnh ≥ 2 core.
> ✅ Đã chạy cả ba cấu hình: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.
> CPU được đốt thật; *quota* được mô phỏng bằng một khóa chung. Bản dùng cgroup thật cần Docker: [CTR-10 lab](../../../../02-devops-and-cloud/containers-k8s/10-requests-limits-qos/lab/README.md) (**chưa chạy kiểm chứng**).

```bash
java ThrottleLab.java
java fixed/ThrottleLab.java       # sau khi điều tra
```

## Thử nghiệm
1. Chỉ đổi `GC_THREADS` thành 1, 2, 4. Vẽ p99 theo số thread. `nr_throttled` có đổi theo không?
2. Giữ 8 thread, tìm `CPU_LIMIT` nhỏ nhất mà p99 dưới 15 ms. So với mức dùng trung bình.
3. Giảm việc của GC từ 96 xuống 40 ms (ít cấp phát hơn), giữ limit 0,5. Bao nhiêu phần vấn đề biến mất?
4. Thêm biến đo tổng thời gian chờ quỹ (tương đương `throttled_usec`). Nó có xếp hạng ba cấu hình đúng hơn `nr_throttled` không?
