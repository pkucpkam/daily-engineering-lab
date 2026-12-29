# BASE-02 · Bài tập — Lập trình hướng đối tượng: class, đóng gói, interface

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Ai đổi?
```java
Account a = new Account("An", 100);
Account b = a;
Account c = new Account("An", 100);
b.withdraw(30);
```
Số dư của `a`, `b`, `c`? `a == b`? `a == c`?

### E2. Đọc lỗi
`Cannot invoke "Address.city()" because the return value of "Customer.address()" is null`. Cái gì là null? Sửa ở đâu: chỗ gọi hay chỗ tạo khách?

### E3. Tìm bất biến
Viết một điều phải luôn đúng cho: `Order`, `DateRange(from, to)`, `Email`.

### E4. "Là một" hay "có một"?
(a) Xe – động cơ. (b) Quản lý – nhân viên. (c) Đơn hàng – danh sách dòng hàng. (d) Hình vuông – hình chữ nhật có `setWidth`, `setHeight`.

## 🟡 L2 — Apply

### E5. Hoàn thành lab
- [ ] [lab/](./lab/README.md) `start/Bank.java` in `10/10`.

<details><summary>💡 Hint</summary>Làm `deposit`, `withdraw` trước. Dòng "bên ngoài không sửa được lịch sử" chỉ cần đổi một chỗ.</details>

### E6. Phí có trần
Thêm chính sách: 1%, tối thiểu 2.000, tối đa 50.000.
- [ ] Không sửa `transfer`, `PercentFee` hay `Account`.
- [ ] Chuyển 100.000 / 1.000.000 / 10.000.000 mất phí 2.000 / 10.000 / 50.000.

<details><summary>💡 Hint</summary>Class mới có thể *chứa* một `FeePolicy` khác và chặn trên kết quả của nó.</details>

### E7. DateRange
Viết class `DateRange` với `LocalDate from, to`. Không thể tạo khoảng có `to` trước `from`. Có hàm `contains(LocalDate)` và `overlaps(DateRange)`.
- [ ] Kiểm: hai khoảng chạm nhau đúng một ngày thì `overlaps` là true.

<details><summary>💡 Hint</summary>Hai khoảng *không* giao nhau khi cái này kết thúc trước khi cái kia bắt đầu. Phủ định câu đó.</details>

## 🔴 L3 — Deep

### E8. Tái cấu trúc
```java
class OrderService {
    static double total;
    double calculate(List<Item> items, String customerType) {
        total = 0;
        for (Item i : items) total += i.price * i.quantity;
        if (customerType.equals("VIP")) total = total * 0.9;
        else if (customerType.equals("STAFF")) total = total * 0.7;
        return total;
    }
}
```
1. Hai người dùng cùng gọi một lúc thì `total` ra sao?
2. `customerType` là `null` hoặc `"vip"` thì sao?
3. Viết lại: không static, tiền là `long`, loại khách là interface hoặc enum. Thêm loại "MEMBER giảm 5%" phải sửa mấy chỗ?
- [ ] Bản mới không còn chuỗi `if` theo loại khách.

## 🏆 Challenge
Viết máy bán nước: nhận tiền, chọn món, trả lại tiền thừa, hết hàng, hủy. Viết ra các điều luôn đúng *trước* khi viết code.

---
➡️ Đáp án: [solutions.md](./solutions.md)
