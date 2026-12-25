# INC-10 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Chỉ nhìn cột `dbQueries`. Bao nhiêu giây bằng 0? Khi khác 0 thì bao nhiêu? Bao nhiêu query *thật sự cần* cho một key?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Query mất 400 ms, tải 1.000 req/s. Trong 400 ms đó có bao nhiêu request đến, và mỗi request thấy gì trong cache?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Đọc `homepage()`: giữa lúc phát hiện hết hạn và lúc `cache.put` có gì ngăn request thứ hai làm cùng việc? Thêm nữa: nếu query bị timeout ở pool, ai ghi lại cache?
</details>
