# PERF-06 · Lab — CPU profile chỉ ra Jackson, wall-clock chỉ ra lock

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) CPU profile và wall-clock profile của **cùng một lần chạy** chỉ ra hai thủ phạm khác nhau (Jackson 82% vs audit lock 92%); (2) sửa đúng thứ CPU profile chỉ thì throughput **không đổi** (531 → 521 đơn/s), sửa thứ wall-clock chỉ thì tăng **8×** (4.235 đơn/s); (3) dùng JFR (có sẵn trong JDK, chạy trên Windows) để thấy hot method, allocation và lock contention; (4) tự tính self time từ collapsed stacks.
> **Thời lượng:** ~60 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 (có `jfr`, `jcmd` trong `bin/`) | `java -version`, `jfr --version` |
| Maven | 3.9+ | `mvn -v` |
| async-profiler (tùy chọn) | 3.x | **chỉ Linux/macOS** — trên Windows dùng WSL2 hoặc container |
| JDK Mission Control (tùy chọn) | 9.x | mở file `.jfr` để xem flame graph |

> Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml                                  # Jackson databind, JUnit 5, AssertJ
├── scripts/
│   ├── profile-jfr.sh / .ps1                # JFR: hot-methods, allocation-by-site, contention-by-site
│   └── async-profiler.sh                    # flame graph cpu / wall / alloc (Linux/macOS)
├── src/main/java/lab/performance/profiling/
│   ├── OrderService.java                    # 3 vấn đề: String.matches, new ObjectMapper(), I/O trong synchronized
│   ├── PoorMansSampler.java                 # sampler ThreadMXBean.dumpAllThreads mỗi 5ms → CPU (RUNNABLE) & WALL
│   └── ProfilingLabRunner.java              # chạy SLOW / chỉ sửa CPU / chỉ sửa lock / FIXED
├── src/test/java/lab/performance/profiling/
│   └── ProfilingLabTest.java                # 3 test
└── solutions/lab/performance/profiling/solutions/
    └── SelfTimeSolutionTest.java            # E7
