# AI-07 · Bài tập — LLM trong production

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính tiền
500.000 request/tháng; 6.000 token vào (4.000 ổn định), 500 ra. Giá vào $2, ra $10, đọc cache $0,10 mỗi MTok. Tính không cache và có cache (bỏ qua tiền ghi).

### E2. Phá cache
Chỗ nào làm mất cache? Từ đâu trở đi?
```text
tools: [danh sách từ HashMap] · system: "Phiên: 8f2a… Bạn là trợ lý." · messages: tài liệu, câu hỏi
```

### E3. Stop reason
Với `end_turn`, `max_tokens`, `refusal`, `tool_use`: hiện gì cho người dùng, ghi gì, có thử lại không?

### E4. Chọn cách gọi
Đồng bộ, streaming, hay batch: chat hỗ trợ; gắn nhãn 300.000 đánh giá cũ; trích JSON từ hóa đơn khi upload; tóm tắt cuộc họp dài gửi email.

## 🟡 L2 — Apply
### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Có bảng chi phí theo tính năng, và giải thích dòng đắt nhất.

### E6. Ngân sách
Thêm giới hạn: mỗi tính năng tối đa $X mỗi giờ, vượt thì sang dự phòng.
- [ ] Test chứng minh lời gọi thứ N bị chặn và hết giờ thì mở lại.

### E7. Bộ kiểm tra tự động
Viết hàm kiểm tra câu trả lời RAG: có ít nhất một trích nguồn `[doc-12]`, và mọi nguồn nằm trong danh sách đã cung cấp.
- [ ] 5 ca, gồm nguồn bịa và không có nguồn.

## 🔴 L3 — Deep
### E8. Chi phí gấp 5 sau một PR vô hại
```text
PR: "thêm tên và giờ địa phương của người dùng vào đầu system prompt để trả lời thân thiện hơn"
              trước      sau
request/ngày  40.000     41.000
token vào     5.200      5.230      (4.500 ổn định)
đọc cache     4.480      0
ghi cache     20         4.510
latency TTFT  0,9 s      1,6 s
```
Giá vào $2, đọc $0,10, ghi 1,25× giá vào, ra 250 token × $10.
1. Tính chi phí một request trước và sau. 2. Vì sao *đắt hơn cả không dùng cache*? 3. Sửa mà vẫn giữ lời chào thân thiện. 4. Cảnh báo nào bắt được trong một giờ?
- [ ] Có phép tính từng thành phần.

## 🏆 Challenge
Thêm LLM-as-judge chấm 1% câu trả lời theo rubric 3 tiêu chí; đo độ đồng thuận với bạn trên 30 câu.

---
➡️ Đáp án: [solutions.md](./solutions.md)
