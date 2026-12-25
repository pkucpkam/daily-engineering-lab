# DIST-07 · Lab — Đồng hồ lệch ăn mất dữ liệu

> **Mục tiêu:** đo tỉ lệ cập nhật bị mất theo độ lệch đồng hồ, so LWW với version.
> **Thời lượng:** 45 phút · **Cấp:** L2 · Chỉ cần JDK 21.
> ✅ **Phần 1 đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25); phần 2 (PostgreSQL) chưa. Số tham khảo nằm cuối file.

`ClockSkew.java`, thời gian ảo nên chạy tức thì:
```java
import java.util.*;

public class ClockSkew {
    record Version(int value, long timestamp) {}

    /** Khách sửa liên tiếp, mỗi lần qua một node ngẫu nhiên. Trả về tỉ lệ khách mất lần sửa CUỐI. */
    static double lostWithLww(long skewMs, long gapMs) {
        Random random = new Random(42);
        int customers = 20_000, lost = 0;
        for (int c = 0; c < customers; c++) {
            Version stored = new Version(0, 0);
            long realTime = 1_000_000;
            int edits = 3;
            for (int edit = 1; edit <= edits; edit++) {
                realTime += 1 + (long) (random.nextDouble() * 2 * gapMs);
                boolean fastNode = random.nextBoolean();
                long nodeClock = realTime + (fastNode ? skewMs : 0);
                if (nodeClock > stored.timestamp()) stored = new Version(edit, nodeClock);   // LWW
            }
            if (stored.value() != edits) lost++;
        }
        return 100.0 * lost / customers;
    }

    public static void main(String[] args) {
        System.out.println("Khoảng cách trung bình giữa hai lần sửa: 2000 ms");
        for (long skew : new long[]{0, 10, 100, 1000, 3000, 10_000})
            System.out.printf("lệch %6d ms -> mất lần sửa cuối: %5.1f%%%n", skew, lostWithLww(skew, 2000));
    }
}
```

## Nhiệm vụ
1. Dự đoán: lệch 10 giây thì tỉ lệ tiến tới bao nhiêu? (Gợi ý: khi nào lần sửa cuối rơi vào node chậm mà trước đó đã có lần qua node nhanh?)
2. Chạy, điền bảng, so với dự đoán.
3. Viết `lostWithVersion`: node đọc version hiện tại, ghi `version + 1`. Tỉ lệ mất?
4. Cho đồng hồ của *một* node chạy lùi 5 giây giữa chừng. LWW mất gì ngay cả khi chỉ có một node?

| Lệch | Dự đoán | LWW | Version |
| ---: | ---: | ---: | ---: |
| 0 | | | |
| 100 ms | | | |
| 1 s | | | |
| 10 s | | | |

## Phần 2: PostgreSQL
Tái hiện E7 bằng hai cửa sổ `psql`: `BEGIN; INSERT …; SELECT pg_sleep(60); COMMIT;` và một job đọc `updated_at > :last`.

## Khi gặp lỗi
- Tỉ lệ đúng 0 ở lệch 0: đúng, vì thời gian ảo tăng ít nhất 1 ms mỗi lần sửa. Bỏ `1 +` để thấy va chạm cùng mili giây.

## Số tham khảo
<details><summary>Mở sau khi đã dự đoán</summary>

| Lệch | 0 | 10 ms | 100 ms | 1 s | 3 s | 10 s |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| Mất lần sửa cuối (%) | 0,0 | 0,1 | 0,7 | 6,5 | 22,1 | 37,4 |

Giới hạn lý thuyết với 3 lần sửa: 1/2 × 3/4 = 37,5%.
</details>
