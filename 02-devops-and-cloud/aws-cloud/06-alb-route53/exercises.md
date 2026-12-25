# AWS-06 · Bài tập — ALB & Route 53

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Mã lỗi
Gán 502/503/504/460: (a) mọi máy trượt health check vì đường dẫn sai và target group mới tạo chưa có máy nào; (b) truy vấn 90 giây; (c) app OOM giữa request; (d) người dùng đóng tab; (e) SG app không cho ALB.

### E2. Thời gian phát hiện
Interval 30 giây, ngưỡng hỏng 5. Máy chết bao lâu thì ngừng nhận traffic? Chỉnh để dưới 30 giây. Giá phải trả khi chỉnh quá gắt?

### E3. Alias hay CNAME
`shop.vn`, `www.shop.vn`, `api.shop.vn` → ALB; `mail.shop.vn` → nhà cung cấp ngoài.

### E4. Rule
Viết thứ tự rule: `/api/v2/*` → v2; `/api/*` → v1; host `admin.shop.vn` → admin, chỉ từ IP công ty; còn lại → web; HTTP → HTTPS.

## 🟡 L2 — Apply
### E5. HTTPS + canary
Làm [lab/](./lab/README.md).
- [ ] 1.000 request, phân bố thật so với trọng số; thời gian quay về 0%.

### E6. 502 khi deploy
Tái hiện 502 bằng cách tắt app trước khi deregister; sửa tới 0 lỗi với 50 req/s.
- [ ] Bảng cấu hình trước/sau.

### E7. Canary DNS
Tạo hai record weighted 90/10, `dig` 100 lần từ một máy, rồi từ 3 resolver khác nhau.
- [ ] Giải thích phân bố thấy được.

## 🔴 L3 — Deep
### E8. 502 bí ẩn 0,05%
```text
ALB idle timeout 60 s. HTTPCode_ELB_502: ~0,05%, đều cả ngày, cao hơn lúc VẮNG khách
Access log các dòng 502: target_processing_time = -1, request_processing_time = 0.001
App log: không có gì. Tomcat keepAliveTimeout = 20 s
Client thử lại thì được; nhưng POST /payments không thử lại
```
1. Kể chuyện từng mili giây. 2. Vì sao nhiều hơn lúc *vắng*? 3. `-1` nghĩa là gì? 4. Sửa ở đâu, giá trị nào, vì sao không sửa phía ALB? 5. Với `POST /payments` bị 502: app đã nhận request chưa? Client phải làm gì?
- [ ] Có dự đoán con số sau khi sửa và cách kiểm chứng.

## 🏆 Challenge
Hai vùng, Route 53 failover; đo thời gian chuyển thật ở client Java có và không chỉnh `networkaddress.cache.ttl`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
