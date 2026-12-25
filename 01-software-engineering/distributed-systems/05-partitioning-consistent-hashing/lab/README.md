# DIST-05 · Lab — Vòng băm, đo bằng số

> **Mục tiêu:** đo độ lệch và số khóa di chuyển, so với công thức.
> **Thời lượng:** 60 phút · **Cấp:** L2 · Chỉ cần JDK 21.
> ✅ **Đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25). Số tham khảo nằm cuối file, tự dự đoán trước rồi hãy mở.

`RingLab.java`, chạy `java RingLab.java`:
```java
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.function.Function;

public class RingLab {
    static final int KEYS = 200_000;

    static long hash(String text) {
        try {
            return ByteBuffer.wrap(MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8))).getLong();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static Function<String, String> modulo(int nodes) {
        return key -> "node-" + Math.floorMod(hash(key), nodes);
    }

    static Function<String, String> ring(int nodes, int virtualNodes) {
        TreeMap<Long, String> ring = new TreeMap<>();
        for (int n = 0; n < nodes; n++)
            for (int v = 0; v < virtualNodes; v++) ring.put(hash("node-" + n + "#" + v), "node-" + n);
        return key -> {
            Map.Entry<Long, String> next = ring.ceilingEntry(hash(key));
            return (next != null ? next : ring.firstEntry()).getValue();
        };
    }

    static double maxOverAverage(Function<String, String> router, int nodes) {
        Map<String, Integer> load = new HashMap<>();
        for (int i = 0; i < KEYS; i++) load.merge(router.apply("user:" + i), 1, Integer::sum);
        return Collections.max(load.values()) / ((double) KEYS / nodes);
    }

    static double moved(Function<String, String> before, Function<String, String> after) {
        int count = 0;
        for (int i = 0; i < KEYS; i++) if (!before.apply("user:" + i).equals(after.apply("user:" + i))) count++;
        return 100.0 * count / KEYS;
    }

    public static void main(String[] args) {
        System.out.println("Độ lệch, 10 node (max / trung bình)");
        System.out.printf("  modulo      %.3f%n", maxOverAverage(modulo(10), 10));
        for (int v : new int[]{1, 10, 100, 1000}) System.out.printf("  ring V=%-5d%.3f%n", v, maxOverAverage(ring(10, v), 10));
        System.out.println("Khóa phải chuyển khi 10 -> 11 node (%)");
        System.out.printf("  modulo      %.1f%n", moved(modulo(10), modulo(11)));
        for (int v : new int[]{1, 100, 1000}) System.out.printf("  ring V=%-5d%.1f%n", v, moved(ring(10, v), ring(11, v)));
    }
}
```

## Nhiệm vụ
1. **Dự đoán** từng dòng, ghi ra, rồi chạy.
2. Viết `removed(...)`: bỏ một node, kiểm tra tải của nó chia cho mấy node với V=1 và V=100.
3. Thay MD5 bằng `String.hashCode()`. Độ lệch đổi thế nào?
4. Cho 30% lượt truy cập vào *một* khóa (đếm lượt thay vì đếm khóa). V nào cứu được?

| | Dự đoán | Đo được | Lý thuyết |
| :--- | ---: | ---: | ---: |
| modulo 10→11 | | | 90,9% |
| ring V=1000 10→11 | | | 9,1% |
| lệch V=1 | | | — |
| lệch V=1000 | | | ~1,05 |

## Khi gặp lỗi
- Chạy lâu: MD5 tạo `MessageDigest` mỗi lần gọi; giảm `KEYS` xuống 50.000.
- ring V=1 chuyển ít hơn hoặc nhiều hơn 9,1% nhiều: bình thường, một điểm ngẫu nhiên thì phương sai lớn.

## Số tham khảo
<details><summary>Mở sau khi đã dự đoán</summary>

| | modulo | V=1 | V=10 | V=100 | V=1000 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| lệch (max / trung bình), 10 node | 1,010 | 2,782 | 1,630 | 1,089 | 1,052 |
| khóa phải chuyển 10 → 11 node (%) | 90,8 | 11,3 | — | 7,8 | 9,4 |
</details>
