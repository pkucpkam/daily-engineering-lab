# CTR-01 · Đáp án — Namespaces & cgroups

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) `net`. (b) `pid` (và `/proc` được mount lại). (c) Không có: `/proc/meminfo` không theo namespace. (d) `uts`. (e) Đồng hồ thực dùng chung với host; time namespace chỉ cô lập monotonic/boottime. Múi giờ chỉ là file `/etc/localtime` + biến `TZ`, thuộc `mnt`. (f) Không có: chung kernel. Đây là bằng chứng gọn nhất cho "container không phải VM".
</details>

### E2
<details><summary>Xem đáp án</summary>

- `0`: kết thúc bình thường; với service chạy mãi thì vẫn đáng hỏi vì sao nó thoát.
- `1`: app lỗi → `docker logs`.
- `137` + OOMKilled: kernel giết → `dmesg`, `memory.events`, bóc tách heap/native.
- `137` không OOMKilled: `SIGKILL` từ nơi khác: `docker stop` quá 10 giây, `docker kill`, OOM của *cả host*, hoặc cờ không được ghi do nạn nhân là tiến trình con. Xem `docker events`.
- `143` = 128+15: nhận `SIGTERM` và thoát: bình thường khi deploy.
</details>

### E3
<details><summary>Xem đáp án</summary>

Hạn mức 200 ms CPU mỗi 100 ms. 16 thread đốt 200 ms sau `200/16 = 12,5 ms`, đứng **87,5 ms**. Request cần 30 ms CPU trên một thread: 12,5 + 12,5 + 5 → trải qua ba chu kỳ, khoảng 205 ms nếu bắt đầu đúng đầu chu kỳ (`100 + 100 + 5`), xấu hơn nếu tới lúc vừa hết hạn mức. Với 2 thread: dùng đúng 200 ms mỗi chu kỳ, không bị hãm: khoảng 30 ms.

**Bài học:** số thread tính toán nên gần bằng số CPU *được cấp*, không phải số nhân của máy. (Kernel phân hạn mức theo từng lát nhỏ cho mỗi nhân nên thực tế không tròn như trên.)
</details>

### E4
<details><summary>Xem đáp án</summary>

Từ nguy hiểm nhất: (c) và (a) gần như ngang nhau, đều là root trên host; (f) thấy và (nếu là root) tác động được tới tiến trình host, đọc biến môi trường của chúng; (e) nguy hiểm khi có lỗ hổng kernel hoặc mount sai; (d) chỉ đọc một thư mục, tùy nội dung; (b) gần như vô hại: chỉ cho nghe port < 1024.
</details>

### E5
<details><summary>Xem đáp án</summary>

Nếu vượt 100 MB mà không bị giết: `memory.swap.max` chưa bằng 0, hoặc chương trình mới *xin* chứ chưa *chạm* bộ nhớ. Dòng mong đợi: `Memory cgroup out of memory: Killed process …` và `oom_kill 1`.
</details>

### E6
<details><summary>Xem đáp án</summary>

| Entrypoint | PID 1 | In? | Thời gian |
| :--- | :--- | :--- | :--- |
| `CMD java Main` | `/bin/sh -c`; nhiều shell tự `exec` lệnh cuối nên có thể thành `java` | tùy shell | nhanh hoặc 10 s |
| `CMD ["java","Main"]` | `java` | có | nhanh |
| `sh -c "java Main; echo done"` | `sh`, vì còn lệnh phía sau | **không** | khoảng 10 s, exit 137 |

Dòng đầu là lý do nên dùng dạng exec: kết quả không phụ thuộc vào shell trong image.
</details>

### E7
<details><summary>Xem đáp án</summary>

```bash
PID=$(docker inspect -f '{{.State.Pid}}' app)
sudo nsenter -t $PID -n ss -ltnp
cat /sys/fs/cgroup$(cut -d: -f3 /proc/$PID/cgroup)/memory.max
grep Threads /proc/$PID/status
sudo tr '\0' '\n' < /proc/$PID/environ
```
Dòng cuối cũng cho thấy secret trong biến môi trường lộ dễ ra sao với ai có root trên host.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Heap dùng 180 MB, trần 512 MB; nếu heap là vấn đề thì đã thấy `OutOfMemoryError`. `anon` 610 MB gồm heap đã chạm (có thể tới 512 MB dù sau GC chỉ còn 180) + metaspace + stack + native.
2. Bình thường page cache *sạch* bị thu hồi trước khi OOM. Nhưng trang **bẩn** phải ghi xuống đĩa rồi mới bỏ được, và trang đang được **mmap** thì khó thu hồi hơn. Ghi 2 GB nhanh hơn tốc độ đĩa → trang bẩn dồn lại → thu hồi không kịp → OOM.
3. Giả thuyết: (a) trang bẩn do `MappedByteBuffer`: theo dõi `file_dirty`, `file_mapped`, `file_writeback` trong `memory.stat` khi xuất báo cáo; (b) native tăng dần (direct buffer, thread): bật NMT, `jcmd VM.native_memory` hai lần rồi so; (c) heap commit không trả lại: so committed với `anon`; (d) báo cáo chạy đúng chu kỳ 40 phút: đối chiếu lịch job với giờ chết.
4. Không, cho tới khi biết phần nào tăng. Nếu là (a), báo cáo 4 GB sẽ lặp lại; sửa bằng ghi `FileChannel` theo khối, `force()` định kỳ. Nếu là rò rỉ, 2 GB chỉ mua thêm thời gian.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Namespace: nhìn thấy gì. cgroup: dùng được bao nhiêu.
2. RAM: không thu hồi đủ thì `SIGKILL`. CPU: bị hãm tới chu kỳ sau.
3. Chung kernel. Capabilities, seccomp, LSM, user namespace.
4. Không có hành động mặc định cho tín hiệu, phải dọn con mồ côi. Không xử lý `SIGTERM` thì chờ 10 giây rồi bị giết.
5. `docker inspect` OOMKilled, `dmesg`, `memory.events`.
</details>
