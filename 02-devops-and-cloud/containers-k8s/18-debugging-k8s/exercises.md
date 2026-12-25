# CTR-18 · Bài tập — Debug Kubernetes

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Lệnh kế tiếp
Mỗi trạng thái, *một* lệnh: `Pending`; `ImagePullBackOff`; `CrashLoopBackOff`; `Running 0/1`; `CreateContainerConfigError`; Deployment 0/3 mà không có pod.

### E2. Exit code
(a) 127; (b) 137 + reason `Error`; (c) 137 + `OOMKilled`; (d) 0, restart 14 lần; (e) 1.

### E3. Đọc FailedScheduling
```text
0/6 nodes are available: 3 Insufficient memory, 1 node(s) were unschedulable, 2 node(s) had volume node affinity conflict.
```
Pod này có PVC. Thêm một node mới ở AZ bất kỳ có chắc giải quyết không?

### E4. Lỗi mạng
Từ pod A gọi B: `connection refused`; `i/o timeout`; `no such host`; `503`. Mỗi cái nghi gì trước?

## 🟡 L2 — Apply
### E5. Sáu manifest hỏng
Làm [lab/](./lab/README.md).
- [ ] Mỗi cái một câu "kẹt ở… vì… bằng chứng…", và thời gian.

### E6. Distroless
Deploy một app Java trên image distroless; lấy thread dump và danh sách cổng đang nghe.
- [ ] Không đổi image, không khởi động lại pod.

### E7. Chặn ở CI
Lỗi nào trong 6 lỗi của lab bắt được trước khi apply?
- [ ] Bảng: lỗi, công cụ bắt, hoặc "chỉ thấy lúc chạy".

## 🔴 L3 — Deep
### E8. Pod "khỏe" mà 1/4 request timeout
```text
4 pod orders, 1/1 Running, 0 restart. Client: 25% timeout 5s, còn lại 20 ms
$ kubectl get pod -o wide → 3 pod ở node-1, node-2, node-3; 1 pod ở node-7 (node mới, sáng nay)
$ kubectl exec client -- curl -m2 http://<IP pod node-7>:8080/healthz → timeout
$ kubectl exec client2(trên node-7) -- curl -m2 http://<cùng IP> → 200
kubectl -n kube-system get pod -o wide | grep node-7 → calico-node-x 0/1 Running
```
1. Vì sao readiness vẫn xanh? 2. Khoanh vùng: hỏng ở tầng nào, bằng chứng nào? 3. Giảm thiểu trong một phút. 4. Phép kiểm nào sẽ phát hiện node kiểu này trước khi nó nhận pod?
- [ ] Giải thích được *ai* gọi readiness và từ *đâu*.

## 🏆 Challenge
Nhờ người khác phá một manifest bằng lỗi của họ; bấm giờ. Đổi vai.

---
➡️ Đáp án: [solutions.md](./solutions.md)
