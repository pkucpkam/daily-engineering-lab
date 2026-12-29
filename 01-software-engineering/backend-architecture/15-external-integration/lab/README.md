# ARCH-15 · Lab — Đối tác không trả lời, webhook không đáng tin

> **Mục tiêu:** thấy tiền đi hai lần chỉ vì đổi mã giao dịch, và tự làm hỏng chữ ký bằng một dấu cách.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026: 8/8 test xanh (JDK 26 với `--release 21`, Windows 11, khoảng 10 giây).

## 0. Yêu cầu môi trường
JDK 21 trở lên, Maven 3.9+. Không cần Docker: đối tác là một `HttpServer` chạy trong test.

## 1. Cấu trúc
```text
lab/src/
├── main/java/lab/arch/integration/
│   ├── PartnerClient.java      # gọi ra: DONE, REJECTED, NOT_FOUND, UNKNOWN
│   └── WebhookReceiver.java    # nhận vào: chữ ký, thời gian, chống trùng
└── test/java/lab/arch/integration/
    ├── PartnerClientTest.java
    └── WebhookReceiverTest.java
```

## 2. Các bước thí nghiệm

### Bước 1 — Dự đoán
Đọc hàm `handle` trong `PartnerClientTest`: đối tác chuyển tiền **trước**, rồi mới trả lời chậm. **Ghi dự đoán** `moneyMoved` khi: timeout một lần; gửi lại cùng mã; gửi lại bằng mã mới.

### Bước 2 — Chạy
```bash
mvn -B clean verify
```

### Bước 3 — Phá chữ ký
Trong `WebhookReceiverTest`, thử từng thay đổi và đoán trước kết quả:
- thêm một dấu cách vào cuối `BODY` *sau khi* ký;
- bỏ `timestamp` khỏi `WebhookReceiver.sign`: test nào đỏ? Điều đó cho phép tấn công gì?

### Bước 4 — Nghĩ tiếp
`inbox` ở đây là `Set` trong bộ nhớ. Kể hai tình huống nó cho xử lý trùng mà bảng DB thì không.

## 3. Kết quả tham khảo

| Kịch bản | Client thấy | Tiền đi |
| :--- | :--- | :---: |
| Đối tác trả lời chậm hơn 500 ms | `UNKNOWN` | 1 lần |
| Gửi lại, cùng `T-1` | `DONE` | 1 lần |
| Gửi lại, đổi thành `T-2` | `DONE` | **2 lần** |

## 4. Biến thể
- E6: hai khóa cùng lúc. E7: đọc file có dòng tổng.
- Cho đối tác trả 502 *sau khi* đã chuyển tiền. Client của bạn ghi gì?

## 5. Dọn dẹp
```bash
mvn clean
```
