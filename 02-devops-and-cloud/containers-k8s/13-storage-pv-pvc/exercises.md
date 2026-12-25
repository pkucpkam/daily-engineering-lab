# CTR-13 · Bài tập — Storage

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Còn hay mất?
StorageClass mặc định (`Delete`), StatefulSet `pg` một bản. Dữ liệu ra sao khi: (a) `delete pod pg-0`; (b) `delete sts pg`; (c) `scale --replicas=0`; (d) `delete pvc data-pg-0` khi pod đang chạy; (e) `delete ns`?

### E2. Chọn lưu trữ
Cache giải nén 10 GB dùng lại được; ảnh đại diện người dùng; WAL của PostgreSQL; file cấu hình; thư mục mà phần mềm kế toán cũ và 3 pod cùng ghi.

### E3. Access mode
3 pod dùng chung một PVC RWO. Chạy được không trên cluster 1 node? 3 node? Vì sao "ở máy tôi chạy"?

### E4. Pending
Ba lý do PVC đứng `Pending`, một trong số đó là bình thường. Lệnh nào phân biệt?

## 🟡 L2 — Apply
### E5. PostgreSQL + PVC
Làm [lab/](./lab/README.md).
- [ ] Bảng E1 được kiểm chứng bằng dữ liệu thật.

### E6. Cứu ổ
Xóa PVC có `Retain`, phục hồi vào PVC mới.
- [ ] Đọc lại được đúng dòng dữ liệu; có danh sách lệnh dùng lại được.

### E7. Mở rộng
Tăng PVC khi pod đang chạy.
- [ ] `df -h` trong pod trước/sau, hoặc lý do driver không hỗ trợ.

## 🔴 L3 — Deep
### E8. Pod DB kẹt sau khi node chết
```text
03:12 node ip-10-0-1-23 (AZ 1a) NotReady
03:18 pg-0 trạng thái Terminating … vẫn Terminating lúc 03:50
Người trực: kubectl delete pod pg-0 --force --grace-period=0
03:52 pg-0 mới: Pending → "1 node(s) had volume node affinity conflict" · AZ 1a không còn node nào khác
04:05 thêm node ở 1a → "Multi-Attach error for volume pvc-8f2: Volume is already exclusively attached to one node"
```
1. Vì sao 03:18–03:50 K8s không tự làm gì? 2. `--force` nguy hiểm ở đâu, và lần này may ở đâu? 3. Giải thích hai lỗi tiếp theo. 4. Thứ tự hành động đúng từ 03:20. 5. Thiết kế nào làm sự cố này còn dưới một phút?
- [ ] Nêu được điều phải *xác nhận* trước khi ép tháo ổ.

## 🏆 Challenge
CronJob `pg_dump` lên S3/MinIO + job hằng tuần tự phục hồi vào DB tạm và so số dòng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
