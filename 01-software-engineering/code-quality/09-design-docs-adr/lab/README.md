# CQ-09 · Lab — Review một design doc có lỗi

> **Mục tiêu:** tập đọc doc như người có quyền nói "không", rồi viết lại phần yếu nhất.
> **Thời lượng:** 90 phút · **Cấp:** L2
> Lab này không có code để chạy.

## 1. Cấu trúc
```text
lab/
├── doc-can-review.md          # design doc có 12 vấn đề cài sẵn
└── solutions/review-mau.md    # mở SAU khi đã viết review của mình
```

## 2. Các bước

### Bước 1 — Đọc một lượt, 5 phút
Đóng file. Viết ra: vấn đề là gì? Quyết định cần đưa ra là gì? Không viết được thì đó đã là góp ý đầu tiên.

### Bước 2 — Review, 40 phút
Đọc [doc-can-review.md](./doc-can-review.md) theo thứ tự ở README §3.5: vấn đề → mục tiêu → phương án rẻ hơn → khi hỏng → quay lại. Mỗi góp ý ghi:
```text
[chặn | câu hỏi | gợi ý] Mục X: vấn đề → vì sao quan trọng → điều gì sẽ giải quyết được nó
```
Tự tính lại mọi con số trong doc.

### Bước 3 — So sánh, 15 phút
Mở [review-mau.md](./solutions/review-mau.md). Ghi lại **loại** vấn đề bạn bỏ sót (số liệu, bảo mật, vận hành, dữ liệu…). Đó là danh sách nhắc cho lần review sau.

### Bước 4 — Viết lại, 30 phút
Viết lại mục 1, 2 và 6 theo [template](../../../../docs/templates/design-doc-template.md).

## 3. Tự chấm

| Tìm được | Nhận xét |
| :--- | :--- |
| dưới 5 | đọc lại README §3.2–§3.4 rồi làm lại sau một tuần |
| 5–8 | tốt; xem nhóm bị bỏ sót |
| 9 trở lên, có cả lỗi phép tính | sẵn sàng review doc thật |
