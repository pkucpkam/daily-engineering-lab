# ARCH-13 · Đáp án — DDD vừa đủ

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Value object: địa chỉ *trên đơn* (bản chụp lúc đặt, khách chuyển nhà thì đơn cũ không đổi), khoảng thời gian, số tiền, tọa độ. Entity: tài khoản ngân hàng, ghế.

Tùy ngữ cảnh: địa chỉ trong *sổ địa chỉ* của khách có thể là entity (sửa, đặt mặc định). Ghế là entity khi bán vé theo ghế, còn với vé đứng thì chỉ có số lượng. Cùng một thứ ngoài đời, khác context thì khác loại.
</details>

### E2
<details><summary>Xem đáp án</summary>

Điều trị: chỗ nằm có thể nhận bệnh nhân (`BedSlot`, trống hoặc có người). Tài chính: mức giá theo ngày (`RoomRate`). Thiết bị: tài sản có số seri, lịch bảo trì (`BedAsset`). Nối nhau bằng mã giường.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) **Chung**: hai người (hai tab) cùng thêm dòng thứ 50 thì vỡ luật. (b) **Tách**: không luật nào nối chúng; chung thì bài viết hot luôn xung đột. (c) Luật nằm ở *từng ghế*, nên mỗi ghế một aggregate, hoặc unique constraint `(showtime, seat)`. (d) Luật nối *các lượt đặt với nhau*, nên cần thứ gì đó giữ chung: aggregate theo *(phòng, ngày)* là vừa đủ nhỏ; hoặc exclusion constraint của PostgreSQL.

Sai phổ biến ở (d): mỗi lượt đặt một aggregate rồi kiểm tra bằng SELECT trước khi ghi. Hai người cùng thấy trống.
</details>

### E4
<details><summary>Xem đáp án</summary>

Lệnh: `SendInvoice`, `CancelOrder` (có thể bị từ chối). Event: `PaymentReceived`, `StockReserved`. `OrderUpdated` đúng thì quá khứ nhưng vô nghĩa về nghiệp vụ: bên nhận phải tự so sánh xem cái gì đổi. Tách thành `OrderAddressChanged`, `OrderCancelled`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Cả 20 đọc version 0. Người đầu ghi thành công, version thành 1. 19 người còn lại vẫn cầm version 0 nên đều thua. Luôn có đúng một người thắng mỗi vòng.

Thử lại đồng loạt: vòng 1 có 20 lần ghi, vòng 2 có 19, …: 20 + 19 + … + 1 = **210** lần ghi cho 20 đơn hàng không liên quan gì nhau. Với *n* người là *n(n+1)/2*. Đó là trường hợp xấu nhất, khi mọi người luôn đọc cùng lúc.
</details>

### E6
<details><summary>Xem đáp án</summary>

`lab/solutions/.../CreditLimitSolutionTest.java`. Hai điểm chính: luật thuộc aggregate mới `CreditAccount`; lưu theo `orderId` nên gọi trùng không trừ hai lần và trả lại đúng số.

Biến thể: khách có hàng nghìn đơn mở thì giữ `Map` trong aggregate là quá to. Khi đó lưu `used` cùng `@Version`, còn các khoản giữ nằm ở bảng riêng với unique `(account, order)`, ghi trong cùng transaction.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
// Aggregate: chỉ luật
void cancel(String reason) {
    if (status == SHIPPED) throw new IllegalStateException("đã giao, dùng quy trình trả hàng");
    if (status == CANCELLED) return;                 // gọi trùng thì thôi
    boolean needRefund = status == PAID;
    status = CANCELLED; this.reason = reason;
    events.add(new OrderCancelled(id, quantities(), needRefund ? paymentId : null));
}
// Application service: nạp, gọi, lưu, outbox. Hết.
// Kho, hoàn tiền, email: mỗi bên một listener, thử lại độc lập, lũy đẳng theo orderId
```
Lỗi ở bản gốc: (1) hoàn tiền xong, `save` lỗi → tiền đã trả mà đơn vẫn PAID, bấm hủy lần nữa hoàn lần hai. (2) `release` lỗi → tùy có transaction hay không, đơn hủy mà hàng bị giữ mãi. (3) SMTP chậm 30 giây → giữ transaction và connection 30 giây; lỗi mail làm rollback cả việc hủy trong khi tiền đã hoàn.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Đúng ngay: một ghế bán một lần; vé đã xuất không đổi. Gần đúng ngay: tối đa 8 vé (có thể kiểm tra lúc thanh toán). Không cần ngay: doanh thu (trễ 1 phút). Nhả ghế: ghế quá hạn coi như trống *khi có người hỏi*, không cần job chạy đúng giây.

**2.** 300 ghế chung một version: hai người chọn hai ghế khác nhau vẫn xung đột. Hàng nghìn người đọc cùng version, mỗi "vòng" chỉ một người thắng.

**3.**
| Cách | Xung đột | Luật khó giữ |
| :--- | :--- | :--- |
| Mỗi (suất, ghế) một aggregate | chỉ khi cùng ghế: xung đột *thật* | tối đa 8 vé, ghế liền nhau |
| Mỗi (suất, hàng ghế) | trung bình | liền nhau dễ giữ; tối đa 8 vé vẫn khó |
| Hàng đợi vào suất, xử lý tuần tự | không có | thêm hạ tầng; độ trễ |

Chọn cách 1: `UPDATE seat SET held_by=?, held_until=? WHERE showtime=? AND seat=? AND status='FREE' OR held_until<now()` (nhớ đóng ngoặc điều kiện OR).

**4.** Aggregate nhỏ thứ hai: `CustomerQuota(showtime, customer)` giữ số vé. Cùng transaction trong monolith, tranh chấp gần như không có vì mỗi khách một dòng.

**5.** Giữ cả 4 trong một transaction, cập nhật theo *thứ tự mã ghế* để tránh deadlock; số dòng cập nhật khác 4 thì rollback và báo ghế nào đã mất. Đây là sửa 4 aggregate trong một transaction: ngoại lệ có chủ ý, ghi vào ADR.

**6.** ADR cần có: con số 97%, hai phương án bị loại và lý do, ngoại lệ ở câu 5, và điều kiện xem lại (ví dụ khi suất chiếu cần bán theo khu vực thay vì ghế).
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Context là ranh giới *ngôn ngữ và model*; module là ranh giới *code*; microservice là ranh giới *triển khai*. Thường một context ứng với một hoặc vài module, và module có thể thành service sau.
2. Bất biến phải đúng sau mỗi lần ghi nên mọi thứ trong đó phải commit cùng nhau; muốn vậy khi có nhiều người sửa thì phải khóa cả nhóm.
3. To: xung đột giả, nạp nhiều (kho 1/20). Nhỏ: không ai giữ được luật chung (tổng đơn, write skew).
4. Tìm aggregate còn thiếu; nhất quán sau kèm bù trừ; chung transaction khi ít tranh chấp và chấp nhận dính nhau.
5. CRUD ít luật, công cụ nội bộ, phần có thể mua sẵn, hoặc khi chưa ai hiểu nghiệp vụ.
</details>
