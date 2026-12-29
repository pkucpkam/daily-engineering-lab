# ARCH-15 · Đáp án — Tích hợp hệ thống ngoài: webhook, API đối tác, trao đổi file

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Chưa gửi được gì: gửi lại được, cùng mã. (b) UNKNOWN: hỏi trạng thái. (c) REJECTED: không gửi lại. (d) UNKNOWN: 502 do máy trung gian trả, máy phía sau có thể đã làm. (e) UNKNOWN và cảnh báo: mã lạ không được đoán.

Sai phổ biến: coi (e) là thành công vì HTTP 200. Nhiều đối tác luôn trả 200 và để kết quả thật trong body.
</details>

### E2
<details><summary>Xem đáp án</summary>

Sinh mã → lưu `CREATED` → commit → gọi → cập nhật kết quả. Gọi trước khi commit: tiến trình chết hoặc rollback thì tiền đã đi mà DB không có dòng nào, không ai biết để hỏi lại. Đồng thời connection DB bị giữ suốt lời gọi.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) 200 sau khi commit. (b) 200. (c) 401. (d) 5xx (ví dụ 503) để họ gửi lại; tuyệt đối không 200. (e) 200, và đếm lại để biết.
</details>

### E4
<details><summary>Xem đáp án</summary>

(1) Gửi lại nguyên request bất cứ lúc nào, chỉ cần sửa timestamp trong header cho mới. (2) Đổi `event-id` để qua bước chống trùng, làm một sự kiện "đã thanh toán" được xử lý nhiều lần. Sửa: ký cả ba.
</details>

### E5
<details><summary>Xem đáp án</summary>

Một timeout: 1. Gửi lại cùng mã: 1. Gửi lại mã mới: 2.

Đổi thành `equals`: **không test nào đỏ**. Kết quả đúng sai y hệt; chỉ khác *thời gian chạy*. Lỗ hổng kiểu này không lộ ra bằng test chức năng, nên phải bắt bằng review hoặc quy tắc phân tích tĩnh.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
boolean valid = false;
for (byte[] secret : secrets) {
    valid |= MessageDigest.isEqual(sign(secret, …), received);
}
```
Dùng `|=` và không dừng sớm để thời gian không cho biết khóa nào khớp. Quy trình: thêm khóa mới ở bên nhận → bên gửi chuyển sang ký bằng khóa mới → chờ hết thời gian gửi lại của đối tác → bỏ khóa cũ. Đảo hai bước đầu thì mọi webhook bị từ chối.
</details>

### E7
<details><summary>Xem đáp án</summary>

Các bước: đọc hết → dòng cuối phải bắt đầu bằng `TOTAL` → so số dòng → so tổng tiền → mới trả kết quả. Tiền là `long` hoặc `BigDecimal`. Chống xử lý lại: lưu `(tên file, checksum)` với ràng buộc unique, *cùng transaction* với việc nạp dữ liệu.

File trống (0 byte) khác với "không có giao dịch" (chỉ có `TOTAL;0;0`). Trường hợp đầu là lỗi truyền.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Webhook cho biết 1.189 giao dịch đầu *đã thành công* dù ta ghi FAILED; 15 cái còn lại chưa rõ. 615 lần bấm lại cũng thành công. Người bấm lại mà lần đầu cũng thành công thì bị trừ hai lần. Số đó **tối đa 615** và ít nhất khoảng 600 (615 trừ 15 chưa rõ), *với giả định* mỗi người bấm lại một lần và mọi webhook là của nhóm 1.204. Số chính xác phải khớp từng cặp bằng mã khách, số tiền và file đối soát.

Còn khoảng 574 khách (1.189 − 615) bị trừ một lần nhưng thấy "thất bại": đơn của họ chưa được giao. Nhóm này thường bị quên vì ít gọi hơn.

**2.** (i) Timeout ghi thành FAILED. (ii) Cho sinh mã mới khi mã cũ chưa rõ kết quả. (iii) Bỏ qua webhook báo thành công vì "đã FAILED": hệ đã được báo sự thật 1.189 lần và đã vứt đi.

**3.** Không: cùng mã, nên đối tác nhận ra (cần xác nhận họ lũy đẳng). Hại khác: nhân tải lên gấp bốn vào một hệ đang chậm, có thể kéo dài sự cố ([INC-11](../../../03-production-troubleshooting/incident-labs/11-retry-storm/README.md)).

**4.**
1. Tắt nút "Thử lại" cho giao dịch chưa rõ. Dừng chảy máu trước.
2. Chạy job: với 1.204 mã, hỏi trạng thái từ đối tác, đối chiếu với webhook đã lưu.
3. Khớp cặp trùng (cùng khách, cùng đơn, hai mã đều thành công theo *đối tác*). Bằng chứng để hoàn: cả hai mã có trạng thái thành công từ API hoặc file đối soát, không phải lời khách kể hay log của ta.
4. Hoàn tiền bằng khóa `refund-{mã}` để job chạy lại không hoàn hai lần. Nhóm 574: chuyển đơn sang đã thanh toán.
5. Báo khách chủ động, trước khi họ gọi: "Chúng tôi ghi nhận giao dịch của bạn lúc 14:xx bị trừ hai lần; khoản thừa sẽ được hoàn trong N ngày, bạn không cần làm gì."

**5.** Thêm UNKNOWN; màn hình ghi "Đang xác nhận với ngân hàng, đừng thanh toán lại", tự cập nhật. Unique index theo `order_id` cho giao dịch còn sống (`SENT`, `UNKNOWN`, `DONE`) để không thể có hai mã cùng lúc. Webhook được quyền chuyển UNKNOWN → DONE; nếu gặp FAILED mà nhận "succeeded" thì *báo động*, không bỏ qua.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Timeout chỉ nói ta không nhận được trả lời; việc có thể đã xong. Ghi UNKNOWN → hỏi trạng thái bằng cùng mã → có thì DONE, chắc chắn chưa có thì gửi lại cùng mã → quá hạn thì chuyển người xử lý.
2. Parse rồi ghi lại JSON làm đổi byte nên chữ ký sai. Ký timestamp để không gửi lại được request cũ; ký mã sự kiện để không lách được chống trùng.
3. 200: trả lỗi thì đối tác gửi mãi. Chỉ trả 200 sau khi sự kiện đã commit vào DB.
4. Đủ: đổi tên sau khi ghi xong hoặc có file báo hiệu, cộng dòng tổng số dòng và số tiền. Chưa xử lý: lưu tên và checksum với ràng buộc unique.
5. Giữ ngôn ngữ của đối tác ở ngoài code nghiệp vụ, đổi đối tác chỉ sửa adapter. Mã lạ thành UNKNOWN kèm cảnh báo.
</details>
