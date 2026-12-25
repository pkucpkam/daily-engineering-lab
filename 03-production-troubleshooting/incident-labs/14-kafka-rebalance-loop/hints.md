# INC-14 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Ở `normal-day.log`, mỗi lần poll được mấy bản ghi? Ở `incident.log`? Dòng `coordinator … left the group` xuất hiện *trước* hay *sau* dòng `processed 50 records`?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Consumer bị coi là chết khi nào, nếu heartbeat vẫn gửi đều từ một thread khác? Sau khi commit thất bại, chủ mới của partition đọc từ offset nào?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

50 × 70 ms = 3,5 giây. Giới hạn giữa hai lần `poll` là 3 giây. Không lô nào *từng* commit được.
</details>
