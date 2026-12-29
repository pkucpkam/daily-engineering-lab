---
id: SD-10
title: "Hệ thống nhiều region: dự phòng thảm họa và active-active"
domain: 01-software-engineering/system-design
phase: Y3Q2
kind: design
status: draft
prerequisites: []
related_lessons: [DIST-02, DIST-03, DIST-06, DIST-07, DIST-14, DB-16, SEC-08, LEAD-01, LEAD-06]
related_existing: []
last_updated: 2026-12-29
---

# SD-10 · Hệ thống nhiều region: dự phòng thảm họa và active-active

> **TL;DR** — Nhiều region là đánh đổi với **tốc độ ánh sáng**, không phải với ngân sách.
> - Hỏi trước: vì *chết region*, vì *người dùng ở xa*, hay vì *luật dữ liệu*? Ba lý do cho ba thiết kế.
> - RPO bằng 0 giữa hai châu lục nghĩa là mỗi lần ghi chờ thêm một vòng đi về, khoảng 160 ms.
> - Cách dùng được cho đa số: mỗi bản ghi có **một region chủ**. Mọi nơi đọc, một nơi ghi.
> - Chuyển region là lúc nguy hiểm nhất: hai bên cùng tưởng mình là chủ thì dữ liệu rẽ nhánh.
> - Kế hoạch chưa diễn tập thì chưa có kế hoạch.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 3 · Q2 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [DIST-02](../distributed-systems/02-cap-pacelc/README.md), [DIST-06](../distributed-systems/06-raft-consensus/README.md), [LEAD-01](../tech-leadership/01-architecture-from-quality-attributes/README.md), [LEAD-06](../tech-leadership/06-cost-and-build-vs-buy/README.md) |

**Phạm vi bắt buộc**
- RTO, RPO và bốn mức dự phòng
- region chủ, dữ liệu theo vị trí, active-active
- chuyển region, chống hai chủ, quay về
- chi phí và diễn tập

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào nhiều region là lãng phí? → §1
- Vì sao active-active ghi ở mọi nơi thường là câu trả lời sai? → §5.2
- Region chính im lặng: chết thật hay chỉ mất mạng? Ai quyết? → §5.3
- Đã chuyển sang region dự phòng, vài nghìn đơn chưa kịp sao chép thì sao? → §5.4

**Gói đầu ra**
- [x] Toàn bộ file này theo [system-design-template](templates/system-design-template.md)
- [x] Estimation có số, ≥ 1 sơ đồ Mermaid, mục trade-off

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Statement
Nền tảng đặt phòng chạy ở một region tại Singapore, ba AZ. Ba yêu cầu đến cùng lúc:
1. Năm ngoái region gặp sự cố ba giờ. Ban giám đốc: "không được lặp lại".
2. Mở thị trường châu Âu. Trang mất hơn hai giây ở Paris.
3. Pháp chế: hồ sơ khách châu Âu phải nằm ở châu Âu. *(Yêu cầu của bài toán; ở ngoài đời, phạm vi chính xác do pháp chế xác định.)*

**Trước khi thiết kế, hỏi xem có cần không.** Phần lớn sự cố đến từ deploy, cấu hình và phụ thuộc, không phải từ region chết; thêm region còn làm hai loại đầu *nhiều hơn*. Chỉ có lý do 1 thì ba AZ, backup ở region khác và một kế hoạch khôi phục đã thử thường đủ. Chỉ có lý do 2 thì CDN và bớt số lượt gọi rẻ hơn nhiều. Ở đây có cả ba, và lý do 3 không thương lượng được.

## 2. Requirements
**Chức năng:** tìm phòng, đặt, hủy, xem đơn; khách châu Âu đặt được khách sạn châu Á và ngược lại.
**Phi chức năng:**

| Dữ liệu | RPO (mất tối đa) | RTO (ngừng tối đa) |
| :--- | ---: | ---: |
| Đơn đặt phòng | 5 giây, có đối soát | 15 phút |
| Thanh toán | 0 sau khi đối soát với cổng thanh toán | 15 phút |
| Tìm kiếm, ảnh, đánh giá | 10 phút | 5 phút, cho phép dữ liệu cũ |
| Báo cáo | 24 giờ | 24 giờ |

