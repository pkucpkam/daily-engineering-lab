# DIST-12 · Đáp án — Saga

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Bù được: tạo đơn, giữ kho, trừ điểm, authorize. Pivot: capture. Thử mãi: vận đơn, hóa đơn, email. Thứ tự: tạo đơn → giữ kho → trừ điểm → authorize → **capture** → hóa đơn → vận đơn → email. Hóa đơn điện tử đã phát hành phải hủy theo quy định, nên đặt sau pivot.
</details>

### E2
<details><summary>Xem đáp án</summary>

Ghế: nhả ghế; người khác đã thấy hết chỗ và bỏ đi. Điểm: cộng lại; điểm có thể đã hết hạn trong lúc đó. SMS: gửi tin xin lỗi; không thu hồi được. Chuyển khoản: yêu cầu hoàn; phụ thuộc bên kia, mất nhiều ngày → phải là bước cuối cùng.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Lost update → semantic lock. (b) Dirty read → chỉ tính đơn sau pivot. (c) Không phải dị thường của saga nếu giữ kho là `UPDATE … WHERE available >= n` trong một transaction cục bộ: một bên thắng.
</details>

### E4
<details><summary>Xem đáp án</summary>

Chỉ được chờ. Coordinator có thể đã ghi quyết định *commit* và bên kia đã commit. Tự rollback là phá tính nguyên tử. Vì vậy khóa treo tới khi coordinator hồi phục hoặc DBA quyết tay.
</details>

### E5
<details><summary>Xem đáp án</summary>

Bất biến: `available + reserved + sold = tồn ban đầu`; `reserved = 0` khi mọi saga kết thúc; mọi đơn `COMPLETED` có đúng một lần trừ; mọi đơn `CANCELLED` có số tiền ròng bằng 0. Sai thường gặp: kiểm tra bất biến khi vẫn còn saga đang chạy.
</details>

### E6
<details><summary>Xem đáp án</summary>

Không tombstone: release thấy không có gì → bỏ qua; reserve đến sau → giữ hàng mãi mãi. Có tombstone: reserve `INSERT … ON CONFLICT DO NOTHING` trả 0 dòng và trạng thái là `CANCELLED` → trả lời thất bại.
</details>

### E7
<details><summary>Xem đáp án</summary>

`PENDING`/`RESERVING_STOCK`/`CHARGING`: ghi `cancel_requested = true`, trả 202; khi bước hiện tại trả lời, rẽ sang nhánh bù (đã trừ tiền thì hoàn). `CREATING_SHIPMENT` trở đi: từ chối, hướng dẫn trả hàng. Kết thúc: 409. Không hủy ngay trong `CHARGING` vì chưa biết tiền đã đi hay chưa.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 4,2% kho: `OrderCancelled` tới trước khi giữ kho được xử lý (hoặc trước khi reservation được tạo) → "không thấy thì bỏ qua" → giữ mãi. 310 đơn: timeout 5 s coi là thất bại trong khi PSP xong ở giây 6–11. 87 đơn: bước hoàn tiền không lũy đẳng, sự kiện giao lại. Hai key khác nhau: sự kiện của cùng một đơn nằm ở hai topic/partition, không có thứ tự chung.
2. Không nơi nào biết trạng thái cả luồng; mỗi service đều "làm đúng" phần mình.
3. Tombstone; timeout → `UNKNOWN` + hỏi lại PSP; khóa hoàn tiền `refund-{orderId}`; key = orderId ở mọi topic (giúp trong từng topic, không giữa các topic); mọi consumer kiểm tra trạng thái và version.
4. Kho: join reservation `RESERVED` với đơn kết thúc > 1 giờ → trả. Tiền: đơn `CANCELLED` có capture và không có refund → hoàn, có người duyệt. Hoàn đôi: danh sách cho kế toán. Chạy đối soát này *hằng ngày*, giữ lại mãi.
5. Nên: 5 bước, có nhánh tiền. Order service làm orchestrator. Các sự kiện phụ (email, phân tích) giữ choreography. Chuyển sau khi vá các lỗi trên, vì chúng cũng sẽ xảy ra với orchestration.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Isolation: người khác thấy trạng thái giữa chừng.
2. Bước quyết định; capture tiền.
3. Thử lại lũy đẳng → cảnh báo → người xử lý.
4. Lệnh hủy có thể tới trước lệnh làm.
5. Giữ khóa khi chờ, coordinator chết thì kẹt; độ sẵn sàng nhân nhau; công nghệ không hỗ trợ.
</details>
