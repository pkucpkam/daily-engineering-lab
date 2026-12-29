---
id: BASE-01
title: "Chương trình Java đầu tiên: biến, kiểu, điều kiện, vòng lặp, hàm"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: []
related_lessons: [BASE-02, GIT-01, JVM-01, JVM-03]
related_existing: []
last_updated: 2026-12-29
---

# BASE-01 · Chương trình Java đầu tiên: biến, kiểu, điều kiện, vòng lặp, hàm

> **TL;DR** — Lập trình là chia một việc thành những bước nhỏ tới mức máy không thể hiểu sai.
> - `java TenFile.java` là đủ để chạy. Chưa cần IDE, chưa cần framework.
> - Mỗi giá trị có một **kiểu**. Kiểu quyết định phép tính cho ra gì: `7 / 2` là `3`.
> - Ba cấu trúc là đủ viết mọi thứ: tuần tự, rẽ nhánh (`if`), lặp (`for`, `while`).
> - Hàm là một bước được đặt tên. Đặt tên được thì bạn đã hiểu nó.
> - Đọc thông báo lỗi từ dòng đầu tiên. Nó chỉ đúng file, đúng dòng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | Không có. Đây là điểm bắt đầu của cả repo. |

**Phạm vi bắt buộc**
- cài JDK, chạy chương trình từ terminal
- biến, kiểu cơ bản, phép tính, chuỗi
- if, for, while, hàm
- đọc lỗi biên dịch

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Từ file `.java` tới lúc chữ hiện lên màn hình, chuyện gì xảy ra? → §3.1
- Vì sao `7 / 2` ra `3`, còn 2 tỉ + 2 tỉ ra số âm? → §3.3
- Vì sao không so sánh chuỗi bằng `==`? → §3.4
- Khi nào nên tách một đoạn code thành hàm? → §3.6

