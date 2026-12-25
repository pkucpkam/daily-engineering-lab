# DIST-05 · Bài tập — Partitioning & Consistent hashing

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đi trên vòng
Vòng 0–99. A ở 10, 60; B ở 30, 80; C ở 45. Khóa băm ra 5, 12, 30, 50, 95 thuộc node nào? Bỏ B thì khóa nào đổi chủ, sang ai?

### E2. Chi phí thêm node
Cụm cache 10 node, 200 GB, hit 96%, 50.000 req/s. Thêm một node. Tính số miss/giây ngay sau đó với `% N` và consistent hashing. DB chịu 4.000 req/s: cách nào sống?

### E3. Range hay hash?
(a) Log theo thời gian, xóa sau 30 ngày; (b) phiên đăng nhập; (c) tin nhắn trong phòng chat, đọc 50 tin gần nhất; (d) bảng tra mã tỉnh.

### E4. Khóa này hỏng khi nào?
`country` · `UUIDv4` · `auto_increment` với range · `(tenant_id)` với một khách chiếm 60% dữ liệu · `order_status`.

## 🟡 L2 — Apply
### E5. Cài và đo
Làm [lab/](./lab/README.md).
- [ ] Bảng độ lệch theo V và phần trăm khóa di chuyển khi thêm/bớt node; so với lý thuyết.

### E6. Vòng băm có trọng số và nhân bản
Mở rộng: node có trọng số; `nodesFor(key, 3)` trả ba node **vật lý khác nhau**.
- [ ] Test: ba điểm liên tiếp của cùng một node không làm trả trùng.

### E7. Tách khóa nóng
Bộ đếm lượt xem trên Redis: khóa thường và khóa nóng (tách 16). Viết `increment`, `get`, và cách chuyển một khóa từ thường sang nóng *khi đang chạy*.
- [ ] Không mất lượt nào trong lúc chuyển.

## 🔴 L3 — Deep
### E8. Cụm 12 node, một node đỏ
```text
Cụm KV 12 node, consistent hashing V=256. CPU trung bình 31%.
node-7: CPU 98%, p99 900 ms. Các node khác p99 6 ms.
Dung lượng: node-7 = 104% trung bình. Số khóa: 101% trung bình.
QPS node-7: 61.000; trung bình: 14.000
Đội đã thử: thêm 3 node → node-7 vẫn 97%. Tăng V lên 1024 → không đổi.
Top key node-7: config:global  46.500 QPS (GET, 1,2 KB, đổi vài lần mỗi ngày)
```
1. Vì sao hai việc đã thử không có tác dụng? 2. Ba cách sửa, so độ mới của dữ liệu và công sức. 3. Trong hai lần thử đó, hệ đã trả giá gì? 4. Dashboard cần thêm gì để thấy điều này trong 5 phút?
- [ ] Có tính tải node-7 sau khi sửa.

## 🏆 Challenge
Cài jump consistent hash (Lamping & Veach) và so với vòng băm về độ đều, bộ nhớ, khả năng bỏ một node bất kỳ.

---
➡️ Đáp án: [solutions.md](./solutions.md)
