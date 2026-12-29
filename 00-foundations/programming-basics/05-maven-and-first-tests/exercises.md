# BASE-05 · Bài tập — Maven và bài test đầu tiên

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Nằm ở đâu?
Đặt vào đúng thư mục: class tính thuế, test của nó, file `schema.sql` mà ứng dụng cần, file `.class` đã biên dịch.

### E2. Đọc kết quả
`Tests run: 12, Failures: 1, Errors: 2, Skipped: 1`. Bao nhiêu test xanh? `Failures` khác `Errors` thế nào? Có file `.jar` không?

### E3. Chọn ranh giới
Luật: mật khẩu dài 8–64 ký tự. Viết các độ dài cần thử.

### E4. Test này sai gì?
```java
@Test void discountTest() {
    Cart cart = SharedData.cart;             // test trước đã thêm hàng
    assertTrue(cart.discount() > 0);
}
```

## 🟡 L2 — Apply

### E5. Phá có chủ đích
Làm [lab/](./lab/README.md), bước 2.
- [ ] Bảng: năm cách phá, test nào bắt được.
- [ ] Tìm một cách phá mà **không** test nào bắt, rồi viết test cho nó.

<details><summary>💡 Hint</summary>Thử cho cân nặng thật lớn, hoặc tổng tiền bằng 0.</details>

### E6. Test một class cũ
Viết test cho `Bank.Account` của [BASE-02](../02-classes-and-objects/README.md).
- [ ] Có: nạp, rút, rút đúng bằng số dư, rút quá, số âm.
- [ ] Sau lần rút bị từ chối, số dư không đổi.

<details><summary>💡 Hint</summary>`assertThatThrownBy(() -> account.withdraw(999)).isInstanceOf(IllegalStateException.class)`.</details>

### E7. Test trước
Viết test **trước**, rồi mới viết hàm: đổi điểm 0–100 thành A (≥ 85), B (≥ 70), C (≥ 50), F. Ngoài 0–100 thì từ chối.
- [ ] Có ít nhất một lần chạy đỏ trước khi viết code.
- [ ] Không quá một `@ParameterizedTest` cho phần hợp lệ.

<details><summary>💡 Hint</summary>Bảng ranh giới: 0, 49, 50, 69, 70, 84, 85, 100.</details>

## 🔴 L3 — Deep

### E8. Xanh mà sai
Đội có 94% độ phủ. Tuần trước khách bị tính phí giao hàng 5 lần cho đơn nhiều kiện. Test hiện có:
```java
@Test void feeForManyParcels() {
    Order order = new Order(List.of(parcel(1), parcel(1)));
    long fee = service.fee(order);
    assertNotNull(fee);
}
```
1. Vì sao test này không bao giờ đỏ được, kể cả khi `fee` trả về số ngẫu nhiên?
2. Độ phủ của dòng code có bug là bao nhiêu? Con số 94% nói lên điều gì?
3. Viết lại test. Cần hỏi nghiệp vụ câu gì trước khi viết con số mong đợi?
4. Đề xuất một việc rẻ để tìm các test tương tự trong 800 test.
- [ ] Câu 4 không phải "đọc lại hết".

## 🏆 Challenge
Thử [PIT](https://pitest.org/) trên lab: nó tự phá code và đếm số lần test bắt được. So kết quả với bảng của bạn ở E5.

---
➡️ Đáp án: [solutions.md](./solutions.md)
