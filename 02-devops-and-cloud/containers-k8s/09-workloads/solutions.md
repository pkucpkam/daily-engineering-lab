# CTR-09 · Đáp án — Workloads

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Deployment; StatefulSet (qua operator); DaemonSet; Job; CronJob; Deployment nếu mất cache chấp nhận được; Deployment `Recreate`; Deployment (offset nằm ở broker, pod không có trạng thái).
</details>

### E2
<details><summary>Xem đáp án</summary>

Đổi image, đổi label trong template, `rollout restart` (nó thêm annotation thời gian vào template). `scale` và ConfigMap thì không.
</details>

### E3
<details><summary>Xem đáp án</summary>

Không: 3 bản cũ vẫn Ready. Bản mới kẹt 22 phút. Kế tiếp: `kubectl describe pod` và `logs` của pod thuộc `orders-9a`.
</details>

### E4
<details><summary>Xem đáp án</summary>

02:00 UTC = **09:00** Việt Nam: job "ban đêm" chạy giữa giờ làm việc. Mỗi giờ với việc 90 phút và `Allow`: luôn có 1–2 lượt chồng nhau; nếu chồng làm mỗi lượt chậm đi thì số lượt tăng dần.
</details>

### E5
<details><summary>Xem đáp án</summary>

Gián đoạn gồm: tắt pod + tạo lại + gắn ổ + phục hồi WAL. Vài giây tới vài chục giây trong kind. Một bản StatefulSet *không* có sẵn sàng cao.
</details>

### E6
<details><summary>Xem đáp án</summary>

Điểm hay quên: `exit 1` sau khi undo, nếu không pipeline báo xanh cho một lần deploy hỏng.
</details>

### E7
<details><summary>Xem đáp án</summary>

Đối soát: `Forbid`. Làm mới cache: `Replace` cũng được, vì chỉ kết quả mới nhất có giá trị.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 10 giờ × 12 = 120 lượt > 100: controller từ chối đoán nên chạy lượt nào.
2. Khi không có `startingDeadlineSeconds`, nó đếm từ lần chạy *cuối cùng*; con số chỉ tăng thêm, nên không bao giờ tự hết. (Hành vi chi tiết thay đổi giữa các phiên bản; xem ghi chú phát hành của cluster bạn dùng.)
3. Đặt `startingDeadlineSeconds: 200`: chỉ đếm lượt lỡ trong 200 giây gần nhất → chạy lại ngay. Bù: một Job riêng nhận `--from --to`, chạy tuần tự theo ngày, lũy đẳng, ngoài giờ cao điểm, theo dõi tải DB. Đối chiếu số dòng từng ngày trước khi chuyển ngày kế.
4. `time() - kube_cronjob_status_last_successful_time{cronjob="reconcile"} > 900`. Tốt hơn nữa: đo *kết quả*, "bản ghi đối soát mới nhất cũ hơn 15 phút".
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tên mạng, ổ riêng bám theo tên, thứ tự.
2. Có thể pod cũ còn sống sau mạng đứt; hai bản cùng ghi thì hỏng dữ liệu.
3. Không, nếu `maxUnavailable: 0` và readiness đúng.
4. `concurrencyPolicy`, `startingDeadlineSeconds`, `timeZone`, giới hạn/deadline.
5. Gián đoạn cố ý (drain); không chống node chết, OOM.
</details>
