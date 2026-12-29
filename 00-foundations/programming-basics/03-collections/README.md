---
id: BASE-03
title: "Collections và Stream: List, Set, Map"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-02]
related_lessons: [BASE-02, DSA-01, DSA-02, JVM-01, JVM-02]
related_existing: []
last_updated: 2026-12-29
---

# BASE-03 · Collections và Stream: List, Set, Map

> **TL;DR** — Chọn đúng collection thì phần lớn thuật toán đã xong.
> - Cần thứ tự: `List`. Cần không trùng: `Set`. Cần tra theo khóa: `Map`.
> - Mặc định: `ArrayList`, `HashSet`, `HashMap`. Có lý do mới đổi.
> - Tìm trong `HashSet` không chậm đi khi dữ liệu lớn lên; tìm trong `ArrayList` thì có.
> - Object làm khóa phải có `equals` và `hashCode`. `record` cho sẵn cả hai.
> - Không sửa một collection trong lúc đang duyệt nó.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-02](../02-classes-and-objects/README.md) |

**Phạm vi bắt buộc**
- List, Set, Map và cách chọn
- generics ở mức dùng được
- equals và hashCode
- lambda và stream cơ bản

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào dùng List, Set, Map? → §3.1
- Vì sao hai object giống hệt nhau vẫn nằm cạnh nhau trong HashSet? → §3.3
- Vì sao xóa phần tử trong vòng for lại lỗi? → §3.4
- Stream khác vòng lặp ở đâu? → §3.5

