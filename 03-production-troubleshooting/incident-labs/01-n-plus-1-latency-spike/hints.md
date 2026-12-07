# INC-01 · Gợi ý điều tra (Hints)

> Mở từng tầng một. Thử kiểm chứng lại trên lab trước khi mở tầng kế tiếp.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

So sánh hai dòng trong [evidence/dashboard.md](./evidence/dashboard.md): **Transactions/s** của DB gần như không đổi (`430 → 440`), nhưng **Statements/s** tăng từ `~450` lên `~21.300` (~×50). Mỗi request đang làm *nhiều* việc với DB hơn, dù mỗi việc rất nhanh (`mean exec 0,04ms`). Slow query log chỉ bắt *từng* câu chậm — không bắt được *nhiều* câu nhanh.
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

1. Đếm câu SQL trong [evidence/app-sql.log](./evidence/app-sql.log) cho **một** request (cùng thread `exec-17`, từ câu đầu tới dòng `AccessLog`): `grep -c "org.hibernate.SQL" evidence/app-sql.log`. Có bao nhiêu câu giống hệt nhau chỉ khác tham số?
2. Trên lab: `--mode=buggy --rttMs=0` vs `--rttMs=1`. Latency thay đổi bao nhiêu khi **mỗi** round-trip thêm 1ms? Nhân với số câu SQL.
3. Changelog: thay đổi nào khiến code mới **chạm vào** một quan hệ trước đây không dùng? Thay đổi nào làm mỗi round-trip đắt hơn?
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

Mở `OrderListApp.listOrdersBuggy` và `PurchaseOrder.customer` (`FetchType.LAZY`). Câu HQL chỉ lấy `PurchaseOrder`; khi `map()` gọi `o.getCustomer().getName()`, Hibernate khởi tạo proxy **từng cái một** → `1 + 50` câu. Tại sao staging không thấy: `50 × RTT` với RTT ≈ 0 là ≈ 0; ở prod sau `OPS-80` (khác AZ), `50 × ~1ms` = `~50ms`. Connection bị giữ suốt thời gian đó → Hikari `active` tăng `2,1 → 9,6` (Little's Law).
</details>
