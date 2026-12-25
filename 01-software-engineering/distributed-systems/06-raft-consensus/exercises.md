# DIST-06 · Bài tập — Consensus & Raft

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đếm
Với cụm 3, 5, 6 node: đa số, số node được phép chết. Cụm 5 node tách 3–2: phía nào ghi được? 6 node tách 3–3?

### E2. Ai được bầu?
Log (term của từng mục): A=[1,1,2,3], B=[1,1,2,2,2], C=[1,1,2], D=[1,1,2,3,3], E=[1,1,2,3]. Ứng viên nào *có thể* thắng? Mục nào chắc chắn đã commit?

### E3. Đúng hay sai
1. Raft bảo đảm không bao giờ có hai node cùng nghĩ mình là leader. 2. Thêm node làm ghi nhanh hơn. 3. Client nhận timeout nghĩa là ghi thất bại. 4. Mục có trong log leader là đã commit. 5. Follower đọc được luôn là bản mới nhất.

### E4. Chọn công cụ
(a) Chỉ một instance chạy job đêm, đã có PostgreSQL. (b) 200 microservice cần cấu hình đổi nóng. (c) Lưu 5 TB đơn hàng. (d) Chọn primary cho PostgreSQL HA.

## 🟡 L2 — Apply
### E5. Giết leader
Làm [lab/](./lab/README.md).
- [ ] Bảng thời gian mất ghi khi leader chết, và khi mất hai node.

### E6. Mô phỏng bầu cử
Viết mô phỏng 5 node trong Java, thời gian ảo. So tỉ lệ chia phiếu khi election timeout cố định 200 ms và khi ngẫu nhiên 150–300 ms, độ trễ mạng 5–20 ms.
- [ ] Bảng số vòng bầu trung bình qua 1.000 lần chạy.

### E7. Leader bằng PostgreSQL
Viết `LeaderElection` dùng bảng `leader(name, holder, epoch, expires_at)`; thời gian lấy từ DB. `epoch` tăng mỗi lần đổi chủ.
- [ ] Test hai instance tranh nhau; test gia hạn thất bại thì tự dừng; `epoch` dùng được làm fencing token.

## 🔴 L3 — Deep
### E8. Cụm Kubernetes đóng băng
```text
etcd 3 node, cùng 3 master ảo, đĩa mạng dùng chung với hệ sao lưu.
01:00 job sao lưu bắt đầu. wal_fsync p99: 4 ms → 1.800 ms
01:02 leader_changes tăng 14 lần trong 5 phút; API server: "etcdserver: request timed out"
01:10 quản trị viên thấy node-2 "unhealthy", chạy: etcdctl member add node-4 (máy chưa bật)
01:11 toàn bộ ghi dừng: "etcdserver: no leader"
Ứng dụng đang chạy vẫn phục vụ khách bình thường
```
1. Nối đĩa chậm với đổi leader. 2. Vì sao thêm node lại làm dừng hẳn? 3. Vì sao ứng dụng vẫn chạy, và những gì *không* hoạt động? 4. Khôi phục từng bước. 5. Phòng ngừa.
- [ ] Có tính đa số trước và sau 01:10.

## 🏆 Challenge
Làm lab 2A/2B của MIT 6.5840 (Raft bằng Go).

---
➡️ Đáp án: [solutions.md](./solutions.md)
