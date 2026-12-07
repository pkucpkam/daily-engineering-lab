# Đối soát sau flash sale "IPHONE-17-256" — 06/12 10:00 (đội vận hành kho)

> Số liệu khớp lab tái hiện (`lab/`, chế độ mặc định của v2.3).

| Hạng mục | Giá trị |
| :--- | ---: |
| Tồn kho mở bán (`product.stock` lúc 09:59:59) | 50 |
| Số đơn `sale_order` tạo thành công (10:00:00–10:00:01) | **100** |
| `product.stock` sau sale | **47** |
| Tồn kho kỳ vọng = 50 − 100 | −50 |
| Hàng thật trong kho | 50 |
| Khách nhận email "Đặt hàng thành công" | 100 |
| Khách nhận "Hết hàng" | 0 |

**Truy vấn của đội data** (`sale_order.stock_seen` = giá trị tồn kho app đọc được khi xử lý đơn):

```text
 stock_seen | orders | buyers (rút gọn)
------------+--------+------------------------------------------
         50 |      6 | {3,26,27,56,58,59}
         49 |     27 | {11,12,14,15,16,18,20,24,29,35,...}
         48 |     40 | {1,2,4,5,6,7,8,9,10,13,...}
         47 |     27 | {17,38,41,57,60,61,62,64,65,66,...}
```

**Log ứng dụng:** không có exception, không có lỗi DB, mọi request trả `201 Created`, p99 `340ms`.

**Code liên quan** — `ProductService.buy()` (v2.3, Spring `@Transactional`, isolation mặc định của PostgreSQL):
```java
Product p = productRepo.findBySku(sku);           // SELECT stock FROM product WHERE sku = ?
if (p.getStock() <= 0) throw new SoldOutException();
promotionClient.validate(buyer, sku);              // ~3ms
p.setStock(p.getStock() - 1);                      // UPDATE product SET stock = ? WHERE sku = ?
orderRepo.save(new SaleOrder(sku, buyer, ...));
```

**Ghi chú QA:** test tích hợp `buy()` đều PASS (chạy tuần tự từng request).
