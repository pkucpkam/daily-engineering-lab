# OBS-03 · Bài tập — Cardinality

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Nhân
`http_request_duration_seconds` histogram 12 thùng (kể cả +Inf), `method` 5, `status` 8, `uri` 60, 15 pod. Trần số chuỗi? (Nhớ `_sum`, `_count`.)

### E2. Duyệt nhãn
Cho qua hay không: `tenantId` (35 khách doanh nghiệp); `country`; `exception`; `sqlQuery`; `httpReferer`; `jobRunId`; `productCategory` (20).

### E3. RAM
Thêm 2 triệu chuỗi, ước lượng 5 KB mỗi chuỗi. Bao nhiêu? Vì sao sau khi sửa app RAM chưa giảm ngay?

### E4. Lọt lưới
Vì sao `"/items/" + sku` làm nổ còn `uri("/items/{sku}", sku)` thì không?

## 🟡 L2 — Apply
### E5. Gây nổ và đo
Làm [lab/](./lab/README.md).
- [ ] Số KB mỗi chuỗi *đo được* trên máy bạn.

### E6. Ngân sách trong CI
Test khởi động app, gọi mọi endpoint, đếm chuỗi, đỏ khi vượt.
- [ ] Thông báo lỗi nêu tên 3 metric lớn nhất.

### E7. Thiết kế lại
`api_calls{customer_id, endpoint, status}` với 20.000 khách, dùng để (a) cảnh báo lỗi, (b) tính tiền, (c) xem khách nào gọi nhiều.
- [ ] Ba cơ chế cho ba nhu cầu.

## 🔴 L3 — Deep
### E8. Nổ không vì ai thêm nhãn
```text
head_series 1,1 triệu → 6,8 triệu trong 3 giờ; không deploy app nào
/tsdb-status: http_client_requests_seconds_bucket 5,2 triệu; nhãn uri: 78.000 giá trị
  uri="/v2/quotes/8f1c…", "/v2/quotes/91ab…"
Chiều đó: bật feature flag "new-pricing" cho 100%
```
1. Nối các dữ kiện thành nguyên nhân. 2. Vì sao review không bắt được? 3. Hành động 10 phút đầu, kèm cấu hình. 4. Ba lưới để lần sau thiệt hại dừng ở một service.
- [ ] Giải thích được vì sao chọn `drop` hay `labeldrop`.

## 🏆 Challenge
Viết bộ đếm top-K (Space-Saving) xuất 10 khách gọi nhiều nhất mà số chuỗi luôn ≤ một hằng số. Bẫy: khách ra khỏi top thì chuỗi cũ làm sao?

---
➡️ Đáp án: [solutions.md](./solutions.md)
