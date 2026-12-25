# INC-12 · Gợi ý điều tra

<details><summary>🔍 Hint 1 — Nhìn vào đâu?</summary>

`TIME_WAIT` tự biến mất, do hệ điều hành quản lý. `CLOSE_WAIT` **không bao giờ** tự hết. Có bao nhiêu? Cột cuối là PID của ai?
</details>

<details><summary>🛠️ Hint 2 — Hỏi câu gì?</summary>

Trong bắt tay đóng kết nối, `CLOSE_WAIT` nghĩa là: "bên kia đã đóng, hệ điều hành đã báo cho ứng dụng, đang chờ ứng dụng gọi `close()`". Bao nhiêu lần gọi trong `app.log` thất bại?
</details>

<details><summary>🎯 Hint 3 — Gần đáp án</summary>

Trong `orderStatus()`, tìm mọi đường thoát khỏi method. Đường nào không đi qua `socket.close()`?
</details>
