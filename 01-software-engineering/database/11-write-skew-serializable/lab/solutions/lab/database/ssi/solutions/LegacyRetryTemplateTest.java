package lab.database.ssi.solutions;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import lab.database.ssi.WriteSkewLab;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LegacyRetryTemplateTest {

    static EmbeddedPostgres pg;
    static DataSource ds;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        ds = pg.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void sixDoctorsRequestLeaveConcurrentlyExactlyOneStays() throws Exception {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS on_call");
            st.execute("CREATE TABLE on_call (doctor TEXT PRIMARY KEY, on_duty BOOLEAN NOT NULL)");
            st.execute("INSERT INTO on_call SELECT 'd' || i, true FROM generate_series(1,6) i");
        }
        final LegacyRetryTemplate tpl = new LegacyRetryTemplate(ds, 15, 2);
        final CyclicBarrier barrier = new CyclicBarrier(6);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<Boolean>> fs = new ArrayList<Future<Boolean>>();
        for (int i = 1; i <= 6; i++) {
            final String doctor = "d" + i;
            fs.add(pool.submit(new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    barrier.await();
                    return tpl.execute(Connection.TRANSACTION_SERIALIZABLE, new LegacyRetryTemplate.TxCallback<Boolean>() {
                        @Override
                        public Boolean doInTransaction(Connection c) throws SQLException {
                            int seen;
                            try (Statement st = c.createStatement();
                                 ResultSet rs = st.executeQuery("SELECT count(*) FROM on_call WHERE on_duty")) {
                                rs.next();
                                seen = rs.getInt(1);
                            }
                            if (seen < 2) {
                                return false;
                            }
                            try (Statement st = c.createStatement()) {
                                st.executeUpdate("UPDATE on_call SET on_duty = false WHERE doctor = '" + doctor + "'");
                            }
                            return true;
                        }
                    });
                }
            }));
        }
        int off = 0;
        for (Future<Boolean> f : fs) {
            if (f.get(60, TimeUnit.SECONDS)) {
                off++;
            }
        }
        pool.shutdown();
        assertThat(off).isEqualTo(5);
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM on_call WHERE on_duty")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void nonTransientErrorIsNotRetried() {
        LegacyRetryTemplate tpl = new LegacyRetryTemplate(ds, 5, 1);
        assertThatThrownBy(() -> tpl.execute(Connection.TRANSACTION_SERIALIZABLE, c -> {
            try (Statement st = c.createStatement()) {
                st.execute("SELECT 1/0");
            }
            return null;
        })).isInstanceOf(SQLException.class).hasMessageContaining("division by zero");
        assertThat(tpl.lastAttempts()).isEqualTo(1);
        assertThat(WriteSkewLab.SERIALIZATION_FAILURE).isEqualTo("40001");
    }
}
