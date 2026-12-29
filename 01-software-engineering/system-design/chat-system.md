---
id: SD-08
title: "Hệ thống chat realtime"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [DIST-07, DIST-08, LNX-07, PAT-10]
related_existing: []
last_updated: 2026-12-29
---

# SD-08 · Hệ thống chat realtime

> **TL;DR** — Chat khó ở **kết nối giữ lâu** và **người nhận không có mặt**, không khó ở số tin nhắn.
> - Lưu tin trước, đẩy sau. WebSocket chỉ là đường nhanh; đường đúng là *đồng bộ theo số thứ tự*.
> - Mỗi cuộc trò chuyện có một bộ đếm `seq`. Client chỉ cần nhớ "tôi có tới số mấy" là tự bù được mọi thứ đã lỡ.
> - Tin tới trùng thì bỏ theo `client_message_id`.
> - Deploy một máy gateway là ngắt 100.000 kết nối cùng lúc: phải thiết kế cho cơn bão kết nối lại.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [DIST-08](../distributed-systems/08-kafka-architecture/README.md), [LNX-07](../../02-devops-and-cloud/linux-networking/07-epoll-io-multiplexing/README.md), [PAT-10](../patterns/fan-out-write-vs-read.md) |

**Phạm vi bắt buộc**
- kết nối giữ lâu, định tuyến tới đúng máy
- thứ tự, chống trùng, đồng bộ sau khi mất mạng
- nhóm lớn, đã đọc, đang online
- thông báo đẩy khi offline

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Hai người trong cùng cuộc trò chuyện nối tới hai máy khác nhau thì tin đi thế nào? → §5.1
- Mất mạng 10 phút rồi có lại, làm sao không mất và không trùng tin? → §5.2
- Vì sao "đang online" có thể tốn hơn chính tin nhắn? → §5.4

**Gói đầu ra**
- [x] Toàn bộ file này theo [system-design-template](templates/system-design-template.md)
- [x] Estimation có số, ≥ 1 sơ đồ Mermaid, mục trade-off

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Statement
Người dùng nhắn 1-1 và nhóm tới 500 người. Tin hiện gần như tức thì khi cả hai đang mở ứng dụng; ai tắt máy thì nhận thông báo và thấy đủ tin khi mở lại. Một người dùng nhiều thiết bị cùng lúc.

## 2. Requirements
**Chức năng:** gửi/nhận 1-1 và nhóm; lịch sử; đã gửi/đã nhận/đã đọc; đang online; nhiều thiết bị; thông báo đẩy; gửi ảnh qua object storage.
**Phi chức năng:** tin đã báo "đã gửi" thì **không được mất**; p99 dưới 500 ms giữa hai người đang online; đúng thứ tự *trong một cuộc trò chuyện*; sẵn sàng 99,95%.
**Không làm:** gọi thoại/video; nhóm trên 500 người (kênh phát tin là bài toán khác); mã hóa đầu cuối (nêu ảnh hưởng ở §8).

**Câu nên hỏi lại:** "Thứ tự toàn hệ thống hay trong một cuộc trò chuyện?" Chỉ cần trong một cuộc trò chuyện. Câu trả lời này bỏ đi phần khó nhất.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Người dùng mỗi ngày | giả định | 10 triệu |
| Kết nối đồng thời lúc đỉnh | 15% × 1,3 thiết bị | ~2 triệu |
| Tin gửi | 40 tin/người/ngày | 400 triệu/ngày ≈ 4.600/s, đỉnh ×5 ≈ 23.000/s |
| Tin *giao* | trung bình 4 người nhận | đỉnh ≈ 92.000/s |
| Dung lượng | 400M × 300 B | 120 GB/ngày ≈ 44 TB/năm, chưa nhân bản |
| Bộ nhớ kết nối | 2 triệu × ~20 KB (giả định) | ~40 GB trên toàn cụm |
| Máy gateway | 100.000 kết nối/máy | 20 máy, cộng dự phòng → 26 |

Kết luận: 23.000 lượt ghi/s và 44 TB/năm vượt một PostgreSQL thoải mái → lưu trữ phải chia được theo cuộc trò chuyện. Nhưng thứ quyết định số máy là **2 triệu kết nối**, không phải CPU.

## 4. Architecture Design + API
```mermaid
flowchart LR
    A[App người gửi] <-->|WebSocket| G1[Gateway 1]
    B[App người nhận] <-->|WebSocket| G2[Gateway 2]
    G1 --> M[Message service]
    M --> S[("Kho tin<br/>chia theo conversation_id")]
    M --> K["Kafka<br/>khóa = conversation_id"]
    K --> F[Fan-out]
    F --> R[("Redis: user → gateway")]
    F --> G2
    F -->|không có kết nối nào| P["Push: APNs, FCM"]
    A -.->|"HTTP: đồng bộ, lịch sử"| M
```
```text
WebSocket, client → server
  {"type":"send","clientMessageId":"uuid","conversationId":"c1","body":"xin chào"}
  {"type":"read","conversationId":"c1","seq":1042}
WebSocket, server → client
  {"type":"ack","clientMessageId":"uuid","seq":1043}
  {"type":"message","conversationId":"c1","seq":1043,"from":"u7","body":"…"}
HTTP
  GET /v1/conversations/c1/messages?after=1042&limit=200     bù tin đã lỡ
  GET /v1/sync?cursor=…                                      cuộc trò chuyện nào có tin mới
```

