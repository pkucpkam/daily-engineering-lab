---
id: BASE-04
title: "Exception, đọc ghi file và debugger"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-03]
related_lessons: [BASE-03, READ-01, GIT-03, LNX-03]
related_existing: []
last_updated: 2026-12-29
---

# BASE-04 · Exception, đọc ghi file và debugger

> **TL;DR** — Lỗi không phải tai nạn hiếm. Nó là một nửa công việc.
> - Exception là cách một hàm nói "tôi không làm được, và đây là lý do".
> - Chỉ bắt lỗi ở nơi *biết phải làm gì* với nó. Bắt rồi bỏ qua là giấu bug.
> - Mở file, connection thì dùng `try (…)` để chắc chắn được đóng.
> - Stack trace đọc từ trên xuống, dừng ở dòng đầu tiên thuộc code của bạn.
> - Debugger trả lời "biến này đang là gì" nhanh hơn mười lần `println`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-03](../03-collections/README.md) |

**Phạm vi bắt buộc**
- ném, bắt, checked và unchecked
- try-with-resources
- đọc file từng dòng, encoding
- đọc stack trace, dùng debugger

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào bắt exception, khi nào để nó đi tiếp? → §3.2
- Mất "nguyên nhân gốc" nghĩa là gì, tránh thế nào? → §3.3
- Vì sao phải đóng file, và nếu lỗi xảy ra trước khi đóng? → §3.4
- Đọc một stack trace 80 dòng bắt đầu từ đâu? → §3.6

