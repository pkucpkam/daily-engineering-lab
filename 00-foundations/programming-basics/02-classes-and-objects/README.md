---
id: BASE-02
title: "Lập trình hướng đối tượng: class, đóng gói, interface"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-01]
related_lessons: [BASE-01, BASE-03, CQ-01, CQ-02, JVM-02]
related_existing: []
last_updated: 2026-12-29
---

# BASE-02 · Lập trình hướng đối tượng: class, đóng gói, interface

> **TL;DR** — Một object gộp **dữ liệu** với **quy tắc** bảo vệ dữ liệu đó.
> - `private` không phải để giấu bí mật, mà để chỉ có *một nơi* được quyền thay đổi.
> - Từ chối ngay trong constructor thì không bao giờ tồn tại một object sai.
> - Interface nói *làm được gì*, class nói *làm thế nào*. Nhờ vậy thêm cách làm mới mà không sửa code cũ.
> - Ưu tiên **chứa** một object khác hơn là **kế thừa** nó.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-01](../01-first-java-program/README.md) |

**Phạm vi bắt buộc**
- class, object, constructor, this, static
- đóng gói và bất biến
- interface, đa hình
- kế thừa và vì sao nên dè dặt

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Biến chứa object thật ra chứa cái gì? → §3.2
- Vì sao không để `public long balance`? → §3.3
- Interface giúp gì mà một chuỗi if không làm được? → §3.4
- Khi nào dùng kế thừa, khi nào không? → §3.5

