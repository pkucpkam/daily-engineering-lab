# CTR-07 · Bài tập — Kiến trúc Kubernetes

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Ai làm việc đó?
(a) chọn node; (b) kéo image; (c) tạo ReplicaSet; (d) kiểm quyền; (e) lưu Secret; (f) thêm IP pod vào danh sách của Service.

### E2. Mắt xích nào đứt?
| # | Có | Không có |
| :---: | :--- | :--- |
| 1 | Deployment | ReplicaSet |
| 2 | ReplicaSet (desired 3) | Pod |
| 3 | Pod, không có `nodeName` | |
| 4 | Pod có node, `ContainerCreating` 5 phút | |
| 5 | Pod Running, 0/1 Ready | |

Nghi phạm đầu tiên của mỗi dòng?

### E3. Lệnh hay khai báo
Vì sao xóa pod để "restart" có tác dụng, còn xóa pod để "giảm số bản" thì không?

### E4. Ma trận hỏng
Không nhìn §3.5: scheduler chết 1 giờ. Điều gì xảy ra với (a) traffic hiện có, (b) deploy mới, (c) HPA tăng số bản, (d) container bị OOM?

## 🟡 L2 — Apply
### E5. Theo dõi apply
Làm [lab/](./lab/README.md) phần A.
- [ ] Dòng thời gian 8 bước, mỗi bước có event hoặc trường chứng minh.

### E6. Tắt từng thành phần
Lab phần B.
- [ ] Bảng dự đoán và thực tế; giải thích một dự đoán sai.

### E7. Tranh trường
Đặt HPA và `replicas` trong file cho cùng Deployment, apply lại hai lần.
- [ ] Ghi lại số bản theo thời gian; sửa để hết giằng co.

## 🔴 L3 — Deep
### E8. Cluster "khỏe" mà không deploy được
```text
$ kubectl apply -f orders.yaml       → deployment.apps/orders configured
$ kubectl get rs                     → orders-7c9  DESIRED 3  CURRENT 0
$ kubectl get events
  Warning FailedCreate replicaset/orders-7c9 Error creating: Internal error occurred: failed calling webhook
  "policy.example.io": Post "https://policy.policy-system.svc:443/validate": no endpoints available for service "policy"
$ kubectl -n policy-system get pod   → policy-0  0/1  Pending   (sau khi node cũ bị thay lúc 02:10)
```
1. Chuỗi nhân quả? 2. Vì sao pod `policy-0` cũng không tự quay lại được? 3. Gỡ trong 5 phút thế nào? 4. Ba thay đổi để không tái diễn.
- [ ] Nêu rủi ro của cách gỡ ở câu 3.

## 🏆 Challenge
Dựng cluster 3 control plane bằng kind; tắt một, rồi hai. Ghi lại lúc nào `kubectl get` và `kubectl create` ngừng hoạt động.

---
➡️ Đáp án: [solutions.md](./solutions.md)
