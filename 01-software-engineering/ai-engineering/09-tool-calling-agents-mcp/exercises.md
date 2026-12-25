# AI-09 · Bài tập — Tool calling, agent, MCP

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Một lần gọi, workflow, hay agent?
(a) gán nhãn ticket; (b) dịch rồi kiểm thuật ngữ rồi sửa; (c) tìm nguyên nhân test đỏ trong repo lạ; (d) trích số hóa đơn; (e) tổng hợp báo cáo tuần từ 5 nguồn cố định.

### E2. Sửa vòng lặp
Model trả 3 khối `tool_use`; code chạy khối đầu, gửi một `tool_result`, gọi lại. Chuyện gì xảy ra? Sửa.

### E3. Viết lại mô tả
`name: query`, `description: "Query data"`, `input: {q: string}` cho kho metric.

### E4. MCP hay không?
(a) một bot nội bộ, 3 tool; (b) 4 ứng dụng AI cùng cần Jira; (c) muốn "bảo mật hơn".

## 🟡 L2 — Apply
### E5. Trợ lý trực ca
Làm [lab/](./lab/README.md).
- [ ] Bảng 5 sự cố × đúng/sai × số bước × tiền.

### E6. Chi phí theo bước
Prompt + tool 3.000 token; mỗi vòng thêm 1.200 token (gọi + kết quả). Tính tổng token vào ở 5 và 15 vòng, chưa kể cache.
- [ ] Có công thức; nêu hai cách giảm.

### E7. Chống lặp
Thêm phát hiện lời gọi trùng và trần tiền vào vòng lặp ở §4.2.
- [ ] Test bằng model giả, không gọi API.

## 🔴 L3 — Deep
### E8. Agent tự tin và sai
```text
Hỏi: "vì sao checkout chậm từ 14:00?"  Agent: "Do payment v2.3 deploy lúc 13:55. Khuyên rollback."
Nhật ký: listDeploys(payment) → v2.3 13:55 · getServiceHealth(checkout) → p99 6 s · (không gọi gì thêm)
Người trực rollback. Không hết. Thật: PostgreSQL thiếu index từ migration của orders lúc 13:40
```
1. Agent mắc lỗi suy luận gì? Người trực mắc lỗi gì? 2. Tool nào thiếu? Mô tả tool nào cần sửa? 3. Sửa prompt để ép kiểm giả thuyết đối lập. 4. Thiết kế phép đánh giá bắt được loại lỗi này.
- [ ] Phép đánh giá có ca "có deploy trùng giờ nhưng vô can".

## 🏆 Challenge
Viết cùng bài toán thành workflow (thu 8 số cố định → một lần gọi model tổng hợp). So với agent ở E5 về độ đúng, tiền, thời gian.

---
➡️ Đáp án: [solutions.md](./solutions.md)
