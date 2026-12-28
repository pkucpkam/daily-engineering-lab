# INC-20 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Trong log đêm 1, `page 0` là 1..100 và `page 1` là 201..300. Câu truy vấn của trang 1 là gì, và lúc nó chạy thì tập `PENDING` bắt đầu từ id nào?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

`OFFSET 100` bỏ qua 100 dòng đầu *của tập hiện tại*, không phải của tập lúc job bắt đầu. Job đã làm gì với tập đó giữa hai lần truy vấn?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Hãy nhớ *đã đọc tới id nào* thay vì *đã đọc bao nhiêu trang*.
</details>
