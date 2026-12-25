# IAC-06 · Bài tập — Ansible

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. ok hay changed?
Lần chạy thứ hai, không ai đụng vào máy: (a) `dnf state=present`; (b) `shell: date > /tmp/x`; (c) `template` với nội dung có `{{ ansible_facts.date_time.iso8601 }}`; (d) `command` có `creates`; (e) `systemd_service state=restarted`.

### E2. Handler
Ba task cùng `notify: Restart app`, hai cái `changed`. Restart mấy lần, khi nào? Task thứ ba lỗi thì sao?

### E3. Terraform hay Ansible?
Tạo RDS; cài agent log; mở cổng ở SG; mở cổng ở firewalld; tạo user OS; tạo IAM role; đổi heap JVM.

### E4. Sửa task
```yaml
- shell: echo "vm.swappiness=1" >> /etc/sysctl.conf && sysctl -p
- shell: "[ -d /opt/app ] || mkdir /opt/app; chown app /opt/app"
```

## 🟡 L2 — Apply
### E5. Deploy app
Làm [lab bước 1–3](./lab/README.md).
- [ ] Lần hai `changed=0` trên mọi máy.

### E6. Lùi bản
Deploy v2 rồi trở về v1 chỉ bằng đổi biến.
- [ ] Đo thời gian; không tải lại jar v1.

### E7. Bản hỏng
Deploy một jar không khởi động được với `serial: 1` và 2 máy.
- [ ] Máy thứ hai vẫn chạy bản cũ; giải thích dòng nào của playbook bảo vệ nó.

## 🔴 L3 — Deep
### E8. "Đã đổi pool size mà không ăn"
```text
T2: đổi poolSize 20→50, chạy playbook. web-3: FAILED ở task "Unit systemd" (hết đĩa). web-1,2 xong.
T3: dọn đĩa, chạy lại: web-3 ok=9 changed=1 failed=0
T5: web-3 vẫn có 20 connection. /etc/app.env trên web-3 ghi 50. systemctl: "active since T1"
```
1. Dựng lại chuỗi sự kiện trên web-3. 2. Vì sao lần T3 không sửa được? `changed=1` là task nào? 3. Sửa ngay và sửa gốc. 4. Viết một kiểm tra phát hiện "cấu hình mới hơn tiến trình" trên mọi máy.
- [ ] Câu 4 là task Ansible chạy được, chỉ đọc.

<details><summary>Hint</summary>Handler ở T2 đã được gọi nhưng có chạy không? Lần T3, unit file có thay đổi thì sẽ notify… hãy xem kỹ task nào `changed=1`.</details>

## 🏆 Challenge
Viết kiểm thử role bằng Molecule: chạy, chạy lại (idempotence), kiểm tra cổng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
