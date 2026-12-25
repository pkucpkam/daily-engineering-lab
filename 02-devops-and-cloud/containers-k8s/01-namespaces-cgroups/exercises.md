# CTR-01 · Bài tập — Namespaces & cgroups

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Namespace nào?
Mỗi hiện tượng do namespace nào (hoặc *không* do namespace nào)? (a) Hai container cùng nghe 8080. (b) `ps aux` chỉ thấy 3 dòng. (c) `free -m` hiện RAM của host. (d) `hostname` khác host. (e) `date` trong container giống host, đổi múi giờ hệ thống thì không cần đổi đồng hồ. (f) `uname -r` giống hệt host.

### E2. Đọc exit code
Giải thích và nêu bước kiểm tra tiếp theo: `0`, `1`, `137` với `OOMKilled=true`, `137` với `OOMKilled=false`, `143`.

### E3. Tính throttling
`cpu.max = "200000 100000"` (2 CPU). App có 16 thread tính toán liên tục trên máy 16 nhân. Mỗi chu kỳ 100 ms, app chạy bao lâu, đứng bao lâu? Một request cần 30 ms CPU trên một thread, xấu nhất mất bao lâu? Nếu chỉ có 2 thread thì sao?

### E4. Có an toàn không?
Xếp theo mức nguy hiểm, giải thích: (a) `-v /var/run/docker.sock:/var/run/docker.sock`; (b) `--cap-add NET_BIND_SERVICE`; (c) `--privileged`; (d) `-v /data/app:/data:ro`; (e) chạy bằng root, không cờ gì thêm; (f) `--pid=host`.

## 🟡 L2 — Apply
### E5. Tự dựng container
Làm [lab/](./lab/README.md) phần 1–3.
- [ ] Bên trong thấy PID 1, hostname riêng, không thấy tiến trình của host.
- [ ] Vượt 100 MB thì bị giết; bạn chỉ ra dòng tương ứng trong `dmesg` *và* `memory.events`.

### E6. Tắt êm
Viết app Java in "đang tắt" trong shutdown hook. Chạy bằng ba entrypoint: `CMD java Main`, `CMD ["java","Main"]`, `CMD ["sh","-c","java Main; echo done"]`. **Dự đoán** bản nào in được và `docker stop` mất bao lâu, rồi kiểm chứng.
- [ ] Bảng ba dòng: PID 1 là ai, có in không, bao nhiêu giây.

### E7. Soi container không có shell
Chạy một image distroless. Không vào được bằng `docker exec sh`. Từ host, tìm: PID, cổng đang nghe, giới hạn RAM, số thread, biến môi trường.
- [ ] Mỗi thứ một lệnh, không cài gì vào container.

## 🔴 L3 — Deep
### E8. Điều tra
```text
docker inspect: OOMKilled=true ExitCode=137 Memory=1073741824
JVM: -Xmx512m, log GC phút cuối: heap 180M/512M
memory.events: oom 3, oom_kill 3
memory.stat (30 giây trước khi chết): anon 610M · file 395M · kernel_stack 12M · slab 40M
App vừa thêm: ghi file báo cáo 2 GB ra volume bằng MappedByteBuffer
Sau restart 40 phút thì lặp lại
```
1. Vì sao không phải do heap? 2. `file` 395 MB có gây OOM được không, trong điều kiện nào? 3. Lập ≥ 3 giả thuyết, mỗi cái kèm cách kiểm chứng. 4. Tăng limit lên 2 GB có phải là cách sửa?
- [ ] Phân biệt được trang sạch, trang bẩn và trang đang được map.

## 🏆 Challenge
Viết chương trình (Go/C/Java+`ProcessBuilder` gọi `unshare`) nhận lệnh và giới hạn RAM, chạy lệnh đó trong namespace + cgroup riêng, dọn sạch khi xong.

---
➡️ Đáp án: [solutions.md](./solutions.md)
