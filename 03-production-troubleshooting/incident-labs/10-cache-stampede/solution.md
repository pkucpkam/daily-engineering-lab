# INC-10 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
**Cache stampede.** Key nóng hết hạn, mọi request đến trong lúc bản mới chưa tính xong đều miss và cùng chạy query. `1.000 req/s × 0,4 s = 400` request miss cho một key, trong khi cần đúng **một** query. Pool chỉ có 20 connection nên 380 người còn lại xếp hàng, nhiều người quá 1 giây và lỗi.

## 2. Bằng chứng
| Trong `metrics.log` | Ý nghĩa |
| :--- | :--- |
| `dbQueries=0` ở đa số các giây | cache hoạt động tốt; hit-rate trung bình cao là thật |
| t=3–5s: 18 + 42 + 20 = **80 query** cho một key | stampede: thừa 79 |
| `poolWaiting=343`, sau đó `errors=323` | hàng đợi ở pool biến thành lỗi sau đúng 1 giây timeout |
| Đợt hai ở t=8–10s | chu kỳ xấp xỉ TTL 3 giây + thời gian hỗn loạn khoảng 2 giây |

Trung bình che đỉnh: cần biểu đồ *số miss đồng thời trên một key* hoặc `dbQueries` theo giây, không phải hit-rate 5 phút.

**Vì sao tăng pool không chữa được?** Pool 200 cho phép 200 query nặng chạy cùng lúc. Lab giả định DB luôn mất 400 ms; DB thật sẽ tranh CPU, mỗi query chậm đi, cửa sổ stampede *dài hơn*.

## 3. Xử lý
**Hotfix không cần deploy:** tăng TTL của key này; hoặc chạy một job làm mới key mỗi 2 giây để nó không bao giờ hết hạn khi có khách.

**Sửa đúng** ([lab/fixed/HotKey.java](./lab/fixed/HotKey.java)):
1. **Single-flight:** `putIfAbsent` chọn một người đi tính.
2. **Stale-while-revalidate:** người khác nhận bản cũ ngay, không chờ.
3. **Jitter** cho TTL để nhiều key không hết hạn cùng lúc.
4. DB lỗi thì phục vụ bản cũ.

| Đo trên cùng máy | Bản lỗi | Bản sửa |
| :--- | ---: | ---: |
| Query cho mỗi lần hết hạn | ~80 | **1** |
| Request lỗi trong 11 giây | 651 | **0** |
| p99 xấu nhất theo giây | 1.402 ms | < 1 ms |

Lưu ý: single-flight ở đây là trong một JVM. 20 instance thì tối đa 20 query, thường chấp nhận được. Muốn đúng một: khóa Redis ngắn hạn.

Trong Redis, muốn có "bản cũ" thì TTL vật lý phải dài hơn hạn logic, vì Redis xóa key hết hạn.

## 4. Phòng ngừa
- Load test phải kéo dài **qua ít nhất hai lần hết TTL**. Test 2 giây sẽ xanh.
- Danh sách key nóng và chiến lược làm mới của từng key.
- Alert theo `poolWaiting` và số query đồng thời giống nhau.

## 5. Kiến thức liên quan
[ARCH-07 · Cache stampede](../../../01-software-engineering/backend-architecture/07-cache-stampede-hot-key/README.md) · [PAT-11 · Cache-Aside](../../../01-software-engineering/patterns/cache-aside.md)
</details>
