# DIST-10 · Lab — Crash ở mọi khe

> **Mục tiêu:** thấy bốn thứ tự ghi khác nhau sai thế nào, và một thứ tự luôn đúng.
> **Thời lượng:** 60 phút · **Cấp:** L2 · Phần A chỉ cần JDK 21.
> ✅ **Phần A đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25); phần B chưa. Số tham khảo nằm cuối file.

## Phần A: mô phỏng
`Semantics.java`: "Kafka" là một danh sách + offset đã commit; "DB" có transaction giả bằng bản chụp.
```java
import java.util.*;

public class Semantics {
    static class Crash extends RuntimeException {}
    static class Db { long balance; Set<String> keys = new HashSet<>(); }

    static final int EVENTS = 1_000;
    static Random random;
    static int committedOffset;
    static Db db;
    static Set<String> redisKeys;

    static void maybeCrash() { if (random.nextInt(100) < 3) throw new Crash(); }

    static void commitFirst(String id) {
        committedOffset++; maybeCrash(); db.balance -= 10;
    }
    static void processFirst(String id) {
        db.balance -= 10; maybeCrash(); committedOffset++;
    }
    static void redisKey(String id) {
        if (redisKeys.add(id)) { maybeCrash(); db.balance -= 10; }
        maybeCrash(); committedOffset++;
    }
    static void keyInSameTransaction(String id) {
        if (!db.keys.contains(id)) {
            maybeCrash();                                  // crash trước COMMIT: không có gì được ghi
            db.keys.add(id); db.balance -= 10;             // hai thay đổi, một COMMIT
        }
        maybeCrash(); committedOffset++;
    }

    interface Handler { void handle(String id); }

    static void run(String name, Handler handler) {
        random = new Random(7); committedOffset = 0; db = new Db(); redisKeys = new HashSet<>();
        int crashes = 0;
        while (committedOffset < EVENTS) {                 // vòng ngoài = consumer khởi động lại
            try {
                while (committedOffset < EVENTS) handler.handle("payment-" + committedOffset);
            } catch (Crash crash) { crashes++; }
        }
        long expected = -10L * EVENTS;
        System.out.printf("%-22s crash=%3d  số dư=%7d  lệch=%+d giao dịch%n", name, crashes, db.balance, (expected - db.balance) / 10);
    }

    public static void main(String[] args) {
        run("commit trước", Semantics::commitFirst);
        run("xử lý trước", Semantics::processFirst);
        run("khóa Redis", Semantics::redisKey);
        run("khóa cùng transaction", Semantics::keyInSameTransaction);
    }
}
```
"Lệch" dương = trừ thừa (trùng), âm = trừ thiếu (mất).

| Cách | Dự đoán (trùng / mất / đúng) | Đo được |
| :--- | :--- | ---: |
| commit trước | | |
| xử lý trước | | |
| khóa Redis | | |
| khóa cùng transaction | | |

## Phần B: thật
Với cụm [DIST-08](../../08-kafka-architecture/lab/README.md) và PostgreSQL: viết consumer §4.2, chèn `Runtime.getRuntime().halt(1)` ở bốn điểm (chọn bằng tham số), chạy trong vòng lặp shell tự khởi động lại, gửi 200 tin.
```sql
SELECT balance FROM account WHERE id = 1;     -- phải bằng số đầu − 200 × số tiền
SELECT count(*) FROM processed_message;       -- phải = 200
```
Dùng `halt`, không dùng `System.exit`: `exit` chạy shutdown hook và có thể commit offset đẹp đẽ, che mất lỗi.

## Khi gặp lỗi
- Consumer khởi động lại mất ~45 giây mới nhận partition: thành viên cũ chưa hết session timeout; hạ `session.timeout.ms` xuống 10 giây khi làm lab.

## Số tham khảo (phần A)
<details><summary>Mở sau khi đã dự đoán</summary>

| Cách | Crash | Số dư (đúng là −10000) | Lệch |
| :--- | ---: | ---: | :--- |
| commit trước | 32 | −9680 | mất 32 giao dịch |
| xử lý trước | 33 | −10330 | trùng 33 giao dịch |
| khóa Redis | 50 | −9730 | mất 27 giao dịch |
| khóa cùng transaction | 50 | −10000 | đúng |
</details>
