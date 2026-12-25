# IAC-06 · Đáp án — Ansible

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) ok. (b) changed, luôn luôn. (c) changed: nội dung chứa giờ nên lần nào cũng khác, kéo theo restart. (d) ok (hiện là `ok`/skipped tùy phiên bản, không phải changed). (e) changed: `restarted` là *hành động*, không phải trạng thái; đó là lý do nó thuộc về handler.
</details>

### E2
<details><summary>Xem đáp án</summary>

Một lần, cuối play. Nếu task ba lỗi: handler không chạy trên máy đó, trừ khi `force_handlers`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Terraform: RDS, SG, IAM role. Ansible: agent log, firewalld, user OS, heap JVM.
</details>

### E4
<details><summary>Xem đáp án</summary>

```yaml
- ansible.posix.sysctl:
    name: vm.swappiness
    value: "1"
    state: present
- ansible.builtin.file:
    path: /opt/app
    state: directory
    owner: app
```
Bản gốc thứ hai *tình cờ* cho kết quả đúng khi chạy lại, nhưng vẫn báo `changed`. Idempotent về kết quả chưa đủ, báo cáo cũng phải đúng.
</details>

### E5
<details><summary>Xem đáp án</summary>

Task hay còn `changed`: template chứa thời gian hoặc thứ tự map không cố định; `get_url` thiếu `checksum`; `file` với `mode` khác `template` cho cùng một đường dẫn.
</details>

### E6
<details><summary>Xem đáp án</summary>

Đổi `appVersion` và `appSha256`. Jar v1 còn trong `releases/`, hash khớp nên không tải. Chỉ symlink đổi → một `changed` + handler. Nhớ rằng lùi code *không* lùi schema DB.
</details>

### E7
<details><summary>Xem đáp án</summary>

`uri … until` thất bại sau 60 giây trên máy một; `max_fail_percentage: 0` cùng `serial: 1` dừng cả play trước khi tới máy hai. Không có `flush_handlers`, bước kiểm tra sẽ gặp *tiến trình cũ*, báo khỏe, rồi restart ở cuối: máy một hỏng mà play báo thành công.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. T2: task "Cấu hình" ghi 50 → `changed`, gọi handler. Task sau lỗi vì hết đĩa → handler bị bỏ. Tiến trình vẫn là bản T1.
2. T3: file cấu hình đã đúng → `ok`, không gọi handler. `changed=1` phải là một task **không** `notify`. Nếu đó là "Unit systemd" theo role §4.2, nó có `notify` và app đã được restart; dữ kiện "active since T1" nói rằng điều đó không xảy ra. Vậy hoặc role thật thiếu `notify` ở task đó, hoặc task `changed` là cái khác. Xem log T3 thay vì đoán.
3. Ngay: `ansible web-3 -b -m systemd_service -a "name=app state=restarted"`. Gốc: `force_handlers: true`; kiểm tra đĩa ở `pre_tasks`; mọi task đổi thứ app đọc đều phải `notify`.
4.
```yaml
- name: Thời điểm app khởi động
  ansible.builtin.shell: date -d "$(systemctl show app -p ActiveEnterTimestamp --value)" +%s
  register: startedAt
  changed_when: false
- name: Thời điểm sửa cấu hình
  ansible.builtin.stat:
    path: /etc/app.env
  register: envFile
- name: Tiến trình phải mới hơn cấu hình
  ansible.builtin.assert:
    that: envFile.stat.mtime | int <= startedAt.stdout | int
    fail_msg: "app chạy trước khi cấu hình đổi: cần restart"
```
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Chạy nhiều lần cho cùng kết quả; kiểm bằng `changed=0` ở lần hai.
2. Nó luôn báo `changed`.
3. Khi task sau đó lỗi; file mới, tiến trình cũ, và lần sau không được gọi lại.
4. Không gì cả.
5. Hệ điều hành: ngoài là Terraform, trong là Ansible.
</details>
