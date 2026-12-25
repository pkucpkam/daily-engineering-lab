# DIST-01 · Bài tập — 8 Fallacies

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Ba kết cục
Client gửi "tạo đơn" và timeout sau 2 giây. Với mỗi khả năng: đơn có tồn tại không, và thử lại (không có khóa) gây ra gì?

### E2. Gắn nhãn
Fallacy nào? (a) Hóa đơn AWS tăng 40% sau khi bật replica ở AZ khác. (b) App lỗi 10 phút sau khi RDS failover dù DB đã sống lại sau 60 giây. (c) Request đầu tiên mỗi sáng luôn `Connection reset`. (d) Trang danh sách nhanh ở máy dev, 3 giây ở production. (e) Đối tác đổi chứng chỉ, ta sập. (f) Service nội bộ tin header `X-User-Id`.

### E3. Tính
Một request đi qua 6 service nối tiếp, mỗi bước 5 ms xử lý + 1 ms mạng. Độ trễ? Dời 3 service sang vùng cách 35 ms (một vòng)? Nếu một service gọi service khác 20 lần thay vì 1 lần?

### E4. Phát hiện lỗi
Hệ thống heartbeat mỗi 1 giây. GC pause tệ nhất từng thấy là 8 giây. Đặt ngưỡng chết 3 giây hay 15 giây? Phân tích theo cái giá của tố oan và phát hiện muộn, cho: (a) loại pod khỏi load balancer; (b) bầu primary mới cho DB.

## 🟡 L2 — Apply
### E5. Tiêm lỗi
Làm [lab/](./lab/README.md).
- [ ] Có một lần chạy chứng minh đơn được tạo hai lần, và một lần chạy chứng minh đã sửa.

### E6. Kiểm kê
Chọn một API thật, lập bảng mọi lời gọi mạng: đích, timeout, khi "không biết" thì làm gì, idempotent không.
- [ ] Tìm được ít nhất một ô trống, và đề xuất cách sửa.

### E7. Trạng thái UNKNOWN
Viết `PaymentService.charge()` với ba kết cục và job đối soát hỏi lại PSP sau 1, 5, 30 phút.
- [ ] Test với PSP giả: trừ tiền xong rồi mới "đứt mạng". Kết quả cuối phải đúng, tiền trừ một lần.

## 🔴 L3 — Deep
### E8. "Mạng vẫn tốt mà"
```text
order-api (AZ a) → LB nội bộ → stock-api (AZ b). Cứ khoảng 1/2.000 request tạo đơn lỗi:
java.net.SocketException: Connection reset
- Chỉ lúc tải THẤP (ban đêm). Ban ngày gần như không có.
- stock-api: không có log lỗi, không có restart. Mạng: mất gói 0%.
- HTTP pool phía order-api: keep-alive, idle tối đa 5 phút. LB idle timeout: 60 s.
- order-api retry POST khi gặp Connection reset. Đêm qua 3 đơn bị trừ kho hai lần.
```
1. Giải thích vì sao chỉ xảy ra ban đêm. 2. Vì sao có lúc retry an toàn, có lúc không? 3. Ba trường hợp trừ hai lần xảy ra thế nào? 4. Sửa ở ít nhất hai tầng. 5. Fallacy nào có mặt?
- [ ] Phân biệt reset *trước* khi server nhận request và *sau*.

## 🏆 Challenge
Viết "chaos client": một `HttpClient` bọc ngoài, ngẫu nhiên thêm trễ, bỏ response, gửi đôi request. Chạy bộ test của Project 1 qua nó.

---
➡️ Đáp án: [solutions.md](./solutions.md)
