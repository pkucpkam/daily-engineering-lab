# INC-04 · Gợi ý điều tra (Hints)

> Mở từng tầng một.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

`stock_seen = 48` có **40** đơn: 40 transaction đọc được tồn kho 48 rồi mỗi transaction ghi `stock = 47`. Ghi giá trị **tuyệt đối** tính từ một lần đọc cũ — người ghi sau đè lên người ghi trước.
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

Ở `READ COMMITTED`, `SELECT` không khóa gì. `UPDATE product SET stock = ?` chờ khóa dòng nếu transaction khác đang sửa, nhưng khi được chạy, nó ghi đúng giá trị `?` mà app đã tính — không đánh giá lại gì ([DB-10](../../../01-software-engineering/database/10-isolation-levels-anomalies/README.md) §lost update). Còn kiểm tra `stock <= 0` thì dựa trên giá trị đọc cũ → không ai thấy hết hàng.
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

Mẫu "đọc → kiểm tra → tính ở app → ghi tuyệt đối" trong `@Transactional` mặc định. 100 request đọc gần như cùng lúc (cửa sổ ~3ms do gọi `promotionClient`), đều thấy stock 47–50, đều qua kiểm tra, đều ghi `stock_seen − 1`. Kết quả cuối = giá trị ghi bởi transaction commit cuối (47). Test tuần tự không bao giờ chồng lấn → không phát hiện.
</details>