p95 trang tìm kiếm dưới 500 ms ở cả hai châu lục. Hồ sơ khách EU không rời EU.
**Không làm:** chịu mất hai region cùng lúc; region riêng cho từng nước.

Một RTO chung cho mọi thứ là dấu hiệu chưa ai hỏi kinh doanh.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Vòng đi về Singapore–Frankfurt | giả định, đo bằng `ping` giữa hai region | ~160 ms |
| Trang gọi 6 lượt nối tiếp từ Paris | 6 × 160 ms | **~960 ms** chỉ để chờ mạng |
| Ghi đồng bộ hai châu lục | commit chờ bên kia xác nhận | +160 ms mỗi lần ghi |
| Trần của một dòng nóng khi đó | khóa giữ suốt 160 ms | **~6 lần ghi/giây** |
| Lượng ghi đỉnh | 1.500/s × ~2 KB WAL | 3 MB/s |
| Dữ liệu sao chép | trung bình 1/4 đỉnh | ~65 GB/ngày ≈ 2 TB/tháng |
| Sao chép bất đồng bộ trễ 1 s lúc region chết | 1.500/s × 1 s | tới **1.500 lần ghi** chưa sang |
| Công suất: 2 region, mỗi bên gánh được tất cả | 2 × 100% | 200% |
| Công suất: 3 region, mất một vẫn đủ | 3 × 50% | 150% |

Dòng thứ tư giết chết ý tưởng "cứ đồng bộ hết cho chắc": phòng cuối cùng của một khách sạn đông khách không thể chỉ được cập nhật sáu lần mỗi giây.

## 4. Architecture Design + API
```mermaid
flowchart TB
    U1["Khách châu Á"] & U2["Khách châu Âu"] --> E["DNS theo vị trí + CDN"]
    E --> AS & EU
    subgraph AS["Singapore: chủ của khách và khách sạn châu Á"]
        A1["App"] --> D1[("PostgreSQL chủ, 3 AZ")]
        S1[("Chỉ mục tìm kiếm")]
    end
    subgraph EU["Frankfurt: chủ của khách và khách sạn châu Âu"]
        A2["App"] --> D2[("PostgreSQL chủ, 3 AZ")]
        S2[("Chỉ mục tìm kiếm")]
    end
    D1 -. "bất đồng bộ" .-> R1[("Dự phòng: Tokyo")]
    D2 -. "bất đồng bộ" .-> R2[("Dự phòng: Ireland")]
    D1 <-. "sự kiện: danh mục khách sạn, không có hồ sơ khách" .-> D2
    A2 -- "đặt phòng châu Á: gọi region chủ" --> A1
    C["Bảng định tuyến: miền → region chủ, epoch<br/>quorum ở 3 region"] --- A1 & A2
```

Mỗi dữ liệu có đúng một region chủ:

| Dữ liệu | Region chủ | Bản sao |
| :--- | :--- | :--- |
| Hồ sơ khách | theo nơi cư trú của khách | chỉ trong cùng khu vực pháp lý |
| Khách sạn, giá | theo vị trí khách sạn | mọi region, trễ vài giây |
| Tồn phòng | theo vị trí khách sạn | mọi region, chỉ để *hiển thị* |
| Đơn đặt | theo **khách sạn** | bản rút gọn ở region của khách |

Đơn đi theo khách sạn vì chỗ cần đúng tuyệt đối là *không bán trùng phòng*. Đặt chung với tồn phòng thì cả hai nằm trong một transaction ở một nơi.

```http
POST /v1/bookings            (tới region gần nhất)
Idempotency-Key: 7f3c…
{ "hotelId": "sgp-5521", "roomType": "DLX", "from": "2028-03-02", "to": "2028-03-05" }
→ 201 { "bookingId": "0190…", "homeRegion": "ap" }
```
`bookingId` là UUIDv7 sinh tại chỗ: hai region không cần hỏi nhau để có id không trùng. Tiền tố của `hotelId` cho biết region chủ mà không cần tra.

## 5. Deep Dive

