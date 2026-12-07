package lab.incident.stats;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

class StaleStatsIncidentTest {

    static EmbeddedPostgres pg;
    static DataSource ds;

    @BeforeAll
    static void start() throws Exception {
        pg = StaleStatsApp.start();
        ds = pg.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void staleStatisticsPickTheWrongIndexAndFixesRestoreIt() throws Exception {
        StaleStatsApp.setup(ds);
        assertThat(String.join("\n", StaleStatsApp.explain(ds)))
                .contains("shipment_created_at_idx").contains("Rows Removed by Filter");
        double stale = StaleStatsApp.runDashboard(ds, 5);

        StaleStatsApp.applyMode(ds, "analyze");
        assertThat(String.join("\n", StaleStatsApp.explain(ds))).contains("shipment_status_idx");
        double analyzed = StaleStatsApp.runDashboard(ds, 5);
        assertThat(stale).isGreaterThan(analyzed * 50);
    }

    @Test
    void partialIndexIsFastEvenWithStaleStatistics() throws Exception {
        StaleStatsApp.setup(ds);
        StaleStatsApp.applyMode(ds, "partial-index");
        assertThat(String.join("\n", StaleStatsApp.explain(ds))).contains("shipment_pending_created_idx");
        assertThat(StaleStatsApp.runDashboard(ds, 5)).isLessThan(20);
    }
}
