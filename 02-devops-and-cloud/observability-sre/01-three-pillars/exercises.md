# OBS-01 · Bài tập — Observability và ba tín hiệu

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chọn tín hiệu
(a) p99 tuần này so với tuần trước; (b) vì sao đơn 8812 bị từ chối; (c) request 4 giây tốn ở đâu; (d) tỉ lệ lỗi vượt 1%; (e) ai đã xóa tài khoản X; (f) method nào ăn CPU.

### E2. Known hay unknown unknown?
Đĩa đầy; chứng chỉ hết hạn; chỉ người dùng có emoji trong tên bị lỗi 500; pool DB cạn; chậm vào đúng phút thứ 0 của mỗi giờ.

### E3. Tính dung lượng
400 request/giây, 8 dòng log mỗi request, 600 byte. Mỗi ngày bao nhiêu GB? Đổi thành một sự kiện 1,5 KB thì sao?

### E4. Dùng sai
Vì sao mỗi thứ sau là sai, sửa thế nào: cảnh báo khi "ERROR" xuất hiện > 10 lần/phút; `http_requests_total{user_id}`; `log.info("entering method")`.

## 🟡 L2 — Apply
### E5. Bản đồ quan sát
Với một service bạn biết, lập bảng 10 câu hỏi → tín hiệu → có sẵn chưa → bao lâu trả lời.
- [ ] Ít nhất 3 câu "chưa trả lời được" kèm việc phải làm.

### E6. Sự kiện rộng
Thiết kế sự kiện cho API thanh toán: 15 trường. Đánh dấu trường nào được làm nhãn metric, trường nào nhạy cảm.
- [ ] Mỗi trường gắn với một câu hỏi điều tra.

### E7. Đường nối
Viết ra từng cú bấm từ "biểu đồ p99 có đỉnh" tới "dòng log gây lỗi" trong hệ của bạn.
- [ ] Chỉ ra chỗ phải *chép tay* một mã; đề xuất cách bỏ.

## 🔴 L3 — Deep
### E8. Mọi thứ xanh, khách vẫn kêu
```text
p50 80ms · p95 210ms · p99 640ms · lỗi 0,08% · CPU 35%. SLO: xanh
Hỗ trợ: 41 ticket "app quay mãi" từ 08:00, đa số khách doanh nghiệp
Log: 210 GB/ngày dạng "OrderService - processing done in 9120 ms" · không có customerId, không traceId
Khách doanh nghiệp = 0,3% số request
```
1. Vì sao mọi số đều xanh? Dùng con số 0,3%. 2. Câu hỏi đầu tiên cần đặt, và dữ liệu thiếu để trả lời. 3. Với đúng dữ liệu *đang có*, làm gì trong 30 phút? 4. Ba thay đổi, để lần sau mất 5 phút.
- [ ] Có một metric mới với nhãn an toàn về cardinality.

## 🏆 Challenge
Ghi lại một lần điều tra thật (hoặc trong [incident-labs](../../../03-production-troubleshooting/incident-labs/README.md)) thành chuỗi câu hỏi → dữ liệu → câu trả lời. Đếm câu hỏi thừa.

---
➡️ Đáp án: [solutions.md](./solutions.md)
