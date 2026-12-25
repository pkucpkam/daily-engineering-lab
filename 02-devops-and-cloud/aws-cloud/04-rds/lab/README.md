# AWS-04 · Lab — Failover và một app Java

> **Mục tiêu:** đo thời gian *app* bị lỗi, không phải thời gian DB failover.
> **Thời lượng:** 2 giờ · **Cấp:** L2/L3
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo): db.t4g.micro Multi-AZ ≈ $0,032/giờ + 20 GB gp3 Multi-AZ ≈ $4,6/tháng (2 giờ: ~$0,01) → 2 giờ **dưới $0,10**. Quên một tháng: **khoảng $28**.

## 1. Tạo
RDS PostgreSQL 16, `db.t4g.micro`, Multi-AZ (một standby), 20 GB, parameter group riêng, SG chỉ cho IP của bạn hoặc máy EC2 trong VPC. Mất 10–15 phút.

## 2. App đo
```java
import java.sql.*;
import java.time.*;

public class FailoverProbe {
    public static void main(String[] args) throws Exception {
        java.security.Security.setProperty("networkaddress.cache.ttl", "5");
        String url = args[0];                                    // jdbc:postgresql://…?user=…&password=…&connectTimeout=3&socketTimeout=5
        Connection connection = null;
        long id = 0;
        while (true) {
            long start = System.nanoTime();
            String result;
            try {
                if (connection == null) {
                    connection = DriverManager.getConnection(url);
                    try (Statement s = connection.createStatement()) {
                        s.execute("CREATE TABLE IF NOT EXISTS probe(id bigint PRIMARY KEY, at timestamptz DEFAULT now())");
                    }
                }
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO probe(id) VALUES (?) ON CONFLICT DO NOTHING RETURNING inet_server_addr()::text")) {
                    insert.setLong(1, ++id + start / 1_000_000_000L * 1_000_000);
                    try (ResultSet row = insert.executeQuery()) { result = "OK " + (row.next() ? row.getString(1) : ""); }
                }
            } catch (SQLException e) {
                result = "LỖI " + e.getSQLState() + " " + e.getMessage().lines().findFirst().orElse("");
                if (connection != null) try { connection.close(); } catch (SQLException ignored) { }
                connection = null;
            }
            System.out.printf("%s %5d ms %s%n", LocalTime.now(), (System.nanoTime() - start) / 1_000_000, result);
            Thread.sleep(500);
        }
    }
}
```
```bash
java -cp postgresql-42.7.7.jar FailoverProbe.java "$URL"
```

## 3. Failover
```bash
aws rds reboot-db-instance --db-instance-identifier lab-pg --force-failover
aws rds describe-events --source-identifier lab-pg --source-type db-instance --duration 30
```

| Cấu hình | Dự đoán | Giây lỗi | IP có đổi? |
| :--- | ---: | ---: | :--- |
| `socketTimeout=5`, DNS TTL 5 | | | |
| không `socketTimeout` | | | |
| DNS TTL `-1` (nhớ mãi) | | | |

`reboot --force-failover` đóng kết nối tử tế hơn sự cố thật; muốn giống máy chết, chặn cổng 5432 bằng NACL trong 1 phút.

## 4. Khôi phục
Làm E6. Bấm giờ từ lúc gõ lệnh tới lúc truy vấn được dữ liệu cũ.

## 🧹 Teardown
```bash
aws rds delete-db-instance --db-instance-identifier lab-pg --skip-final-snapshot --delete-automated-backups
aws rds describe-db-instances --query 'DBInstances[].DBInstanceIdentifier'        # gồm cả bản khôi phục PITR
aws rds describe-db-snapshots --snapshot-type manual --query 'DBSnapshots[].DBSnapshotIdentifier'
```
Xóa parameter group, subnet group. **Stop không phải là xóa**: RDS tự bật lại sau 7 ngày.

## Khi gặp lỗi
- Không kết nối được: SG, *publicly accessible*, subnet. Xem [AWS-02](../../02-vpc-networking/README.md).
- `no pg_hba.conf entry … no encryption`: PostgreSQL 15+ trên RDS bắt buộc SSL; thêm `sslmode=require`.
