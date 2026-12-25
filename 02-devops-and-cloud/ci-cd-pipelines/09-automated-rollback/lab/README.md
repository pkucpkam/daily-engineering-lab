# CICD-09 · Lab — Chọn ngưỡng rollback bằng mô phỏng

> **Mục tiêu:** thấy đánh đổi giữa phát hiện nhanh và rollback oan, trước khi đụng vào cluster.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ **Đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25) phần A. Phần B, C **chưa chạy kiểm chứng**.

## Phần A — Mô phỏng
`RollbackLab.java`:
```java
import java.util.*;

public class RollbackLab {
    static final int RUNS = 5_000;
    static final int TICKS = 20;                 // 20 lần đo, mỗi lần 30 giây
    static final double BASE = 0.005;            // tỉ lệ lỗi bình thường

    static int errors(int requests, double rate, Random random) {
        int count = 0;
        for (int i = 0; i < requests; i++) if (random.nextDouble() < rate) count++;
        return count;
    }

    /** Trả về lần đo phát hiện (1..TICKS), hoặc 0 nếu bản được thăng cấp. */
    static int run(double canaryRate, int perTick, double maxDelta, int badNeeded, boolean relative, boolean outage, Random random) {
        Deque<Boolean> window = new ArrayDeque<>();
        for (int tick = 1; tick <= TICKS; tick++) {
            double common = outage && tick >= 5 && tick <= 8 ? 0.05 : 0;      // đối tác hỏng 2 phút, cả hai bản cùng chịu
            double canary = (double) errors(perTick, canaryRate + common, random) / perTick;
            double stable = (double) errors(perTick * 9, BASE + common, random) / (perTick * 9);
            boolean bad = relative ? canary - stable > maxDelta : canary > BASE + maxDelta;
            window.addLast(bad);
            if (window.size() > 5) window.removeFirst();
            if (window.stream().filter(b -> b).count() >= badNeeded) return tick;
        }
        return 0;
    }

    static void report(String name, int perTick, double maxDelta, int badNeeded, boolean relative) {
        Random random = new Random(42);
        int falseAlarm = 0, outageAlarm = 0, caught = 0;
        long ticks = 0;
        for (int i = 0; i < RUNS; i++) {
            if (run(BASE, perTick, maxDelta, badNeeded, relative, false, random) > 0) falseAlarm++;
            if (run(BASE, perTick, maxDelta, badNeeded, relative, true, random) > 0) outageAlarm++;
            int tick = run(0.03, perTick, maxDelta, badNeeded, relative, false, random);
            if (tick > 0) {
                caught++;
                ticks += tick;
            }
        }
        System.out.printf(Locale.ROOT, "%-30s %8.1f%% %14.1f%% %10.1f%% %10.0fs%n", name, 100.0 * falseAlarm / RUNS,
                100.0 * outageAlarm / RUNS, 100.0 * caught / RUNS, caught == 0 ? 0 : 30.0 * ticks / caught);
    }

    public static void main(String[] args) {
        System.out.println("cau hinh                       oan(ban tot)  oan(doi tac hong)  bat ban loi  tre TB");
        report("tuyet doi, 1 lan, 300 req", 300, 0.01, 1, false);
        report("tuyet doi, 3/5, 300 req", 300, 0.01, 3, false);
        report("tuong doi, 1 lan, 300 req", 300, 0.01, 1, true);
        report("tuong doi, 3/5, 300 req", 300, 0.01, 3, true);
        report("tuong doi, 3/5, 50 req", 50, 0.01, 3, true);
        report("tuong doi, 3/5, 10 req", 10, 0.01, 3, true);
    }
}
```
Bản lỗi có tỉ lệ lỗi 3% so với nền 0,5%. **Dự đoán** trước khi chạy: cấu hình nào rollback oan nhiều nhất khi đối tác hỏng? Với 10 request mỗi lần đo thì sao?

| Cấu hình | Oan (bản tốt) | Oan (đối tác hỏng) | Bắt bản lỗi | Trễ |
| :--- | ---: | ---: | ---: | ---: |
| | | | | |

Rồi thử: ngưỡng 0,005 và 0,02; bản lỗi chỉ 1%. Loại lỗi nào không cấu hình nào bắt được trong 10 phút?

## Phần B — Trên app thật
Dùng [lab CICD-07](../../07-deployment-strategies/lab/README.md) (Nginx + hai phiên bản). Viết `watch.sh`: mỗi 10 giây gửi 100 request, tách theo `X-Version`, phán quyết như [README §4.3](../README.md), khi hỏng thì tự sửa `nginx.conf` về 0% và reload. Deploy bản lỗi 20%, bấm giờ:

| Mốc | Giờ |
| :--- | :--- |
| canary bắt đầu | |
| request lỗi đầu tiên | |
| quyết định | |
| request cuối vào v2 | |

Sau đó: tắt hẳn container canary. Script nói gì? Nếu nó nói "đạt", bạn vừa tái hiện lỗi "rỗng = 0".

## Phần C — Kubernetes (tùy chọn)
kind + Argo Rollouts + Prometheus, dùng YAML ở [README §4.2](../README.md). `kubectl argo rollouts get rollout orders --watch`.

## Kỳ vọng
Kết quả một lần chạy (hạt giống cố định nên bạn sẽ ra gần như vậy):
```text
tuyệt đối, 3/5, 300 req   oan khi đối tác hỏng 100%   bắt 100%   trễ  95 s
tương đối, 1 lần, 300 req                       76%        100%        32 s
tương đối, 3/5, 300 req                          5%        100%        96 s
tương đối, 3/5, 50 req                          51%        100%       121 s
tương đối, 3/5, 10 req                          26%         57%       315 s
```
So sánh tương đối *một mình* chưa đủ: chỉ một lần xấu là quay lại thì vẫn oan 76%. Phải ghép với "3 trên 5" và đủ request. Cái giá là khoảng một phút phát hiện chậm hơn.

## Khi gặp lỗi
- Chạy lâu: giảm `RUNS` xuống 1.000.
