# DIST-04 · Lab — "Tôi đã lưu rồi mà!"

> **Mục tiêu:** đo tỉ lệ vi phạm read-your-writes ở các mức lag, rồi đưa về 0 bằng LSN.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Dùng cụm của [DIST-03](../../03-replication-models/lab/README.md).

## 1. Tạo lag có kiểm soát
Trên replica: PostgreSQL có sẵn tham số trì hoãn replay.
```sql
ALTER SYSTEM SET recovery_min_apply_delay = '200ms';
SELECT pg_reload_conf();
```

## 2. Chương trình
Dự án Maven với `org.postgresql:postgresql`. `ReadYourWrites.java`:
```java
import java.sql.*;

public class ReadYourWrites {
    public static void main(String[] args) throws Exception {
        boolean trackLsn = args.length > 0 && args[0].equals("lsn");
        try (Connection primary = DriverManager.getConnection("jdbc:postgresql://localhost:5441/app", "app", "app");
             Connection replica = DriverManager.getConnection("jdbc:postgresql://localhost:5442/app", "app", "app")) {
            try (Statement st = primary.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS profile(id int primary key, phone int)");
                st.execute("INSERT INTO profile VALUES (1, 0) ON CONFLICT DO NOTHING");
            }
            Thread.sleep(3000);                                   // chờ bảng có mặt ở replica
            int stale = 0, fromPrimary = 0, rounds = 200;
            for (int i = 1; i <= rounds; i++) {
                String lsn;
                try (PreparedStatement ps = primary.prepareStatement("UPDATE profile SET phone = ? WHERE id = 1")) {
                    ps.setInt(1, i);
                    ps.executeUpdate();                           // autocommit
                }
                lsn = queryString(primary, "SELECT pg_current_wal_lsn()::text");   // SAU commit
                Connection source = replica;
                if (trackLsn && queryString(replica, "SELECT (pg_last_wal_replay_lsn() >= '" + lsn + "'::pg_lsn)::text").equals("false")) {
                    source = primary;
                    fromPrimary++;
                }
                if (Integer.parseInt(queryString(source, "SELECT phone FROM profile WHERE id = 1")) != i) stale++;
            }
            System.out.printf("trackLsn=%s: đọc cũ %d/%d, đọc từ primary %d%n", trackLsn, stale, rounds, fromPrimary);
        }
    }

    static String queryString(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }
}
```
(`lsn` lấy từ chính DB nên ghép chuỗi ở đây an toàn; đừng làm vậy với dữ liệu người dùng.)

## 3. Kết quả
Dự đoán từng ô trước khi chạy.

| Lag | Không theo dõi: đọc cũ | LSN: đọc cũ | LSN: đọc từ primary |
| :--- | ---: | ---: | ---: |
| 0 | | | |
| 200 ms | | | |
| 2 s | | | |

**Kỳ vọng:** cột LSN "đọc cũ" luôn 0. Cột cuối tăng theo lag: đó là giá phải trả.

## 4. Mở rộng
- Thêm bước chờ tối đa 50 ms trước khi lùi về primary. Với lag thật 5–20 ms, tỉ lệ về primary giảm bao nhiêu?
- Lấy LSN *trước* câu `UPDATE` (cố ý sai). Tìm vi phạm.

## 5. Dọn dẹp
`ALTER SYSTEM RESET recovery_min_apply_delay; SELECT pg_reload_conf();`

## 6. Khi gặp lỗi
- `relation "profile" does not exist` trên replica: lag dài hơn thời gian chờ 3 giây.
- LSN luôn chưa tới dù đã chờ: `pg_current_wal_lsn()` có thể gồm hoạt động của phiên khác; vẫn đúng, chỉ thận trọng hơn.
