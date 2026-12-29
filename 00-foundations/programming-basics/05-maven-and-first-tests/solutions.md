# BASE-05 · Đáp án — Maven và bài test đầu tiên

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`src/main/java/…`, `src/test/java/…` (cùng package), `src/main/resources/schema.sql`, `target/classes`.
</details>

### E2
<details><summary>Xem đáp án</summary>

8 xanh (12 − 1 − 2 − 1). Failure: chạy xong, kết quả khác mong đợi. Error: ném exception ngoài dự kiến. Không có `.jar`, build dừng ở bước test.
</details>

### E3
<details><summary>Xem đáp án</summary>

7, 8, 64, 65; thêm 0 (trống). Có thể thêm một giá trị ở giữa. Hỏi thêm: đếm ký tự hay đếm byte? Chữ có dấu chiếm hơn một byte.
</details>

### E4
<details><summary>Xem đáp án</summary>

Dựa vào dữ liệu do test khác sửa: đổi thứ tự chạy là hỏng. `> 0` quá lỏng: giảm 1 đồng hay giảm 100% đều xanh. Tên không nói luật nào.
</details>

### E5
<details><summary>Xem đáp án</summary>

| Phá | Bị bắt bởi |
| :--- | :--- |
| `>=` → `>` | `500000, 0` |
| `weightKg - 1` → `weightKg` | mọi ca có phí |
| bỏ kiểm `weightKg <= 0` | `impossibleInputIsRejected` |
| `20_000` → `25_000` | mọi ca có phí |
| `return 0` → `return 1` khi miễn phí | `500000`, `500001` |

Không bị bắt: bỏ chữ `L` trong `5_000L`. Với `weightKg` khoảng 430.000 trở lên phép nhân `int` tràn. Test cho nó: `of(0, 1_000_000)` phải là 5.000.015.000. Trước khi viết hãy hỏi: có đơn 1.000 tấn không? Giới hạn cân nặng hợp lệ có khi là câu trả lời tốt hơn.
</details>

### E6
<details><summary>Xem đáp án</summary>

Ca hay quên: rút **đúng bằng** số dư phải được phép, còn lại 0. Kiểm số dư *sau* lần bị từ chối là cách bắt lỗi "trừ rồi mới kiểm".
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
@ParameterizedTest
@CsvSource({"0,F", "49,F", "50,C", "69,C", "70,B", "84,B", "85,A", "100,A"})
void scoreBecomesGrade(int score, String grade) { assertThat(Grades.of(score)).isEqualTo(grade); }
```
Phần không hợp lệ (−1, 101) là test riêng vì kỳ vọng khác loại.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** `fee` là `long`, không bao giờ null; bị bọc thành `Long` rồi so với null luôn qua.

**2.** Dòng đó được tính là *đã phủ*, 100%. 94% nói rằng 94% số dòng đã chạy trong lúc test, không nói dòng nào được kiểm kết quả.

**3.** Hỏi: phí tính theo đơn, theo kiện, hay kiện đầu đủ giá và các kiện sau giảm? Test chỉ ghi lại câu trả lời đó. Ví dụ nếu tính một lần theo tổng cân nặng: `assertThat(service.fee(orderOf(parcel(1), parcel(1)))).isEqualTo(25_000)`. Viết con số mà không hỏi là chép lại điều code đang làm, kể cả khi nó sai.

**4.** Tìm bằng máy: `grep` các `assertNotNull` là khẳng định duy nhất của test, test không có `assert` nào; hoặc chạy PIT trên các package tính tiền trước. Cả hai cho danh sách ngắn để đọc.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. validate, compile, test, package, verify. Test đỏ thì dừng ngay, không đóng gói.
2. Tải từ Maven Central (hoặc kho nội bộ) về `~/.m2/repository`. `test`: chỉ dùng khi chạy test, không đi kèm sản phẩm.
3. 499.999, 500.000, 500.001: lỗi `>` và `>=` chỉ lộ ở đúng ranh giới.
4. Độ phủ chỉ cho biết dòng đã chạy, không cho biết kết quả có được so hay không, và không biết ca nào bị quên.
5. Thấy đỏ chứng minh test thật sự tái hiện bug; sau đó xanh mới có nghĩa là đã sửa.
</details>
