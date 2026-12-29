# INC-23 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

CPU thấp mà mọi thứ chậm nghĩa là *đang chờ*, không phải đang làm. Cột `wait_event_type` và `blocked_by` trong `sessions.txt` cho biết chờ ai.
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

`state = idle in transaction` nghĩa là gì? Câu `SELECT` của nó xong từ 13:20. Khi nào khóa của một transaction được nhả?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Hàng đợi khóa của PostgreSQL có thứ tự. Người tới sau phải chờ cả người *đang chờ* trước mình, nếu hai bên xung đột.
</details>
