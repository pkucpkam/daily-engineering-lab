---
id: IAC-06
title: "Ansible fundamentals"
domain: 02-devops-and-cloud/iac-terraform
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [IAC-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# IAC-06 · Ansible fundamentals

> **TL;DR** — Ansible đi vào máy qua SSH và đưa nó về trạng thái mô tả trong playbook. Không cần cài agent, không có state.
> - Giá trị nằm ở **idempotency**: chạy lần hai phải báo `changed=0`. Nếu không, playbook đang nói dối.
> - Module chuyên dụng *kiểm tra trước khi làm*. `shell` chỉ làm, nên luôn báo `changed`.
> - Handler chạy **một lần, ở cuối**, và chỉ khi có thay đổi: khởi động lại service khi cấu hình thật sự đổi.
> - Terraform lo *có bao nhiêu máy, nối ra sao*. Ansible lo *bên trong máy có gì*.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | Infrastructure as Code |
| **Tiên quyết** | [IAC-05](../05-drift-import-refactor/README.md) |

**Phạm vi bắt buộc**
- inventory
- playbook
- role
- idempotency
- handlers
- vault

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Module shell vs module chuyên dụng ảnh hưởng idempotency ra sao? → §3.3
- Ansible vs Terraform ranh giới ở đâu? → §3.6

**Ý tưởng lab / demo**
- Playbook cài JDK + app + systemd service lên EC2

**Tài liệu gốc gợi ý**
- Terraform: Up & Running
- developer.hashicorp.com/terraform
- Ansible docs
- HashiCorp Vault docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.4 | E1, E2, E3 | đoán được `ok`/`changed` của từng task ở lần chạy hai |
| 2 (45') | §3.5–§6 | E4, E5 | viết lại một task `shell` thành module |
| 3 (2 giờ) | §7–§10 | [lab/](./lab/README.md), E6–E8 | deploy bản mới bằng một lệnh, lần hai `changed=0` |

**Hướng tiếp cận:** cài app bằng tay *một lần* trên một máy sạch, ghi lại từng lệnh. Mỗi lệnh trở thành một task. Đó là cách viết playbook nhanh nhất.

## 1. Vấn đề: tại sao phải biết cái này?

Script `setup.sh` chạy tốt lần đầu. Lần hai: `useradd: user 'app' already exists`, dừng. Thêm `|| true` khắp nơi: giờ lỗi thật cũng bị nuốt. Có 12 máy, 3 máy đã được sửa tay, và không ai biết máy nào đang chạy cấu hình nào.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** danh sách kiểm tra của tổ buồng phòng khách sạn. Không phải "thay ga", mà là "ga sạch": sạch rồi thì đi tiếp.

```mermaid
flowchart LR
    C["Máy điều khiển<br/>playbook + inventory"] -->|SSH| H1["web-1"]
    C -->|SSH| H2["web-2"]
    subgraph H1x["Trên mỗi máy, mỗi task"]
      A["đọc trạng thái"] --> B{"đã đúng?"}
      B -->|đúng| OK["ok"]
      B -->|sai| CH["sửa → changed"] --> N["ghi nhớ handler"]
    end
    H1 --> H1x
    N --> E["cuối play: chạy handler một lần"]
```
**Chỗ ẩn dụ không còn đúng:** nhân viên buồng phòng thấy thứ lạ sẽ dọn. Ansible *không gỡ* thứ bạn đã xóa khỏi playbook. Xóa task cài gói ≠ gỡ gói; phải ghi rõ `state: absent`.

## 3. Cơ chế bên trong

### 3.1 Chạy thế nào
Với mỗi task: Ansible dựng một chương trình Python nhỏ, chép qua SSH vào thư mục tạm trên máy đích, chạy, đọc JSON trả về, xóa. Yêu cầu máy đích có SSH và Python. Mặc định 5 máy song song (`forks`); xong task này trên *mọi* máy mới sang task sau (chiến lược `linear`).

Máy điều khiển phải là Linux/macOS; trên Windows dùng WSL hoặc container.

### 3.2 Các mảnh ghép
| Khái niệm | Là gì |
| :--- | :--- |
| Inventory | danh sách máy, chia nhóm; file tĩnh hoặc *động* (hỏi AWS theo tag) |
| Module | đơn vị việc: `dnf`, `user`, `template`, `systemd_service` |
| Task | một lời gọi module |
| Play | nhóm máy + danh sách task |
| Role | thư mục chuẩn gói task, template, handler, biến mặc định |
| Facts | thông tin máy tự thu thập (`ansible_facts`) |

Biến có hơn 20 mức ưu tiên. Chỉ cần nhớ: `role/defaults` thấp nhất, `group_vars` < `host_vars`, `-e` trên dòng lệnh cao nhất. Đặt mỗi biến ở *một* nơi.

### 3.3 Module `shell` và module chuyên dụng ảnh hưởng idempotency ra sao?
`dnf: name=nginx state=present` hỏi "đã cài chưa?" rồi mới làm. `shell: dnf install -y nginx` *không biết* kết quả nghĩa là gì, nên luôn chạy và luôn báo `changed`. Hậu quả dây chuyền:

1. `changed` luôn có → **handler luôn chạy** → service khởi động lại mỗi lần, kể cả không đổi gì.
2. Báo cáo mất ý nghĩa: không phân biệt được máy lệch và máy đúng.
3. `--check` (chạy thử) bỏ qua `shell`, nên bạn không xem trước được.
4. `shell: echo "x=1" >> app.conf` chạy năm lần thì có năm dòng.

Khi buộc phải dùng lệnh:
```yaml
- name: Khởi tạo schema
  ansible.builtin.command: /opt/app/bin/init-schema
  args:
    creates: /opt/app/.schema-done        # có file này thì bỏ qua
```
Hoặc `register` + `changed_when: "'updated' in result.stdout"` + `failed_when`. Lệnh chỉ đọc: `changed_when: false`. Ưu tiên `command` hơn `shell`: không qua shell nên không bị chèn lệnh; dùng `shell` khi cần pipe.

### 3.4 Handler
Task có `notify: Restart app`. Nhiều task cùng gọi, handler vẫn chạy **một lần**, sau khi mọi task của play xong, theo thứ tự *khai báo handler*.

Bẫy: task giữa chừng lỗi thì handler đã được gọi **không chạy**. Cấu hình mới nằm trên đĩa, service vẫn chạy bản cũ; lần sau chạy lại, file đã đúng nên không `changed`, handler không được gọi nữa. Kết quả: lệch vĩnh viễn trong im lặng. Khắc phục: `force_handlers: true`, hoặc `meta: flush_handlers` ở chỗ cần.

### 3.5 Bí mật: Ansible Vault
`ansible-vault encrypt group_vars/prod/vault.yml` mã hóa file bằng AES-256 với một mật khẩu, commit được. Hạn chế: một mật khẩu chung cho mọi người, không có log ai đọc, không tự xoay vòng. Lớn hơn thì đọc từ Secrets Manager/Vault lúc chạy ([IAC-08](../08-secrets-vault/README.md)). Ansible Vault và HashiCorp Vault là hai sản phẩm không liên quan.

Task có bí mật: `no_log: true`, nếu không giá trị hiện trong log CI khi chạy `-v` hoặc khi lỗi.

### 3.6 Ansible vs Terraform: ranh giới ở đâu?
| | Terraform | Ansible |
| :--- | :--- | :--- |
| Giỏi | tạo/xóa tài nguyên qua API, biết phụ thuộc | cấu hình bên trong OS, chạy tuần tự nhiều máy |
| Nhớ mình đã làm gì | state | không |
| Xóa khỏi code | bị xóa thật | không có gì xảy ra |
| Thứ tự | suy từ đồ thị | từ trên xuống |

**Đường cắt: hệ điều hành.** Terraform dừng khi máy lên và SSH/SSM được. Ansible bắt đầu từ đó. Nối hai bên bằng *tag* + inventory động, không bằng file IP chép tay, không bằng `provisioner`.

Dùng Ansible tạo VPC: làm được, nhưng xóa và đổi tên phải tự lo. Dùng Terraform cài gói: không thấy được drift bên trong máy.

Có image dựng sẵn thì Ansible chuyển sang chạy *lúc build* ([IAC-07](../07-provisioning-vs-config/README.md)).

## 4. Code minh họa

### 4.1 Sai
```yaml
- hosts: all
  tasks:
    - shell: useradd app || true
    - shell: wget https://example.com/app.jar -O /opt/app.jar   # không ghim, không kiểm hash
    - shell: echo "DB_PASSWORD=s3cret" >> /etc/app.env          # thêm mãi; bí mật trong git
    - shell: systemctl restart app                              # luôn gián đoạn
```

### 4.2 Đúng: role `springapp`
`roles/springapp/tasks/main.yml`:
```yaml
- name: Cài JDK
  ansible.builtin.dnf:
    name: java-21-amazon-corretto-headless
    state: present

- name: Tài khoản hệ thống cho app
  ansible.builtin.user:
    name: app
    system: true
    shell: /sbin/nologin

- name: Thư mục phát hành
  ansible.builtin.file:
    path: /opt/app/releases
    state: directory
    owner: app
    mode: "0755"

- name: Tải jar đúng phiên bản
  ansible.builtin.get_url:
    url: "{{ appArtifactUrl }}"
    dest: "/opt/app/releases/app-{{ appVersion }}.jar"
    checksum: "sha256:{{ appSha256 }}"
    owner: app
    mode: "0644"

- name: Trỏ current sang phiên bản này
  ansible.builtin.file:
    src: "/opt/app/releases/app-{{ appVersion }}.jar"
    dest: /opt/app/current.jar
    state: link
  notify: Restart app

- name: Cấu hình
  ansible.builtin.template:
    src: app.env.j2
    dest: /etc/app.env
    owner: root
    group: app
    mode: "0640"
  no_log: true
  notify: Restart app

- name: Unit systemd
  ansible.builtin.template:
    src: app.service.j2
    dest: /etc/systemd/system/app.service
    mode: "0644"
  notify: Restart app

- name: Bật service
  ansible.builtin.systemd_service:
    name: app
    enabled: true
    state: started
    daemon_reload: true
```
`handlers/main.yml`:
```yaml
- name: Restart app
  ansible.builtin.systemd_service:
    name: app
    state: restarted
    daemon_reload: true
```
Playbook, triển khai từng máy:
```yaml
- hosts: web
  become: true
  serial: 1                      # một máy một lúc
  max_fail_percentage: 0         # một máy hỏng thì dừng, các máy còn lại giữ bản cũ
  roles: [springapp]
  post_tasks:
    - name: Áp dụng restart trước khi kiểm tra
      ansible.builtin.meta: flush_handlers
    - name: Chờ app khỏe
      ansible.builtin.uri:
        url: http://localhost:8080/actuator/health/readiness
      register: health
      until: health.status == 200
      retries: 30
      delay: 2
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Symlink `current` | lùi bản trong vài giây | chỉ đổi con trỏ rồi restart |
| `serial: 1` + chờ khỏe | khách không thấy gián đoạn | bản hỏng chỉ hạ một máy |
| Kiểm `checksum` | không chạy nhầm file | tải lại khi hash khác, bỏ qua khi giống |

Muốn thật sự không gián đoạn phải rút máy khỏi load balancer trước, đưa lại sau.

### 4.3 Legacy corner
Ansible hợp với đội máy JBoss cũ hơn mọi công cụ container: chỉ cần SSH. Bắt đầu bằng playbook *chỉ đọc* thu thập phiên bản JDK, hash của `standalone.xml`, cờ JVM trên mọi máy: bạn sẽ tìm ra khác biệt ngay buổi đầu. Máy đích quá cũ (Python 2.6) cần bản Ansible cũ, hoặc module `raw`. JBoss: dùng `jboss-cli` qua `command` với `changed_when`, đừng sửa XML bằng regex khi server đang chạy.

## 5. Quan sát & đo đạc
- **Dòng PLAY RECAP lần hai:** `changed=0` là bài test idempotency. Đưa vào CI: chạy hai lần, lần hai `changed` phải bằng 0.
- `--check --diff` theo lịch = phát hiện drift.
- `ANSIBLE_CALLBACKS_ENABLED=profile_tasks` để thấy task chậm; `pipelining = True` thường giảm đáng kể thời gian.

## 6. Trade-offs & khi nào KHÔNG dùng
Không hợp: app chạy trên Kubernetes; đội máy co giãn tự động (máy mới sinh ra lúc 2 giờ sáng, ai chạy playbook?); hàng nghìn máy cần đồng bộ liên tục (Puppet/Chef kiểu kéo).

Hợp: máy sống lâu, on-premise, thiết bị mạng, dựng image, việc vận hành một lần trên nhiều máy.

## 7. Cạm bẫy production
1. **`hosts: all`** và quên `--limit`. Để `hosts` theo nhóm; bắt gõ môi trường.
2. **Handler bị bỏ** sau lỗi giữa chừng (§3.4).
3. **`state: latest`** → hai máy cách nhau một tuần, hai phiên bản.
4. **YAML ép kiểu:** `mode: 0644` không nháy có thể bị hiểu sai; `version: 1.10` thành `1.1`. Luôn đặt trong nháy.
5. **`ignore_errors: true`** cho qua rồi quên.
6. **Tắt `host_key_checking`** ở production → mở cửa cho giả mạo máy.

## 8. Liên hệ thực tế công việc
- Lấy một trang wiki "cách cài server" ở chỗ bạn. Viết 5 bước đầu thành task, chạy hai lần trên một container.

## 9. Self-check — Explain-back
1. Idempotency nghĩa là gì và kiểm tra bằng cách nào?
2. Vì sao `shell` làm handler chạy vô cớ?
3. Handler bị bỏ khi nào, hậu quả?
4. Xóa một task khỏi playbook thì máy thay đổi gì?
5. Ranh giới Terraform/Ansible?

## 10. Cheatsheet 1 trang
- Lần hai `changed=0`.
- Module trước, `command` + `creates`/`changed_when` sau, `shell` cuối cùng.
- `--check --diff --limit web-1` trước khi chạy thật.
- `serial`, `max_fail_percentage`, chờ khỏe.
- Muốn gỡ: `state: absent`.

## 11. Tài liệu tham khảo
- [Ansible docs](https://docs.ansible.com/ansible/latest/index.html): [Playbooks](https://docs.ansible.com/ansible/latest/playbook_guide/playbooks_intro.html), [Handlers](https://docs.ansible.com/ansible/latest/playbook_guide/playbooks_handlers.html), [Vault](https://docs.ansible.com/ansible/latest/vault_guide/index.html).
- Jeff Geerling, *Ansible for DevOps*.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [IAC-07](../07-provisioning-vs-config/README.md)
