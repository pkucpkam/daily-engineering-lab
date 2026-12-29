# INC-21 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
`payment-gateway` nạp keystore **một lần** lúc khởi động (01/09) và giữ trong bộ nhớ. Job gia hạn ngày 31/10 ghi chứng chỉ mới ra đĩa đúng cách, nhưng không ai bảo tiến trình nạp lại. Chứng chỉ trong bộ nhớ hết hạn đúng 00:00:00 ngày 30/11.

```mermaid
sequenceDiagram
    participant J as Job gia hạn
    participant F as server.p12
    participant S as payment-gateway
    participant C as Đối tác
    S->>F: 01/09 nạp chứng chỉ A (hết hạn 30/11)
    J->>F: 31/10 ghi chứng chỉ B (hết hạn 29/01)
    Note over S: vẫn giữ A trong bộ nhớ
    C->>S: 30/11 bắt tay TLS
    S-->>C: chứng chỉ A
    C--xS: từ chối: certificate has expired
```

## 2. Ba lần kiểm tra, ba thứ khác nhau
| Lệnh | Kiểm cái gì | Kết quả |
| :--- | :--- | :--- |
| `openssl x509 -in …` | file trên đĩa | còn 60 ngày |
| `curl http://…:8081/health` | tiến trình còn sống, không qua TLS | OK |
| `openssl s_client -connect …:443` | **thứ khách hàng thật sự nhận** | hết hạn |

Dashboard lấy số từ lệnh đầu. Nó đo việc *job đã làm*, không đo *kết quả mà khách thấy*.

## 3. Vì sao lỗi tăng dần?
Chứng chỉ chỉ được kiểm lúc **bắt tay**. Kết nối keep-alive đang mở vẫn chạy bình thường. Đối tác mất dần khi từng kết nối cũ đóng lại và phải bắt tay lại, tối đa bằng thời gian sống của connection pool phía họ, ở đây khoảng 20 phút.

Hệ quả khi điều tra: "một số request vẫn chạy" *không* loại trừ lỗi TLS.

## 4. Vì sao log trống?
Bắt tay hỏng *trước khi* có request HTTP nào, nên không có gì tới tầng ứng dụng. Client là bên từ chối; server chỉ thấy một TLS alert, thường ở mức DEBUG. Tín hiệu nhìn thấy được là **số request giảm mà số lỗi không tăng**. Im lặng cũng là triệu chứng.

## 5. Cầm máu
1. Lưu `openssl s_client … -showcerts` (chứng chỉ đang phục vụ, số serial), thời điểm khởi động tiến trình, danh sách file và mtime.
2. Khởi động lại lần lượt từng instance; kiểm từng cái bằng `s_client` trước khi sang cái tiếp theo.
3. Đối tác có circuit breaker: báo họ khi đã xong. Đối soát giao dịch trong khoảng đó ([ARCH-15](../../../01-software-engineering/backend-architecture/15-external-integration/README.md)).

Restart *là đúng* ở đây, nhưng chỉ khi đã biết vì sao: đội vận hành chạy lại job gia hạn vì tin vào dashboard, và mất thêm 25 phút.

## 6. Sửa
[lab/fixed/PaymentGateway.java](./lab/fixed/PaymentGateway.java): một `X509ExtendedKeyManager` bọc ngoài, được hỏi ở *mỗi lần bắt tay*, nên thay bên trong là có hiệu lực với kết nối mới.

**Một bản sửa trông đúng mà không chạy:** ghi đè `HttpsConfigurator.getSSLContext()` để trả về context mới. Khi soạn lab này, cách đó đã được thử và **vẫn lỗi ở T2**, vì `HttpsServer` lấy context một lần lúc cấu hình. Bài học: bản sửa cho lỗi "không nạp lại" phải được test bằng cách để chứng chỉ cũ *hết hạn thật*.

Trong hệ thật thường không phải tự viết:
- Nginx: `nginx -s reload` trong hook của công cụ gia hạn.
- Spring Boot 3.2 trở lên: SSL bundle với `reload-on-update: true`.
- Kubernetes: kết thúc TLS ở Ingress. Chú ý: Secret gắn bằng `subPath` **không** tự cập nhật.

## 7. Phòng ngừa
- Cảnh báo dựa trên chứng chỉ lấy qua mạng, đúng tên miền và cổng khách dùng: `blackbox_exporter`, metric `probe_ssl_earliest_cert_expiry`. Ngưỡng: 21 ngày tạo ticket, 7 ngày gọi người.
- Kiểm **từng instance**, không chỉ qua load balancer: một instance quên khởi động lại sẽ gây lỗi ngẫu nhiên.
- Sau khi gia hạn, job phải tự nối vào cổng 443 và so serial. Khác thì job **thất bại**.
- Danh sách mọi chứng chỉ, gồm cả chứng chỉ client, CA nội bộ và của *đối tác*.
- Thời hạn chứng chỉ công khai đang được rút ngắn dần, nên "nhớ khởi động lại" ngày càng không phải là giải pháp.

## 8. Kiến thức liên quan
[LNX-12 · TLS handshake](../../../02-devops-and-cloud/linux-networking/12-tls-handshake/README.md) · [ARCH-15 · Tích hợp hệ thống ngoài](../../../01-software-engineering/backend-architecture/15-external-integration/README.md) · [OBS-08 · Cảnh báo theo triệu chứng](../../../02-devops-and-cloud/observability-sre/08-symptom-based-alerting/README.md)
</details>