**Ý tưởng lab / demo**
- Nhập file thanh toán có dòng hỏng; tìm lỗi bằng stack trace và breakpoint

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
| 1 (75') | §1–§3.3 | E1–E3 | nói được nên bắt lỗi ở tầng nào |
| 2 (90') | §3.4–§3.5 | [lab/](./lab/README.md) `ImportPayments` | `5/5` |
| 3 (75') | §3.6–§8 | `BrokenAverage` bằng debugger, E6–E8 | tìm ra lỗi thứ hai, lỗi không có stack trace |

**Hướng tiếp cận:** với mỗi lỗi, hỏi: *ai là người đọc được thông báo này, và họ cần biết gì để sửa?*

## 1. Vấn đề: tại sao phải biết cái này?

Chương trình nhập 10.000 dòng thanh toán. Dòng 7.312 ghi `50.000đ` thay vì `50000`. Có ba cách cư xử: dừng hẳn mà không nói dòng nào; bỏ qua im lặng, thiếu tiền và không ai biết; hoặc nhập 9.999 dòng rồi báo "dòng 7312: số tiền không hợp lệ: 50.000đ". Khác biệt nằm ở vài dòng xử lý lỗi, không nằm ở thuật toán.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** báo cáo sự cố trong công ty. Nhân viên gặp việc vượt quyền thì báo lên trên. Người ở cấp *có thể quyết định* sẽ xử lý. Người ở giữa không giấu, cũng không tự chế ra câu chuyện khác.

```mermaid
sequenceDiagram
    participant M as main
    participant R as read(file)
    participant P as parse(line)
    M->>R: đọc file
    R->>P: dòng "Bình#59;abc"
    P--xR: IllegalArgumentException, kèm nguyên nhân NumberFormatException
    R->>R: ghi "dòng 2: …", đọc tiếp dòng 3
    R-->>M: 2 dòng tốt, 3 dòng hỏng
```

**Chỗ ẩn dụ không còn đúng:** exception không ai bắt thì đi thẳng lên `main` và **dừng thread**, kể cả khi chỉ là chuyện nhỏ.

## 3. Cơ chế bên trong

### 3.1 Ném và bắt
`throw new IllegalArgumentException("số tiền phải lớn hơn 0")` dừng hàm ngay. JVM tìm ngược theo các hàm đang gọi cho tới `catch` đầu tiên có kiểu phù hợp. Không có thì thread dừng và in stack trace.

| Loại | Ví dụ | Trình biên dịch bắt xử lý? | Nghĩa là |
| :--- | :--- | :---: | :--- |
| Checked | `IOException`, `SQLException` | có | bên ngoài hỏng, code đúng vẫn gặp |
| Unchecked (`RuntimeException`) | `NullPointerException`, `IllegalArgumentException` | không | thường là bug, hoặc đầu vào sai |
| `Error` | `OutOfMemoryError` | không | JVM gặp nạn, đừng bắt |

### 3.2 Bắt ở đâu?
Chỉ bắt khi làm được một trong ba việc: **sửa** (thử lại, dùng giá trị khác), **thêm thông tin** rồi ném tiếp, hoặc **đứng ở ranh giới** (vòng lặp nhập dòng, nơi nhận request) và quyết định báo ra sao.

Trong lab, `parse` ném; `read` bắt vì nó biết *số dòng* và biết phải đọc tiếp. Nhưng `read` không bắt lỗi "file không tồn tại": trả về danh sách rỗng khi đó là nói dối, vì người gọi sẽ tưởng hôm nay không có giao dịch.

### 3.3 Đừng làm mất nguyên nhân
```java
} catch (NumberFormatException e) {
    throw new IllegalArgumentException("số tiền không hợp lệ: " + parts[1], e);   // e là nguyên nhân
}
```
Thiếu `, e` thì stack trace chỉ còn chỗ ném lại; chỗ hỏng thật biến mất. Hai dạng tệ hơn: `catch (Exception e) {}` không để lại gì, và `e.printStackTrace()` rồi chạy tiếp như không có chuyện gì.

### 3.4 Đóng những gì đã mở
File, connection, socket là tài nguyên của hệ điều hành, có hạn. `try-with-resources` đóng chúng *dù có lỗi hay không*, theo thứ tự ngược lúc mở:
```java
try (BufferedReader reader = Files.newBufferedReader(file)) {
    String line;
    while ((line = reader.readLine()) != null) { … }
}
```
Tự gọi `reader.close()` ở cuối hàm thì dòng nào ném lỗi trước đó cũng làm nó không được gọi. Rò vài nghìn lần là `Too many open files` ([LNX-03](../../../02-devops-and-cloud/linux-networking/03-memory-pagecache-oom/README.md)).

### 3.5 Đọc file
- `Files.readString` và `Files.readAllLines` đọc hết vào bộ nhớ: tiện cho file nhỏ. File lớn thì đọc từng dòng.
- Encoding: `Files` mặc định dùng UTF-8. File từ Excel tiếng Việt thường không phải UTF-8, hoặc có ký tự ẩn (BOM) ở đầu làm cột đầu tiên so sánh không khớp.
- Đường dẫn tương đối tính từ *thư mục đang đứng khi chạy*, không phải thư mục chứa file code. Đây là lý do "chạy trong IDE được, chạy terminal thì không".

### 3.6 Đọc stack trace
```text
Exception in thread "main" java.lang.ArithmeticException: / by zero
	at BrokenAverage.average(BrokenAverage.java:16)
	at BrokenAverage.main(BrokenAverage.java:7)
```
Dòng đầu: *chuyện gì*. Các dòng sau: *đang ở đâu*, hàm trong cùng ở trên. Với stack trace 80 dòng: (1) tìm `Caused by:` **cuối cùng**, đó là nguyên nhân gốc; (2) từ đó đi xuống tới dòng đầu tiên thuộc package của bạn; (3) mở đúng file, đúng dòng.

### 3.7 Debugger
Trong IntelliJ: bấm lề trái để đặt **breakpoint**, chạy bằng nút Debug. Chương trình dừng *trước khi* chạy dòng đó.

| Phím (mặc định trên Windows) | Làm gì |
| :--- | :--- |
| F8 | chạy dòng này, sang dòng kế |
| F7 | đi vào trong hàm |
| Shift+F8 | chạy hết hàm, ra ngoài |
| Alt+F8 | tính thử một biểu thức |
| F9 | chạy tiếp tới breakpoint sau |

Breakpoint có điều kiện (`i == 7311`) đáng giá hơn mọi thứ khác khi lỗi nằm ở dòng thứ mấy nghìn.

`BrokenAverage` in "An: trung bình 35" cho hai số 50 và 70. Không có exception, nhưng **sai**. Loại lỗi này không có stack trace; chỉ có so kết quả với điều bạn tính tay, rồi bước từng dòng.

## 4. Code minh họa

### 4.1 Sai
```java
try {
    total += Long.parseLong(text);
} catch (Exception e) {
    // bỏ qua          ← thiếu tiền, không ai biết, kể cả khi lỗi là NullPointerException
}
```

### 4.2 Đúng
[ImportPayments.java](./lab/solutions/ImportPayments.java): ném kèm lý do, bắt đúng kiểu, ghi số dòng, và để lỗi mở file đi tiếp lên trên.

### 4.3 Legacy corner
`try-with-resources` có từ Java 7. Trước đó là `finally { if (reader != null) reader.close(); }`. `Files.readString` có từ Java 11; Java 7 dùng `Files.readAllLines(path, StandardCharsets.UTF_8)`.

## 5. Quan sát & đo đạc

- Một thông báo lỗi tốt có: việc đang làm, giá trị gây lỗi, và nơi (dòng, id). "Lỗi không xác định" không có gì trong ba thứ đó.
- Đừng đưa mật khẩu, số thẻ vào thông báo lỗi.
- Đếm dòng hỏng so với tổng: 3/10.000 là dữ liệu bẩn, 9.998/10.000 là sai định dạng file.

## 6. Trade-offs & khi nào KHÔNG dùng

| Cách báo "không làm được" | Hợp khi |
| :--- | :--- |
| Exception | người gọi không thể đi tiếp bình thường |
| `Optional` | không có kết quả là chuyện thường: tìm khách theo số điện thoại |
| Trả về đối tượng `Result` gồm cả lỗi | xử lý lô, muốn gom mọi lỗi rồi báo một lần |
| Trả `null` hoặc `-1` | tránh: người gọi sẽ quên kiểm |

Không dùng exception để điều khiển luồng bình thường, như thoát vòng lặp.

## 7. Cạm bẫy production

1. **Báo cáo thiếu tiền, log sạch** → `catch` rỗng → cấm trong review; ít nhất phải ghi log kèm exception.
2. **"Lỗi: null"** → chỉ log `e.getMessage()` → log cả `e` để có stack trace.
3. **Máy chủ hết file mở sau ba ngày** → quên đóng khi có lỗi → `try-with-resources`.
4. **Nhập nửa chừng thì chết, chạy lại bị trùng** → ghi từng dòng vào DB không có transaction → [BASE-07](../07-tables-transactions-jdbc/README.md).

## 8. Liên hệ thực tế công việc

Tìm trong code công ty các `catch` rỗng hoặc chỉ có `printStackTrace`. Chọn một cái và trả lời: nếu lỗi này xảy ra ngày mai, ai biết, và biết bằng cách nào?

## 9. Self-check — Explain-back

1. Ba lý do chính đáng để bắt một exception là gì?
2. `new IllegalArgumentException("…", e)` khác gì bản không có `e`?
3. `try-with-resources` giải quyết vấn đề gì mà `close()` ở cuối hàm không giải quyết được?
4. Đọc một stack trace dài theo thứ tự nào?
5. Lỗi không có exception (kết quả sai) thì tìm thế nào?

## 10. Cheatsheet 1 trang

- Bắt đúng kiểu, ở nơi biết phải làm gì. Không bao giờ `catch` rỗng.
- Ném lại thì kèm `e`.
- Mở gì cũng trong `try (…)`.
- Stack trace: `Caused by` cuối cùng → dòng đầu tiên của mình.
- Debugger: breakpoint có điều kiện.

## 11. Tài liệu tham khảo

- [dev.java: Exceptions](https://dev.java/learn/exceptions/), [Common I/O tasks](https://dev.java/learn/java-io/).
- [IntelliJ IDEA: Debug code](https://www.jetbrains.com/help/idea/debugging-code.html).
- *Effective Java*: mục 69–77 (exceptions), mục 9 (try-with-resources).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
