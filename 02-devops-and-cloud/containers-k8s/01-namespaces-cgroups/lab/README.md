# CTR-01 · Lab — Tự dựng "container" không cần Docker

> **Mục tiêu:** ghép `unshare` + rootfs + cgroup thành một container, rồi giết nó bằng cách vượt giới hạn.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Linux có quyền root và cgroup v2. Trên Windows: WSL2 với Ubuntu. Đừng làm trên máy production.

## 0. Kiểm tra
```bash
stat -fc %T /sys/fs/cgroup                    # cần: cgroup2fs
cat /sys/fs/cgroup/cgroup.controllers         # cần có: cpu memory pids
```
WSL2 vẫn ở v1/hybrid: thêm `kernelCommandLine = cgroup_no_v1=all` vào mục `[wsl2]` của `.wslconfig` rồi `wsl --shutdown`.

## 1. Namespace
```bash
mkdir -p ~/ctr/rootfs && cd ~/ctr
curl -LO https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/x86_64/alpine-minirootfs-3.20.3-x86_64.tar.gz
sudo tar -xzf alpine-minirootfs-*.tar.gz -C rootfs
sudo unshare --pid --fork --mount --uts --ipc --net chroot rootfs /bin/sh
# bên trong:
mount -t proc proc /proc && hostname box
ps; hostname; ip addr; uname -r
```
Dự đoán trước: `ps` thấy mấy dòng? `uname -r` giống hay khác host? Mở terminal thứ hai trên host, tìm chính tiến trình `sh` đó.

## 2. cgroup
Trên host, trước khi `unshare`:
```bash
sudo mkdir /sys/fs/cgroup/box
echo 100M | sudo tee /sys/fs/cgroup/box/memory.max
echo 0    | sudo tee /sys/fs/cgroup/box/memory.swap.max
echo 64   | sudo tee /sys/fs/cgroup/box/pids.max
sudo sh -c 'echo $$ > /sys/fs/cgroup/box/cgroup.procs; exec unshare --pid --fork --mount --uts --ipc --net chroot /home/USER/ctr/rootfs /bin/sh'
```

## 3. Giết nó
Bên trong: `tail /dev/zero` (đọc một "dòng" vô tận vào bộ nhớ). Ở terminal khác:
```bash
watch -n0.2 'cat /sys/fs/cgroup/box/memory.current; cat /sys/fs/cgroup/box/memory.events'
sudo dmesg | tail
```

## 4. Hãm CPU
```bash
echo "50000 100000" | sudo tee /sys/fs/cgroup/box/cpu.max
```
Bên trong chạy 1 rồi 4 tiến trình `while :; do :; done &`. Mỗi lần đọc `cpu.stat` hai lần cách nhau 10 giây.

| Số tiến trình | `nr_periods` tăng | `nr_throttled` tăng | `throttled_usec` tăng |
| ---: | ---: | ---: | ---: |
| 1 | | | |
| 4 | | | |

**Kỳ vọng:** cả hai đều bị hãm ở hầu hết chu kỳ (một tiến trình bận đã cần 100 ms mỗi chu kỳ, chỉ được 50); tổng thời gian bị hãm lớn hơn khi có 4.

## 5. Đối chiếu với Docker
`docker run -d --memory 100m --cpus 0.5 alpine sleep 600`, lấy PID, mở cgroup của nó. Bạn sẽ thấy đúng những file vừa tự ghi.

## 6. Dọn dẹp
```bash
exit                                   # rời shell bên trong
sudo rmdir /sys/fs/cgroup/box          # rmdir, không phải rm -r
```

## 7. Khi gặp lỗi
- `rmdir: Device or resource busy`: còn tiến trình trong `cgroup.procs`.
- `ps` thấy tiến trình của host: chưa mount lại `/proc`.
- `cannot fork: Cannot allocate memory`: thiếu `--fork`, hoặc PID 1 của namespace đã thoát.
- Không ghi được `memory.max`: controller chưa bật ở cha: `echo "+memory +cpu +pids" | sudo tee /sys/fs/cgroup/cgroup.subtree_control`.
