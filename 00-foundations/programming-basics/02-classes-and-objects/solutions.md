# BASE-02 · Đáp án — Lập trình hướng đối tượng: class, đóng gói, interface

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

a = 70, b = 70, c = 100. `a == b` là true (cùng một object). `a == c` là false: hai object khác nhau dù nội dung từng giống nhau.
</details>

### E2
<details><summary>Xem đáp án</summary>

`customer.address()` trả null. Chỗ gọi chỉ là nơi *phát hiện*. Hỏi trước: khách không có địa chỉ có hợp lệ không? Không hợp lệ thì chặn trong constructor của `Customer`. Hợp lệ thì kiểu trả về nên nói rõ điều đó, ví dụ `Optional<Address>`.

Sai phổ biến: thêm `if (address != null)` ở chỗ gọi rồi thôi. Lỗi chuyển thành một ô trống trên màn hình, khó tìm hơn.
</details>

### E3
<details><summary>Xem đáp án</summary>

`Order`: có ít nhất một dòng, mọi số lượng > 0. `DateRange`: `from` không sau `to`. `Email`: có đúng dạng tối thiểu; kiểm một lần khi tạo, sau đó mọi nơi nhận `Email` khỏi kiểm lại.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) có một. (b) là một, nhưng người ta được thăng chức: vai trò nên là trường. (c) có một. (d) về toán là "là một", nhưng trong code thì hỏng: ai đó đặt rộng 5, cao 3 trên một hình chữ nhật và mong diện tích 15, hình vuông cho ra 9. Con không thay được cha ở mọi chỗ thì không kế thừa.
</details>

### E5
<details><summary>Xem đáp án</summary>

[Bank.java](./lab/solutions/Bank.java). Để ý `withdraw` kiểm *trước khi* đổi gì: bị từ chối thì object còn nguyên.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
record CappedFee(FeePolicy inner, long maximum) implements FeePolicy {
    public long feeFor(long amount) {
        return Math.min(maximum, inner.feeFor(amount));
    }
}
```
Dùng: `new CappedFee(new PercentFee(), 50_000)`. Chứa một chính sách khác rồi thêm hành vi gọi là *decorator*.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
record DateRange(LocalDate from, LocalDate to) {
    DateRange {
        if (to.isBefore(from)) throw new IllegalArgumentException("to trước from");
    }
    boolean contains(LocalDate day) { return !day.isBefore(from) && !day.isAfter(to); }
    boolean overlaps(DateRange other) { return !to.isBefore(other.from) && !other.to.isBefore(from); }
}
```
Sai phổ biến: liệt kê bốn kiểu giao nhau và quên kiểu "nằm trọn bên trong".
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** `total` là static, dùng chung. Người thứ hai đặt nó về 0 khi người thứ nhất đang cộng: cả hai có thể nhận số sai. Không tái hiện được khi thử một mình.

**2.** `null` thì NullPointerException. `"vip"` thì không giảm, không báo gì: tệ hơn.

**3.**
```java
enum CustomerType {
    REGULAR(0), VIP(10), STAFF(30);
    private final int discountPercent;
    CustomerType(int discountPercent) { this.discountPercent = discountPercent; }
    long apply(long total) { return total - total * discountPercent / 100; }
}

long calculate(List<Item> items, CustomerType type) {
    long total = 0;
    for (Item item : items) total += item.price() * item.quantity();
    return type.apply(total);
}
```
Thêm MEMBER: một dòng `MEMBER(5)`. Enum hợp vì các loại chỉ khác nhau ở *con số*. Nếu mỗi loại có cách tính khác hẳn thì dùng interface.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Class là bản vẽ, object là vật cụ thể có dữ liệu riêng. `new` cấp bộ nhớ, chạy constructor, trả về tham chiếu.
2. Có, vì gán chỉ chép tham chiếu; `a` và `b` trỏ cùng một object.
3. Điều luôn đúng về object, ví dụ số dư không âm. `private` giới hạn số nơi có thể phá nó xuống còn các phương thức trong class.
4. Với `if`: tìm và sửa mọi chuỗi if. Với interface: thêm một class, code gọi không đổi.
5. Kế thừa khi con dùng được ở mọi chỗ dùng cha. Chỉ muốn dùng lại hoặc thay đổi hành vi thì chứa.
</details>
