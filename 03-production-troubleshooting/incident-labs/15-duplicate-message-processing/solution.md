# INC-15 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
`handle()` sinh `UUID.randomUUID()` *mỗi lần xử lý*. Xử lý lại cùng một đơn cho ra khóa mới, nên cổng thanh toán hiểu đó là một yêu cầu mới. Có idempotency key, nhưng nó nhận diện *lần gọi*, không nhận diện *ý định*.

Kafka giao ít nhất một lần, nên xử lý lại là chuyện **bình thường**, không phải sự cố. Lỗi nằm ở nơi xử lý.

## 2. Bằng chứng
**Đường 1 — chết trước khi commit.** pod-a commit lần cuối ở offset 10, xử lý tới 13 rồi bị thay. pod-b `started, committed offset=10` và làm lại 10–13: các đơn 111, 112, 113, 114.

**Đường 2 — producer gửi lại.** Sự kiện `evt-12` nằm ở *hai* offset, 11 và 20. Đơn 112 vì vậy bị trừ ba lần: `ch_012`, `ch_016`, `ch_025`.

| Đơn | Số lần | Trừ thừa |
| :--- | ---: | ---: |
| order-111 | 2 | 200.000 |
| order-112 | 3 | 100.000 |
| order-113 | 2 | 100.000 |
| order-114 | 2 | 150.000 |
| **Tổng** | 25 giao dịch / 20 đơn | **550.000** |

## 3. Vì sao các đề xuất kia không đủ?
- **Commit từng bản ghi:** thu hẹp cửa sổ từ 5 bản ghi xuống 1, không đóng được: vẫn có thể chết giữa `charge` và `commit`. Không động tới đường 2. Và tốn thêm nhiều lần commit.
- **Commit *trước* khi xử lý:** hết trùng, đổi thành *mất*: đơn không bao giờ được trừ tiền.
- **Khử trùng theo offset:** chặn đường 1, bỏ sót đường 2 vì cùng sự kiện nằm ở hai offset.
- **Producer idempotent:** chỉ chống trùng khi producer *tự* thử lại trong một phiên; ứng dụng gửi lại thì vẫn trùng.

## 4. Xử lý
**Chặn ngay:** tạm dừng consumer (sự kiện vẫn nằm trong Kafka, không mất gì).

**Hoàn tiền:** nhóm giao dịch theo `orderId`, giữ cái đầu, hoàn phần còn lại với khóa `refund-{chargeId}` để chính việc hoàn cũng lũy đẳng.

**Sửa đúng** ([lab/fixed/WalletConsumer.java](./lab/fixed/WalletConsumer.java)): khóa suy ra từ nghiệp vụ, `"charge-" + orderId`. Kết quả chạy: `orders=20 charges=20`, dù log cho thấy vẫn có 25 lượt xử lý.

**Lớp thứ hai, trong DB của mình:** bảng `charge` có `UNIQUE (order_id)`, ghi dòng `PENDING` *trước khi* gọi cổng. Không phụ thuộc thời hạn nhớ khóa của cổng (nhiều cổng chỉ nhớ 24 giờ, trong khi có người tua lại offset sau 3 ngày).

**Thứ ba:** tắt tử tế: nhận SIGTERM thì ngừng poll, làm xong, commit, rồi thoát. Giảm số lần làm lại; *không thay thế* được lũy đẳng.

## 5. Phòng ngừa
- Đối soát hằng ngày: `số giao dịch thành công ≠ số đơn đã trả` → alert. Sẽ bắt được lỗi này trong một ngày.
- Test bắt buộc cho mọi consumer: gọi `handle(event)` hai lần, khẳng định trạng thái cuối giống gọi một lần.
- Quy tắc review: thấy `randomUUID()` gần chữ `idempotency` thì dừng lại hỏi.
- Đo số sự kiện trùng bị chặn; số này bằng 0 mãi cũng đáng nghi.

## 6. Kiến thức liên quan
[DIST-10 · Delivery semantics](../../../01-software-engineering/distributed-systems/10-delivery-semantics/README.md) · [Pattern: Idempotent consumer](../../../01-software-engineering/patterns/idempotent-consumer.md) · [SD-07 · Payment](../../../01-software-engineering/system-design/payment-system.md)
</details>
