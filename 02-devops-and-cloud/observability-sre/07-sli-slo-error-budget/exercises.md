# OBS-07 · Bài tập — SLI, SLO, error budget

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. SLI tốt hay tệ?
CPU < 80%; % đơn đặt thành công trong 2 giây; số pod Ready; % báo cáo xong trước 6:00; uptime server.

### E2. Đổi đơn vị
SLO 99,95%, 28 ngày, 40 triệu request. (a) Bao nhiêu phút hỏng hoàn toàn? (b) Bao nhiêu request lỗi? (c) Một sự cố lỗi 25% trong 30 phút tiêu bao nhiêu % ngân sách (traffic đều)?

### E3. Nối tiếp
Gateway 99,99%, app 99,95%, DB 99,95%, đối tác 99,5%. Trần của "thanh toán thành công"? Hai cách nâng.

### E4. 4xx
Quyết định cho 400, 401, 404, 409, 429 trong SLI. Bẫy sau deploy?

## 🟡 L2 — Apply
### E5. SLO cho API
Làm [lab/](./lab/README.md).
- [ ] Có câu tiếng Việt, PromQL, và ngân sách còn lại.

### E6. Chính sách
Viết một trang chính sách error budget cho đội 6 người.
- [ ] Có ngưỡng, hành động, ngoại lệ, *tên vai trò* quyết định.

### E7. SLO cho thứ không phải API
Consumer hóa đơn hoặc job đêm.
- [ ] SLI đo từ góc nhìn người nhận hóa đơn.

## 🔴 L3 — Deep
### E8. SLO xanh, khách bỏ đi
```text
SLO: 99,9% non-5xx, đo trong app. 3 tháng liền 99,97%.
Cùng kỳ: tỉ lệ hoàn tất thanh toán 71% → 58%
Phát hiện: (a) ALB trả 502/504 khi pod thay thế, app không thấy; (b) /checkout p95 6 s;
           (c) lỗi nghiệp vụ trả HTTP 200 {"success": false}; (d) /health chiếm 62% số request
```
1. Mỗi phát hiện làm số đẹp giả thế nào? 2. Ước lượng tỉ lệ lỗi thật nếu loại `/health`: 0,03% lỗi trên tổng → bao nhiêu trên request thật? 3. Viết lại SLI. 4. Bạn trình bày với sếp con số mới *tệ hơn* thế nào?
- [ ] SLI mới bắt được cả bốn.

## 🏆 Challenge
Dùng Sloth sinh toàn bộ rule cho hai SLO; so với bản viết tay.

---
➡️ Đáp án: [solutions.md](./solutions.md)
