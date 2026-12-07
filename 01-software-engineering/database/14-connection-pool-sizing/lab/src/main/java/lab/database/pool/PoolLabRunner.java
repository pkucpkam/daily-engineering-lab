package lab.database.pool;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/** Chạy toàn bộ thí nghiệm DB-14 (output ASCII). Mất ~2–3 phút. */
public final class PoolLabRunner {

    /** Câu CPU-bound: toàn bộ thời gian là CPU của backend PG. */
    public static final String CPU_SQL = "SELECT sum(i) FROM generate_series(1, 200000) i";
    /** Câu wait-bound: backend ngủ — mô phỏng chờ disk/lock/mạng, không tốn CPU. */
    public static final String WAIT_SQL = "SELECT pg_sleep(0.02)";

    private PoolLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-14: Connection pool sizing & exhaustion ===");
        System.out.println("CPU cores (logical) seen by JVM: " + Runtime.getRuntime().availableProcessors());
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            try (Connection c = pg.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
                System.out.println("PostgreSQL " + c.getMetaData().getDatabaseProductVersion());
                ResultSet rs = st.executeQuery("SHOW max_connections");
                rs.next();
                System.out.println("max_connections=" + rs.getString(1));
                long t = System.nanoTime();
                for (int i = 0; i < 20; i++) {
                    st.executeQuery(CPU_SQL).close();
                }
                System.out.printf("CPU_SQL single-thread latency: %.1f ms%n", (System.nanoTime() - t) / 1e6 / 20);
            }

            System.out.println("[1] Connection cost: " + PoolLab.connectionCost(pg, 30));

            System.out.println("[2] Pool sizing, 200 client threads, 3000 requests:");
            for (int size : new int[]{2, 4, 6, 12, 24, 48, 100, 200}) {
                System.out.println("    " + PoolLab.sizing(pg, "CPU", CPU_SQL, size, 200, 3000));
            }
            for (int size : new int[]{6, 24, 100, 200}) {
                System.out.println("    " + PoolLab.sizing(pg, "WAIT", WAIT_SQL, size, 200, 3000));
            }

            System.out.println("[3] Pool exhaustion: " + PoolLab.exhaustion(pg));
            System.out.println("[4] Connection leak : " + PoolLab.leak(pg));
        }
    }
}
