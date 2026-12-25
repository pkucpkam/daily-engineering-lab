# DIST-14 · Bài tập — Distributed locks & fencing

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đúng hay hiệu quả?
(a) Chỉ một instance làm nóng cache; (b) không bán chiếc cuối hai lần; (c) không gửi báo cáo ngày hai lần; (d) giới hạn 1 lời gọi đồng thời tới API đối tác; (e) không sinh hai số hóa đơn giống nhau.

### E2. Tìm lỗi
```java
if (redis.setnx(key, "x") == 1) {
    redis.expire(key, 10);
    work();                // p99 = 14 giây
    redis.del(key);
}
```
Nêu ≥ 4 lỗi và hậu quả cụ thể.

### E3. Redlock
5 node, TTL 10 s, xin mất 1,2 s, được 3 node. Thời gian hiệu lực còn lại (bỏ qua độ trôi)? Một trong ba node restart mất dữ liệu ngay sau đó: người khác lấy được khóa không?

### E4. Thay khóa
Thay từng khóa Redis bằng cơ chế DB: trừ kho; mỗi khách một giỏ hàng đang mở; 10 worker chia nhau bảng jobs; sửa hồ sơ từ hai màn hình.

## 🟡 L2 — Apply
### E5. Dừng đúng lúc
Làm [lab/](./lab/README.md).
- [ ] Bảng số lần ghi đè sai của ba phương án.

### E6. Dịch vụ khóa trên PostgreSQL
`acquire(name, ttl)` trả token tăng dần, `renew`, `release`; giờ lấy từ DB.
- [ ] Token không bao giờ lùi, kể cả khi khóa bị nhả rồi xin lại.

### E7. Nhả khóa trước commit
Tái hiện: khóa Redis bọc *bên trong* `@Transactional`. Đo số lần đọc cũ với 20 luồng trên một dòng.
- [ ] Bản sửa và giải thích thứ tự.

## 🔴 L3 — Deep
### E8. Số hóa đơn trùng
```text
Sinh số hóa đơn liên tục, không được nhảy số. Redisson RLock "invoice-seq", lock() có watchdog
Đọc max(number) từ DB, +1, INSERT, unlock, rồi transaction commit (@Transactional bọc ngoài)
Trùng: khoảng 3 lần/ngày. Ngày Redis failover: 41 lần. Một ngày có full GC 35 giây: 2 lần
Cột invoice.number KHÔNG có unique ("vì đã có khóa")
```
1. Ba nguyên nhân độc lập khớp với ba con số. 2. Vì sao watchdog không cứu ngày full GC? 3. Thiết kế lại không cần Redis, vẫn liên tục không nhảy số. 4. Giá phải trả về thông lượng, và cách giảm. 5. Xử lý các số đã trùng.
- [ ] Giải thích vì sao sequence của DB không đáp ứng "không nhảy số".

## 🏆 Challenge
Cài khóa bằng etcd lease + `mod_revision` làm token; dừng container bằng `docker pause` để giả lập GC.

---
➡️ Đáp án: [solutions.md](./solutions.md)
