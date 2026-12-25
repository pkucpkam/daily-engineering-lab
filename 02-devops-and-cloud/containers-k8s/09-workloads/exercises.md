# CTR-09 · Bài tập — Workloads

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chọn loại
API đặt hàng; Kafka 3 broker; agent thu log; migration DB trước deploy; gửi báo cáo 7 giờ sáng; Redis làm cache; app cũ chỉ được chạy một bản; consumer Kafka.

### E2. Revision
Thao tác nào tạo ReplicaSet mới: đổi image; `scale`; đổi ConfigMap; đổi label trong template; `rollout restart`?

### E3. Đọc trạng thái
```text
NAME         READY  UP-TO-DATE  AVAILABLE
orders       3/3    1           3
orders-5f (rs)  DESIRED 3 READY 3   ·  orders-9a (rs)  DESIRED 1 READY 0  AGE 22m
```
Khách có bị ảnh hưởng không? Lệnh kế tiếp?

### E4. Lịch
`schedule: "0 2 * * *"`, không `timeZone`, controller chạy UTC. Chạy lúc mấy giờ Việt Nam? Việc mất 90 phút và lịch đổi thành mỗi giờ: chuyện gì xảy ra với cấu hình mặc định?

## 🟡 L2 — Apply
### E5. App + PostgreSQL
Làm [lab/](./lab/README.md).
- [ ] Xóa `pg-0`: dữ liệu còn, app tự nối lại, đo thời gian gián đoạn.

### E6. Rollout kẹt
Đẩy image không tồn tại; viết script deploy tự lùi.
- [ ] Script trả mã lỗi; tải chạy suốt không lỗi.

### E7. CronJob an toàn
Job ngủ 90 giây, lịch mỗi phút. So `Allow`, `Forbid`, `Replace`.
- [ ] Bảng số pod theo thời gian; chọn cho đối soát và cho làm mới cache.

## 🔴 L3 — Deep
### E8. Đối soát không chạy 9 ngày
```text
$ kubectl get cronjob reconcile → SCHEDULE */5 * * * *  SUSPEND False  ACTIVE 0  LAST SCHEDULE 9d
Events: Warning  TooManyMissedTimes  too many missed start times. Set or decrease .spec.startingDeadlineSeconds or check clock skew
Lịch sử: control plane bảo trì 10 giờ, cách đây 9 ngày. Không có startingDeadlineSeconds.
Không có cảnh báo nào.
```
1. Tính số lượt đã lỡ trong 10 giờ, liên hệ với thông báo. 2. Vì sao control plane đã sống lại mà CronJob không? 3. Khôi phục lịch và *bù 9 ngày dữ liệu* thế nào cho an toàn? 4. Cảnh báo nào bắt được trong 15 phút?
- [ ] Có kế hoạch bù theo cửa sổ, không chạy 2.592 job cùng lúc.

## 🏆 Challenge
Thay StatefulSet tự viết bằng CloudNativePG 3 bản; giết primary, đo thời gian chuyển.

---
➡️ Đáp án: [solutions.md](./solutions.md)
