---
id: CTR-01
title: "Container internals: namespaces & cgroups"
domain: 02-devops-and-cloud/containers-k8s
phase: Y1Q3
kind: lesson
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# CTR-01 · Container internals: namespaces & cgroups

> **TL;DR** — Container không phải là một vật thể. Nó là **tiến trình Linux bình thường** bị giới hạn bởi hai cơ chế của kernel:
> - **Namespace** quyết định tiến trình *nhìn thấy* gì (PID, mạng, filesystem, hostname…).
> - **cgroup** quyết định nó *được dùng* bao nhiêu (CPU, RAM, số tiến trình, I/O).
> - VM có kernel riêng; container **dùng chung kernel** với host. Vì vậy container nhẹ hơn, và ranh giới bảo mật mỏng hơn.
> - Vượt `memory.max` thì kernel giết tiến trình (OOM kill). Vượt `cpu.max` thì chỉ bị *hãm lại*, không bị giết.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Containers & Kubernetes |

**Phạm vi bắt buộc**
- các loại namespace
- cgroups v1 vs v2
- container ≠ VM
- tự tạo container bằng unshare

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Container khác VM ở đâu về bảo mật? → §3.5
- cgroup giới hạn memory hoạt động thế nào? → §3.4

**Ý tưởng lab / demo**
- Tạo "container" thủ công bằng unshare + cgroup

