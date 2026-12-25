# AI-09 · Đáp án — Tool calling, agent, MCP

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) một lần. (b) workflow. (c) agent. (d) một lần + schema. (e) workflow.
</details>

### E2
<details><summary>Xem đáp án</summary>

API từ chối: mỗi `tool_use` phải có `tool_result` tương ứng ở tin nhắn kế. Chạy cả ba (có thể song song) và gửi chung một tin nhắn; cái nào lỗi thì `isError`.
</details>

### E3
<details><summary>Xem đáp án</summary>

`getLatencyPercentile`: "p50/p99 (giây) của một endpoint, trong khoảng tối đa 24 giờ. Dùng khi cần biết *từ khi nào* chậm. Không dùng cho tỉ lệ lỗi." Tham số: `service` (enum), `endpoint`, `fromMinutesAgo` (1–1440).
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) không. (b) có. (c) sai lý do: bảo mật đến từ quyền, MCP thêm bề mặt.
</details>

### E5
<details><summary>Xem đáp án</summary>

Hay gặp: agent đúng ở sự cố "vừa deploy" và yếu ở sự cố cần đối chiếu hai service.
</details>

### E6
<details><summary>Xem đáp án</summary>

Vòng i gửi 3.000 + 1.200(i − 1). Tổng n vòng = 3.000n + 600n(n − 1). n = 5: **27.000**. n = 15: **171.000**, gấp 6,3 lần cho 3 lần số vòng. Giảm: prompt caching cho phần đầu không đổi; kết quả tool ngắn hơn; bớt vòng bằng tool trả nhiều số cùng lúc.
</details>

### E7
<details><summary>Xem đáp án</summary>

`Map<String, Integer>` theo `name + input chuẩn hóa`; lần 3 trả `isError` "đã gọi với tham số này, kết quả không đổi; thử hướng khác"; lần 4 dừng. Tiền: cộng `usage` mỗi vòng × đơn giá.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Agent: trùng thời gian thành nguyên nhân; dừng ở giả thuyết đầu tiên. Người trực: rollback mà không xem bằng chứng rằng *payment* chậm.
2. Thiếu: sức khỏe của phụ thuộc và DB (`getDependencyHealth`, `getSlowQueries`), danh sách deploy của *mọi* service. `listDeploys` nên trả cả migration và service liên quan trong 1 giờ.
3. "Trước khi nêu nguyên nhân: (a) kiểm phụ thuộc đó có chậm thật không; (b) liệt kê mọi thay đổi trong 60 phút trước ở mọi service; (c) nêu một số liệu mà nếu giả thuyết đúng thì phải thấy, và kiểm nó."
4. Bộ ca có mồi nhử: deploy vô can cùng giờ. Chấm: đúng nguyên nhân; *có gọi* tool kiểm giả thuyết không (đọc nhật ký); không khuyến nghị hành động khi chưa có bằng chứng. Chạy mỗi ca nhiều lần.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Code của bạn; nên quyền, kiểm tra, trần đều đặt được ở đó.
2. Workflow: code chọn bước. Agent: model chọn bước.
3. ~60%; phản hồi từ môi trường và khả năng thử lại.
4. M + N; không giải quyết phân quyền, chất lượng tool, injection.
5. Số bước, tiền, thời gian.
</details>
