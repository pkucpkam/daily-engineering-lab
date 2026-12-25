# IAC-06 · Lab — Cài JDK, app và systemd bằng Ansible

> **Mục tiêu:** một role idempotent, deploy và lùi phiên bản trên 2 máy.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** bản container **$0**. Bản EC2: 2 × t3.micro ≈ $0,03/giờ kèm IP (us-east-1, tham khảo).

Trên Windows: chạy mọi thứ trong **WSL Ubuntu**, bật tích hợp WSL của Docker Desktop.

## 1. Hai "máy" bằng container có systemd
`Dockerfile`:
```dockerfile
FROM amazonlinux:2023
RUN dnf install -y systemd python3 python3-pip sudo shadow-utils && dnf clean all
CMD ["/usr/sbin/init"]
```
```bash
docker build -t lab-node .
for n in web-1 web-2; do
  docker run -d --name $n --privileged --cgroupns=host -v /sys/fs/cgroup:/sys/fs/cgroup:rw --tmpfs /run lab-node
done
pipx install --include-deps ansible
ansible-galaxy collection install community.docker
```
`--privileged` chỉ chấp nhận được ở lab trên máy mình.

`inventory.yml`:
```yaml
web:
  hosts:
    web-1:
    web-2:
  vars:
    ansible_connection: community.docker.docker
```
`ansible web -i inventory.yml -m ping` → hai dòng `pong`.

## 2. Role
Tạo `roles/springapp` theo [README §4.2](../README.md). Hai template:

`templates/app.env.j2`
```jinja
SERVER_PORT=8080
SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE={{ poolSize }}
```
`templates/app.service.j2`
```jinja
[Unit]
Description=Lab app
After=network-online.target

[Service]
User=app
EnvironmentFile=/etc/app.env
ExecStart=/usr/bin/java -XX:MaxRAMPercentage=50 -jar /opt/app/current.jar
SuccessExitStatus=143
Restart=on-failure
TimeoutStopSec=30

[Install]
WantedBy=multi-user.target
```
Jar: dùng một app Spring Boot bất kỳ có actuator của bạn. Phục vụ bằng `python3 -m http.server 9000` trên máy điều khiển; `appArtifactUrl` trỏ tới `http://host.docker.internal:9000/...` hoặc IP của WSL. Lấy hash bằng `sha256sum`.

## 3. Chạy
```bash
ansible-playbook -i inventory.yml site.yml --check --diff
ansible-playbook -i inventory.yml site.yml
ansible-playbook -i inventory.yml site.yml
```
`--check` lần đầu có thể lỗi ở bước bật service: vì unit chưa tồn tại thật. Bình thường.

**Dự đoán** số `changed` lần một và lần hai.

| Lần | ok | changed | Thời gian |
| :---: | ---: | ---: | ---: |
| 1 | | | |
| 2 | | | |
| Đổi `poolSize` | | | |

## 4. Phá
1. Đổi một task thành `shell: cp …`. Chạy hai lần. App bị restart mấy lần?
2. Sửa tay `/etc/app.env` trên `web-2` (`docker exec`). Chạy `--check --diff`: thấy gì?
3. Deploy file rác có hash đúng làm "jar". `web-2` có bị ảnh hưởng không?
4. Tái hiện E8: thêm một task `ansible.builtin.fail` ngay sau task Cấu hình.

## Kỳ vọng
Lần hai `changed=0`. Bước 4.3 dừng ở `web-1`.

## 🧹 Teardown
`docker rm -f web-1 web-2`

## Khi gặp lỗi
- `System has not been booted with systemd`: container không chạy `/usr/sbin/init`, hoặc thiếu mount cgroup.
- Health check không bao giờ 200: `docker exec web-1 journalctl -u app -n 50`.
- `Permission denied` trên WSL: để thư mục lab trong `~`, không để trong `/mnt/c`.
