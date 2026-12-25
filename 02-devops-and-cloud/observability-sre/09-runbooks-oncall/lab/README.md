# OBS-09 · Lab — Ba runbook, thử bằng người thật

> **Mục tiêu:** runbook dùng được bởi người không viết ra nó. **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần môi trường của [OBS-08 lab](../../08-symptom-based-alerting/lab/README.md) hoặc bất kỳ app nào bạn có.

## 1. Chọn ba cảnh báo
| | Cảnh báo | Cách gây ra |
| :---: | :--- | :--- |
| 1 | `OrdersErrorBudgetFastBurn` | bật lỗi 30% bằng cờ (giả bản deploy hỏng) |
| 2 | `OrdersLatencyHigh` | giữ khóa trên một hàng nóng bằng `psql` |
| 3 | `InvoiceConsumerLagHigh` | gửi một message không phân tích được |

## 2. Tự xử lý, ghi lại
Gây sự cố, xử lý, *ghi mọi lệnh đã gõ* (`script` hoặc lịch sử terminal), cả lệnh thừa. Rồi viết runbook theo mẫu [README §4.2](../README.md). Tối đa hai màn hình.

## 3. Thử với người khác
Bạn gây sự cố. Người kia chỉ có tin cảnh báo và link. **Bạn không được nói.** Ghi:

| Runbook | Thời gian tới giảm thiểu | Câu họ hỏi/chỗ họ dừng | Lệnh sai/thiếu |
| :--- | ---: | :--- | :--- |
| 1 | | | |
| 2 | | | |
| 3 | | | |

Không có ai? Để ba ngày, rồi tự làm theo *đúng từng chữ*, không dùng trí nhớ.

## 4. Sửa rồi thử lại
Sửa runbook theo bảng trên. Lần hai nhanh hơn bao nhiêu? ______

## 5. Lên một bậc
Chọn phần chẩn đoán lặp lại của một runbook, viết `triage.sh` in ra: phiên bản đang chạy, lần deploy cuối, tỉ lệ lỗi theo endpoint, pending của pool, top 3 truy vấn đang chạy. Chỉ *đọc*, không sửa gì.

## Kỳ vọng
Lần thử đầu luôn lộ ít nhất một giả định bạn không biết là mình có: context kubectl, quyền, tên namespace.

## 🧹 Teardown
Tắt các cờ gây lỗi; nhả khóa `psql`.

## Khi gặp lỗi
- Người thử bỏ cuộc sau 10 phút: đó là kết quả tốt nhất có thể; hỏi *lúc nào* họ mất phương hướng.