**Ý tưởng lab / demo**
- Năm hàm nhỏ tự điền, chương trình tự chấm; năm điều bất ngờ về số và chuỗi

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (4 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | cài JDK, chạy `Hello.java` | sửa được dòng chữ và chạy lại |
| 2 (60') | §3.3–§3.4 | E1–E3, `Surprises.java` | đoán đúng 5/5 dòng khi chạy lần hai |
| 3 (90') | §3.5–§4 | [lab/](./lab/README.md) hai hàm đầu | viết được vòng `for` không nhìn mẫu |
| 4 (90') | §5–§8 | nốt lab, E5–E8 | chương trình báo `11/11` |

**Hướng tiếp cận:** gõ lại mọi ví dụ bằng tay, đừng dán. Mỗi ví dụ sửa một chỗ rồi *đoán* kết quả trước khi chạy. Ở giai đoạn này **đừng nhờ AI viết hộ**: thứ bạn cần luyện chính là phần nó làm thay.

## 1. Vấn đề: tại sao phải biết cái này?

Bạn bảo một người: "tính tổng tiền các đơn của tháng này". Họ tự hiểu là bỏ đơn đã hủy, tự biết tháng này là tháng mấy. Máy không hiểu gì cả. Nó làm đúng *từng chữ* bạn viết, kể cả khi điều bạn viết không phải điều bạn muốn.

Mọi bài sau trong repo này, từ transaction tới Kubernetes, đều giả định bạn đọc được 20 dòng Java và nói được nó làm gì. Bài này đưa bạn tới đó.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** công thức nấu ăn. **Biến** là cái bát có dán nhãn. **Kiểu** nói bát đựng được gì. **Hàm** là một công thức con: "làm nước chấm" nhận nguyên liệu, trả ra nước chấm, và dùng lại được ở mười món.

```mermaid
flowchart LR
    A["FirstSteps.java<br/>(chữ bạn viết)"] -->|"javac: biên dịch, bắt lỗi kiểu"| B["bytecode<br/>(.class)"]
    B -->|"java: JVM chạy"| C["Kết quả trên màn hình"]
    A -->|"java FirstSteps.java<br/>làm cả hai bước"| C
```

**Chỗ ẩn dụ không còn đúng:** đầu bếp thấy công thức ghi "10 kg muối" sẽ dừng lại. Máy thì cho đủ 10 kg.

## 3. Cơ chế bên trong

### 3.1 Từ chữ tới kết quả
Cài JDK 21 trở lên (ví dụ từ [Adoptium](https://adoptium.net/)), mở terminal, gõ `java -version`. Tạo `Hello.java`:

```java
public class Hello {
    public static void main(String[] args) {
        System.out.println("Xin chào");
    }
}
```
Chạy `java Hello.java`. **Trình biên dịch** đọc cả file, kiểm cú pháp và kiểu, rồi dịch thành *bytecode*. **JVM** chạy bytecode đó, bắt đầu từ `main`. Nhờ có bước dịch, lỗi như gán chữ vào biến số bị bắt *trước khi* chạy dòng nào.

Những chữ `public static void` có lý do cả, nhưng hôm nay coi chúng là khung bắt buộc. [BASE-02](../02-classes-and-objects/README.md) giải thích dần.

### 3.2 Biến và kiểu
```java
int quantity = 3;              // số nguyên tới khoảng 2,1 tỉ
long price = 199_000;          // số nguyên rất lớn: dùng cho tiền đồng
double score = 7.5;            // số thực, gần đúng
boolean paid = true;           // true hoặc false
char letter = 'A';             // một ký tự
String name = "An";            // chuỗi
```
`=` là *gán*: đưa giá trị bên phải vào biến bên trái. `quantity = quantity + 1` không phải phương trình; nó đọc giá trị cũ, cộng 1, cất lại. So sánh bằng thì viết `==`.

### 3.3 Số trong máy có giới hạn
Chạy `Surprises.java` trong lab, kết quả thật:

| Biểu thức | Ra | Vì sao |
| :--- | :--- | :--- |
| `7 / 2` | `3` | hai số nguyên chia nhau thì **bỏ phần lẻ** |
| `7 / 2.0` | `3.5` | một bên là số thực thì tính số thực |
| `0.1 + 0.2` | `0.30000000000000004` | `double` lưu theo hệ nhị phân, 0,1 không lưu đúng tuyệt đối |
| `2_000_000_000 + 2_000_000_000` | `-294967296` | `int` chỉ tới 2.147.483.647, vượt thì **quay vòng, không báo lỗi** |

Quy tắc rút ra: tiền đồng dùng `long`; tiền có phần lẻ dùng `BigDecimal`; không dùng `double` cho tiền. Khi tính phần trăm trên số nguyên thì **nhân trước, chia sau**: `price * 15 / 100` đúng, `15 / 100 * price` luôn ra 0.

### 3.4 Chuỗi
`==` trên chuỗi hỏi "có phải *cùng một vật* trong bộ nhớ?", còn `equals` hỏi "nội dung có giống nhau?". Bạn gần như luôn muốn câu thứ hai: `typed.equals("admin")`. Nguy hiểm ở chỗ `==` *đôi khi* cho kết quả đúng, vì Java dùng chung các chuỗi viết sẵn trong code.

Chuỗi không đổi được. `name.toUpperCase()` trả về chuỗi *mới*; viết một mình câu đó mà không gán lại thì không có tác dụng gì.

### 3.5 Rẽ nhánh và lặp
```java
if (score >= 8) {
    System.out.println("Giỏi");
} else if (score >= 5) {          // tới đây thì chắc chắn score < 8
    System.out.println("Đạt");
} else {
    System.out.println("Trượt");
}

for (int i = 1; i <= 3; i++) {    // bắt đầu; còn lặp khi; sau mỗi vòng
    System.out.println(i);        // 1, 2, 3
}
```
Đọc `for` bằng cách lập bảng: mỗi hàng là một vòng, mỗi cột là một biến. Kỹ thuật này, *chạy bằng tay*, giải được phần lớn lỗi của người mới. Hai lỗi hay gặp nhất: lệch một vòng (`<` hay `<=`), và lặp mãi vì điều kiện dừng không bao giờ đổi (thoát bằng Ctrl+C).

Dùng `for` khi biết trước số vòng, `while` khi lặp *tới lúc* điều gì đó xảy ra.

### 3.6 Hàm
```java
static long discounted(long price, int percent) {
    return price - price * percent / 100;
}
```
Nhận vào tham số, trả ra giá trị. Tách thành hàm khi: bạn viết cùng một đoạn lần thứ hai; hoặc bạn định viết comment "đoạn này để tính X", vì khi đó `X` chính là tên hàm. Hàm tốt nói được bằng một câu không có chữ "và".

`return` kết thúc hàm ngay. Hàm kiểu `void` không trả gì.

## 4. Code minh họa

### 4.1 Khó đọc
```java
static int f(int a) { int b = 0; for (int i = 0; i <= a; i++) { if (i % 2 == 0) { b = b + i; } } return b; }
```

### 4.2 Dễ đọc
```java
/** Tổng các số chẵn từ 1 tới n. */
static int sumEven(int n) {
    int sum = 0;
    for (int i = 2; i <= n; i += 2) {
        sum += i;
    }
    return sum;
}
```
Cùng kết quả. Khác ở chỗ bản sau đọc một lần là hiểu. Code được đọc nhiều lần hơn được viết. Quy ước Java: biến và hàm viết `camelCase`, class viết `PascalCase`.

### 4.3 Legacy corner
Hệ cũ dùng Java 7: chạy trực tiếp `java Hello.java` chỉ có từ Java 11, trước đó phải `javac Hello.java` rồi `java Hello`. Cú pháp trong bài này có từ Java 7.

## 5. Quan sát & đo đạc

Khi sai, đọc theo thứ tự:
```text
FirstSteps.java:12: error: incompatible types: String cannot be converted to int
        int total = "5";
                    ^
```
File, dòng, lý do, và mũi tên chỉ đúng chỗ. Có 20 lỗi thì **sửa lỗi đầu tiên** rồi biên dịch lại: các lỗi sau thường chỉ là hệ quả. Muốn biết biến đang là gì, in nó ra: `System.out.println("sum = " + sum);`. [BASE-04](../04-exceptions-files-debugging/README.md) dạy công cụ tốt hơn.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì |
| :--- | :--- | :--- |
| Terminal + trình soạn thảo đơn giản | hiểu chuyện gì đang xảy ra | gõ chậm hơn |
| IDE (IntelliJ) | gợi ý, debugger | che mất các bước bên dưới |
| Nhờ AI viết | có kết quả ngay | không luyện được gì |

Tuần đầu dùng terminal. Từ [BASE-04](../04-exceptions-files-debugging/README.md) chuyển sang IDE.

## 7. Cạm bẫy production

1. **Tổng doanh thu thành số âm** → cộng vào `int`, vượt 2,1 tỉ → dùng `long`; chỗ quan trọng dùng `Math.addExact`, nó ném lỗi khi tràn.
2. **Giảm giá luôn bằng 0** → `percent / 100` chia nguyên trước → nhân trước chia sau.
3. **Lệch một đồng trong báo cáo** → tiền để `double` → `long` hoặc `BigDecimal`.
4. **So sánh đúng khi thử, sai khi chạy thật** → `==` trên chuỗi, vì chuỗi từ người dùng là vật khác → `equals`.

## 8. Liên hệ thực tế công việc

Lấy một file Java ở công ty, chọn một hàm dưới 20 dòng. Viết ra giấy: nhận gì, trả gì, chạy bằng tay với một ví dụ. Chưa hiểu mọi từ cũng không sao; hãy ghi lại các từ lạ và quay lại sau mỗi bài.

## 9. Self-check — Explain-back

1. Trình biên dịch và JVM mỗi bên làm gì? Lỗi nào bị bắt ở bước nào?
2. `7 / 2` ra gì, vì sao? Muốn ra 3,5 thì làm thế nào?
3. Vì sao không dùng `double` cho tiền, và khi nào `int` cho kết quả sai mà không báo lỗi?
4. `==` và `equals` trên chuỗi khác nhau thế nào? Vì sao dùng sai mà vẫn có lúc đúng?
5. Dấu hiệu nào cho biết nên tách một đoạn code thành hàm?

## 10. Cheatsheet 1 trang

- Chạy: `java TenFile.java`.
- Tiền: `long`. Chuỗi: `equals`. Phần trăm: nhân trước, chia sau.
- `for (bắt đầu; còn lặp khi; sau mỗi vòng)`.
- Bí thì chạy bằng tay, lập bảng biến theo từng vòng.
- Nhiều lỗi: sửa lỗi đầu tiên trước.

## 11. Tài liệu tham khảo

- [dev.java/learn](https://dev.java/learn/): giáo trình chính thức cho người mới.
- [JEP 330](https://openjdk.org/jeps/330): chạy thẳng một file nguồn.
- Java Language Specification: [chương 4, kiểu và giá trị](https://docs.oracle.com/javase/specs/jls/se21/html/jls-4.html).
- *Head First Java*, chương 1–5.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
