# ARCH-10 · Lab — Một use case, hai kiến trúc

> **Mục tiêu:** viết cùng nghiệp vụ đặt đơn theo hai cách, rồi *so bằng số*: số file, thời gian test, số chỗ phải sửa khi yêu cầu đổi.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Lab thiên về tự viết; dưới đây là khung và kịch bản.

## 1. Nghiệp vụ
- Khách VIP có đơn *trên* 2.000.000đ được giảm 5%.
- Không đặt được đơn rỗng.
- Đơn mới ở trạng thái `AWAITING_PAYMENT`.
- Đơn đã giao (`SHIPPED`) không hủy được; hủy đơn đã trả tiền sinh ra khoản hoàn.

## 2. Phần A — Layered
Dự án Spring Boot 3 (web, jdbc, H2 hoặc PostgreSQL). Viết `OrderController`, `OrderService`, `OrderRepository` (JdbcTemplate), quy tắc nằm trong service. Viết test bằng `@SpringBootTest`.

## 3. Phần B — Hexagonal, Java thuần trước
Không thêm Spring cho tới khi mọi test domain và application xanh.

```java
// domain/Money.java
public record Money(long amount) {
    public Money { if (amount < 0) throw new IllegalArgumentException("Số tiền âm: " + amount); }
    public boolean isGreaterThan(Money other) { return amount > other.amount; }
    public Money minusPercent(int percent)    { return new Money(amount - amount * percent / 100); }
}

// domain/Order.java
public final class Order {
    private final String id;
    private final String customerId;
    private final Money payable;
    private OrderStatus status;

    private Order(String id, String customerId, Money payable, OrderStatus status) {
        this.id = id; this.customerId = customerId; this.payable = payable; this.status = status;
    }
    public static Order awaitingPayment(String id, String customerId, Money payable) {
        return new Order(id, customerId, payable, OrderStatus.AWAITING_PAYMENT);
    }
    // TODO: markPaid(), ship(), cancel() trả Optional<Refund>. Không có setter.
}

// domain/Orders.java — port ra
public interface Orders { void save(Order order); Optional<Order> byId(String id); }
```
Thứ tự gợi ý: test `DiscountPolicy` → code → test `Order.cancel` → code → `InMemoryOrders` → test `PlaceOrder` → code → cuối cùng mới tới controller và adapter JDBC.

## 4. Phần C — Thử thách thay đổi
Áp ba yêu cầu mới cho **cả hai bản**, ghi số file phải sửa và thời gian:
1. Khách GOLD giảm 3% với đơn trên 3 triệu.
2. Nhận đơn từ file CSV.
3. Thêm trường `note` tùy ý cho đơn, không có quy tắc gì.

**Dự đoán trước:** bản nào thắng ở từng yêu cầu?

## 5. Kết quả của bạn
| | Layered | Hexagonal |
| :--- | ---: | ---: |
| Số file ban đầu | | |
| Thời gian chạy test quy tắc | | |
| File sửa cho yêu cầu 1 | | |
| File sửa cho yêu cầu 2 | | |
| File sửa cho yêu cầu 3 | | |

**Kỳ vọng:** hexagonal thắng ở 1 và 2, **thua** ở 3. Nếu bạn thấy hexagonal thắng cả ba, xem lại xem đã đếm mapping chưa.

## 6. Khi gặp lỗi
- `@SpringBootTest` không tìm thấy bean `PlaceOrder`: lõi không có `@Component`, bạn phải khai báo `@Bean` trong lớp cấu hình. Đó là điểm nối duy nhất giữa Spring và lõi.
- H2 không hiểu cú pháp PostgreSQL: xem [CQ-08](../../../code-quality/08-testcontainers/README.md) về lý do nên test với DB thật.
