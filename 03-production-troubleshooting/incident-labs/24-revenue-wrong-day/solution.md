# INC-24 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Code quy đổi thời điểm thanh toán sang ngày bằng `ZoneId.systemDefault()`. Trên VM cũ, giá trị đó là `Asia/Ho_Chi_Minh`. Ngày 30/10 báo cáo chuyển sang chạy trong container, nơi mặc định là **UTC**. Mọi giao dịch từ 00:00 tới 06:59 giờ Việt Nam bị tính vào ngày hôm trước.

Không dòng code nào đổi. Thứ đổi là *một đầu vào mà code không khai báo*.

## 2. Loại trừ bằng "tổng khớp"
Tổng khớp loại hết: mất giao dịch, tính trùng, sai làm tròn, thiếu điều kiện lọc. Còn lại đúng một loại: giao dịch bị **xếp sai ngăn**. Ngăn ở đây là ngày.

## 3. Tính bằng tay
Mỗi giờ một đơn 100.000; riêng 0h, 1h, 2h ngày 02/11 là 2.000.000 (flash sale).

| Ngày trên báo cáo (UTC) | Giờ Việt Nam tương ứng | Tính | Kết quả |
| :--- | :--- | :--- | ---: |
| 31/10 | 00–07h ngày 01/11 | 7 × 100.000 | 700.000 |
| 01/11 | 07h ngày 01/11 → 07h ngày 02/11 | 17 × 100.000 + 3 × 2.000.000 + 4 × 100.000 | 8.100.000 |
| 02/11 | 07h ngày 02/11 → 07h ngày 03/11 | 24 × 100.000 | 2.400.000 |
| 03/11 | 07h–24h ngày 03/11 | 17 × 100.000 | 1.700.000 |

Khớp với báo cáo từng đồng. Khi phép tính tay ra đúng số *sai*, bạn đã tìm được nguyên nhân chứ không chỉ một giả thuyết hợp lý.

Chú ý ngày 02/11 của kế toán là 8.100.000 = 21 × 100.000 + 3 × 2.000.000. Trùng số với dòng 01/11 của báo cáo là do dữ liệu mẫu, và nó khiến nhiều người đoán nhầm là "báo cáo lệch đúng một ngày". Dòng 31/10 và 03/11 cho thấy không phải vậy.

## 4. Vì sao bây giờ mới lộ?
- **Máy lập trình viên** đặt giờ Việt Nam, nên luôn đúng.
- **Tháng 10** báo cáo còn chạy trên VM giờ Việt Nam.
- Sau 30/10, nếu không có flash sale lúc nửa đêm, lệch mỗi ngày gần như bằng 0: 7 giờ đêm trôi đi và 7 giờ đêm trôi tới xấp xỉ bằng nhau (ở đây đúng 2.400.000 cả hai bên). Lỗi vẫn có, chỉ không ai thấy.

## 5. Sửa
[lab/fixed/RevenueReport.java](./lab/fixed/RevenueReport.java): `BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh")` nằm trong code nghiệp vụ.

Đặt `TZ=Asia/Ho_Chi_Minh` cho container là **cầm máu tốt** nhưng không phải bản sửa: người dựng container kế tiếp không biết nó quan trọng.

SQL có cùng lỗi: `paid_at::date` dùng múi giờ của *phiên*. Viết lại:
```sql
WHERE paid_at >= timestamp '2027-11-01' AT TIME ZONE 'Asia/Ho_Chi_Minh'
  AND paid_at <  timestamp '2027-11-02' AT TIME ZONE 'Asia/Ho_Chi_Minh'
```
Dạng này vừa đúng múi giờ vừa dùng được index trên `paid_at`.

## 6. Test bắt được trên mọi máy
Test với giao dịch lúc 00:30 giờ Việt Nam, và chạy nó khi múi giờ mặc định **không phải** Việt Nam: đặt `-Duser.timezone=Pacific/Kiritimati` (UTC+14) cho Surefire. Dùng múi giờ lạ làm mặc định cho *mọi* test thì chỗ nào dựa vào máy sẽ tự lộ ra. Dùng UTC cũng được, nhưng không bắt được code lỡ giả định là UTC.

## 7. Phòng ngừa
- Lưu thời điểm bằng `timestamptz` / `Instant`. Chỉ đổi sang ngày ở ranh giới nghiệp vụ, với múi giờ ghi rõ.
- Cấm trong review hoặc bằng ArchUnit/Error Prone: `ZoneId.systemDefault()`, `LocalDate.now()` không tham số, `new Date().getDay()`, `@Scheduled(cron = …)` không có `zone`.
- Đối soát hằng ngày với kế toán theo **từng ngày**, không chỉ theo tổng tháng.
- Checklist chuyển sang container: múi giờ, charset, locale ([JVM-11](../../../01-software-engineering/java-jvm/11-legacy-upgrade/README.md)).
- Phát hành lại báo cáo các ngày từ 30/10 và báo cho người đã dùng số cũ.

## 8. Kiến thức liên quan
[DIST-07 · Thời gian & đồng hồ](../../../01-software-engineering/distributed-systems/07-time-clocks-ordering/README.md) · [ARCH-14 · Đối soát](../../../01-software-engineering/backend-architecture/14-batch-reconciliation/README.md) · [CTR-04 · JVM trong container](../../../02-devops-and-cloud/containers-k8s/04-jvm-in-containers/README.md)
</details>
