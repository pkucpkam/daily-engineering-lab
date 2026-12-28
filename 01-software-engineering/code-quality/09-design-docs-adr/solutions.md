# CQ-09 · Đáp án — Design doc và ADR

> ⚠️ Chỉ mở sau khi đã tự làm. Bài viết không có một đáp án đúng; so *lý do*, không so câu chữ.

### E1
<details><summary>Xem đáp án</summary>

(a) PR; ADR ngắn nếu thư viện lộ ra API. (b) Design doc, kèm ADR cho từng lựa chọn lớn. (c) PR. (d) ADR: nhỏ nhưng rất khó quay lại và sẽ bị hỏi mãi. (e) Làm thử trước, rồi viết ADR với kết quả. Viết doc trước khi biết là đoán.
</details>

### E2
<details><summary>Xem đáp án</summary>

- Tỷ lệ bỏ giỏ ở bước thanh toán từ 38% xuống dưới 30%, đo bằng sự kiện `checkout_started`/`checkout_completed`.
- Giữ p99 dưới 300 ms ở 500 req/s trong 30 phút, đo bằng k6 trên staging; hiện vỡ ở 180 req/s.
- Tỷ lệ deploy phải rollback hoặc vá nóng từ 6/30 xuống dưới 2/30 (change failure rate).

Dấu hiệu tốt: bạn hình dung được ngày nào đó phải nói "chưa đạt".
</details>

### E3
<details><summary>Xem đáp án</summary>

Ví dụ: không gửi tin khuyến mãi (chỉ tin giao dịch); không cho người dùng chọn giờ nhận; không bảo đảm thứ tự giữa email và SMS; không lưu nội dung quá 30 ngày. Dòng vô dụng: "không thay thế hệ thống kế toán".
</details>

### E4
<details><summary>Xem đáp án</summary>

"Không hiện đại" không phải tiêu chí đã nêu. Viết lại: *"Cron mỗi phút: đơn giản nhất, không thêm hạ tầng, đội đã quen, và đủ nếu chấp nhận trễ tới 60 giây. Không chọn vì mục tiêu 2 yêu cầu dưới 10 giây. Nếu mục tiêu này được nới, cron là lựa chọn tốt hơn."* Câu cuối cho người đọc biết điều gì sẽ đổi quyết định.
</details>

### E5
<details><summary>Xem đáp án</summary>

Xem [lab/solutions/review-mau.md](./lab/solutions/review-mau.md).
</details>

### E6
<details><summary>Xem đáp án</summary>

Tự chấm: (1) Context có ít nhất 3 con số? (2) Phương án bị loại vì tiêu chí có trong Context? (3) Có ít nhất một hệ quả xấu? (4) Điều kiện xem lại có số? (5) Bỏ tên công nghệ đi, người đọc còn hiểu bài toán không?
</details>

### E7
<details><summary>Xem đáp án</summary>

ADR cũ chỉ đổi dòng trạng thái: `Superseded by ADR-000X`. ADR mới mở đầu: *"ADR-0003 giả định đỉnh 60 đơn/giây. Từ tháng 6, đỉnh đo được 1.200/giây."* Quyết định cũ không sai; nó đúng với dữ kiện lúc đó. Viết như vậy để người sau dám ghi quyết định.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Đồng ý: cần không dấu, chịu sai nhẹ, 30 req/s, 6 tuần. Khác ở giả định: (i) PostgreSQL có đủ nhanh và đủ *đúng* với 400.000 sản phẩm không; (ii) tính năng gợi ý có thật sự sắp tới không; (iii) công vận hành Elasticsearch với 4 người. Cuộc tranh luận về "chuẩn ngành" không chạm vào cái nào.

**2.** Hai ngày, dữ liệu thật: 100 câu tìm lấy từ log, người bán hàng đánh dấu kết quả đúng. Ngưỡng đặt trước: PostgreSQL (`unaccent` + `pg_trgm`) đạt khi p95 < 150 ms ở 30 req/s **và** sản phẩm đúng nằm trong 10 kết quả đầu ở ít nhất 85/100 câu. Đạt thì chọn PostgreSQL. Trượt thì đo Elasticsearch bằng đúng bộ đó; nó cũng phải đạt.

**3.** Khung: vấn đề; mục tiêu (hai ngưỡng trên); không phải mục tiêu: gợi ý cá nhân hóa, tìm trong mô tả dài; phương án: không làm gì (`LIKE`), PostgreSQL, Elasticsearch, dịch vụ thuê; kết quả đo; khi hỏng (Elasticsearch lệch với DB thì sao? PostgreSQL chậm thì ảnh hưởng đặt hàng không?); triển khai sau cờ.

**4.** *"An chỉ ra rằng nếu làm gợi ý trong năm nay thì sẽ phải có Elasticsearch và việc chuyển đổi tốn khoảng 3 tuần. Chúng tôi chấp nhận rủi ro đó vì tính năng chưa có trong kế hoạch. Xem lại khi nó được duyệt, hoặc khi tỷ lệ tìm đúng dưới 80%."* Ý kiến của An trở thành điều kiện xem lại, không phải kẻ thua cuộc.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Doc: lớn, nhiều đội, khó quay lại, trước khi làm. ADR: một lựa chọn sẽ bị hỏi lại. Không gì cả: nhỏ và dễ quay lại, chỉ cần mô tả PR.
2. Tốt: "không bảo đảm thứ tự giữa các kênh". Vô dụng: "không làm hệ kế toán".
3. Chết, chậm, lặp, sai.
4. Bước mà sau đó rollback code không khôi phục được: xóa cột, gửi email, phát event đổi nghĩa.
5. Giá trị của nó là lý do *lúc đó*. Sửa đi thì mất thông tin duy nhất không có trong code.
</details>
