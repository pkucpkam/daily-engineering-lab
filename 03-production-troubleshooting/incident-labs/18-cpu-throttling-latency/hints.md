# INC-18 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Dòng cuối của `summary.txt`. `nr_throttled` đếm cái gì?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Cứ 2 giây lại có gì đó chạy. Nó dùng tổng cộng bao nhiêu CPU, bằng bao nhiêu thread? So với quỹ của một khung 100 ms.
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

GC cần 96 ms CPU, quỹ mỗi khung là 50 ms, và request nào tới đúng lúc quỹ cạn thì phải chờ tới khung sau, dù nó chỉ cần 8 ms.
</details>