**Tài liệu gốc gợi ý**
- Docker docs
- Kubernetes docs
- Kubernetes in Action
- Kubernetes the Hard Way
- Learnk8s blog

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | giải thích được vì sao trong container PID là 1 còn trên host là 48213 |
| 2 (60') | §3.3–§3.5 | E3, E4 | đọc được `memory.max`, `cpu.stat` và nói container có bị hãm không |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md): tự dựng container bằng `unshare`; E5–E8 | không còn thấy Docker là phép thuật |

**Hướng tiếp cận:** quên Docker đi trong hai buổi đầu. Học kernel trước, rồi quay lại nhận ra `docker run` chỉ là một lệnh gọi các thứ bạn đã tự làm bằng tay. Cần Linux thật: WSL2 trên Windows dùng được.

## 1. Vấn đề: tại sao phải biết cái này?

Những câu hỏi production chỉ trả lời được khi hiểu bên dưới:
- Container Java chết, log ứng dụng không có gì, exit code **137**. Ai giết nó?
- API chậm theo từng nhịp 100 ms dù CPU trung bình chỉ 30%. Vì sao?
- Bên bảo mật hỏi: "chạy container bằng root có sao không, nó cách ly rồi mà?"
- `free -m` trong container hiện 64 GB trong khi bạn giới hạn 512 MB.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** VM là *căn nhà riêng* có móng, điện, nước riêng. Container là *phòng trong một chung cư*: tường riêng (namespace), đồng hồ điện nước riêng (cgroup), nhưng chung móng và chung hệ thống ống (kernel).

```mermaid
flowchart TB
    subgraph VM
      direction TB
      A1[App] --> K1[Kernel khách] --> H1[Hypervisor] --> HW1[Phần cứng]
    end
    subgraph Container
      direction TB
      A2["App A<br/>(namespace + cgroup)"] --> K2[Kernel host dùng chung]
      A3["App B<br/>(namespace + cgroup)"] --> K2
      K2 --> HW2[Phần cứng]
    end
```

**Chỗ ẩn dụ không còn đúng:** tường chung cư là vật thật. "Tường" ở đây chỉ là việc kernel *trả lời khác nhau* cho những tiến trình khác nhau. Một lỗ hổng trong kernel là mất hết tường cùng lúc.

## 3. Cơ chế bên trong

### 3.1 Namespace: tiến trình nhìn thấy gì?

| Namespace | Cô lập | Dấu hiệu thấy được |
| :--- | :--- | :--- |
| `pid` | danh sách tiến trình | `ps` trong container chỉ thấy vài dòng; app là PID 1 |
| `net` | card mạng, bảng định tuyến, port | hai container cùng nghe 8080 không đụng nhau |
| `mnt` | cây mount | `/` là của image, không phải của host |
| `uts` | hostname | mỗi container một hostname |
| `ipc` | shared memory, semaphore | PostgreSQL hai container không giẫm nhau |
| `user` | ánh xạ UID | root trong container = UID thường ngoài host (nếu bật) |
| `cgroup` | cây cgroup nhìn thấy | `/proc/self/cgroup` hiện `/` |
| `time` | đồng hồ monotonic, boottime | ít dùng |

Mỗi tiến trình thuộc đúng một namespace mỗi loại, xem ở `/proc/<pid>/ns/`. Hai tiến trình có cùng số inode ở đó là chung namespace. `docker exec` chính là "chạy một tiến trình mới trong các namespace đã có" (`setns`).

**PID là hai con số cùng lúc.** Tiến trình trong PID namespace con có PID 1 bên trong và PID 48213 ở host. Vì thế trên host bạn `ps`, `jcmd`, `strace` được tiến trình trong container.

**PID 1 có trách nhiệm đặc biệt:**
1. Kernel không áp hành động mặc định của tín hiệu cho PID 1: app không tự đăng ký xử lý `SIGTERM` thì `docker stop` sẽ chờ 10 giây rồi `SIGKILL`. JVM có xử lý `SIGTERM`, nhưng nếu PID 1 là `sh -c "java …"` thì shell nhận tín hiệu và có thể không chuyển tiếp.
2. Phải dọn (reap) tiến trình con mồ côi, nếu không thành zombie. Dùng `docker run --init` khi app sinh tiến trình con.

### 3.2 Root filesystem

`pivot_root` đổi `/` của tiến trình sang thư mục đã giải nén từ image. Image chỉ là các file và metadata. Cách ghép các layer: [CTR-02](../02-overlayfs-image-layers/README.md).

### 3.3 cgroup v1 và v2

cgroup là một cây thư mục trong `/sys/fs/cgroup`. Ghi số vào file là đặt giới hạn; ghi PID vào `cgroup.procs` là đưa tiến trình vào.

| | v1 | v2 |
| :--- | :--- | :--- |
| Cấu trúc | mỗi loại tài nguyên một cây riêng | **một cây duy nhất** |
| RAM | `memory.limit_in_bytes` | `memory.max`, `memory.high` |
| CPU | `cpu.cfs_quota_us` / `cpu.cfs_period_us` | `cpu.max` = `"50000 100000"` |
| Áp lực tài nguyên | không có | PSI: `memory.pressure`, `cpu.pressure` |

Kiểm tra: `stat -fc %T /sys/fs/cgroup` → `cgroup2fs` là v2. JDK cũ không hiểu v2 (hỗ trợ có từ JDK 15, được backport về 11.0.16 và 8u372): chạy JDK quá cũ trên host v2 thì JVM thấy toàn bộ RAM của máy ([CTR-04](../04-jvm-in-containers/README.md)).

### 3.4 cgroup giới hạn memory hoạt động thế nào?

1. Mỗi trang nhớ tiến trình chạm lần đầu được *tính* vào cgroup của nó. Tính cả **page cache** do nó đọc file.
2. Khi `memory.current` sắp vượt `memory.max`, kernel cố thu hồi: bỏ page cache sạch, đẩy ra swap nếu có.
3. Không thu hồi đủ → **OOM killer trong phạm vi cgroup**: chọn tiến trình (thường là tiến trình ngốn nhất), gửi `SIGKILL`.

Hệ quả cần nhớ:
- `SIGKILL` không bắt được: không log, không shutdown hook, không heap dump. Exit code `128 + 9 = 137`.
- Kernel nói rõ trong `dmesg`: `Memory cgroup out of memory: Killed process 48213 (java)`. Đếm trong `memory.events` (`oom_kill`).
- `malloc` **không** thất bại khi gần giới hạn: Linux cấp địa chỉ trước, tính khi *chạm*. App không được báo trước.
- `memory.current` cao không có nghĩa là sắp chết: phần lớn có thể là page cache thu hồi được. Nhìn `memory.stat`: `anon` là phần không bỏ được.

**CPU thì khác.** `cpu.max = "50000 100000"`: mỗi chu kỳ 100 ms được dùng 50 ms CPU, *cộng dồn mọi thread*. App 8 thread cùng chạy đốt hết 50 ms sau 6,25 ms, rồi **đứng yên 93,75 ms**. CPU trung bình thấp mà độ trễ có răng cưa 100 ms là vì vậy. Xem `cpu.stat`: `nr_throttled`, `throttled_usec`.

### 3.5 Container khác VM ở đâu về bảo mật?

| | VM | Container |
| :--- | :--- | :--- |
| Ranh giới | phần cứng ảo hóa + hypervisor | kernel dùng chung, khoảng 300+ system call |
| Lỗ hổng kernel | chỉ hỏng VM đó | có thể thoát ra **host** và mọi container |
| Root bên trong | root của kernel khách | mặc định là **UID 0 của host**, bị tước bớt quyền |

Docker thu nhỏ bề mặt bằng bốn lớp: **capabilities** (chia quyền root thành từng mảnh, bỏ đa số như `SYS_ADMIN`), **seccomp** (chặn nhóm system call nguy hiểm), **LSM** (AppArmor/SELinux), và **user namespace** nếu bật (root trong là người thường ngoài).

Những việc phá tường: `--privileged` (bỏ gần hết các lớp), mount `/var/run/docker.sock` (ai cầm socket này là root của host), `--pid=host`, mount `/` của host. Muốn chạy code *không tin cậy*: dùng VM, hoặc gVisor/Kata/Firecracker.

### 3.6 `docker run` thực ra làm gì?
```text
docker CLI → dockerd → containerd → runc
runc: tạo cgroup → clone() với các cờ CLONE_NEW* → gắn overlayfs, pivot_root
      → bỏ capability, nạp seccomp → execve("java", …)
```
Sau `execve`, runc thoát. Còn lại đúng một tiến trình `java` bình thường, dưới quyền trông coi của containerd-shim.

## 4. Code minh họa

### 4.1 Container trong năm dòng
```bash
mkdir -p /tmp/rootfs && docker export "$(docker create alpine:3.20)" | sudo tar -x -C /tmp/rootfs
sudo unshare --pid --fork --mount --uts --ipc --net \
     chroot /tmp/rootfs /bin/sh -c 'mount -t proc proc /proc; hostname box; exec sh'
# bên trong:
ps        # chỉ thấy 2 tiến trình, sh là PID 1
ip addr   # chỉ có lo, đang DOWN
```
`--fork` bắt buộc: tiến trình gọi `unshare --pid` không tự đổi PID namespace, chỉ *con* của nó mới vào.

### 4.2 Thêm giới hạn bằng cgroup v2
```bash
sudo mkdir /sys/fs/cgroup/box
echo 100M           | sudo tee /sys/fs/cgroup/box/memory.max
echo 0              | sudo tee /sys/fs/cgroup/box/memory.swap.max   # không cho lách qua swap
echo "50000 100000" | sudo tee /sys/fs/cgroup/box/cpu.max
echo $$             | sudo tee /sys/fs/cgroup/box/cgroup.procs      # shell này và mọi con của nó
```

### 4.3 Đọc giới hạn thật từ trong Java
```java
String max = Files.readString(Path.of("/sys/fs/cgroup/memory.max")).trim();    // "536870912" hoặc "max"
long jvmSees = Runtime.getRuntime().maxMemory();
int cpus = Runtime.getRuntime().availableProcessors();
```

| Việc nên làm | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Luôn đặt `memory` limit | một service rò rỉ không kéo chết cả máy đang phục vụ khách | không limit thì OOM killer *toàn máy* chọn nạn nhân |
| `exec java …` trong entrypoint | deploy không cắt ngang giao dịch đang dở | Java là PID 1 nên nhận được `SIGTERM` |

### 4.4 Legacy corner
JBoss + Java 7 trên RHEL 6/7 không có container vẫn dùng được cgroup: systemd đặt mỗi service vào một cgroup, `MemoryMax=` (hoặc `MemoryLimit=` ở bản cũ) và `CPUQuota=` trong unit file. Java 7 **không** đọc giới hạn cgroup: phải đặt `-Xmx`, `-XX:ParallelGCThreads` bằng tay. Với container Windows, cơ chế khác (job object, silo); mọi thứ ở bài này là Linux.

## 5. Quan sát & đo đạc
```bash
docker inspect -f '{{.State.Pid}} {{.State.OOMKilled}} {{.State.ExitCode}}' app
sudo ls -l /proc/<pid>/ns                 # so inode với /proc/1/ns
cat /proc/<pid>/cgroup                    # đường dẫn cgroup
cat /sys/fs/cgroup/<path>/{memory.current,memory.events,cpu.stat}
sudo nsenter -t <pid> -n ss -tnp          # dùng công cụ của host trong mạng của container
```
`nsenter` là câu trả lời khi image distroless không có shell.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Tiến trình thường | Container | VM |
| :--- | :--- | :--- | :--- |
| Khởi động | tức thì | dưới một giây + thời gian app | hàng chục giây (microVM: dưới một giây) |
| Chi phí bộ nhớ nền | 0 | gần 0 | một kernel + OS khách |
| Cô lập | yếu | vừa | mạnh |
| Kernel khác host | không | không | được |

Không dùng container làm ranh giới *duy nhất* giữa các khách hàng không tin nhau.

## 7. Cạm bẫy production
1. **`sh -c` nuốt `SIGTERM`** — mỗi lần deploy chờ đủ 10 giây rồi bị giết ngang → dạng exec hoặc `exec`.
2. **Tin `free`/`top` trong container** — `/proc/meminfo` không được cô lập → đọc cgroup.
3. **Mount docker.sock cho CI** — job bất kỳ thành root của host.
4. **Quên page cache** — alert theo `memory.current` báo động giả → theo `anon` hoặc working set.
5. **Không giới hạn `pids`** — fork bomb hoặc rò thread làm cả host hết PID → `--pids-limit`.

## 8. Liên hệ thực tế công việc
- Lấy một container đang chạy, tìm PID trên host, mở `/proc/<pid>/cgroup`, tính xem nó cách giới hạn bao xa.
- Rà các compose file: chỗ nào dùng `privileged` hoặc mount docker.sock?

## 9. Self-check — Explain-back
1. Namespace và cgroup, mỗi thứ trả lời câu hỏi gì?
2. Vượt giới hạn RAM và vượt giới hạn CPU khác nhau thế nào?
3. Vì sao container "yếu" hơn VM về bảo mật? Bốn lớp bù đắp là gì?
4. PID 1 có gì đặc biệt? Hậu quả với `docker stop`?
5. Exit code 137, không có log: kiểm tra những gì để khẳng định OOM kill?

## 10. Cheatsheet 1 trang
- Container = tiến trình + namespace + cgroup + rootfs + bớt quyền.
- 137 = SIGKILL (thường là OOM); 143 = SIGTERM.
- RAM: giết. CPU: hãm theo chu kỳ 100 ms, cộng dồn mọi thread.
- `/sys/fs/cgroup`: `memory.max`, `memory.events`, `cpu.max`, `cpu.stat`.
- `nsenter -t PID -n` để soi container không có shell.

## 11. Tài liệu tham khảo
- `man 7 namespaces`, `man 7 cgroups`, `man 7 capabilities` — [man7.org](https://man7.org/linux/man-pages/man7/namespaces.7.html).
- [Kernel docs — Control Group v2](https://docs.kernel.org/admin-guide/cgroup-v2.html).
- [Docker — Engine security](https://docs.docker.com/engine/security/).
- Liz Rice — *Container Security* (O'Reilly).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
