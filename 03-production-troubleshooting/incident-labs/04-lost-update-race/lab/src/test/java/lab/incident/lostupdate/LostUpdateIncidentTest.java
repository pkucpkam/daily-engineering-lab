package lab.incident.lostupdate;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LostUpdateIncidentTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void readModifyWriteOversellsAndLosesUpdates() throws Exception {
        var r = FlashSaleApp.run(pg.getPostgresDatabase(), FlashSaleApp.Mode.BUGGY, 100, 50);
        assertThat(r.consistent()).isFalse();
        assertThat(r.oversold()).isPositive();
        assertThat(FlashSaleApp.duplicateStockSeen(pg.getPostgresDatabase())).isNotEmpty();
    }

    @Test
    void everyFixKeepsTheInvariant() throws Exception {
        for (var m : new FlashSaleApp.Mode[]{FlashSaleApp.Mode.ATOMIC, FlashSaleApp.Mode.FOR_UPDATE,
                FlashSaleApp.Mode.OPTIMISTIC}) {
            var r = FlashSaleApp.run(pg.getPostgresDatabase(), m, 100, 50);
            assertThat(r.consistent()).as(m.name()).isTrue();
            assertThat(r.ordersCreated()).as(m.name()).isEqualTo(50);
            assertThat(r.finalStock()).as(m.name()).isZero();
        }
    }
}
