# DIST-03 · Bài tập — Replication

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Mất gì?
Primary cháy lúc 10:00:00.500. Replica trễ 300 ms, tải 2.000 transaction/s. Mất tối đa bao nhiêu giao dịch *đã báo thành công* khi: bất đồng bộ; `on` với một replica đồng bộ; `remote_apply`? Độ trễ mỗi COMMIT thay đổi thế nào?

### E2. Chọn mô hình
(a) Hệ kế toán một vùng; (b) app ghi chú dùng được khi không có mạng; (c) thu thập 500.000 số đo cảm biến mỗi giây; (d) cửa hàng ở châu Âu và châu Á, mỗi khách thuộc một vùng.

### E3. Quorum
N=5. Liệt kê (W, R) sao cho R+W>N, chịu được 2 node chết cho cả đọc lẫn ghi. Chọn gì nếu đọc gấp 100 lần ghi? Hậu quả?

### E4. Xung đột
Hai leader. Lúc 10:00 cả hai có `title='A', price=10`. Vùng 1 sửa `title='B'`, vùng 2 sửa `price=20` và `title='C'`. Kết quả theo LWW (vùng 2 có đồng hồ nhanh hơn 1 giây nhưng ghi trước)? Theo gộp trường? Ai mất gì?

## 🟡 L2 — Apply
### E5. Dựng và đo
Làm [lab/](./lab/README.md) phần 1–3.
- [ ] Bảng lag khi rảnh, khi ghi dồn dập, khi replica bị chặn bởi truy vấn dài.

### E6. Failover bằng tay
Lab phần 4. Promote replica trong lúc có tải ghi; đếm giao dịch mất.
- [ ] Runbook ≤ 15 dòng do bạn viết, người khác làm theo được.

### E7. Mô phỏng quorum
Viết mô phỏng N=3, W=2, R=2 trong Java: mỗi node có `(value, version)`, ghi có thể dừng sau 1 node. Tìm lịch sử vi phạm linearizability bằng cách chạy ngẫu nhiên.
- [ ] In ra lịch sử vi phạm đầu tiên theo thứ tự thời gian.

## 🔴 L3 — Deep
### E8. Đêm hai primary
```text
02:10:00 switch lỗi: node1 (primary) mất liên lạc với node2, node3 và bộ giám sát; app nhóm A cùng rack với node1
02:10:30 bộ giám sát promote node2; app nhóm B chuyển sang node2
02:10:30–02:41 app nhóm A tiếp tục ghi vào node1: 1.840 đơn; nhóm B ghi node2: 9.300 đơn
02:41 mạng nối lại. node1 vẫn chạy như primary. Đội phát hiện lúc 08:00.
Bảng orders dùng sequence. Bất đồng bộ.
```
1. Vì sao node1 không tự dừng? 2. Điều gì xảy ra với id của đơn hàng? 3. Vì sao không thể "nối lại replication"? 4. Kế hoạch cứu dữ liệu, từng bước. 5. Thiết kế lại để không lặp lại.
- [ ] Kế hoạch cứu có bước *dừng ghi* và cách phát hiện id trùng.

## 🏆 Challenge
Dựng Patroni 3 node + etcd bằng compose có sẵn của dự án, ngắt mạng node leader, quan sát nó tự hạ mình.

---
➡️ Đáp án: [solutions.md](./solutions.md)