### 5.1 Bốn mức dự phòng
| Mức | Region kia có gì | RTO (cỡ) | RPO | Chi phí thêm |
| :--- | :--- | :--- | :--- | :--- |
| Backup và dựng lại | bản backup, code hạ tầng | nhiều giờ | vài giờ, hoặc phút nếu chép WAL liên tục | rất thấp |
| Đèn mồi (pilot light) | DB replica chạy, app tắt | chục phút tới giờ | giây | thấp |
| Chờ ấm (warm standby) | mọi thứ chạy ở cỡ nhỏ | phút | giây | vừa |
| Active-active | gánh lưu lượng thật | gần 0 cho phần đang sống | giây, hoặc 0 nếu đồng bộ | cao |

Chọn theo *từng loại dữ liệu*. Ở đây: Tokyo và Ireland là chờ ấm cho đặt phòng; báo cáo chỉ cần backup. Hai region chính cùng chạy, nhưng mỗi bên làm chủ dữ liệu *khác nhau*. Vì vậy mất Singapore thì khách sạn châu Âu vẫn bán bình thường: **mất một nửa, không mất tất cả**.

### 5.2 Vì sao không cho ghi ở mọi nơi?
Còn một phòng. Khách ở Paris và khách ở Hà Nội cùng bấm, mỗi người ghi vào region gần mình. Cả hai được xác nhận trong 20 ms. Một giây sau hai bản ghi gặp nhau.

- **Bản ghi sau thắng:** một khách mất phòng mà không ai biết. "Sau" lại dựa vào đồng hồ của hai máy khác nhau ([DIST-07](../distributed-systems/07-time-clocks-ordering/README.md)).
- **Gộp tự động (CRDT):** hợp với bộ đếm lượt thích, giỏ hàng. Không giữ được luật "không âm", vì luật đó cần biết toàn cục *lúc ghi*.
- **DB đồng thuận toàn cầu** (Spanner, CockroachDB): đúng, đổi lại mỗi lần ghi chờ đa số bản sao. Đặt bản sao trong cùng khu vực thì nhanh, nhưng khi đó bạn lại quay về "dữ liệu có region chủ", chỉ là DB làm hộ.

Vậy chọn region chủ. Khách ở Paris đặt phòng Singapore trả thêm một vòng 160 ms cho **một** lần bấm đặt, và không ai để ý. Phần họ mở hàng chục lần, tìm và xem, đọc bản sao tại chỗ.

Bản sao tồn phòng trễ vài giây nên trang có thể hiện "còn 1" khi đã hết. Region chủ kiểm lại lúc đặt và trả 409. Sai ở *hiển thị* thì chấp nhận, sai ở *cam kết* thì không.

### 5.3 Chuyển region mà không có hai chủ
Singapore im lặng. Có thể nó chết, cũng có thể chỉ đường truyền đứt và nó vẫn đang nhận đơn. Từ bên ngoài **không phân biệt được**. Đưa Tokyo lên trong trường hợp thứ hai là có hai chủ.

1. **Phát hiện** từ nhiều nơi: ba điểm quan sát độc lập cùng thấy hỏng trong 2 phút. Không dựa vào một health check.
2. **Quyết định:** một người trực bấm, theo tiêu chí viết sẵn. Tự động hoàn toàn thì nhanh hơn vài phút nhưng biến một lỗi mạng ngắn thành một lần chuyển region tốn nhiều ngày dọn dẹp.
3. **Rào chủ cũ** (*fencing*, [DIST-14](../distributed-systems/14-distributed-lock-fencing/README.md)): tăng `epoch` của miền `ap` từ 7 lên 8 trong bảng định tuyến (lưu ở quorum ba region). App ở Singapore phải gia hạn quyền chủ mỗi 10 giây; mất liên lạc với quorum thì hết hạn sau tối đa 30 giây và nó **tự ngừng nhận ghi**. Tokyo chỉ mở ghi sau khi đợi đủ thời hạn đó, cộng một khoảng dư cho sai lệch đồng hồ.
4. **Đưa Tokyo lên:** replica thành chủ, tăng số máy, định tuyến đổi.
5. **Báo** cho nghiệp vụ mốc cuối cùng đã sao chép.

