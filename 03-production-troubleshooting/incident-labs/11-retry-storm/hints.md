# INC-11 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Lấy t=5s: 50 khách → 150 lời gọi pricing → 450 lời gọi tax. Hai phép chia cho cùng một kết quả.
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Cột "hàng đợi tax" vẫn trên 1.000 khi `tax` đã nhanh trở lại. `checkout` chờ `pricing` bao lâu, `pricing` chờ `tax` bao lâu? Một request nằm trong hàng đợi 2 giây thì khi được xử lý xong, còn ai chờ kết quả không?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Ba thứ cần nhìn trong code: `callWithRetry` được gọi ở mấy tầng; giữa hai lần thử có gì; `taxWorkers.acquire()` có giới hạn hàng đợi không và server có biết client đã bỏ đi không.
</details>
