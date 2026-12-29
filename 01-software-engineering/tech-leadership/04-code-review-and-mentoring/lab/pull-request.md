# PR #482 — Thêm hủy đơn hàng

> Code cố tình có lỗi, dùng cho lab LEAD-04.

**Tác giả:** Minh (vào nghề 5 tháng) · **Mô tả:** "Thêm API hủy đơn, hoàn kho và hoàn tiền. Đã test tay, chạy ngon."

`V57__order_cancel.sql`
```sql
ALTER TABLE orders ADD COLUMN cancel_reason text NOT NULL;
CREATE INDEX idx_orders_status ON orders (status);
```

`OrderController.java`
```java
@PostMapping("/orders/{id}/cancel")
public Order cancel(@PathVariable long id, @RequestParam String reason) {
    return orderService.cancel(id, reason);
}
```

`OrderService.java`
```java
@Transactional
public Order cancel(long id, String reason) {
    Order order = orderRepository.findById(id).get();
    if (order.getStatus() == Status.PAID) {
        paymentClient.refund(order.getPaymentId(), order.getTotal());
        for (OrderLine line : order.getLines()) {
            Product p = productRepository.findById(line.getProductId()).get();
            p.setStock(p.getStock() + line.getQuantity());
            productRepository.save(p);
        }
        order.setStatus(Status.CANCELLED);
        order.setCancelReason(reason);
        log.info("Cancelled order " + order);
    }
    return orderRepository.save(order);
}
```

`OrderServiceTest.java`
```java
@Test
void testCancel() {
    when(orderRepository.findById(1L)).thenReturn(Optional.of(paidOrder()));
    orderService.cancel(1L, "đổi ý");
    verify(paymentClient).refund(any(), any());
}
```

**Thông tin thêm:** bảng `orders` có 70 triệu dòng. Production chạy 4 bản, deploy lần lượt. `Order.toString()` in cả địa chỉ và số điện thoại.