```

> `PoorMansSampler` cố ý dùng `ThreadMXBean.dumpAllThreads()` — **có safepoint bias**, đúng loại profiler mà README §3.2 cảnh báo. Ở lab này bias không làm sai kết luận vì vấn đề chính là *chờ* (wall), nhưng đừng dùng nó để tìm hot spot CPU thật — đó là việc của JFR/async-profiler.

## 2. Chạy

```bash
mvn -B verify                                      # 4 test (~60 giây)
mvn -B -q -DskipTests verify exec:java             # 4 cấu hình, in bảng CPU vs wall (~40 giây)
bash scripts/profile-jfr.sh                        # JFR 20 giây cấu hình SLOW (Windows: .\scripts\profile-jfr.ps1)
```

Attach JFR vào JVM đang chạy (cách làm trên production):

```bash
mvn -q compile exec:java -Dexec.args=slow &        # hoặc terminal khác
jcmd                                               # tìm PID của ProfilingLabRunner
jcmd <pid> JFR.start duration=15s settings=profile filename=target/attach.jfr
jfr view hot-methods target/attach.jfr
```

## 3. Các bước thí nghiệm

### Bước 1 — CPU profile
- Đọc `OrderService.handle`. **Dự đoán trước khi chạy** (ghi vào `my-notes.md`): trên CPU profile, `regex`, `new ObjectMapper()`, `serialize`, `audit` chiếm bao nhiêu %?
- Chạy runner, đọc cột **CPU profile** của SLOW.

### Bước 2 — Wall-clock profile
- **Dự đoán:** cột wall-clock khác thế nào? Vì sao?
- Đọc cột **wall-clock**. Mở `target/profile-slow-wall.collapsed` — tìm dòng có số lớn nhất; frame cuối của nó là gì?

### Bước 3 — Sửa và đo
- **Dự đoán** throughput của "chỉ sửa CPU" và "chỉ sửa lock" so với 531.
- Đọc 3 dòng throughput còn lại. Giải thích con số ~8× (gợi ý: `THREADS = 8`, lock có `c = 1`).

### Bước 4 — JFR
- Chạy `profile-jfr.*`. Đối chiếu: `hot-methods` có chỉ ra `audit` không? `contention-by-site` có không?
- Xóa dòng `jfr configure …` (dùng `settings=profile` thẳng) và chạy lại — `contention-by-site` thay đổi thế nào? (bài E6)

### Bước 5 (tùy chọn, Linux/WSL2) — async-profiler
- `ASPROF=/path/to/async-profiler/bin/asprof bash scripts/async-profiler.sh` → mở `target/flame-{cpu,wall,alloc}.html`.
- Trên `flame-wall.html` (đã tách theo thread bằng `-t`), dùng Ctrl+F tìm `audit` — chiếm bao nhiêu %?

> ⚠️ Chưa chạy kiểm chứng trong môi trường soạn: bước 5 (`async-profiler.sh`) — máy soạn là Windows, async-profiler không hỗ trợ. Các bước 1–4 đã chạy.

## 4. Kết quả của bạn

| Khung | CPU % | Wall % |
| :--- | ---: | ---: |
| regex | | |
| `new ObjectMapper()` | | |
| serialize | | |
| audit | | |

| Cấu hình | Throughput (đơn/s) |
| :--- | ---: |
| SLOW | |
| chỉ sửa CPU | |
| chỉ sửa lock | |
| FIXED | |

> Số tham khảo của người soạn (JDK 21.0.10, Windows 11, 12 logical CPU):
>
> ```text
> == SLOW: 531 đơn/s (8 thread)
>    khung (inclusive)              CPU profile   wall-clock profile
>    regex (Pattern.compile)              3.0%         0.1%
>    Jackson: new ObjectMapper()         15.2%         0.4%
>    Jackson: serialize                  66.7%         6.9%
>    audit (lock + I/O)                   3.0%        92.2%
> == chỉ sửa CPU (regex + ObjectMapper): 521 đơn/s (8 thread)
> == chỉ sửa lock audit: 4,235 đơn/s (8 thread)
> == FIXED (cả ba): 4,175 đơn/s (8 thread)
>
> JFR contention-by-site (threshold 1ms, 20 giây):
> lab.performance.profiling.OrderService.audit(String, int)   10,427  13.2 ms  28.0 ms
>
> E7 — self time:
> WALL self top: OrderService.audit=80.3%, Unsafe.park=12.1%, ...
> ```
>
> Cột CPU dao động mạnh giữa các lần chạy (một lần khác: regex 11,9%, serialize 54,2%, audit 8,5%) vì có rất ít mẫu RUNNABLE — xem bước 2 của §5.

## 5. Giải thích kết quả

- **Hai profile, hai câu chuyện.** CPU profile chỉ đếm mẫu `RUNNABLE`; 7/8 thread lúc nào cũng `BLOCKED` chờ `AUDIT_LOCK` nên không xuất hiện. Phần CPU ít ỏi còn lại là Jackson + regex → CPU profile "đúng" về CPU, nhưng CPU không phải nút cổ chai.
- **Ít mẫu CPU là một manh mối.** JFR `hot-methods` chỉ có ~211 mẫu trong 20 giây với 8 thread "bận" — tức thread gần như không chạy. Khi app chậm mà CPU profile thưa thớt, chuyển sang wall-clock.
- **Trần do lock:** 531 đơn/s ⇒ mỗi lần giữ lock ≈ 1,9ms. Code park 300µs, nhưng trên Windows `parkNanos` bị làm tròn lên theo độ phân giải timer (xem [PERF-05 lab](../../05-load-testing/lab/README.md)). Trên Linux trần sẽ cao hơn nhiều, nhưng tỉ lệ "sửa lock ≈ ×số thread" giữ nguyên.
- **Self time:** thread BLOCKED dừng ở `monitorenter` *trong* `audit` → frame trên cùng là `audit` (80%); thread giữ lock ở `Unsafe.park` (12%); tỉ lệ ~7 : 1 = 7 người chờ, 1 người làm.

## 6. Biến thể để tự khám phá

- Đổi `THREADS` thành 2 và 32: throughput "chỉ sửa lock" thay đổi ra sao? Có tuyến tính mãi không (gợi ý: CPU 12 core, chi phí Jackson)?
- Thay `synchronized` bằng `ReentrantLock` trong `audit`: self time của wall profile chuyển sang frame nào? JFR `contention-by-site` còn thấy không (gợi ý: event `jdk.ThreadPark`)?
- Đặt `AUDIT_IO_MICROS = 0`: bây giờ CPU profile có trở thành công cụ đúng không? Sửa regex + mapper tăng throughput bao nhiêu?

## 7. Dọn dẹp

```bash
mvn -q clean          # xóa target/ (kể cả file .jfr, .collapsed)
```