**Ý tưởng lab / demo**
- Thống kê đơn hàng bằng Set, Map, stream; đo `contains` trên danh sách và trên tập

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.2 | E1, E2; `Surprises.java` | chọn được collection cho ba đề bài lạ |
| 2 (75') | §3.3–§3.5 | [lab/](./lab/README.md) | `6/6` |
| 3 (90') | §4–§8 | E5–E8 | viết được cùng một việc bằng vòng lặp và bằng stream |

**Hướng tiếp cận:** trước khi gõ, nói thành lời: "tôi có một đống X, tôi muốn hỏi nó câu gì?". Câu hỏi quyết định collection.

## 1. Vấn đề: tại sao phải biết cái này?

Có 100.000 mã khách hàng và 5.000 mã cần kiểm. Trên máy soạn bài, hỏi `contains` 5.000 lần trong `ArrayList` mất **208 ms**, trong `HashSet` chưa tới **1 ms**. Cùng một dòng code, chỉ khác chỗ khai báo. Với 10 triệu mã thì chênh lệch là giữa "xong ngay" và "treo máy".

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** `List` là hàng người xếp hàng: có thứ nhất, thứ hai, trùng tên cũng được. `Set` là danh sách khách mời: có tên hay không, không ai ghi hai lần. `Map` là danh bạ: tra tên ra số.

```mermaid
flowchart TB
    Q{"Tôi cần gì?"} -->|"tra theo khóa"| M["Map → HashMap"]
    Q -->|"có hay chưa, không trùng"| S["Set → HashSet"]
    Q -->|"thứ tự, cho phép trùng"| L["List → ArrayList"]
    M -->|"cần khóa sắp xếp"| TM["TreeMap"]
    M -->|"giữ thứ tự thêm vào"| LM["LinkedHashMap"]
    S -->|"cần sắp xếp"| TS["TreeSet"]
```

**Chỗ ẩn dụ không còn đúng:** danh bạ thật xếp theo ABC. `HashMap` **không có thứ tự nào** mà bạn được phép dựa vào.

## 3. Cơ chế bên trong

### 3.1 Ba loại và cách dùng
```java
List<String> names = new ArrayList<>();
names.add("An"); names.get(0); names.size();

Set<String> cities = new HashSet<>();
cities.add("Hà Nội"); cities.add("Hà Nội");      // vẫn một phần tử

Map<String, Long> totals = new HashMap<>();
totals.put("Hà Nội", 300_000L);
totals.get("Huế");                               // null, không phải 0
totals.getOrDefault("Huế", 0L);
totals.merge("Hà Nội", 200_000L, Long::sum);     // chưa có thì đặt, có rồi thì cộng
```
`merge` là cách ngắn nhất để cộng dồn theo nhóm, việc bạn sẽ làm hằng tuần.

`<String>` là **generics**: nói cho trình biên dịch biết bên trong chứa gì, để nó bắt lỗi giúp. Chỉ dùng được kiểu object, nên viết `List<Integer>`, không phải `List<int>`; Java tự đổi qua lại.

`List.of(…)` tạo danh sách **không sửa được**; gọi `add` sẽ ném `UnsupportedOperationException`. Cần sửa thì `new ArrayList<>(List.of(…))`.

### 3.2 Vì sao nhanh, vì sao chậm
| Việc | `ArrayList` | `LinkedList` | `HashSet` / `HashMap` | `TreeMap` |
| :--- | :--- | :--- | :--- | :--- |
| Lấy phần tử thứ i | ngay | phải đi từng bước | không có | không có |
| `contains` | xem từng cái | xem từng cái | ngay (trung bình) | cỡ 20 bước cho 1 triệu |
| Thêm cuối | ngay (đa số lần) | ngay | ngay | cỡ 20 bước |

`HashSet` tính một con số từ nội dung (*hash*) để biết phần tử nằm ở ngăn nào, rồi chỉ mở đúng ngăn đó. Cách nó hoạt động bên trong: [DSA-02](../../dsa/02-hash-map-internals/README.md).

`LinkedList` gần như không bao giờ là lựa chọn đúng: lấy phần tử giữa 5.000 lần mất 368 ms, `ArrayList` chưa tới 1 ms.

### 3.3 `equals` và `hashCode`
Trong lab: hai điểm cùng `x = 1` cho vào `HashSet`. Class thường: **2 phần tử**. `record`: **1 phần tử**.

`HashSet` tìm ngăn bằng `hashCode`, rồi so trong ngăn bằng `equals`. Bản mặc định của cả hai dựa trên *chính object đó*, không dựa trên nội dung. Vì vậy:
- Viết lại `equals` thì **phải** viết lại `hashCode`. Hai object bằng nhau phải có cùng hash, nếu không chúng nằm ở hai ngăn và không bao giờ gặp nhau.
- Đừng sửa object đang làm khóa. Hash đổi, nó vẫn nằm ở ngăn cũ: `contains` trả false với chính nó.
- Dùng `record` làm khóa thì khỏi lo cả hai.

### 3.4 Đừng sửa khi đang duyệt
```java
for (Integer n : numbers) {
    if (n % 2 == 0) numbers.remove(n);        // ConcurrentModificationException
}
```
Bộ duyệt nhận ra danh sách đã đổi và dừng lại, thay vì âm thầm bỏ sót. Dùng `numbers.removeIf(n -> n % 2 == 0)`, hoặc tạo danh sách mới.

Một bẫy khác trong lab: `remove(1)` trên `[10, 20, 30]` xóa phần tử **ở vị trí 1**, ra `[10, 30]`. Muốn xóa *giá trị* thì `remove(Integer.valueOf(20))`.

### 3.5 Lambda và stream
Lambda là một hàm viết tại chỗ: `order -> order.total() >= 200_000`. Stream nối các bước xử lý:
```java
List<Integer> ids = orders.stream()
        .filter(order -> order.total() >= 200_000)                 // giữ lại
        .sorted((a, b) -> Long.compare(b.total(), a.total()))      // lớn trước
        .map(Order::id)                                            // đổi thành thứ khác
        .toList();                                                 // tới đây mới chạy
```
Vòng lặp nói *làm từng bước thế nào*; stream nói *muốn kết quả gì*. Stream không sửa danh sách gốc. Nó chỉ chạy khi gặp bước cuối (`toList`, `count`, `forEach`…), và chỉ dùng được một lần.

Gom nhóm:
```java
Map<String, Long> byCity = orders.stream()
        .collect(Collectors.groupingBy(Order::city, Collectors.summingLong(Order::total)));
```

## 4. Code minh họa

### 4.1 Sai
```java
List<String> seen = new ArrayList<>();
for (String code : codes) {                 // 100.000 mã
    if (!seen.contains(code)) seen.add(code);   // mỗi lần xem lại từ đầu: ~5 tỉ phép so
}
```

### 4.2 Đúng
```java
Set<String> unique = new LinkedHashSet<>(codes);     // giữ thứ tự xuất hiện
```

### 4.3 Legacy corner
Java 7 không có stream, `List.of`, `merge`, `getOrDefault`. Vòng `for` và `if (map.containsKey(k))` làm được hết. Code trước Java 5 có `List` không ghi kiểu: thêm generics vào là cách tìm bug rẻ nhất.

## 5. Quan sát & đo đạc

- Vòng lặp lồng nhau trên hai danh sách lớn: nghi ngay. Thường thay vòng trong bằng một `Map` hoặc `Set`.
- `map.get(…)` trả `null` rồi gán vào `long`: `NullPointerException` ở dòng trông vô hại.
- Kết quả in ra đổi thứ tự giữa các máy: code đang dựa vào thứ tự của `HashMap`.

## 6. Trade-offs & khi nào KHÔNG dùng

| Dùng | Khi | Đổi lại |
| :--- | :--- | :--- |
| Stream | lọc, đổi, gom nhóm | khó debug từng bước; dưới 4–5 bước thì dễ đọc |
| Vòng lặp | cần dừng giữa chừng, nhiều biến cùng đổi | dài hơn |
| `TreeMap` | cần duyệt theo thứ tự khóa, tìm khoảng | chậm hơn `HashMap` |
| Mảng | kích thước cố định, kiểu nguyên thủy | thiếu phương thức |

## 7. Cạm bẫy production

1. **Job 2 phút thành 6 giờ khi dữ liệu tăng 10 lần** → `list.contains` trong vòng lặp → `HashSet`.
2. **Khách bị tính hai lần** → khóa là class không có `equals`/`hashCode` → `record`.
3. **`UnsupportedOperationException` khi thêm phần tử** → danh sách từ `List.of` hoặc `toList()` → bọc `new ArrayList<>(…)`.
4. **Hết bộ nhớ** → đọc cả bảng 5 triệu dòng vào `List` → lọc và phân trang ở DB ([BASE-06](../06-sql-queries/README.md)).

## 8. Liên hệ thực tế công việc

Tìm trong code công ty một chỗ có hai vòng `for` lồng nhau trên hai danh sách. Hỏi: danh sách trong lớn nhất là bao nhiêu? Viết bản dùng `Map` và so kết quả.

## 9. Self-check — Explain-back

1. Khi nào chọn `List`, `Set`, `Map`? Cho một ví dụ mỗi loại.
2. Vì sao `contains` trên `HashSet` nhanh hơn trên `ArrayList`?
3. Viết lại `equals` mà quên `hashCode` thì chuyện gì xảy ra trong `HashSet`?
4. Vì sao xóa trong vòng for-each lại lỗi, và thay bằng gì?
5. Stream chạy khi nào? Nó có sửa danh sách gốc không?

## 10. Cheatsheet 1 trang

- Mặc định: `ArrayList`, `HashSet`, `HashMap`.
- Cộng dồn: `merge(key, value, Long::sum)`. Thiếu khóa: `getOrDefault`.
- Khóa là `record`.
- Xóa có điều kiện: `removeIf`.
- Stream: `filter → map → sorted → toList`.

## 11. Tài liệu tham khảo

- [dev.java: Collections](https://dev.java/learn/api/collections-framework/), [Streams](https://dev.java/learn/api/streams/).
- Javadoc [Object.hashCode](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Object.html#hashCode()): giao kèo với `equals`.
- *Effective Java*: mục 10, 11 (equals, hashCode), 45–46 (stream).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
