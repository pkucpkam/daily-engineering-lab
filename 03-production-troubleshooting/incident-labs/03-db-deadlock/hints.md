# INC-03 · Gợi ý điều tra (Hints)

> Mở từng tầng một. Thử kiểm chứng lại trên lab trước khi mở tầng kế tiếp.

---

<details><summary>🔍 Hint 1 — Nhìn vào đâu trước?</summary>

Trong mỗi khối `deadlock detected`, dòng `Process A: <câu lệnh>` là câu **đang chờ** của mỗi bên — không phải câu đã lấy khóa. Câu đã lấy khóa là câu chạy **trước** đó trong cùng transaction. Ghi ra: mỗi bên đang chờ bảng nào, và (suy từ code) đã giữ bảng nào.
</details>

---

<details><summary>🛠️ Hint 2 — Dùng công cụ nào và tìm cái gì?</summary>

Mở `FulfillmentApp.cancelOrder` và `FulfillmentApp.restock`. Liệt kê thứ tự bảng mà mỗi transaction ghi. Hai danh sách có cùng thứ tự không? Sau đó: tại sao `deadlock_timeout = 1s` làm mỗi deadlock tốn ít nhất 1 giây cho **cả hàng chờ** phía sau (xem `Wait queue: 25064, 26180, 24412`)?
</details>

---

<details><summary>🎯 Hint 3 — Đường dẫn tới Root Cause</summary>

`cancelOrder`: `order_line` (1 dòng) → `inventory` (SKU). `restock`: `inventory` (SKU) → `order_line` (mọi dòng của SKU). Cùng SKU, ngược thứ tự → chu trình chờ. Flash sale dồn hủy đơn vào 4 SKU và job chạy liên tục → xác suất hai bên chạm cùng SKU cùng lúc tăng vọt. Retry không đổi thứ tự khóa → lại deadlock, lại chờ 1s, kéo theo hàng chờ.
</details>
