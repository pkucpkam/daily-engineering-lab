# BASE-01 · Đáp án — Chương trình Java đầu tiên: biến, kiểu, điều kiện, vòng lặp, hàm

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`2` · `1` · `2.25` · `0` · `5` · `a12` · `3a`.

`1 / 2` ra 0 trước rồi mới nhân 10. Phép `+` tính từ trái sang: gặp chuỗi thì từ đó trở đi là nối chuỗi.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) `int`. (b) `long`: 2,1 tỉ là quá nhỏ cho doanh thu. (c) `String`: không ai cộng số điện thoại, và số 0 ở đầu sẽ mất nếu dùng số. (d) `boolean`. (e) `double`.
</details>

### E3
<details><summary>Xem đáp án</summary>

| i | x |
| ---: | ---: |
| 1 | 1 |
| 2 | 2 |
| 3 | 6 |
| 4 | 24 |

Kết quả 24. Với `<=` thêm vòng i = 5: 120.
</details>

### E4
<details><summary>Xem đáp án</summary>

`>` bỏ sót đúng tuổi 18. Viết lại: `return age >= 18;`. Phép so sánh vốn đã là `boolean`, không cần `if`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lời giải: [FirstSteps.java](./lab/solutions/FirstSteps.java).

`isPrime` dừng ở `i * i > n` vì ước lớn hơn căn bậc hai luôn đi cặp với một ước nhỏ hơn đã thử rồi. Bản mẫu viết `(long) i * i` để không tràn khi n gần 2,1 tỉ.

Sai phổ biến: quên trường hợp `n < 2`, nên 1 thành số nguyên tố; `return true` đặt *trong* vòng lặp, nên chỉ thử một ước.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
static void printTable(int n) {
    for (int i = 1; i <= 10; i++) {
        System.out.println(n + " x " + i + " = " + n * i);
    }
}
```
Vòng ngoài chạy `n` từ 2 tới 9 và gọi `printTable(n)`. "Hai vòng lặp lồng nhau" vẫn đúng: một vòng nằm trong hàm. Tách ra thì mỗi phần đọc riêng được.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
static void change(long amount) {
    long[] notes = {500_000, 200_000, 100_000, 50_000, 20_000, 10_000, 5_000, 2_000, 1_000};
    for (long note : notes) {
        long count = amount / note;
        if (count > 0) System.out.println(count + " x " + note);
        amount = amount % note;
    }
}
```
Lấy tờ lớn nhất trước chỉ đúng với bộ mệnh giá kiểu này. Với mệnh giá 1, 3, 4 và số tiền 6, cách đó ra 4+1+1 (ba tờ) trong khi tốt nhất là 3+3.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** (i) `i = 1` bỏ sót phần tử đầu: mảng đếm từ 0. (ii) `i <= prices.length` đọc quá cuối mảng: *dừng* với `ArrayIndexOutOfBoundsException`. (iii) `int` tràn khi nhân hoặc cộng: số sai. (iv) `discountPercent / 100` ra 0 với mọi mức dưới 100: giảm giá không có tác dụng, số sai. (v) Tên `total * (1 - …)` cho giảm 100% ra 0, đúng tình cờ.

**2.** Chương trình dừng thì ai cũng biết. Số sai thì được in ra, gửi đi, và đưa vào quyết định.

**3.**
```java
static long revenue(long[] prices, int[] quantities, int discountPercent) {
    long total = 0;
    for (int i = 0; i < prices.length; i++) {
        total += prices[i] * quantities[i];
    }
    return total - total * discountPercent / 100;
}
```
2.000.000.000 × 2 + 500 × 3 = 4.000.001.500; giảm 10% còn 3.600.001.350.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Trình biên dịch dịch chữ thành bytecode và bắt lỗi cú pháp, lỗi kiểu. JVM chạy bytecode; lỗi như chia cho 0 hay đọc quá mảng chỉ hiện khi chạy tới dòng đó.
2. Ra 3, vì chia hai số nguyên bỏ phần lẻ. Cho một bên thành số thực: `7 / 2.0`.
3. `double` chỉ gần đúng nên cộng dồn bị lệch. `int` vượt khoảng 2,1 tỉ thì quay vòng thành số âm mà không báo.
4. `==` hỏi có cùng một vật không, `equals` hỏi nội dung có giống không. Java dùng chung các chuỗi viết sẵn trong code nên `==` đôi khi tình cờ đúng.
5. Khi viết lại đoạn đó lần thứ hai, hoặc khi định viết comment giải thích nó làm gì.
</details>
