# INC-09 · Gợi ý điều tra

> Mở từng tầng một; thử lại trên lab trước khi mở tầng tiếp.

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Đếm số dòng `TX BEGIN` trong phần API và trong phần job. Rồi nhìn chữ ở cuối mỗi dòng SQL.
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

"Rollback lỗi" cần có một transaction để rollback. Có transaction nào không? Nếu không, *ai* chịu trách nhiệm mở nó, và người đó có được gọi trong luồng của job không? Thử in stack trace trong `saveOrder()` ở cả hai luồng rồi so.
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Trong `importFile()`, lời gọi `saveOrder(line)` viết đầy đủ là `this.saveOrder(line)`. `this` là object nào? Biến `service` trong `main` là object nào?
</details>
