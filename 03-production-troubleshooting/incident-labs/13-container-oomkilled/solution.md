# INC-13 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
`sessions` giữ vĩnh viễn một `ExportSession` cho **mỗi khách hàng**. Mỗi phiên nắm 2 MB direct buffer và 4 thread, đều nằm *ngoài heap*. Trên heap nó chỉ là vài object nhỏ, nên GC và dashboard heap không thấy gì.

## 2. Bằng chứng
| Tín hiệu | Ý nghĩa |
| :--- | :--- |
| `Java Heap committed` = 14 MB trong tổng **345 MB** | heap chiếm 4% |
| `Other` = 204.812 KB | `100 × 2 MB`: đúng bằng direct buffer của 100 phiên |
| `thread #427`; 400 thread `pool-*` | `100 × 4`, tất cả `WAITING`: không ai dùng, không ai tắt |
| `Thread` committed = 31 MB | stack đã chạm, khoảng 75 KB mỗi thread |
| `heapUsed=4MB` không đổi khi threads 81 → 401 | rò rỉ vô hình với công cụ xem heap |

Mỗi khách mới tốn khoảng `2 MB + 4 × 75 KB ≈ 2,3 MB`. Với container 512 MB, phần nền khoảng 110 MB, heap lớn dần tối đa 256 MB: còn khoảng 150 MB, tức có thể chết từ quanh khách thứ 65 trở đi nếu heap đã được dùng hết. (Ước lượng từ số đo, chưa kiểm chứng trong container.) Nếu heap vẫn nhỏ, app chạm trần direct memory mặc định 256 MB ở khách thứ 128 và ném `OutOfMemoryError`: chính cách này đã xảy ra khi thử lab với 150 khách.

**Vì sao tăng `-Xmx` làm chết sớm hơn?** Hai lý do: heap được phép lấn thêm vào cùng 512 MB; và trần direct memory mặc định **bằng `-Xmx`**, nên tăng heap cũng nới luôn trần của thứ đang rò.

## 3. Xử lý
**Hotfix:** `-XX:MaxDirectMemorySize=100m` và giảm `Xmx`. Pod vẫn lỗi, nhưng lỗi là `OutOfMemoryError: Cannot reserve … bytes of direct buffer memory` kèm stack trace chỉ thẳng `ExportSession.<init>`.

**Sửa đúng** ([lab/fixed/ReportService.java](./lab/fixed/ReportService.java)): tài nguyên native có số lượng **cố định**: một pool 8 thread, 4 buffer mượn rồi trả. Số lượng không còn phụ thuộc số khách.

| Đo sau 100 khách | Bản lỗi | Bản sửa |
| :--- | ---: | ---: |
| Tổng committed (NMT) | 345 MB | **118 MB** |
| `Other` | 200 MB | 8 MB |
| Thread (NMT) | 427 | 35 |

Đánh đổi: tối đa 4 báo cáo chạy cùng lúc, người thứ 5 phải chờ. Với báo cáo, đó là điều mong muốn.

Nếu thật sự cần phiên theo khách: cache có giới hạn và thời gian sống (Caffeine `maximumSize`, `expireAfterAccess`) với `removalListener` gọi `shutdown()`.

## 4. Phòng ngừa
- Ngân sách bộ nhớ: tổng các trần JVM < limit của container ([CTR-04 §4.2](../../../02-devops-and-cloud/containers-k8s/04-jvm-in-containers/README.md)).
- Dashboard: `container_memory_working_set_bytes` cạnh `jvm_memory_committed`; metric số thread và direct buffer (`jvm_buffer_memory_used_bytes`).
- Quy tắc review: Map làm cache phải trả lời "khi nào phần tử bị bỏ ra?"; `newFixedThreadPool` không nằm trong object được tạo theo request/khách.
- Test: 200 khách khác nhau, assert số thread không tăng.

## 5. Kiến thức liên quan
[CTR-04 · JVM trong container](../../../02-devops-and-cloud/containers-k8s/04-jvm-in-containers/README.md) · [CTR-01 · cgroups](../../../02-devops-and-cloud/containers-k8s/01-namespaces-cgroups/README.md)
</details>
