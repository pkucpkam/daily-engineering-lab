# ARCH-10 · Đáp án — Layered, Hexagonal, Clean Architecture

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

1. Ổn: `java.time` là thư viện chuẩn, ổn định. 2. Vi phạm theo nghĩa chặt; nhiều đội chấp nhận có chủ đích để khỏi mapping, miễn là ghi lại quyết định. 3. **Vi phạm rõ:** application phải biết `Orders`, không biết cài đặt. 4. Ổn: hướng vào trong. 5. **Vi phạm:** port lộ Spring Data. 6. Rò rỉ nhỏ, thường chấp nhận (README §3.5).

Khác nhau giữa 3 và 6: (3) làm mất khả năng thay và test; (6) chỉ thêm một annotation, bỏ qua nó thì class vẫn là Java thuần và test vẫn chạy.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) domain (b) adapter web (c) application (d) adapter DB (e) domain, vì làm tròn thuế là quy định pháp lý, không phải chuyện hiển thị (f) adapter web (g) application quyết định *khi nào*, adapter email làm *thế nào*, và chạy sau commit.
</details>

### E3
<details><summary>Xem đáp án</summary>

1. **Sai.** Nghiệp vụ ít phải sửa hơn, nhưng transaction nhiều bảng, ràng buộc duy nhất và hiệu năng thay đổi; use case dựa vào chúng.
2. **Sai.** Port nằm ở ranh giới của lõi và diễn đạt nhu cầu của lõi. Interface để tách nội bộ thì không phải.
3. **Sai.** Nên ném, miễn là exception *nghiệp vụ*, không phải HTTP hay SQL.
4. **Sai.** Nếu quy tắc nằm trong class riêng, hoặc repository là interface, vẫn test được. Hexagonal biến điều đó thành mặc định thay vì phụ thuộc kỷ luật.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Layered: không có quy tắc, ít đổi. (b) Hexagonal: quy tắc phức tạp, đổi thường xuyên, sai là mất tiền, cần test dày. (c) Layered, thậm chí query thẳng ra DTO: không có hành vi để bảo vệ. (d) Hexagonal: ba cổng vào cho cùng nghiệp vụ. (e) Script đơn giản: bỏ sau khi chạy.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lời giải ở README §4.2; hai bản đầy đủ trong [lab](./lab/README.md). `tổng > 2 triệu` nghĩa là đúng 2 triệu **không** được giảm. Câu chữ "đơn trên 2 triệu" khớp, nhưng đây đúng là chỗ phải hỏi lại nghiệp vụ và ghi câu trả lời vào tên test: `vipAtExactThresholdGetsNoDiscount`.

**Sai phổ biến:** đặt `DiscountPolicy` thành `@Component` đọc ngưỡng bằng `@Value`. Lõi lại cần Spring. Để phần cấu hình đọc giá trị rồi `new DiscountPolicy(...)`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Bản HashMap ngây thơ giữ *tham chiếu*: sửa object sau khi lưu là sửa luôn bản "trong kho". DB thật không như vậy. Test xanh nhờ quên gọi `save()`, production mất dữ liệu. Sửa: lưu bản sao (domain bất biến thì không cần), hoặc lưu dạng đã serialize.
```java
abstract class OrdersContract {
    protected abstract Orders create();
    @Test void unsavedChangesAreNotVisible() {
        Orders orders = create();
        Order order = anOrder(); orders.save(order);
        order.cancel();
        assertThat(orders.byId(order.id()).orElseThrow().status()).isEqualTo(AWAITING_PAYMENT);
    }
}
```
Lưu ý với JPA: entity đang được quản lý trong cùng persistence context **sẽ** tự ghi thay đổi. Contract test làm lộ khác biệt này sớm.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
noClasses().that().resideInAPackage("..adapter.web..").should().dependOnClassesThat().resideInAPackage("..adapter.postgres..");
slices().matching("..order.(*)..").should().beFreeOfCycles();
```
Áp vào codebase cũ đầy vi phạm: dùng `FreezingArchRule.freeze(rule)` để ghi nhận vi phạm hiện có và chỉ chặn vi phạm *mới*.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Cách áp dụng. Kiến trúc nhằm bảo vệ nghiệp vụ được áp cho nơi không có nghiệp vụ (34 API), còn nơi có nghiệp vụ (4 API) lại nhiều bug vì test chỉ kiểm tra mapping. Chi phí trả ở chỗ này, lợi ích nằm ở chỗ khác.

**2.** 34 CRUD → layered mỏng: controller → repository/DTO, bỏ interface một cài đặt, test bằng integration test. 4 API giá/khuyến mãi → giữ hexagonal, chuyển quy tắc vào domain, bỏ test mock mapping, viết test theo bảng quyết định. Tiêu chí chuyển một CRUD sang hexagonal: có ≥ 3 quy tắc phụ thuộc trạng thái, hoặc có cổng vào thứ hai.

**3.** Không có dự án "dọn kiến trúc". Mỗi lần động vào một CRUD thì gộp nó lại trong cùng PR. Hai tuần đầu tập trung cho 4 API tính giá: characterization test trước, rồi mới sửa. ArchUnit chỉ áp cho package tính giá.

**4.** ADR gồm: bối cảnh (số liệu ở đề), quyết định (hai kiểu trong một codebase, tiêu chí), hệ quả (người mới phải biết hai kiểu; đổi lại số file mỗi thay đổi giảm). **Đo sau 2 tháng:** số file trung bình mỗi thay đổi CRUD (9 → ≤ 4), bug tính giá mỗi tháng, thời gian từ mở tới merge PR.

**Sai phổ biến:** chọn một trong hai thái cực. "Bỏ hết" sẽ khiến 4 API tính giá tệ hơn nữa.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Đảo phụ thuộc trong source code (ai import ai). Lúc chạy lõi vẫn gọi tới DB, qua interface.
2. Vì ai sở hữu interface thì người đó quyết định khi nào nó đổi. Nằm ở adapter thì lõi phải import adapter.
3. In-memory là cài đặt thật, test nói về kết quả; mock kiểm tra lời gọi. Rủi ro: dễ dãi hơn bản thật → contract test.
4. Tùy hệ thống; lập luận phải dựa trên lượng quy tắc, tần suất đổi, số cổng vào.
5. Trên use case: đó là đơn vị công việc nghiệp vụ. Không ở domain, không ở repository (quá nhỏ), không ở controller (quá rộng).
</details>
