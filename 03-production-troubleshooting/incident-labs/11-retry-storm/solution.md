# INC-11 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Nguyên nhân *kích hoạt* là `tax` chậm 4 giây. Nguyên nhân *khiến nó thành sự cố dài* là **retry storm**:
1. **Retry ở hai tầng nhân nhau:** 3 × 3 = **9 lần**.
2. **Không backoff, không jitter, không budget:** thử lại ngay khi vừa timeout.
3. **`tax` nhận vô hạn việc vào hàng đợi** và làm cả những việc không còn ai chờ.

Trạng thái này có tên: **metastable failure**. Nguyên nhân ban đầu biến mất, hệ vẫn không hồi phục, vì chính lượng retry giữ nó trong trạng thái xấu.

## 2. Bằng chứng
| Trong `services.log` | Ý nghĩa |
| :--- | :--- |
| t=2s: 50 → 50 → 50 | bình thường, hệ số 1 |
| t=5s: 50 → 150 → **450** | hệ số 9 |
| t=6s: hàng đợi 1.354 | tích tụ khi `tax` chỉ xong khoảng 21 việc mỗi giây |
| t=8–14s: `tax xong=500`, khách ok 4–48 | `tax` chạy *hết công suất* cho những request mà client đã bỏ (timeout 300 ms) |
| t=16s mới sạch | 9 giây hồi phục cho 4 giây sự cố |

`tax` làm được `20 / 0,05 = 400` việc mỗi giây theo lý thuyết của 20 worker (số 500 hiển thị vì mỗi "giây" của lab dài hơn 1 giây một chút do `sleep` trên Windows). Khách chỉ cần 50. Lẽ ra dư sức; phần còn lại là việc thừa.

## 3. Xử lý
**5 phút đầu:** *giảm tải vào*, không tăng máy. Tắt retry bằng cờ cấu hình nếu có; hoặc chặn tạm một phần lưu lượng tới `tax` ở gateway; hoặc khởi động lại `tax` để vứt hàng đợi gồm toàn việc hết hạn.

**Sửa đúng** ([lab/fixed/Checkout.java](./lab/fixed/Checkout.java)):

| Tầng | Sửa | Vì sao |
| :--- | :--- | :--- |
| `pricing` | không retry | chỉ một tầng trong chuỗi được retry |
| `checkout` | 2 lần gọi, full jitter, retry budget 10% | lỗi lẻ vẫn được cứu, lỗi hàng loạt thì tự ngừng |
| `tax` | hết worker thì từ chối ngay (503) | không nhận việc sẽ làm không kịp |

| Đo trên cùng máy | Bản lỗi | Bản sửa |
| :--- | ---: | ---: |
| Lời gọi tới `tax` lúc xấu nhất, 50 khách | 450 | **74** |
| Hàng đợi `tax` lớn nhất | 1.469 | 0 |
| Thời gian hồi phục sau khi `tax` khỏe | ~9 giây | **≤ 1 giây** |

**Nói thẳng về giới hạn:** trong 4 giây `tax` chậm, bản sửa vẫn lỗi gần 100% khách. Retry, breaker, budget không tạo ra kết quả mà `tax` không trả được. Muốn khách mua được trong lúc đó cần **fallback nghiệp vụ**: tính thuế bằng bảng thuế suất nội bộ rồi đối soát, hoặc nhận đơn và tính thuế sau.

## 4. Phòng ngừa
- Quy ước: tầng nào được retry được ghi trong tài liệu kiến trúc.
- Metric *số lần thử / số request gốc*, alert khi > 1,2.
- Truyền deadline xuống dưới; server bỏ việc đã quá hạn.
- Load test có kịch bản "downstream chậm rồi khỏe lại", đo thời gian hồi phục.

## 5. Kiến thức liên quan
[ARCH-08](../../../01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md) · [ARCH-09](../../../01-software-engineering/backend-architecture/09-circuit-breaker-bulkhead/README.md) · [Metastable Failures in Distributed Systems (HotOS'21)](https://sigops.org/s/conferences/hotos/2021/papers/hotos21-s11-bronson.pdf)
</details>