Ước lượng: phát hiện 2 phút + quyết định 5 + hết hạn quyền 1 + đưa lên và tăng máy 5 = **13 phút**, sát mức 15. Con số này là giả định cho tới lần diễn tập đầu tiên.

Hai thứ hay làm hỏng kế hoạch:
- **DNS:** đặt TTL 60 giây nhưng nhiều client giữ lâu hơn. Dùng địa chỉ cố định ở tầng mạng của nhà cung cấp (anycast), hoặc cho app biết sẵn cả hai địa chỉ.
- **Phụ thuộc lúc khẩn cấp:** đúng lúc cần tạo 40 máy ở Tokyo thì mọi khách hàng khác cũng đang tạo máy ở đó, và trang quản trị của nhà cung cấp có thể đang quá tải. Phần tối thiểu phải **đang chạy sẵn**. Pipeline, kho image, bí mật, và cả tài liệu hướng dẫn không được nằm ở region vừa chết.

### 5.4 Phần chưa kịp sao chép
Tới 1.500 lần ghi đã trả "thành công" cho khách nhưng không có ở Tokyo. Tìm lại chúng từ những nơi khác còn giữ dấu vết:

| Nguồn | Cho biết |
| :--- | :--- |
| Cổng thanh toán, theo `Idempotency-Key` | tiền đã thu mà không có đơn |
| Bản rút gọn ở region của khách | đơn đã gửi sang nhưng mất ở chủ |
| Nhật ký ở CDN/cổng vào, đẩy ra region khác | request nào đã được trả 201 |
| Ổ đĩa của Singapore khi sống lại | danh sách đầy đủ |

Mỗi đơn thiếu thì tạo lại nếu còn phòng, không thì hoàn tiền và xin lỗi. Quy trình này phải được nghiệp vụ duyệt **trước**. RPO 5 giây không có nghĩa là mất 5 giây rồi thôi; nó nghĩa là "có một danh sách phải xử lý".

**Quay về Singapore** khó hơn chuyển đi, vì nó giữ các ghi mà Tokyo không có. Không bật lại rồi gộp: giữ ổ đĩa cũ để đối soát, dựng Singapore thành replica *mới* của Tokyo, đợi đuổi kịp, rồi chuyển chủ có kế hoạch vào giờ vắng, không mất gì.

### 5.5 Dữ liệu cá nhân
Hồ sơ khách EU chỉ ở Frankfurt và Ireland. Đơn ở Singapore giữ `guestRef` ngẫu nhiên và những gì khách sạn cần để đón khách. Chỗ hay rò không phải DB: **log, trace, backup, chỉ mục tìm kiếm, kho phân tích** đều phải theo cùng luật. Kiểm bằng cách đặt một khách giả với tên đặc biệt ở EU, rồi tìm tên đó ở mọi hệ của Singapore mỗi đêm ([SEC-08](../security/08-audit-log-data-protection/README.md)).

### 5.6 Deploy
Triển khai **từng region**, cách nhau ít nhất một giờ có lưu lượng thật. Deploy mọi region cùng lúc thì hai region không còn hỏng độc lập nữa, và toàn bộ tiền bỏ ra thành vô ích ([LEAD-01](../tech-leadership/01-architecture-from-quality-attributes/README.md)). Cấu hình và feature flag cũng vậy; chúng hay bị quên nhất. Schema phải chịu được hai phiên bản code trong nhiều giờ ([CICD-10](../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md)).

## 6. Bottlenecks
1. **Số vòng gọi xuyên lục địa** trong một thao tác. Gộp thành một lời gọi; chặn bằng kiểm tra trên trace.
2. **Khách sạn nóng** ở region chủ: giống [SD-05](./ticket-booking.md), không liên quan tới số region.
3. **Độ trễ sao chép** lúc đỉnh hoặc khi có job sửa hàng loạt: RPO thật bằng độ trễ *lúc đó*, không phải trung bình. Cảnh báo khi quá 3 giây.
4. **Con người:** đội phải hiểu bốn region. Đây thường là giới hạn thật ([LEAD-07](../tech-leadership/07-org-design-and-technical-strategy/README.md)).

