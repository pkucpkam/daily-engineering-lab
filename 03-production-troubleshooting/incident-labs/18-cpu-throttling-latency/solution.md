# INC-18 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
**CPU throttling do dồn cục.** Limit 0,5 CPU = quỹ 50 ms mỗi khung 100 ms, *chung cho mọi thread*. Mỗi 2 giây, GC chạy 8 thread song song, cần tổng 96 ms CPU. Tám thread đốt hết 50 ms trong khoảng `50 ÷ 8 ≈ 6 ms`, rồi **cả tiến trình** bị dừng tới đầu khung sau. Request tới lúc đó phải đứng chờ cùng.

`ActiveProcessorCount=8` nói với JVM rằng nó có 8 core trong khi nó chỉ được nửa core.

## 2. Bằng chứng
| Tín hiệu | Ý nghĩa |
| :--- | :--- |
| `p50=8`, `p99=159` | đa số không sao, một phần chờ gần 1–2 khung |
| `nr_throttled=20` trên 200 khung (10%) | GC 10 lần trong 20 giây × khoảng 2 khung mỗi lần |
| CPU trung bình 42% limit | trung bình của "100% trong 6 ms" và "0% trong 94 ms" |
| Cụm chậm mỗi 2 giây | trùng nhịp GC |

**Vì sao thêm bản không giúp?** Mỗi pod có GC và quỹ riêng; tỉ lệ request rơi vào lúc bị hãm không đổi (chỉ giảm nhẹ nếu ít cấp phát hơn dẫn tới ít GC hơn).

## 3. Xử lý
| Cấu hình | CPU trung bình | p50 | p90 | p99 | bị hãm |
| :--- | ---: | ---: | ---: | ---: | ---: |
| Lỗi: 0,5 CPU, 8 thread GC | 0,21 | 8 | 55 | **159** | 10% |
| Chỉ giảm còn 1 thread GC | 0,21 | 8 | 8 | **70** | 10% |
| Sửa: 2 CPU, 2 thread GC | 0,21 | 8 | 8 | **8** | 0% |

Hai điều đáng chú ý:
- **Giảm thread chỉ chữa một nửa.** Tổng việc của GC (96 ms) vẫn lớn hơn quỹ một khung (50 ms), nên vẫn cạn quỹ, chỉ muộn hơn trong khung. `nr_throttled` *không đổi* dù p99 giảm hơn một nửa: chỉ số này đếm số khung bị hãm, không đo bị hãm bao lâu. Nhìn thêm `throttled_usec`.
- Bản sửa dùng **đúng bằng đó CPU**, 0,21 core. Limit cao hơn không tốn thêm tài nguyên, chỉ cho phép dùng *đúng lúc cần*.

**Trong 5 phút:** bỏ `limits.cpu` hoặc nâng lên 2, giữ `requests.cpu` sát mức dùng thật. **Sau đó:** `ActiveProcessorCount` khớp với limit hoặc request; giảm cấp phát để ít GC hơn. Tranh luận bỏ hay giữ limit: [CTR-10 §3.4](../../../02-devops-and-cloud/containers-k8s/10-requests-limits-qos/README.md).

Lab đơn giản hóa: GC ở đây không dừng thread của app (không có stop-the-world) để tách riêng ảnh hưởng của quota. Thật ra Parallel GC còn dừng cả app: bị hãm giữa lúc đó thì thời gian dừng 12 ms thành hơn 100 ms.

## 4. Phòng ngừa
- Dashboard mặc định cho mọi service: tỉ lệ khung bị hãm, đặt *cạnh* CPU trung bình.
- Cảnh báo khi trên 5% ở service có SLO latency.
- Quy tắc review: `ActiveProcessorCount` lớn hơn limit làm tròn lên → phải giải thích.
- Load test với *cùng* limit như production.

## 5. Kiến thức liên quan
[CTR-10 · Requests & limits](../../../02-devops-and-cloud/containers-k8s/10-requests-limits-qos/README.md) · [CTR-04 · JVM trong container](../../../02-devops-and-cloud/containers-k8s/04-jvm-in-containers/README.md)
</details>
