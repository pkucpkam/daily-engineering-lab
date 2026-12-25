# DIST-14 · Lab — GC pause ăn mất khóa

> **Mục tiêu:** đếm số lần ghi đè sai với ba phương án, thời gian ảo.
> **Thời lượng:** 45 phút · **Cấp:** L2 · Chỉ cần JDK 21.
> ✅ **Nhiệm vụ 1 đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25); nhiệm vụ 2–4 chưa. Số tham khảo nằm cuối file.

```java
import java.util.*;

public class FencingLab {
    enum Guard { NONE, CHECK_BEFORE_WRITE, FENCING }
    record Event(long at, int client, String step, long token) {}

    static final long TTL = 1_000, WORK = 300;

    static void run(Guard guard) {
        Random random = new Random(3);
        PriorityQueue<Event> queue = new PriorityQueue<>(Comparator.comparingLong(Event::at));
        for (int c = 0; c < 5; c++) queue.add(new Event(c, c, "ACQUIRE", 0));
        long lockToken = 0, lockExpires = 0, highestWritten = 0;
        int writes = 0, stale = 0, rejected = 0, gaveUp = 0;

        while (writes < 50_000) {
            Event e = queue.poll();
            long now = e.at();
            switch (e.step()) {
                case "ACQUIRE" -> {
                    if (now >= lockExpires) {
                        lockToken++;
                        lockExpires = now + TTL;
                        queue.add(new Event(now + WORK + pause(random), e.client(), "CHECK", lockToken));
                    } else queue.add(new Event(lockExpires + random.nextInt(20), e.client(), "ACQUIRE", 0));
                }
                case "CHECK" -> {
                    boolean stillMine = lockToken == e.token() && now < lockExpires;
                    if (guard == Guard.CHECK_BEFORE_WRITE && !stillMine) {
                        gaveUp++;
                        queue.add(new Event(now + 1, e.client(), "ACQUIRE", 0));
                    } else queue.add(new Event(now + 1 + pause(random), e.client(), "WRITE", e.token()));   // có thể dừng Ở ĐÂY
                }
                case "WRITE" -> {
                    if (guard == Guard.FENCING && e.token() < highestWritten) rejected++;
                    else {
                        writes++;
                        if (e.token() < highestWritten) stale++;            // người giữ cũ ghi đè người mới
                        highestWritten = Math.max(highestWritten, e.token());
                    }
                    if (lockToken == e.token()) lockExpires = now;           // chỉ chủ mới được nhả
                    queue.add(new Event(now + 1, e.client(), "ACQUIRE", 0));
                }
            }
        }
        System.out.printf("%-19s ghi=%d  ghi đè sai=%d  bị từ chối=%d  tự bỏ=%d%n", guard, writes, stale, rejected, gaveUp);
    }

    /** 1% số lần bị dừng 0–5 giây. */
    static long pause(Random random) { return random.nextInt(100) == 0 ? random.nextInt(5_000) : 0; }

    public static void main(String[] args) { for (Guard guard : Guard.values()) run(guard); }
}
```

## Nhiệm vụ
1. Dự đoán ba cột, rồi chạy.

| Phương án | Dự đoán ghi đè sai | Đo được |
| :--- | ---: | ---: |
| NONE | | |
| CHECK_BEFORE_WRITE | | |
| FENCING | | |

2. Tăng `TTL` lên 5.300. Ghi đè sai còn không? Đổi lại, khi người giữ *chết thật* thì hệ chờ bao lâu?
3. Với `FENCING`, người giữ cũ ghi *trước* khi người mới kịp ghi: có được chấp nhận không? Có sao không? (Đây là lý do vẫn cần lũy đẳng.)
4. Phần thật: hai tiến trình Java + Redis, giữ khóa rồi dừng một tiến trình bằng `docker pause` / `kill -STOP`.

## Khi gặp lỗi
- Chương trình không dừng: mọi client đang chờ nhau, kiểm tra điều kiện `now >= lockExpires`.

## Số tham khảo (nhiệm vụ 1)
<details><summary>Mở sau khi đã dự đoán</summary>

| Phương án | Ghi | Ghi đè sai | Bị từ chối | Tự bỏ |
| :--- | ---: | ---: | ---: | ---: |
| NONE | 50.000 | 776 | 0 | 0 |
| CHECK_BEFORE_WRITE | 50.000 | 374 | 0 | 446 |
| FENCING | 50.000 | 0 | 790 | 0 |

Kiểm tra trước khi ghi chỉ giảm khoảng một nửa: vẫn còn khe giữa kiểm tra và ghi.
</details>