## 7. Failure Handling
| Hỏng | Khách thấy | Xử lý |
| :--- | :--- | :--- |
| Một AZ | gần như không gì | tự chuyển trong region |
| Singapore chết | khách sạn châu Á tạm không đặt được ~15 phút; tìm kiếm và châu Âu bình thường | §5.3 |
| Đứt đường giữa hai region | đặt chéo châu lục báo "thử lại sau", trong châu lục bình thường | không chuyển chủ |
| Quorum định tuyến mất | dùng bảng đã lưu; quyền chủ hết hạn thì ngừng *ghi* | thiết kế để hiếm hơn cả mất một region |
| Bug xóa dữ liệu | replica sao chép luôn lệnh xóa trong một giây | khôi phục tới một thời điểm từ backup ([DB-16](../database/16-backup-pitr/README.md)) |

Dòng cuối quan trọng: **replica không phải backup**.

**Diễn tập:** mỗi quý chuyển thật một miền sang dự phòng, giờ thấp điểm, chạy ở đó vài ngày rồi về. Ghi thời gian từng bước. Region dự phòng chưa bao giờ nhận khách thật thì phải coi như không hoạt động.

## 8. Trade-offs
- **Region chủ** thay vì ghi mọi nơi: đặt chéo châu lục chậm thêm một vòng, đổi lại không bao giờ phải hòa giải hai đơn cho một phòng.
- **Bất đồng bộ** thay vì đồng bộ: chấp nhận một danh sách đối soát khi thảm họa, đổi lại mỗi lần ghi nhanh hơn 160 ms mỗi ngày.
- **Người bấm** thay vì tự động: chậm khoảng 5 phút, đổi lại không chuyển nhầm vì lỗi mạng thoáng qua. Xem lại khi đã diễn tập đủ nhiều.
- **Bốn region** thay vì hai: do luật dữ liệu bắt dự phòng của EU phải ở EU. Không có luật đó thì hai region dự phòng cho nhau, rẻ hơn đáng kể.
- **Chi phí:** nặng nhất là công suất chờ và công người, không phải 2 TB truyền dữ liệu. Đặt con số đó cạnh thiệt hại của một lần mất region *nhân xác suất*, rồi để kinh doanh quyết ([LEAD-06](../tech-leadership/06-cost-and-build-vs-buy/README.md)).

## 9. Final Summary
Bắt đầu từ lý do, vì ba lý do dẫn tới ba thiết kế. Cho mỗi dữ liệu một region chủ, đặt luật khó nhất vào trong một region. Chuyển region thì rào chủ cũ trước, mở chủ mới sau. Chuẩn bị sẵn danh sách đối soát. Diễn tập mỗi quý.

**Tự kiểm tra:** (1) Sếp muốn RPO = 0 và ghi dưới 50 ms, dự phòng khác châu lục. Trả lời thế nào? (2) Tokyo đã lên làm chủ, Singapore có mạng trở lại sau 4 phút và app ở đó vẫn chạy. Điều gì ngăn nó nhận đơn? (3) Vì sao deploy cùng lúc mọi region làm giảm giá trị của nhiều region?
<details><summary>Gợi ý</summary>

(1) Không thể cùng lúc: RPO 0 cần bên kia xác nhận trước khi trả lời, tối thiểu một vòng đi về, khoảng 160 ms. Ba lựa chọn: RPO 0 với ghi khoảng 200 ms; ghi nhanh với RPO vài giây kèm đối soát; hoặc RPO 0 với dự phòng *gần*, ở region cách vài chục ms, chịu rủi ro thảm họa vùng lớn hơn.

(2) Quyền chủ của Singapore đã hết hạn vì không gia hạn được với quorum, nên app tự ngừng ghi. Khi có mạng, nó đọc bảng định tuyến, thấy epoch 8 lớn hơn 7 của mình và chuyển sang chuyển tiếp request. Chỉ đổi DNS thì không ngăn được: client giữ địa chỉ cũ vẫn tới Singapore.

(3) Bug hoặc cấu hình sai đánh sập mọi region cùng lúc: nguyên nhân chung. Phần đó không giảm dù có bao nhiêu region.
</details>
