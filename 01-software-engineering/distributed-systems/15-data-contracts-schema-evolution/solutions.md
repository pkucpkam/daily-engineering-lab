# DIST-15 · Đáp án — Hợp đồng dữ liệu

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) FULL. (b) Chỉ FORWARD: cho phép null **không** đồng nghĩa có default. (c) Chỉ BACKWARD: reader cũ cần `amount` mà không có. (d) Chỉ BACKWARD: reader mới (`long`) đọc được `int`; reader cũ (`int`) không đọc được `long`. (e) Không chiều nào. Thêm `aliases` thì được BACKWARD.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Tùy ý. (b) Producer trước, và consumer mới không được đọc lại tin cũ. (c), (d), (e có alias): consumer trước, xong **tất cả** rồi mới tới producer.
</details>

### E3
<details><summary>Xem đáp án</summary>

`amount = 3`, không lỗi, còn thừa byte không ai để ý. Đúng writer schema: `amount = 90000`. Vì vậy id schema phải đi cùng từng tin.
</details>

### E4
<details><summary>Xem đáp án</summary>

Consumer cũ thấy nội dung ghi chú nằm trong `coupon` và có thể đem đi kiểm tra mã giảm giá. Không lỗi, vì số hiệu và dạng mã hóa đều khớp. Đúng: `reserved 3; reserved "coupon";` rồi dùng số mới cho `note`.
</details>

### E5
<details><summary>Xem đáp án</summary>

So với v1:

| Schema | Đọc được dữ liệu v1 (backward) | v1 đọc được dữ liệu nó (forward) |
| :--- | :---: | :---: |
| `order-v2-optional` | ✅ | ✅ |
| `order-bad-required` | ❌ | ✅ |
| `order-bad-rename` | ❌ | ❌ |
| `order-rename-alias` | ✅ | ❌ |
| `order-bad-type` | ❌ | ❌ |
| `order-removed` | ✅ | ❌ |

(Hàng thứ bảy là chính v1.)
</details>

### E6
<details><summary>Xem đáp án</summary>

`lab/solutions/.../TransitiveSolutionTest.java`. Lộ ra khi: service mới bật với `auto.offset.reset=earliest`; reset offset để tính lại; topic compact còn giữ tin rất cũ cho khóa ít thay đổi.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
var result = SchemaCompatibility.checkReaderWriterCompatibility(reader, writer).getResult();
assertThat(result.getIncompatibilities())
    .as("%s không đọc được dữ liệu ghi bằng %s", readerName, writerName)
    .isEmpty();   // mỗi phần tử có type, message, location: đủ để chỉ ra trường
```
Chạy cả hai chiều với *mọi* phiên bản đã phát hành, tức `FULL_TRANSITIVE`. Quy trình: phát hành thì copy schema vào `released/` với số mới, không bao giờ sửa file cũ.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Không consumer nào báo lỗi: `amount` vẫn là số. Báo cáo doanh thu tăng khoảng 8–10% từ giờ deploy. Hoàn tiền tính sai. Kho dữ liệu đọc lại Chủ nhật: cùng một cột chứa hai ý nghĩa, không có gì để phân biệt. Đây là kiểu hỏng tệ nhất.

**2.** Không đụng `amount`. Thêm `eventVersion`, `netAmount`, `taxAmount`, `grossAmount` (số nguyên theo đơn vị nhỏ nhất) và `currency`. Ghi định nghĩa từng trường.

**3.** Expand–contract: khóa phân vùng và cấu trúc không đổi, chỉ thêm trường. Topic mới buộc 6 group chuyển offset, tốn hơn mà không được thêm gì.

**4.**
| Bước | Đi tiếp khi | Quay lại |
| :--- | :--- | :--- |
| Viết JSON Schema cho hiện trạng, test CI | mọi tin 24 giờ qua hợp lệ | bỏ test |
| Producer ghi thêm trường mới, giữ `amount` cũ | `netAmount == amount` ở 100% tin | tắt cờ |
| Từng consumer chuyển sang trường mới; **thiếu thì suy từ `amount`** | số liệu hai cách khớp nhau | tắt cờ từng consumer |
| Bán hàng ngoại tệ | cả 6 group đã chuyển | chưa bật thị trường mới |
| Bỏ `amount` | xem câu 6 | ghi lại trường |

Bước 4 phải chờ bước 3: consumer cũ không biết `currency` sẽ cộng USD vào VND.

**5.** Tìm qua địa chỉ client trong `kafka-consumer-groups.sh --describe --members`, ACL, lịch sử tạo group. Không ra: thông báo có thời hạn, rồi chặn thử trong giờ hành chính 15 phút xem ai kêu. Từ đó bắt buộc đăng ký chủ sở hữu.

**6.** Khi cả 6 group đã chuyển **và** đã qua 30 ngày kể từ tin cuối cùng chỉ có `amount`, hoặc kho dữ liệu đã có luật xử lý tin cũ.

**7.** Đối soát tổng tiền theo ngày giữa DB đơn hàng và từng nơi nhận; tỷ lệ tin thiếu trường mới; so doanh thu theo giờ trước và sau mỗi bước.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Tin đã phát vẫn nằm trong topic theo thời hạn giữ; bản cũ giờ phải đọc chúng.
2. Backward: code mới đọc dữ liệu cũ, consumer trước. Forward: code cũ đọc dữ liệu mới, producer trước.
3. Byte chỉ có giá trị nối nhau, không có tên hay dấu phân cách; kiểu trùng hợp là đọc được.
4. Byte magic và id schema. Registry chết: consumer đang chạy dùng cache; khởi động mới hoặc id mới thì lỗi.
5. Thêm tên mới có default và ghi cả hai → chuyển từng consumer → chờ hết tin cũ → bỏ tên cũ.
</details>
