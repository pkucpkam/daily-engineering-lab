# BASE-03 · Bài tập — Collections và Stream: List, Set, Map

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Chọn collection
(a) Lịch sử giao dịch theo thời gian. (b) Các email đã gửi, để không gửi lại. (c) Tồn kho theo mã hàng. (d) Bảng điểm cần in theo tên ABC. (e) 10 sản phẩm xem gần đây, không trùng, mới nhất trước.

### E2. Đoán kết quả
```java
Map<String, Integer> m = new HashMap<>();
m.put("a", 1); m.put("a", 2); m.merge("a", 3, Integer::sum); m.merge("b", 3, Integer::sum);
```
`m.get("a")`, `m.get("b")`, `m.get("c")`, `m.size()`?

### E3. Tìm lỗi
`List<String> l = List.of("x"); l.add("y");` và `int stock = stocks.get("SKU-404");`. Mỗi dòng ném lỗi gì?

### E4. Điền chỗ trống
Viết stream lấy tên các khách ở Huế, viết hoa, không trùng, xếp ABC.

## 🟡 L2 — Apply

### E5. Hoàn thành lab
- [ ] `start/OrderStats.java` in `6/6`; `bigOrders` viết bằng stream.

<details><summary>💡 Hint</summary>Bí ở stream thì viết bằng vòng lặp trước, rồi đổi từng phần.</details>

### E6. Đếm từ
Đọc một đoạn văn, in 5 từ xuất hiện nhiều nhất, không phân biệt hoa thường.
- [ ] Hai từ cùng số lần thì xếp ABC, chạy lại luôn ra cùng thứ tự.

<details><summary>💡 Hint</summary>`text.toLowerCase().split("\\W+")` hỏng với tiếng Việt có dấu; thử `split("[^\\p{L}]+")`.</details>

### E7. Nối hai danh sách
Có `List<Order>` và `List<Customer>`. In mỗi đơn kèm tên khách.
- [ ] Không có vòng lặp lồng nhau.
- [ ] Đơn có mã khách không tồn tại thì in "(không rõ)" thay vì lỗi.

<details><summary>💡 Hint</summary>Dựng `Map<Integer, Customer>` trước.</details>

## 🔴 L3 — Deep

### E8. Giỏ hàng biến mất
```java
class CartKey {
    String userId; String device;
    CartKey(String u, String d) { userId = u; device = d; }
    @Override public boolean equals(Object o) {
        return o instanceof CartKey k && k.userId.equals(userId) && k.device.equals(device);
    }
}
Map<CartKey, Cart> carts = new HashMap<>();
```
Khách thêm hàng, tải lại trang thì giỏ trống. `carts.size()` tăng mãi, vài ngày sau hết bộ nhớ.
1. Giải thích cả hai triệu chứng bằng một nguyên nhân.
2. Vì sao test `assertEquals(new CartKey("a","b"), new CartKey("a","b"))` vẫn xanh?
3. Sửa bằng ít chữ nhất. Viết test bắt được lỗi này.
- [ ] Test của bạn đỏ với bản cũ, xanh với bản mới.

## 🏆 Challenge
Tự viết `SimpleMap<K, V>` với một mảng 16 ngăn, mỗi ngăn một danh sách. Có `put`, `get`. Rồi đọc [DSA-02](../../dsa/02-hash-map-internals/README.md) và so.

---
➡️ Đáp án: [solutions.md](./solutions.md)
