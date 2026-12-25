# CICD-08 · Lab — Bật tính năng theo % người dùng

> **Mục tiêu:** kiểm chứng ba tính chất của việc chia nhóm, so cách đúng với cách sai.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ **Đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25) bước 1. Bước 2–3 **chưa chạy kiểm chứng**.

## 1. Chạy
`FlagLab.java`:
```java
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.ToIntBiFunction;

public class FlagLab {
    static final int USERS = 100_000;
    static final int BUCKETS = 10_000;

    static int sha(String flag, String user) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((flag + ":" + user).getBytes(StandardCharsets.UTF_8));
            return Integer.remainderUnsigned(ByteBuffer.wrap(digest).getInt(), BUCKETS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static int noFlagName(String flag, String user) { return sha("", user); }

    static int hashCodeBucket(String flag, String user) { return Math.floorMod((flag + user).hashCode(), BUCKETS); }

    static double share(ToIntBiFunction<String, String> bucket, String flag, double percent) {
        int on = 0;
        for (int i = 0; i < USERS; i++) if (bucket.applyAsInt(flag, "user-" + i) < percent * 100) on++;
        return 100.0 * on / USERS;
    }

    /** Trong nhóm trúng cờ A 10%, bao nhiêu % cũng trúng cờ B 10%? Độc lập thì khoảng 10. */
    static double overlap(ToIntBiFunction<String, String> bucket) {
        int a = 0, both = 0;
        for (int i = 0; i < USERS; i++) {
            if (bucket.applyAsInt("new-cart", "user-" + i) >= 1000) continue;
            a++;
            if (bucket.applyAsInt("new-search", "user-" + i) < 1000) both++;
        }
        return a == 0 ? 0 : 100.0 * both / a;
    }

    public static void main(String[] args) {
        Map<String, ToIntBiFunction<String, String>> methods = new LinkedHashMap<>();
        methods.put("sha256(flag:user)", FlagLab::sha);
        methods.put("sha256(user)", FlagLab::noFlagName);
        methods.put("hashCode", FlagLab::hashCodeBucket);
        System.out.println("method               0.5%     5%    25%   overlap(A10,B10)");
        methods.forEach((name, bucket) -> System.out.printf(Locale.ROOT, "%-18s %6.2f %6.2f %6.2f %8.1f%%%n", name,
                share(bucket, "new-cart", 0.5), share(bucket, "new-cart", 5), share(bucket, "new-cart", 25), overlap(bucket)));

        int lost = 0;
        for (int i = 0; i < USERS; i++) {
            int bucket = sha("new-cart", "user-" + i);
            if (bucket < 1000 && !(bucket < 2500)) lost++;
        }
        System.out.println("người mất tính năng khi 10% -> 25%: " + lost);

        Random random = new Random(1);
        int flips = 0;
        boolean previous = false;
        for (int i = 0; i < 100; i++) {
            boolean on = random.nextDouble() < 0.3;
            if (i > 0 && on != previous) flips++;
            previous = on;
        }
        System.out.println("Math.random 30%: một người đổi giao diện " + flips + " lần trong 100 request");
    }
}
```
**Dự đoán trước:** cột nào của phương pháp nào sai? `overlap` của `sha256(user)`?

| Phương pháp | 0,5% | 5% | 25% | overlap |
| :--- | ---: | ---: | ---: | ---: |
| sha256(flag:user) | | | | |
| sha256(user) | | | | |
| hashCode | | | | |

## 2. Dùng thật
Đưa `FlagEvaluator` ([README §4.2](../README.md)) vào một app Spring Boot: cấu hình đọc từ `flags.json` mỗi 5 giây, endpoint `/checkout?user=…`. Tăng 0 → 10 → 50 → 100 mà không khởi động lại. Xóa file khi app đang chạy: chuyện gì xảy ra?

## 3. Gỡ
Đi hết vòng đời: 100% → xóa nhánh cũ → chạy lại → xóa cấu hình. Thử làm ngược để thấy lỗi.

## Kỳ vọng
`sha256(flag:user)`: sát con số yêu cầu, overlap khoảng 10%. `sha256(user)`: tỉ lệ vẫn đúng nhưng overlap **100%**.

`hashCode` gây bất ngờ: tỉ lệ nhìn rất đẹp, nhưng overlap ra **0%**. Hai nhóm loại trừ nhau hoàn toàn, tức là *vẫn phụ thuộc nhau*, chỉ theo chiều ngược lại. Kiểm mỗi tỉ lệ thì không phát hiện được: vì vậy lab đo cả overlap.

## Khi gặp lỗi
- Tiếng Việt hiện sai trên Windows: chạy `java -Dstdout.encoding=UTF-8 FlagLab.java` và `chcp 65001`.
