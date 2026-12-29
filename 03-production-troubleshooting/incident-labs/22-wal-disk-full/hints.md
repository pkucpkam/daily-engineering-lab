# INC-22 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

`pg_stat_archiver` bình thường, vậy archive không phải thủ phạm. Còn ai khác có quyền yêu cầu PostgreSQL giữ WAL?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Trong `pg_replication_slots`, dòng nào có `active = f`? Tên nó gợi ra hệ nào, và hệ đó bị làm gì hôm thứ Tư?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Slot là một lời hứa: "đừng xóa WAL cho tới khi tôi đọc xong". Người đọc đã đi, lời hứa vẫn còn.
</details>
