# CTR-10 · Lab — JVM bị hãm trong khi CPU "chỉ 35%"

> **Mục tiêu:** đo ảnh hưởng của CPU limit lên p99, đọc `cpu.stat`.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** (Cần Docker.) Bản mô phỏng không cần Docker: [INC-18](../../../../03-production-troubleshooting/incident-labs/18-cpu-throttling-latency/README.md).

## 1. Chương trình
`ThrottleProbe.java`: mỗi 100 ms một "request", chia việc cho N thread.
```java
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class ThrottleProbe {
    static double burn(long cpuMillis) {
        long end = System.nanoTime();
        double x = 1;
        for (long i = 0; i < cpuMillis * ITERATIONS_PER_MS; i++) x = Math.sqrt(x + i);
        return x + end;
    }

    static long ITERATIONS_PER_MS = 1;

    static void calibrate() {
        for (int round = 0; round < 5; round++) {
            ITERATIONS_PER_MS = 1;
            long n = 20_000_000, start = System.nanoTime();
            double x = 1;
            for (long i = 0; i < n; i++) x = Math.sqrt(x + i);
            if (x < 0) System.out.println(x);
            ITERATIONS_PER_MS = Math.max(1, n * 1_000_000 / (System.nanoTime() - start));
        }
    }

    public static void main(String[] args) throws Exception {
        int threads = Integer.parseInt(args[0]);
        int requests = 200;
        calibrate();
        List<Long> latencies = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < requests; i++) {
                long start = System.nanoTime();
                List<Callable<Double>> parts = new ArrayList<>();
                for (int t = 0; t < threads; t++) parts.add(() -> burn(40 / threads));
                pool.invokeAll(parts);                                   // tổng luôn là ~40 ms CPU
                long elapsed = (System.nanoTime() - start) / 1_000_000;
                latencies.add(elapsed);
                Thread.sleep(Math.max(0, 100 - elapsed));
            }
        }
        Collections.sort(latencies);
        System.out.printf("cpus=%d threads=%d p50=%d p99=%d max=%d%n", Runtime.getRuntime().availableProcessors(),
                threads, latencies.get(requests / 2), latencies.get(requests * 99 / 100), latencies.get(requests - 1));
        Path stat = Path.of("/sys/fs/cgroup/cpu.stat");
        if (Files.exists(stat)) System.out.println(Files.readString(stat));
    }
}
```
```bash
run() { docker run --rm --cpus="$1" -v "$PWD:/w" -w /w eclipse-temurin:21-jdk java ThrottleProbe.java $2; }
run 2 4; run 0.5 1; run 0.5 4; run 0.3 4
```
Phần hiệu chỉnh chạy *trong* giới hạn CPU nên bị hãm sẽ cho số vòng lặp thấp hơn thật. Muốn so công bằng: chạy một lần với `--cpus=2`, in `ITERATIONS_PER_MS`, rồi viết cứng giá trị đó.

**Dự đoán**, rồi điền:

| `--cpus` | thread | CPU cần | p50 | p99 | nr_throttled / nr_periods |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 4 | 40% một core | | | |
| 0.5 | 1 | | | | |
| 0.5 | 4 | | | | |
| 0.3 | 4 | | | | |

## 2. Trong Kubernetes
Deploy app ở [CTR-08](../../08-pod-lifecycle-probes/lab/README.md) với `limits.cpu: 500m`, đo thời gian khởi động, rồi bỏ limit. ______ giây / ______ giây.
```bash
kubectl exec <pod> -- cat /sys/fs/cgroup/cpu.stat
```

## 3. OOMKilled và Evicted
Pod `limits.memory: 128Mi` cấp phát 200Mi (`polinux/stress`): đọc `kubectl get pod -o yaml | grep -A5 lastState`. Evicted: pod ghi 2 GB vào `emptyDir` với `limits.ephemeral-storage: 500Mi`; đọc `status.message`.

## Kỳ vọng
`0.3` CPU thiếu so với nhu cầu 0,4: hàng chờ không bao giờ hết, đó là *quá tải*, khác với throttling do dồn cục ở `0.5`/4 thread.

## 🧹 Teardown
Xóa pod lab.

## Khi gặp lỗi
- Không có `/sys/fs/cgroup/cpu.stat`: máy dùng cgroup v1, xem `/sys/fs/cgroup/cpu/cpu.stat`.
