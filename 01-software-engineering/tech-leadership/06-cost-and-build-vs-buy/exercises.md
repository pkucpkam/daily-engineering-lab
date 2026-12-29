# LEAD-06 · Bài tập — Chi phí, ROI và quyết định tự làm hay mua

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Chi phí nào bị quên?
"Kafka là mã nguồn mở nên miễn phí. Cài mất ba ngày."

### E2. Tốt hay xấu?
| | Tháng 1 | Tháng 6 |
| :--- | ---: | ---: |
| Hóa đơn cloud | 80 triệu | 150 triệu |
| Đơn hàng | 400.000 | 600.000 |

Tính chi phí mỗi đơn. Bạn hỏi gì tiếp?

### E3. Lõi hay phụ trợ?
Với một sàn bán vé: (a) sơ đồ chọn ghế realtime; (b) xuất hóa đơn điện tử; (c) đăng nhập; (d) chống đầu cơ vé; (e) hệ chấm công nhân viên.

### E4. Tiền đã mất
Đã chi 600 triệu cho hệ A. Cần thêm 300 triệu để xong. Hệ B mua ngay 250 triệu, cùng kết quả, cùng chi phí nuôi. Chọn gì? Con số 600 đóng vai trò gì?

## 🟡 L2 — Apply

### E5. Độ nhạy
Dùng [lab/](./lab/README.md).
- [ ] Tìm chi phí một tháng công làm hai phương án bằng nhau sau 3 năm.
- [ ] Đổi phí mua tăng 15% mỗi năm. Kết luận nào đổi?

<details><summary>💡 Hint</summary>Giải bằng tay được: đặt hai tổng bằng nhau, ẩn là chi phí tháng công.</details>

### E6. Chi phí rời đi
Chọn một dịch vụ bạn đang dùng (cloud DB, công cụ log, hệ ticket). Ước lượng công để rời.
- [ ] Chia ra: dữ liệu, tích hợp, thói quen người dùng, hợp đồng.
- [ ] Thử xuất dữ liệu thật của tài khoản thử nghiệm. Có thiếu gì không?

<details><summary>💡 Hint</summary>Lịch sử và quyền truy cập thường không nằm trong file xuất.</details>

### E7. Đề xuất một trang
Viết theo mẫu §4.2 cho một cải tiến thật.
- [ ] Mỗi số ghi *đo*, *hỏi* hoặc *đoán*.
- [ ] Có "không làm gì" và cái giá của nó.

<details><summary>💡 Hint</summary>Viết dòng "Kết luận đổi nếu" trước. Không viết được nghĩa là chưa hiểu.</details>

## 🔴 L3 — Deep

### E8. Rời cloud
```text
CTO đọc bài báo "chúng tôi tiết kiệm hàng triệu đô khi rời cloud" và hỏi: "Còn ta?"
Hiện tại: 420 triệu/tháng. Trong đó: máy chủ 210, DB quản lý 95, truyền dữ liệu 40, log 45, khác 30.
Mức dùng CPU trung bình 14%. Môi trường thử chạy 24/7: 60 triệu (nằm trong 210).
Đề xuất của đội hạ tầng: mua máy 3 tỉ (dùng 5 năm), thuê chỗ đặt 45 triệu/tháng, thêm 2 người (45 triệu/người/tháng).
Tải đỉnh gấp 9 lần thường, 4 ngày mỗi năm.
```
1. Tính chi phí tháng của phương án đội hạ tầng. Nó bỏ sót những gì?
2. Không rời đi: có thể cắt bao nhiêu trong 60 ngày? Ghi rõ giả định.
3. So hai con số *sau* khi tối ưu. Kết luận?
4. Bài báo kia đúng với họ. Kể ba điều kiện khiến nó không đúng với bạn.
5. Viết câu trả lời 5 câu cho CTO.
- [ ] Câu trả lời nói rõ điều gì sẽ làm bạn đổi ý.

## 🏆 Challenge
Tìm một đề xuất đầu tư kỹ thuật đã duyệt cách đây một năm. So con số trong đó với thực tế. Viết nửa trang về chỗ lệch nhất, không nêu tên ai.

---
➡️ Đáp án: [solutions.md](./solutions.md)
