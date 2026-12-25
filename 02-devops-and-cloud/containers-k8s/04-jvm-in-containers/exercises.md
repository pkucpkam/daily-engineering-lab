# CTR-04 · Bài tập — JVM trong container

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. JVM thấy gì?
JDK 21, node 16 nhân 64 GB. Với mỗi pod, cho biết `availableProcessors`, heap tối đa mặc định, GC mặc định: (a) `limits: 2 CPU, 4Gi`; (b) `limits: 500m, 1Gi`; (c) `requests: 500m, 1Gi`, không limits; (d) `limits: 2 CPU, 1Gi`.

### E2. Bệnh nào?
Phân loại và nêu bước đầu tiên: (a) `java.lang.OutOfMemoryError: Java heap space`; (b) exit 137, `OOMKilled`; (c) `OutOfMemoryError: Cannot reserve … bytes of direct buffer memory`; (d) `OutOfMemoryError: unable to create native thread`; (e) exit 137, không OOMKilled, events có `Liveness probe failed`.

### E3. Lập ngân sách
Limit 768 MB. Đo được: metaspace 140, code cache 55, 200 thread, GC và linh tinh 45, Netty direct 80. Chọn `Xmx`. Nếu kết quả không đủ cho app cần 500 MB heap thì làm gì? Nêu ba phương án.

### E4. Đọc NMT
```text
Java Heap (reserved=640MB, committed=640MB)
Class     (reserved=1090MB, committed=78MB)
Thread    (reserved=812MB, committed=812MB)   thread #806
Code      (reserved=247MB, committed=61MB)
Other     (reserved=290MB, committed=290MB)
```
Vùng nào bất thường? "Other" thường là gì? `reserved` 1.090 MB của Class có đáng lo không?

## 🟡 L2 — Apply
### E5. Tái hiện OOMKilled
Làm [lab/](./lab/README.md) phần 1–3.
- [ ] Hai kiểu chết khác nhau từ *cùng một* chương trình, chỉ đổi cờ JVM.
- [ ] Chỉ ra bằng chứng của từng kiểu.

### E6. Tìm vùng tăng
Lab phần 4: dùng NMT baseline/diff để tìm vùng rò rỉ mà không đọc code.
- [ ] Kèm một dòng kết luận có con số MB/phút và ước lượng thời điểm chết.

### E7. Khởi động với CPU thấp
Đo thời gian khởi động một app Spring Boot với `--cpus` 0.5, 1, 2, 4 và `cpu.stat` tương ứng. Đề xuất `requests`, `limits`, `startupProbe`.
- [ ] Có bảng số liệu, đề xuất dựa trên số.

## 🔴 L3 — Deep
### E8. Ổn hai năm rồi chết
```text
Nâng node Kubernetes: Ubuntu 20.04 → 22.04. App không đổi.
Pod: limits 2Gi / 2 CPU. JVM: OpenJDK 11.0.11, không có cờ bộ nhớ nào.
Sau nâng cấp: OOMKilled mỗi 3–5 giờ.
jcmd VM.flags: MaxHeapSize=16877879296, ParallelGCThreads=13
Node: 16 nhân, 64 GB
```
1. Giải thích con số `MaxHeapSize` và `ParallelGCThreads`. 2. Vì sao nâng *node* làm đổi hành vi app? 3. Vì sao chết sau vài giờ, không phải ngay? 4. Hotfix trong 10 phút; sửa tận gốc; phòng ngừa cho 40 service khác.
- [ ] Có cách quét toàn cụm để tìm app cùng nguy cơ.

## 🏆 Challenge
Viết script in ngân sách bộ nhớ của một pod đang chạy: limit, từng vùng NMT, `anon` trong cgroup, và phần "không giải thích được".

---
➡️ Đáp án: [solutions.md](./solutions.md)