**Vì sao WebSocket?** Hỏi định kỳ mỗi 3 giây với 2 triệu client là 670.000 request/s, gần như tất cả trả về trống. SSE cũng đẩy được từ server và tự nối lại, nhưng chỉ một chiều; chat gửi nhiều nên một kênh hai chiều gọn hơn.

```sql
message(conversation_id, seq, sender_id, client_message_id, body, created_at)
  PRIMARY KEY (conversation_id, seq)
  UNIQUE (conversation_id, client_message_id)
conversation(id, last_seq)
member(conversation_id, user_id, last_read_seq)
```

## 5. Deep Dive

### 5.1 Tin đi từ máy này sang máy kia
1. Gateway 1 chuyển tin cho message service.
2. Message service cấp `seq`, **lưu**, rồi mới trả `ack`. Từ lúc này tin không mất nữa.
3. Sự kiện vào Kafka với khóa `conversation_id`: thứ tự trong cuộc trò chuyện được giữ.
4. Fan-out tra Redis xem người nhận nối ở gateway nào, và gọi gateway đó. Người có ba thiết bị thì có ba kết nối, có thể ở ba máy.
5. Không có kết nối nào thì gửi push.

Bảng Redis `user → gateway` có hạn sống (TTL) và được gia hạn bởi heartbeat. Nó **có thể sai**: gateway vừa chết, bản ghi còn. Không sao, vì bước 4 chỉ là *đường nhanh*. Tin đã nằm trong kho và client sẽ tự bù (§5.2). Nhờ vậy cả đoạn 3–5 không cần bảo đảm giao đúng một lần.

### 5.2 Mất mạng 10 phút
`seq` tăng liên tục trong mỗi cuộc trò chuyện: 1040, 1041, 1042. Client nhớ số lớn nhất *liên tục* mà nó có.

- **Kết nối lại:** gọi `/sync`, với mỗi cuộc trò chuyện có `last_seq` lớn hơn thì lấy `?after=1042`.
- **Đang online mà nhận 1045 trong khi mới có 1042:** có lỗ. Lấy bù 1043–1044 trước khi hiện, hoặc hiện kèm chỗ trống.
- **Gửi lại vì không thấy ack:** cùng `clientMessageId` → ràng buộc unique → server trả lại đúng `seq` cũ. Không trùng.

Đây là phần quan trọng nhất của thiết kế: **không cần biết vì sao tin bị lỡ** (mất mạng, gateway chết, Redis sai, app bị hệ điều hành tắt). Mọi nguyên nhân có chung một cách chữa.

**Cấp `seq` thế nào?** `UPDATE conversation SET last_seq = last_seq + 1 … RETURNING last_seq` trong cùng transaction với việc chèn tin. Mỗi cuộc trò chuyện là một dòng riêng nên chỉ tranh chấp trong nội bộ nhóm đó. Nhóm 500 người nhắn liên tục 50 tin/s vẫn trong khả năng của một dòng. Không dùng giờ của client: đồng hồ điện thoại sai là chuyện thường ([DIST-07](../distributed-systems/07-time-clocks-ordering/README.md)).

### 5.3 Nhóm và "đã đọc"
Nhóm 500 người, mỗi tin là 500 lần giao. Lưu tin **một lần** theo cuộc trò chuyện (đọc mới gom), không chép vào 500 hộp thư. Chỉ phần *đẩy* là nhân lên.

"Đã đọc" chỉ là một con số cho mỗi thành viên: `last_read_seq`. Không lưu "ai đã đọc tin nào". Số chưa đọc = `last_seq − last_read_seq`. Trong nhóm lớn, mở nhóm lên là 500 sự kiện "đã đọc" gửi cho 500 người: 250.000 lần giao. Vì vậy với nhóm trên 50 người thì gộp mỗi vài giây, hoặc chỉ gửi khi có người bấm xem.

### 5.4 "Đang online" đắt hơn tin nhắn
Mỗi người có 200 liên hệ. Đi thang máy mất sóng 10 giây là một lần offline và một lần online: 400 thông báo. Với 2 triệu kết nối, mỗi kết nối chập chờn 1 lần/giờ: 2.000.000 × 400 / 3.600 ≈ **222.000 thông báo/s**, gấp hơn hai lần tin nhắn lúc đỉnh.

Giảm bằng cách: chỉ gửi trạng thái của người *đang hiện trên màn hình*; chờ 30–60 giây rồi mới coi là offline; và chấp nhận sai. Đây là dữ liệu không ai chết vì trễ, nên đừng lưu vào kho bền.

