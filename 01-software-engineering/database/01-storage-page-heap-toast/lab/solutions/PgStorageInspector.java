import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Reference solution script querying PostgreSQL page header & heap_page_items metadata.
 * Usage against external/Docker PostgreSQL:
 *   psql or java -cp postgresql.jar PgStorageInspector.java
 */
public class PgStorageInspector {

    public static void main(String[] args) throws Exception {
        String url = System.getProperty("pg.url", "jdbc:postgresql://localhost:5432/storage_lab");
        String user = System.getProperty("pg.user", "lab");
        String pass = System.getProperty("pg.pass", "lab");

        System.out.println("PgStorageInspector SQL pattern for fillfactor + HOT + page_header inspection:");
        System.out.println("  1. ALTER TABLE orders_demo SET (fillfactor = 70);");
        System.out.println("  2. VACUUM FULL orders_demo; -- Rebuilds pages leaving 30% free headroom per 8KB page");
        System.out.println("  3. SELECT lower, upper, special, pagesize FROM page_header(get_raw_page('orders_demo', 0));");

        if (args.length > 0 && "--connect".equals(args[0])) {
            try (Connection c = DriverManager.getConnection(url, user, pass);
                 Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT lower, upper, pagesize FROM page_header(get_raw_page('orders_demo', 0))")) {
                while (rs.next()) {
                    System.out.printf("Live page_header -> lower=%d, upper=%d, freeBytes=%d, pagesize=%d%n",
                            rs.getInt("lower"), rs.getInt("upper"),
                            rs.getInt("upper") - rs.getInt("lower"),
                            rs.getInt("pagesize"));
                }
            }
        }
    }
}
