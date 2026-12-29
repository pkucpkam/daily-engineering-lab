# BASE-04 · Đáp án — Exception, đọc ghi file và debugger

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Checked: file không tồn tại (`NoSuchFileException` là `IOException`), mất kết nối DB (`SQLException`). Unchecked: còn lại. Chia cho 0 và quá chỉ số là bug. Chuỗi không phải số là bug *nếu* chuỗi do code tạo, là đầu vào xấu nếu do người dùng gõ.
</details>

### E2
<details><summary>Xem đáp án</summary>

`ACDE`. `B` bị bỏ qua. `finally` luôn chạy. `E` chạy vì lỗi đã được bắt.
</details>

### E3
<details><summary>Xem đáp án</summary>

Controller, hoặc bộ xử lý lỗi chung ở tầng đó: nơi biết trả HTTP 503 và ghi log. Repository để lỗi đi lên. Service cũng vậy, trừ khi có phương án khác thật sự.

Sai phổ biến: mỗi tầng bắt, log, ném lại. Một lỗi thành ba khối log, người trực tưởng ba sự cố.
</details>

### E4
<details><summary>Xem đáp án</summary>

`PhoneFormatter.java:9`, theo `Caused by` cuối cùng. Nhưng chỗ sửa chưa chắc ở đó: hỏi vì sao `phone` null. Số điện thoại bắt buộc thì phải bị chặn trước khi tới `OrderService:41`; không bắt buộc thì `PhoneFormatter` phải xử lý được.
</details>

### E5
<details><summary>Xem đáp án</summary>

[ImportPayments.java](./lab/solutions/ImportPayments.java). Để ý `catch` nằm *trong* vòng lặp: đặt ngoài thì dòng hỏng đầu tiên làm dừng cả file.
</details>

### E6
<details><summary>Xem đáp án</summary>

Lỗi 1: `i` bắt đầu từ 1, bỏ sót 50; (0 + 70) / 2 = 35. Lỗi 2: mảng rỗng chia cho 0.

Trung bình của không có gì **không phải 0**: in 0 sẽ bị hiểu là "khách trả 0 đồng". Trả `OptionalDouble`, hoặc ném lỗi, hoặc hiện "—". Ngoài ra phép chia nguyên bỏ phần lẻ: trung bình của 50 và 75 ra 62.
</details>

### E7
<details><summary>Xem đáp án</summary>

Đặt nội dung gốc ở cột cuối, vì nó có thể chứa `;`. `Files.write(Path.of("errors.csv"), lines)` ghi đè. Bọc bằng `if (!errors.isEmpty())`, và nhớ xóa file cũ khi lần này không có lỗi: nếu không người ta đọc lỗi của hôm qua.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** (i) Báo thành công khi mới đọc 41%: hại nhất, vì không ai kiểm lại. (ii) Mất loại lỗi và stack trace: chỉ in `getMessage()`. (iii) Một dòng hỏng làm mất 5.873 dòng sau. (iv) `r.close()` không chạy khi có lỗi. (v) Bắt `Exception` nuốt cả bug. (vi) `FileReader` không chỉ định encoding (trước Java 18 dùng mặc định của máy).

**2.** Dòng 4.128 gây lỗi, trong `parse` hoặc `save`, *nếu* mỗi dòng đi qua đúng một lần. `getMessage()` là null: hay gặp ở `NullPointerException` của Java cũ hoặc exception tạo không kèm câu nào. Không kết luận chắc hơn được.

**3.** Trả `Result(payments, errors)` như lab, `try-with-resources`, bắt lỗi *dữ liệu* theo dòng, để lỗi hạ tầng (mất DB) dừng hẳn và đi lên. Thông báo: "Đọc 10.000 dòng: nhập 9.999, hỏng 1 (dòng 4128: số tiền không hợp lệ: '50.000đ'). Chi tiết: errors.csv".

**4.** Bị nhập trùng. Cần một trong hai: cả file trong một transaction, hoặc mỗi dòng có mã duy nhất và DB từ chối mã trùng.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Để sửa hoặc thử lại; để thêm thông tin rồi ném tiếp; hoặc vì đang ở ranh giới và phải quyết định báo ra sao.
2. Bản có `e` giữ được stack trace của lỗi gốc trong phần `Caused by`; bản không có thì mất dấu chỗ hỏng thật.
3. Nó đóng tài nguyên cả khi có lỗi ở giữa; `close()` cuối hàm bị bỏ qua khi có exception.
4. Tìm `Caused by` cuối cùng, đọc thông báo, đi xuống tới dòng đầu tiên thuộc code của mình.
5. Tính tay kết quả đúng cho một ví dụ nhỏ, đặt breakpoint, bước từng dòng và so từng biến với điều mình mong đợi.
</details>
