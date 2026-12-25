# ARCH-11 · Lab — Modular monolith có người gác cổng

> **Mục tiêu:** dựng ba module, để Spring Modulith bắt lỗi khi bạn phá ranh giới, và thấy sự kiện không mất khi listener lỗi.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Phiên bản dưới đây là gợi ý; hãy đối chiếu bảng tương thích trong tài liệu Spring Modulith.

## 1. Tạo dự án
start.spring.io → Java 21, Spring Boot 3.5.x, dependency: *Spring Modulith*, *Spring Data JPA*, *H2*. Nếu tự thêm bằng tay: BOM `org.springframework.modulith:spring-modulith-bom` (dòng 1.4.x cho Boot 3.5), `spring-modulith-starter-core`, `spring-modulith-starter-jpa`, và `spring-modulith-starter-test` (scope test).

## 2. Cấu trúc
```text
com.shop
├── ShopApplication
├── order/            OrderPaid (sự kiện), OrderManagement (API)
│   └── internal/     Order, OrderRepository
├── inventory/        Inventory (API)
│   └── internal/
└── shipping/
    └── internal/     ScheduleShipment (listener)
```

## 3. Các bước
1. Viết `ModularityTest` ở README §4.2. Chạy: phải xanh. In `ApplicationModules.of(ShopApplication.class)` ra màn hình và đọc danh sách module.
2. **Dự đoán** thông báo, rồi lần lượt phá:
   - `shipping` import `order.internal.Order`.
   - `order` gọi `shipping`, trong khi `shipping` đang nghe sự kiện của `order`.
3. Sửa lại cho xanh.
4. **Sự kiện không mất:** cho `ScheduleShipment.on` ném lỗi. Xác nhận thanh toán, rồi xem bảng `event_publication`: dòng tương ứng có `completion_date` không? Đơn có vẫn `PAID` không?
5. Sửa listener, bật `spring.modulith.events.republish-outstanding-events-on-restart=true` (tên thuộc tính có thể khác theo phiên bản, hãy tra tài liệu), khởi động lại với DB dạng file. Sự kiện có được xử lý không?
6. Sinh sơ đồ: `new Documenter(modules).writeDocumentation()` rồi mở `target/spring-modulith-docs`.

## 4. Ghi lại
| Hành động | Dự đoán | Thực tế |
| :--- | :--- | :--- |
| import `internal` của module khác | | |
| tạo vòng phụ thuộc | | |
| listener ném lỗi: trạng thái đơn | | |
| listener ném lỗi: `event_publication` | | |
| sau khi restart | | |

## 5. Suy ngẫm
- Listener chạy lại sau restart: nó có thể chạy *hai lần* không? Điều đó đòi hỏi gì ở `schedule()`? (Trả lời ở [DIST-10](../../../distributed-systems/10-delivery-semantics/README.md).)
- Muốn tách `shipping` thành service riêng, những gì phải đổi? Những gì giữ nguyên?

## 6. Khi gặp lỗi
- Test xanh dù đã phá ranh giới: class bị truy cập có nằm trong package *con* của module không? Kiểu ở package gốc là công khai.
- Listener không chạy: `@ApplicationModuleListener` chạy sau commit; việc phát sự kiện phải nằm trong transaction.
- Bảng `event_publication` không tồn tại: xem thuộc tính khởi tạo schema của Modulith, hoặc để JPA tạo bảng.