### 5.5 Deploy và cơn bão kết nối lại
Tắt một gateway là 100.000 client cùng nối lại trong một giây, mỗi client bắt tay TLS, xác thực, gọi `/sync`. Phần còn lại của cụm có thể đổ theo.

- Client chờ **ngẫu nhiên** 0–30 giây, tăng dần theo số lần thất bại.
- Gateway rút tải từ từ: gửi "hãy nối lại" cho 1% kết nối mỗi giây, mất khoảng 100 giây.
- Giới hạn tốc độ *nhận kết nối mới* ở mỗi máy.
- Giữ 25% dự phòng để chịu mất vài máy.

Gateway nên thật mỏng, ít phải deploy. Đặt logic hay đổi ở message service.

## 6. Bottlenecks
1. **Số kết nối mỗi máy:** giới hạn file descriptor, bộ nhớ đệm TLS. Virtual thread hoặc mô hình event loop đều được; một platform thread cho mỗi kết nối thì không.
2. **Nhóm nóng:** một partition Kafka nhận mọi tin của nhóm đó. Giới hạn tốc độ gửi theo nhóm.
3. **`/sync` buổi sáng:** hàng triệu người mở app cùng giờ. Trả về danh sách cuộc trò chuyện có thay đổi trước, nội dung lấy khi mở.
4. **Lịch sử:** hầu hết lượt đọc là tin trong vài ngày gần đây. Chia theo `(conversation_id, tháng)`, dữ liệu cũ xuống kho rẻ.

## 7. Failure Handling
| Hỏng | Người dùng thấy | Xử lý |
| :--- | :--- | :--- |
| Gateway chết | nối lại sau vài giây | client bù theo `seq` |
| Redis mất | tin tới chậm hơn | client hỏi `/sync` mỗi 30 giây khi nghi ngờ; dựng lại bảng từ heartbeat |
| Kafka chậm | tin "đã gửi" nhưng bên kia nhận trễ | tin đã lưu, không mất |
| Kho tin của một nhóm máy chết | không gửi được ở *một phần* cuộc trò chuyện | app giữ tin ở trạng thái "đang gửi", gửi lại cùng mã |
| Push không tới | không có thông báo | push là nỗ lực tốt nhất; mở app vẫn đủ tin |

Kết nối "nửa sống": điện thoại đổi từ Wi-Fi sang 4G, server vẫn tưởng còn kết nối. Heartbeat 30 giây, mất 2 lần thì đóng.

Chỉ số: p99 từ lúc gửi tới lúc giao (chia online/offline), số lần client phải bù lỗ, số kết nối mỗi máy, tốc độ kết nối mới, độ trễ consumer.

## 8. Trade-offs
- **Lưu trước rồi mới ack:** thêm vài ms, đổi lấy lời hứa "đã gửi là không mất".
- **Thứ tự theo cuộc trò chuyện** thay vì toàn cục: đủ dùng, chia được máy.
- **Bù theo `seq`** thay vì cố giao đúng một lần qua WebSocket: đơn giản hơn nhiều và chịu được mọi kiểu hỏng.
- **Kho tin:** Cassandra/ScyllaDB hợp kiểu ghi nối tiếp theo khóa, nhưng cấp `seq` liên tục và ràng buộc unique cần giao dịch có điều kiện, đắt hơn. PostgreSQL chia theo `conversation_id` dễ đúng hơn, phải tự lo việc chia. Bắt đầu với PostgreSQL trừ khi đội đã biết vận hành loại kia.
- **Mã hóa đầu cuối** sẽ lấy đi: tìm kiếm trên server, kiểm duyệt nội dung, xem trước trong push; và thêm bài toán khóa cho nhiều thiết bị.

## 9. Final Summary
Lưu trước, đẩy sau. Đẩy có thể hỏng; `seq` sửa mọi thứ. Kết nối là tài nguyên đắt nhất, và cơn bão nối lại là sự cố chắc chắn sẽ gặp.

**Tự kiểm tra:** (1) Người dùng gửi tin, server đã lưu nhưng `ack` mất trên đường. Kể tiếp từng bước. (2) Tăng nhóm tối đa từ 500 lên 200.000 người: phần nào gãy trước? (3) Redis `user → gateway` trả về máy đã chết. Tin có mất không?
<details><summary>Gợi ý</summary>

(1) App không thấy ack → gửi lại cùng `clientMessageId` → unique chặn → server trả `seq` cũ → app hiện "đã gửi". Người nhận chỉ thấy một tin.

(2) Fan-out: mỗi tin là 200.000 lần giao. Chuyển sang kênh: người đang mở mới nhận đẩy, còn lại đọc khi vào. Danh sách thành viên và "đang online" cũng phải bỏ hoặc lấy mẫu.

(3) Không. Tin đã ở trong kho. Người nhận nối tới máy khác sẽ gọi `/sync` và lấy phần thiếu. Nếu họ vẫn đang nối mà bảng Redis sai, tin tới trễ cho tới lần kiểm lỗ kế tiếp: đây là lý do cần `/sync` định kỳ thưa, không chỉ lúc nối lại.
</details>
