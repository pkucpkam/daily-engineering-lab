# CICD-08 · Bài tập — Feature flags

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Loại nào?
(a) tắt gợi ý sản phẩm khi quá tải; (b) giao diện thanh toán mới, mở dần; (c) xuất Excel cho gói Pro; (d) nút xanh hay cam. Mỗi cái: vòng đời, ai bật?

### E2. Tính tay
`bucket("new-cart", u) = 1840`. Bật khi percent là 10? 18? 18,5? 25? Người này có thể mất tính năng khi tăng từ 25% lên 50% không?

### E3. Lỗi ở đâu
```java
boolean on = Math.abs(userId.hashCode()) % 100 < percent;
```
Tìm ba vấn đề.

### E4. Flag, canary, hay không cái nào?
Nâng JDK 21→25; công thức tính phí mới; sửa lỗi chính tả; đổi thư viện JSON; màn hình báo cáo mới cho 3 khách.

## 🟡 L2 — Apply
### E5. Bộ đánh giá
Làm [lab/](./lab/README.md).
- [ ] Chứng minh bằng số: phân bố đều, đơn điệu, độc lập giữa hai flag.

### E6. Cấu hình hỏng
Nguồn cấu hình trả lỗi hoặc JSON sai.
- [ ] App dùng bản cuối cùng tốt; có metric tuổi cấu hình; 3 test.

### E7. Test quá hạn
Viết test JUnit đọc danh sách flag, đỏ khi flag release quá hạn 30 ngày.
- [ ] Thông báo nêu chủ và ticket.

## 🔴 L3 — Deep
### E8. Tắt flag, lỗi tăng
```text
09:00 bật "new-address" 20%. Đường mới ghi địa chỉ vào cột address_json, để trống address_line
11:30 lỗi hiển thị nhỏ → tắt flag
11:31 tỉ lệ lỗi 0,2% → 6%: NullPointerException ở OldAddressFormatter
```
1. Vì sao tắt flag làm tệ hơn? 2. 6% là những ai? 3. Hai lựa chọn ngay lúc 11:35, chọn cái nào? 4. Thiết kế lại để flag tắt được bất cứ lúc nào.
- [ ] Câu 4 mô tả được từng giai đoạn đọc/ghi.

## 🏆 Challenge
Thay bộ đánh giá bằng OpenFeature SDK + flagd (Docker), mã nghiệp vụ không đổi dòng nào ngoài chỗ khởi tạo.

---
➡️ Đáp án: [solutions.md](./solutions.md)
