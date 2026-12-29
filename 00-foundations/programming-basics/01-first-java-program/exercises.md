# BASE-01 · Bài tập — Chương trình Java đầu tiên: biến, kiểu, điều kiện, vòng lặp, hàm

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Đoán kết quả
`9 / 4` · `9 % 4` · `9 / 4.0` · `1 / 2 * 10` · `10 * 1 / 2` · `"a" + 1 + 2` · `1 + 2 + "a"`

### E2. Chọn kiểu
(a) Số lượng sách trong giỏ. (b) Tổng doanh thu năm, đơn vị đồng. (c) Số điện thoại. (d) Đã thanh toán chưa. (e) Nhiệt độ.

### E3. Chạy bằng tay
```java
int x = 1;
for (int i = 1; i < 5; i++) { x = x * i; }
```
Lập bảng `i`, `x` từng vòng. Kết quả cuối? Đổi `<` thành `<=` thì sao?

### E4. Tìm lỗi
```java
static boolean canVote(int age) { if (age > 18) { return true; } return false; }
```
Người đủ 18 tuổi được bầu cử. Sai ở đâu? Viết lại trong một dòng.

## 🟡 L2 — Apply

### E5. Hoàn thành lab
Làm [lab/](./lab/README.md) phần `start/FirstSteps.java`.
- [ ] Chương trình in `11/11`, và bạn chưa mở `solutions/`.

<details><summary>💡 Hint</summary>Làm từng hàm một, chạy lại sau mỗi hàm. Bí ở `isPrime` thì chạy bằng tay với n = 9.</details>

### E6. Bảng cửu chương
In bảng nhân từ 2 tới 9, mỗi số một cột hoặc một khối.
- [ ] Dùng hai vòng lặp lồng nhau và một hàm `printTable(int n)`.

<details><summary>💡 Hint</summary>Viết xong bảng cho đúng một số trước.</details>

### E7. Đổi tiền
Viết hàm đổi 787.000 đ thành ít tờ nhất, với các mệnh giá 500.000, 200.000, 100.000, 50.000, 20.000, 10.000, 5.000, 2.000, 1.000.
- [ ] 787.000 ra 1×500.000, 1×200.000, 1×50.000, 1×20.000, 1×10.000, 1×5.000, 1×2.000.

<details><summary>💡 Hint</summary>`amount / note` là số tờ, `amount % note` là phần còn lại. Mảng: `long[] notes = {500_000, …}`.</details>

## 🔴 L3 — Deep

### E8. Báo cáo sai của người trước
```java
static int revenue(int[] prices, int[] quantities, int discountPercent) {
    int total = 0;
    for (int i = 1; i <= prices.length; i++) {
        total = total + prices[i] * quantities[i];
    }
    return total * (1 - discountPercent / 100);
}
```
1. Tìm ít nhất bốn lỗi. Lỗi nào làm chương trình dừng, lỗi nào chỉ cho số sai?
2. Vì sao loại thứ hai nguy hiểm hơn?
3. Viết lại, rồi kiểm với `prices = {2_000_000_000, 500}`, `quantities = {2, 3}`, giảm 10%.
- [ ] Kết quả là 3.600.001.350.

## 🏆 Challenge
Trò đoán số: máy chọn ngẫu nhiên 1–100 (`java.util.Random`), người chơi gõ số (`java.util.Scanner`), máy trả lời lớn hơn hay nhỏ hơn. Đếm số lần đoán. Vì sao luôn thắng được trong tối đa 7 lần?

---
➡️ Đáp án: [solutions.md](./solutions.md)
