# AI-07 · Đáp án — LLM trong production

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Không cache: 3.000 MTok × 2 + 250 × 10 = 6.000 + 2.500 = **$8.500**. Có cache: 2.000 × 0,10 + 1.000 × 2 + 2.500 = 200 + 2.000 + 2.500 = **$4.700**.
</details>

### E2
<details><summary>Xem đáp án</summary>

Hai chỗ: thứ tự tool không cố định (mất từ byte đầu tiên), và mã phiên ở đầu system. Chỉ sửa chỗ thứ hai thì vẫn mất, vì tool đứng trước. Dùng danh sách có thứ tự; chuyển mã phiên xuống message hoặc bỏ hẳn: model không cần nó.
</details>

### E3
<details><summary>Xem đáp án</summary>

`end_turn`: hiện. `max_tokens`: không hiện như câu hoàn chỉnh; tăng hạn mức rồi thử lại một lần. `refusal`: thông báo lịch sự hoặc dự phòng; gửi lại y nguyên thường vô ích. `tool_use`: chưa xong, chạy tool rồi gọi tiếp.
</details>

### E4
<details><summary>Xem đáp án</summary>

Streaming; batch; đồng bộ với structured output (chưa kiểm tra thì chưa cho xem); bất đồng bộ qua hàng đợi, có thể dùng batch nếu chờ được.
</details>

### E5
<details><summary>Xem đáp án</summary>

Trong lab, `report` ít request nhất nhưng đắt nhất trên mỗi 1.000 lượt (khoảng 20,6 USD so với 3,95 của `chat`): 6.000 token vào thay đổi mỗi lần và đầu ra dài. Xếp theo *tiền*, không theo số request.
</details>

### E6
<details><summary>Xem đáp án</summary>

Chi phí thật chỉ biết sau khi gọi: đặt chỗ trước theo ước tính (token vào + `maxTokens`), điều chỉnh sau. Chỉ cộng sau khi xong thì 50 lời gọi đồng thời cùng lọt qua khi ngân sách còn $0,01. Nhiều instance: bộ đếm ở Redis.
</details>

### E7
<details><summary>Xem đáp án</summary>

Regex `\[doc-(\d+)\]`, tập trích ⊆ tập cung cấp và khác rỗng. Nó không chứng minh nguồn *ủng hộ* câu trả lời; việc đó cần chấm mẫu.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Trước: đọc 4.480 × 0,10 = $0,000448; ghi 20 × 2,5 = $0,00005; còn lại 700 × 2 = $0,0014; ra $0,0025 → **$0,0044**. Sau: ghi 4.510 × 2,5 = $0,011275; còn lại 720 × 2 = $0,00144; ra $0,0025 → **$0,0152**, khoảng **3,5 lần**. Tiêu đề nói "gấp 5" không khớp số liệu: nếu hóa đơn thật sự gấp 5 thì còn nguyên nhân khác (đầu ra dài hơn, thử lại, tính năng khác). Luôn tính lại thay vì tin tiêu đề.
2. Mỗi lần ghi trả 1,25× giá vào mà không ai đọc lại. Không cache: 5.230 × 2 + 2.500 → $0,0130.
3. Giữ system ổn định; đưa tên và giờ vào *cuối*, trong message của người dùng. Hoặc không nhờ model: app tự thêm "Chào An," vào trước câu trả lời.
4. Tỉ lệ đọc cache tụt dưới 50% trong 15 phút; chi phí mỗi request lệch quá 50% so với cùng giờ hôm trước.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Token × giá, vào và ra; thường là phần ra và phần vào thay đổi.
2. Tiền tố khác nhau mỗi lần nên không bao giờ trúng cache.
3. TTFT; không cải thiện tổng thời gian.
4. Xem E3.
5. Ít, lệch, và người dùng không biết câu trả lời sai.
</details>