**Ý tưởng lab / demo**
- Tài khoản ngân hàng tự bảo vệ số dư; ba chính sách phí cắm vào cùng một hàm chuyển tiền

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3–4 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | vẽ được mũi tên từ biến tới object |
| 2 (75') | §3.3 | nửa đầu [lab/](./lab/README.md), E3 | nói được quy tắc mà class đang bảo vệ |
| 3 (90') | §3.4–§4 | nốt lab, E5, E6 | thêm được chính sách phí mới mà không sửa `transfer` |
| 4 (60') | §5–§8 | E7, E8 | |

**Hướng tiếp cận:** với mỗi class, hỏi một câu: *điều gì phải luôn đúng về object này?* Số dư không âm. Đơn hàng có ít nhất một dòng. Tìm được câu trả lời thì bạn biết phải viết hàm nào và giấu trường nào.

## 1. Vấn đề: tại sao phải biết cái này?

Chương trình có `long balance` và 40 chỗ trừ tiền. 39 chỗ kiểm đủ tiền, một chỗ quên. Số dư âm xuất hiện và bạn phải lần 40 chỗ để tìm.

Nếu chỉ có **một** hàm `withdraw` được phép đụng vào số dư thì chỉ có một nơi phải đúng, và một nơi phải tìm khi sai. Toàn bộ hướng đối tượng bắt đầu từ ý đó.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** máy ATM. Bạn không thò tay vào két. Bạn bấm nút, máy kiểm tra rồi mới đưa tiền. Nút là **phương thức**, két là **trường private**.

```mermaid
classDiagram
    class Account {
        -String owner
        -long balance
        +deposit(amount)
        +withdraw(amount)
        +balance() long
    }
    class FeePolicy {
        <<interface>>
        +feeFor(amount) long
    }
    FlatFee ..|> FeePolicy
    PercentFee ..|> FeePolicy
```

**Chỗ ẩn dụ không còn đúng:** một máy ATM có thật và chỉ có một cái. Class chỉ là *bản vẽ*; từ một bản vẽ tạo ra bao nhiêu object cũng được, mỗi cái có số dư riêng.

## 3. Cơ chế bên trong

### 3.1 Class và object
```java
Account an = new Account("An", 100_000);
Account binh = new Account("Bình", 0);
an.deposit(50_000);        // chỉ An đổi
```
`new` cấp bộ nhớ rồi chạy **constructor**, hàm cùng tên với class, để đặt giá trị ban đầu. `this.owner` là trường của object đang chạy; cần viết `this` khi tham số trùng tên.

`static` nghĩa là *thuộc về class*, không thuộc object nào: một bản dùng chung. Hàm tiện ích như `Math.max` là static. Biến static thay đổi được là nguồn lỗi, vì mọi nơi cùng sửa nó.

### 3.2 Biến chứa địa chỉ
```java
Account other = an;        // KHÔNG chép tài khoản
other.deposit(10);
an.balance();              // cũng tăng 10
```
Biến kiểu object chứa *tham chiếu*, tức là mũi tên tới object trên heap. Gán là chép mũi tên. Truyền vào hàm cũng vậy: hàm sửa được object, nhưng không đổi được biến của bạn trỏ đi đâu.

`null` là mũi tên không trỏ đi đâu. Gọi phương thức trên nó là `NullPointerException`, lỗi phổ biến nhất của Java. Từ JDK 14, thông báo nói rõ cái gì là null.

### 3.3 Đóng gói: giữ một điều luôn đúng
```java
void withdraw(long amount) {
    requirePositive(amount);
    if (amount > balance) {
        throw new IllegalStateException("Không đủ tiền: còn " + balance);
    }
    balance -= amount;
}
```
Vì `balance` là `private`, trình biên dịch **bảo đảm** không ai ngoài class này sửa được nó. Điều luôn đúng ("số dư ≥ 0") gọi là *bất biến* của class.

Hai lỗ rò hay gặp:
- Sinh `setBalance(long)` cho mọi trường theo thói quen: thế là mở lại cửa két. Đặt tên theo *việc nghiệp vụ* (`withdraw`), không theo trường.
- Trả thẳng danh sách bên trong: `an.history().clear()` xóa sạch lịch sử. Trả `List.copyOf(history)`; lab có một dòng kiểm đúng điều này.

Trường không cần đổi thì thêm `final`. Object không đổi được gì sau khi tạo là loại dễ dùng nhất; Java có `record` cho việc đó ([JVM-02](../../../01-software-engineering/java-jvm/02-records-sealed-pattern-matching/README.md)).

### 3.4 Interface và đa hình
Bản dùng `if`:
```java
if (type.equals("FLAT")) fee = 1_000;
else if (type.equals("PERCENT")) fee = Math.max(2_000, amount / 100);
```
Thêm loại phí thứ ba phải tìm và sửa *mọi* chuỗi if như vậy. Bản dùng interface:
```java
interface FeePolicy { long feeFor(long amount); }

static void transfer(Account from, Account to, long amount, FeePolicy policy) {
    from.withdraw(amount + policy.feeFor(amount));
    to.deposit(amount);
}
```
`transfer` không biết và không cần biết đang dùng loại nào. Lúc chạy, JVM nhìn vào object thật để chọn hàm: đó là **đa hình**. Thêm loại mới là thêm một class, `transfer` không đổi một chữ. Interface có một hàm còn viết gọn được bằng lambda: `amount -> 0`.

Đây cũng là thứ làm cho test dễ: đưa vào một `FeePolicy` giả.

### 3.5 Kế thừa: dùng dè dặt
`class SavingsAccount extends Account` nhận mọi thứ của `Account`. Nghe tiện, nhưng lớp con dính chặt vào chi tiết bên trong lớp cha: cha đổi, con hỏng. Chỉ kế thừa khi con **thật sự là một** loại cha và dùng được ở *mọi* chỗ dùng cha.

Muốn dùng lại code thì **chứa**: `Account` có một trường `FeePolicy`, không phải "là một" `FeePolicy`. Đổi được cả khi đang chạy. [CQ-01](../../../01-software-engineering/code-quality/01-solid-in-practice/README.md) đi sâu hơn.

### 3.6 Mọi object đều có
Mọi class ngầm kế thừa `Object`, nên có `toString`, `equals`, `hashCode`. Bản mặc định của `equals` so sánh mũi tên. Muốn so nội dung thì phải viết lại cả `equals` lẫn `hashCode`; [BASE-03](../03-collections/README.md) cho thấy chuyện gì xảy ra nếu quên.

## 4. Code minh họa

### 4.1 Sai
```java
class Account {
    public String owner;
    public long balance;          // ai cũng sửa được, không nơi nào chịu trách nhiệm
}
account.balance -= 500_000;       // âm, không ai biết
```

### 4.2 Đúng
Xem [Bank.java](./lab/solutions/Bank.java): kiểm trong constructor, `private`, phương thức mang tên nghiệp vụ, trả bản sao.

### 4.3 Legacy corner
Hệ cũ hay có "class dữ liệu" toàn getter/setter và "class service" 3.000 dòng chứa mọi quy tắc. Đừng đập đi. Mỗi lần sửa một quy tắc, chuyển đúng quy tắc đó vào class giữ dữ liệu. Java 7 không có lambda và record: dùng class ẩn danh và trường `final`.

## 5. Quan sát & đo đạc

- In object ra `Account@1b6d3586` nghĩa là chưa viết `toString`.
- `NullPointerException: Cannot invoke "Account.balance()" because "binh" is null`: đọc hết câu, nó chỉ đúng tên biến.
- Số tham số của hàm vượt 4: thường là đang thiếu một class gom chúng lại.

## 6. Trade-offs & khi nào KHÔNG dùng

| Cách | Hợp khi | Tránh khi |
| :--- | :--- | :--- |
| Class có quy tắc | có điều phải luôn đúng | chỉ chở dữ liệu qua lại: dùng `record` |
| Interface | đã có, hoặc chắc chắn sắp có, hai cách làm | chỉ có một cách làm: thêm sau cũng dễ |
| Kế thừa | quan hệ "là một" bền vững | chỉ để dùng lại vài hàm |
| Hàm static thuần | tính toán không có trạng thái | cần thay thế khi test |

## 7. Cạm bẫy production

1. **Số dư âm** → trường `public` hoặc có setter → `private` + phương thức nghiệp vụ, và ràng buộc ở DB ([BASE-07](../07-tables-transactions-jdbc/README.md)).
2. **Dữ liệu người này hiện ở người kia** → biến `static` hoặc trường của object dùng chung giữ dữ liệu của một request → để trong biến cục bộ.
3. **Sửa một nơi, nơi khác đổi theo** → hai biến trỏ cùng object → trả bản sao hoặc dùng object bất biến.
4. **Thêm loại mới, quên một chuỗi if** → đa hình, hoặc `switch` trên sealed class để trình biên dịch nhắc.

## 8. Liên hệ thực tế công việc

Mở một class nghiệp vụ ở công ty. Viết ra một điều phải luôn đúng về nó. Đếm số nơi có thể phá điều đó. Con số ấy là số nơi bạn phải kiểm mỗi lần có lỗi.

## 9. Self-check — Explain-back

1. Class và object khác nhau thế nào? `new` làm những gì?
2. `Account b = a; b.deposit(10);` thì `a` có đổi không, vì sao?
3. Bất biến của class là gì, và `private` giúp giữ nó thế nào?
4. Thêm loại phí thứ ba: so sánh cách dùng `if` với cách dùng interface.
5. Khi nào nên kế thừa, khi nào nên chứa?

## 10. Cheatsheet 1 trang

- Trường `private`, `final` nếu được. Kiểm trong constructor.
- Hàm đặt tên theo việc nghiệp vụ, không phải `setX`.
- Trả danh sách: `List.copyOf`.
- Nhiều cách làm một việc: interface.
- Gán object là chép mũi tên.

## 11. Tài liệu tham khảo

- [dev.java: Classes and Objects](https://dev.java/learn/classes-objects/), [Interfaces](https://dev.java/learn/interfaces/).
- [JEP 358](https://openjdk.org/jeps/358): thông báo NullPointerException rõ ràng.
- *Effective Java* (Bloch): mục 15–18 (đóng gói, bất biến, chứa thay vì kế thừa).
- *Head First Java*, chương 7–9.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
