# INC-19 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

Chạy `simulate.sh` và đọc `backups/backup.err`. Có bao nhiêu dòng lỗi? Log `backup.log` có nhắc tới file đó không? So với nhật ký thay đổi.
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Trong `a | b`, biến `$?` là mã thoát của `a` hay của `b`? Thử: `false | true; echo $?`
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

`gzip` nén xong những gì nó nhận được, và nó nhận được rất ít. Giờ đếm: giữ 7 bản, hỏng 10 đêm.
</details>
