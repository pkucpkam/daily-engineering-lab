# DIST-16 · Bài tập — Tìm kiếm với Elasticsearch và đồng bộ từ database

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Dựng inverted index
Hai tài liệu: #1 "Giày chạy bộ nam", #2 "Giày da nam". Analyzer: cắt theo dấu cách, viết thường, bỏ dấu. Viết index. Tìm "giầy nam" (sai chính tả) ra gì, vì sao?

### E2. PostgreSQL hay Elasticsearch?
(a) Tìm nhân viên theo tên, 8.000 người. (b) Sàn thương mại 30 triệu sản phẩm, lọc nhiều chiều. (c) Tìm trong 2 TB log mỗi ngày. (d) Tìm hợp đồng theo nội dung, 400.000 văn bản, phải khớp ngay sau khi lưu.

### E3. Đọc từ đâu?
Chọn DB hay index cho: danh sách kết quả tìm; giá khi thanh toán; trang chi tiết; "sản phẩm tôi vừa tạo"; gợi ý khi gõ.

### E4. Sắp thứ tự reindex
Sắp lại: đổi alias · chép toàn bộ từ DB · tạo index mới · xóa index cũ · bật ghi song song · đối chiếu. Đổi chỗ hai bước nào gây mất dữ liệu?

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán kết quả tìm của cả năm test trước khi chạy.
- [ ] Đổi `>=` thành `>` trong `SearchCluster.write`: test nào đỏ? Hành vi đó có sai không?

### E6. Đối chiếu
Viết hàm nhận hai danh sách `(id, version)` đã sắp theo id (từ DB và index), trả về: thiếu, thừa, cũ. Chỉ duyệt mỗi danh sách một lần.
- [ ] Test đủ ba loại lệch, hai danh sách trống, và một bên trống.
- [ ] Bộ nhớ không tăng theo số phần tử nếu nguồn là iterator.

<details><summary>💡 Hint</summary>Giống bước merge của merge sort: hai con trỏ, tiến bên có id nhỏ hơn.</details>

### E7. Xóa và dọn dẹp
Trong lab, thêm hàm dọn mọi tài liệu đã đánh dấu xóa. Viết test cho thấy dọn quá sớm làm sản phẩm sống lại.
- [ ] Test chứng minh lỗi, và bạn nêu được quy tắc chọn thời gian chờ trước khi dọn.

<details><summary>💡 Hint</summary>Sự kiện muộn nhất có thể trễ bao lâu? Nghĩ tới thời gian giữ của Kafka và lúc consumer dừng.</details>

## 🔴 L3 — Deep

### E8. Thiếu 1.200 sản phẩm sau khi đổi alias
```text
09:00  tạo products_v2
09:05  bắt đầu chép từ DB (SELECT … ORDER BY id, theo lô 5.000)
09:40  bật ghi song song v1 + v2
10:28  chép xong. DB: 50.000.000   v2: 49.999.120
10:30  đổi alias sang v2, xóa v1
11:00  khách báo: giá cũ, sản phẩm mới đăng sáng nay không thấy
Log bulk: "HTTP 200" cho mọi lô. Trong một lô được lưu lại:
  {"errors": true, "items": [ … {"index":{"_id":"8812","status":400,
   "error":{"type":"document_parsing_exception","reason":"failed to parse field [weight]"}}} … ]}
Indexer không dùng version_type. DB nhận khoảng 25 thay đổi/giây.
```
1. Có ít nhất ba lỗi độc lập. Mỗi lỗi gây ra triệu chứng nào?
2. Ước lượng số thay đổi bị ảnh hưởng do cửa sổ 09:05–09:40.
3. Vì sao so tổng số lượng không đủ để phát hiện hết? Cho ví dụ lệch mà tổng vẫn bằng nhau.
4. Bây giờ làm gì? v1 đã xóa. Hệ vẫn đang nhận thay đổi.
5. Viết lại quy trình, có cổng dừng ở mỗi bước.
- [ ] Câu 4 không cần ngừng tìm kiếm.

## 🏆 Challenge
**Gắn với:** Project 1, danh mục sản phẩm. Dựng Elasticsearch bằng Docker Compose, nối với outbox có sẵn, đo p99 độ trễ đồng bộ, rồi reindex trong khi k6 đang ghi. Chứng minh lệch bằng 0.

---
➡️ Đáp án: [solutions.md](./solutions.md)
