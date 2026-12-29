# BASE-03 · Lab — Hỏi một đống đơn hàng

> **Mục tiêu:** thống kê đơn hàng bằng Set, Map và stream; tự đo chỗ nào chậm.
> **Thời lượng:** 90 phút · **Cấp:** L1–L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11): `start/` 2/6, `solutions/` 6/6.

## 1. Đoán trước
```bash
java Surprises.java
```
Dòng 1–3: đoán kết quả. Dòng 4–5: đoán bên nào nhanh hơn, *bao nhiêu lần*.

Kết quả tham khảo:

| Phép đo | Chậm | Nhanh |
| :--- | ---: | ---: |
| 5.000 lần `contains`, 100.000 phần tử | `ArrayList` 208 ms | `HashSet` < 1 ms |
| 5.000 lần `get` ở giữa | `LinkedList` 368 ms | `ArrayList` < 1 ms |

Đo một lần, chưa làm nóng JVM: chỉ dùng để thấy *cỡ* chênh lệch.

## 2. Viết
```bash
java start/OrderStats.java
```

## 3. Phá
- Thay `HashSet` bằng `ArrayList` trong `customers`. Dòng nào `SAI`?
- Đổi `record Order` thành class thường không có `equals`. Có dòng nào `SAI` không? Vì sao?

## 4. So lời giải
`solutions/OrderStats.java`.
