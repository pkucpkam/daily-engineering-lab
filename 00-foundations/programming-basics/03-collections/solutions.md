# BASE-03 · Đáp án — Collections và Stream: List, Set, Map

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) `List`. (b) `Set`. (c) `Map<String, Integer>`. (d) `TreeMap`, hoặc `HashMap` rồi sắp khi in. (e) `LinkedHashSet` (xóa rồi thêm lại để lên mới nhất), hoặc `ArrayList` ngắn: 10 phần tử thì `contains` tuần tự không đáng lo.
</details>

### E2
<details><summary>Xem đáp án</summary>

`5`, `3`, `null`, `2`. `put` lần hai ghi đè thành 2, `merge` cộng 3.
</details>

### E3
<details><summary>Xem đáp án</summary>

`UnsupportedOperationException`. `NullPointerException`: `get` trả `null` kiểu `Integer`, Java phải đổi nó thành `int`.
</details>

### E4
<details><summary>Xem đáp án</summary>

```java
customers.stream().filter(c -> "Huế".equals(c.city())).map(c -> c.name().toUpperCase()).distinct().sorted().toList();
```
Viết `"Huế".equals(…)` để không lỗi khi `city` là null.
</details>

### E5
<details><summary>Xem đáp án</summary>

[OrderStats.java](./lab/solutions/OrderStats.java). Sai phổ biến ở sắp xếp: `(a, b) -> (int) (b.total() - a.total())` tràn số khi chênh lệch lớn. Dùng `Long.compare`.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
Map<String, Integer> counts = new HashMap<>();
for (String word : text.toLowerCase().split("[^\\p{L}]+")) {
    if (!word.isEmpty()) counts.merge(word, 1, Integer::sum);
}
counts.entrySet().stream()
        .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
        .limit(5).forEach(e -> System.out.println(e.getKey() + " " + e.getValue()));
```
Không có `thenComparing` thì thứ tự của các từ bằng nhau phụ thuộc `HashMap`.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
Map<Integer, String> names = new HashMap<>();
for (Customer c : customers) names.put(c.id(), c.name());
for (Order o : orders) System.out.println(o.id() + " " + names.getOrDefault(o.customerId(), "(không rõ)"));
```
Đây là *hash join*, đúng thứ DB làm khi bạn viết `JOIN`.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Có `equals` nhưng không có `hashCode`. Mỗi `new CartKey(…)` có hash riêng nên rơi vào ngăn khác: `get` không tìm thấy (giỏ trống), `put` lần sau thêm một mục mới thay vì ghi đè (bộ nhớ phình).

**2.** Test chỉ gọi `equals`, và `equals` đúng. Lỗi nằm ở giao kèo giữa hai hàm, chỉ lộ khi dùng trong `HashMap`.

**3.** `record CartKey(String userId, String device) {}`. Test:
```java
Map<CartKey, String> map = new HashMap<>();
map.put(new CartKey("a", "b"), "giỏ");
assertEquals("giỏ", map.get(new CartKey("a", "b")));
```
Ngoài ra map này vẫn giữ giỏ hàng mãi: cần giới hạn hoặc thời hạn, và không nên nằm trong bộ nhớ của một máy.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. `List`: thứ tự, cho trùng (lịch sử). `Set`: có hay chưa (email đã gửi). `Map`: tra theo khóa (tồn kho theo mã).
2. `HashSet` tính hash để tới thẳng ngăn chứa; `ArrayList` phải xem từng phần tử.
3. Hai object bằng nhau nằm ở hai ngăn khác nhau: tập có phần tử trùng và tìm không ra.
4. Bộ duyệt phát hiện danh sách bị đổi và ném `ConcurrentModificationException`. Dùng `removeIf` hoặc tạo danh sách mới.
5. Khi gặp bước kết thúc như `toList`. Không sửa danh sách gốc.
</details>
