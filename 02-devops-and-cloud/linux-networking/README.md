# Linux & Networking

Khu vực lưu trữ kiến thức và bài thực hành chuyên sâu về hệ điều hành Linux và mạng máy tính dưới góc nhìn của Backend/DevOps Engineer.

---

## 🎯 Nội dung trọng tâm

1. **Linux Internals**:
   * Quản lý tiến trình (Processes, Threads, Zombie processes, Signal handling).
   * Memory management (Virtual Memory, Page Cache, Swap, OOM Killer).
   * File descriptors, I/O multiplexing (`select`, `poll`, `epoll`).
   * Performance troubleshooting tools: `top`, `htop`, `vmstat`, `iostat`, `strace`, `perf`.

2. **Networking**:
   * Mô hình OSI và TCP/IP Stack trong Linux kernel.
   * Quá trình bắt tay 3 bước TCP (Three-way handshake) và ngắt kết nối (4-way handshake).
   * TIME_WAIT, CLOSE_WAIT sockets và cách tránh socket exhaustion.
   * DNS resolution process và troubleshooting (`dig`, `nslookup`, `tcpdump`, `curl -v`).
   * Linux firewall: `iptables`, `nftables`, network namespaces.

> **Tiến độ chủ đề:** `14 / 15` bài đã soạn (`✍️ draft`) · `0` hoàn thành (`✅ done`) · Cập nhật: `2026-11-27`.
> **Tiến độ chủ đề:** `15 / 15` bài đã soạn (`✍️ draft`) · `0` hoàn thành (`✅ done`) · Cập nhật: `2026-11-27`.

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** SSH vào một máy đang có vấn đề và trong 5 phút biết nó nghẽn ở CPU, bộ nhớ, đĩa hay mạng.

### Bản đồ
```mermaid
flowchart TB
    A["Ứng dụng"] -->|syscall| K["Kernel"]
    K --> P["Process, signal"] & M["Bộ nhớ, page cache"] & F["File descriptor"]
    F --> S["Socket"] --> T["TCP"] --> N["DNS → TLS → HTTP"]
    P & M --> C["Container = process + namespace + cgroup"]
```
Chủ đề này là **nền của toàn bộ DevOps**. Container, Kubernetes, load balancer đều là các mảnh ở đây ghép lại.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| File descriptor | con số trỏ tới file, socket, pipe | "too many open files" thường là rò socket |
| Page cache | RAM trống được dùng để nhớ file | "free thấp" chưa phải là thiếu RAM: xem `available` |
| SIGTERM, SIGKILL | xin dừng; giết ngay | `kill -9` làm mất việc dở dang |
| TIME_WAIT | bên đóng trước chờ gói lạc | nhiều là bình thường; CLOSE_WAIT nhiều mới là lỗi của bạn |
| Load average | số việc đang chạy, chờ CPU, *và chờ đĩa* | cao không đồng nghĩa với CPU bận |

### Thứ tự học
1. **Một máy:** [LNX-01](./01-processes-signals/README.md) → [LNX-02](./02-file-descriptors-io/README.md) → [LNX-03](./03-memory-pagecache-oom/README.md) → [LNX-05](./05-linux-perf-tools/README.md) → [LNX-06](./06-shell-scripting/README.md).
2. **Mạng:** [LNX-08](./08-tcp-handshake-states/README.md) → [LNX-09](./09-time-wait-close-wait/README.md) → [LNX-11](./11-dns-resolution/README.md) → [LNX-12](./12-tls-handshake/README.md) → [LNX-10](./10-http-versions/README.md) → [LNX-13](./13-load-balancer-nginx/README.md), làm [INC-12](../../03-production-troubleshooting/incident-labs/12-close-wait-leak/README.md).
3. **Khi cần:** [LNX-04](./04-systemd-services/README.md), [LNX-07](./07-epoll-io-multiplexing/README.md), [LNX-14](./14-tcpdump-wireshark/README.md), [LNX-15](./15-iptables-netns/README.md).

### Tự thí nghiệm (trong WSL2)
- `strace -f -e trace=network curl http://example.com`: thấy DNS, `connect`, `send`, `recv` theo thứ tự.
- 60 giây đầu trên một máy lạ: `uptime`, `dmesg | tail`, `vmstat 1 5`, `free -m`, `iostat -xz 1 3`, `ss -s`, `top`.

### Kiểm tra cả chủ đề
<details><summary>Gõ URL rồi Enter: điều gì xảy ra, và mỗi bước hỏng thì trông thế nào?</summary>

DNS (hỏng: `could not resolve`) → TCP (đóng cổng: `connection refused`; bị firewall nuốt: treo rồi timeout) → TLS (chứng chỉ hết hạn, sai tên) → HTTP (502: proxy không nói chuyện được với app; 504: app quá chậm) → app → DB. `curl -v` chỉ ra dừng ở bước nào.
</details>
<details><summary>"Connection refused" khác "timeout" ở đâu?</summary>

Refused: máy kia *trả lời* rằng không ai nghe ở cổng đó. App chết hoặc sai cổng. Timeout: không ai trả lời. Firewall, security group, sai route hoặc máy tắt.
</details>

**Bẫy khi học:** chép lệnh. Với mỗi lệnh, nói được con số nào là xấu và vì sao.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| LNX-01 | [Process, thread & signal](01-processes-signals/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-02 | [File descriptor & I/O](02-file-descriptors-io/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-03 | [Virtual memory, page cache, swap & OOM killer](03-memory-pagecache-oom/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-04 | [systemd & quản lý service](04-systemd-services/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-05 | [Công cụ hiệu năng Linux](05-linux-perf-tools/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-06 | [Shell scripting tự động hóa](06-shell-scripting/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-07 | [select, poll, epoll & event loop](07-epoll-io-multiplexing/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-08 | [TCP: handshake, state machine, backlog](08-tcp-handshake-states/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-09 | [TIME_WAIT, CLOSE_WAIT & socket exhaustion](09-time-wait-close-wait/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-10 | [HTTP/1.1 vs HTTP/2 vs HTTP/3](10-http-versions/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-11 | [DNS resolution & troubleshooting](11-dns-resolution/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-12 | [TLS handshake & certificate chain](12-tls-handshake/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-13 | [Load balancer L4 vs L7 & Nginx reverse proxy](13-load-balancer-nginx/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-14 | [Bắt gói tin: tcpdump & Wireshark](14-tcpdump-wireshark/README.md) | Năm 1 · Q1 | ✍️ |
| LNX-15 | [iptables/nftables & network namespace](15-iptables-netns/README.md) | Năm 1 · Q1 | 🔲 |
| LNX-15 | [iptables/nftables & network namespace](15-iptables-netns/README.md) | Năm 1 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** The Linux Command Line · Operating Systems: Three Easy Pieces · Systems Performance (Gregg) · High Performance Browser Networking (hpbn.co) · TCP/IP Illustrated

<!-- CURRICULUM:END -->
