# ARCH-12 · Bài tập — JPA/Hibernate internals

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Bao nhiêu câu SQL?
Trong một transaction, `flush mode` mặc định, chưa có gì trên bàn. Viết ra từng câu SQL và thời điểm nó chạy:
```java
PurchaseOrder a = em.find(PurchaseOrder.class, 1L);
PurchaseOrder b = em.find(PurchaseOrder.class, 1L);
a.approve();
System.out.println(b.getStatus());
long n = em.createQuery("select count(c) from Customer c", Long.class).getSingleResult();
long m = em.createQuery("select count(o) from PurchaseOrder o", Long.class).getSingleResult();
```

### E2. Đúng hay sai, vì sao?
(a) `flush()` xong thì transaction khác thấy dữ liệu. (b) `merge(x)` làm `x` thành managed. (c) Đổi `@ManyToOne` sang EAGER thì hết N+1. (d) `order.getCustomer().getId()` luôn cần một câu SELECT. (e) Trong transaction `readOnly = true`, sửa field entity rồi commit thì DB đổi.

### E3. Trạng thái entity
Cho biết trạng thái (transient, managed, detached, removed) của biến sau từng dòng:
```java
Customer c = new Customer("An");   // 1
em.persist(c);                     // 2
em.clear();                        // 3
Customer d = em.merge(c);          // 4: c? d?
em.remove(d);                      // 5
```

### E4. Chọn cách nạp
(a) Danh sách đơn 50 dòng, hiện tên khách và số dòng hàng. (b) Sửa địa chỉ một đơn, cần đơn và khách. (c) Xuất 300.000 đơn ra CSV. (d) Trang 20 đơn, mỗi đơn hiện đầy đủ các dòng hàng.

## 🟡 L2 — Apply

### E5. Chạy lab và dự đoán
Làm [lab/](./lab/README.md) bước 1–3.
- [ ] Bảng dự đoán so với kết quả cho ít nhất 6 test, kèm lời giải thích cho chỗ đoán sai.

### E6. Lưới an toàn
Không đổi dòng code nào của `nPlusOne()`, đưa 21 câu SQL xuống còn 3 chỉ bằng cấu hình. Viết thành test.
- [ ] Test xanh; giải thích vì sao đúng 3. Với `size=50` thì bao nhiêu?

<details><summary>💡 Hint</summary>`hibernate.default_batch_fetch_size`.</details>

### E7. Trần số SQL
Viết hàm `assertMaxQueries(int max, Runnable work)` dùng `Statistics`, áp cho 3 cách đọc trong lab. Sau đó cố ý thêm `o.getLines().size()` vào một cách và xem test đỏ.
- [ ] Thông báo lỗi ghi rõ số câu thật và trần.

## 🔴 L3 — Deep

### E8. Ticket: job đối soát càng chạy càng chậm
```text
Job đọc 400.000 đơn, đánh dấu RECONCILED, ghi một dòng audit mỗi đơn.
@Transactional bao cả job. for (Long id : ids) { find; set; repo.save(new Audit()); if (repo.countByStatus("ERROR") > 100) stop; }
10.000 đơn đầu: 40 giây. 10.000 đơn thứ năm: 9 phút. Đơn thứ ~70.000: OutOfMemoryError.
Audit dùng IDENTITY. batch_size=100 "đã bật nhưng không thấy tác dụng".
Trong lúc chạy, API sửa đơn bị treo.
```
1. Giải thích vì sao thời gian tăng dần chứ không tuyến tính. 2. Vì sao hết bộ nhớ? 3. Vì sao batching không có tác dụng? Có ít nhất hai lý do. 4. Vì sao API treo? 5. Viết lại job; ước lượng số lượt đi về DB trước và sau. 6. Job chết giữa chừng thì chạy lại thế nào?
- [ ] Có bảng so sánh trước/sau và cách kiểm chứng từng giả thuyết.

## 🏆 Challenge
**Gắn với:** Project 1 — Milestone 1. Đặt trần số SQL cho mọi endpoint đọc và chạy trong CI.

---
➡️ Đáp án: [solutions.md](./solutions.md)
