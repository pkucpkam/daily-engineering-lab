# CTR-04 · Đáp án — JVM trong container

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

| Pod | CPU | Heap max | GC |
| :--- | ---: | :--- | :--- |
| a | 2 | 1 GB | G1 |
| b | 1 | 256 MB | Serial |
| c | **16** | **16 GB** (25% của node) | G1 |
| d | 2 | 256 MB | **Serial**: đủ CPU nhưng RAM < 1.792 MB |

(c) nguy hiểm nhất: JVM cư xử như chủ cả node.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Heap đầy → heap dump. (b) Tổng vượt limit → NMT, so với limit. (c) Chạm `MaxDirectMemorySize` → ai cấp direct buffer, có trả không. (d) Hết giới hạn thread/PID hoặc bộ nhớ cho stack → đếm thread, `pids.max`; tăng heap làm tệ hơn. (e) Kubelet giết vì probe → vì sao app không trả lời: GC, throttling, khởi động chậm.
</details>

### E3
<details><summary>Xem đáp án</summary>

`768 − 140 − 55 − 40 (200 × 0,2) − 45 − 80 = 408`, trừ dự phòng 10% (77) → khoảng **330 MB**. Không đủ 500.

Phương án: (1) tăng limit lên khoảng 960 MB; (2) giảm thread (200 có cần không?) và direct buffer; (3) giảm nhu cầu heap: tìm cache lớn, stream thay vì nạp hết. Đặt `Xmx500m` rồi hy vọng không phải là phương án.
</details>

### E4
<details><summary>Xem đáp án</summary>

Bất thường: **806 thread** (rò thread pool?) và **Other 290 MB**: từ JDK 11, direct buffer thường được tính vào "Other". `Thread committed` 812 MB: NMT ở nhiều phiên bản tính cả vùng stack, không phải phần đã chạm; kiểm tra RSS thật. `reserved` của Class chỉ là địa chỉ giữ chỗ, không tốn RAM; nhìn `committed`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Không đặt `MaxDirectMemorySize` → kernel giết, exit 137, log cụt. Đặt 100 MB → `OutOfMemoryError: Cannot reserve…` có stack trace chỉ đúng dòng. Cùng một bug; kiểu thứ hai sửa trong 10 phút.
</details>

### E6
<details><summary>Xem đáp án</summary>

Báo cáo mẫu: "Other +48 MB trong 4 phút = 12 MB/phút; còn 310 MB tới limit → chết sau khoảng 26 phút". Nếu chỉ `Thread` tăng thì lấy thread dump, gom theo tên. NMT đứng yên mà `anon` tăng: native ngoài JVM hoặc phân mảnh malloc.
</details>

### E7
<details><summary>Xem đáp án</summary>

Xu hướng thường gặp: thời gian giảm mạnh từ 0,5 lên 2 CPU, ít lợi hơn từ 2 lên 4. Đề xuất mẫu: `requests` theo mức dùng ổn định, `limits` ≥ 2 CPU, `startupProbe` với `failureThreshold × periodSeconds` ≥ 2 lần thời gian khởi động chậm nhất đo được.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 16.877.879.296 byte ≈ 15,7 GiB = 25% của 64 GB. 13 GC thread là công thức cho 16 nhân: `8 + (16 − 8) × 5/8`. JVM đang nhìn *node*, không nhìn container.
2. Ubuntu 22.04 mặc định dùng **cgroup v2**. JDK 11.0.11 chỉ hiểu v1; không thấy file quen thuộc nên coi như không bị giới hạn. Hỗ trợ v2 vào 11.0.16.
3. Heap ban đầu 1/64 RAM = 1 GB, lớn dần theo nhu cầu. JVM nghĩ còn 14 GB nên không vội full GC. Tới khi tổng chạm 2 GB thì bị giết.
4. Hotfix: `JAVA_TOOL_OPTIONS="-Xmx1200m -XX:ActiveProcessorCount=2"`, rollout. Tận gốc: nâng JDK ≥ 11.0.16 (nên lên 17/21) và đặt heap tường minh. Phòng ngừa: quét mọi pod `java -version` và `jcmd 1 VM.flags | grep MaxHeapSize`, so với limit; base image dùng chung có JDK mới; policy chặn image JDK cũ; nâng node theo kiểu canary một node trước.

**Sai phổ biến:** kết luận "bản Ubuntu mới tốn RAM hơn" và tăng limit.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Metaspace (`MaxMetaspaceSize`), code cache (`ReservedCodeCacheSize`), stack (số thread, `Xss`), direct (`MaxDirectMemorySize`), GC (chọn GC, cỡ heap).
2. Kernel tính phần đã chạm, và còn native.
3. 1 nhân, Serial GC, common pool nhỏ, khởi động chậm, bị hãm.
4. `kubectl describe pod` → OOMKilled? → metric working set so với heap committed → NMT.
5. Có thông báo, stack trace, heap dump.
</details>
