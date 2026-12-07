package lab.incident.deadlock;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeadlockIncidentTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().setServerConfig("deadlock_timeout", "1s").start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void oppositeLockOrderDeadlocks() throws Exception {
        var r = FulfillmentApp.run(pg.getPostgresDatabase(), "buggy", 8, 2, 5, 0);
        assertThat(r.deadlocks()).isPositive();
        assertThat(FulfillmentApp.FIRST_DEADLOCK).contains("deadlock detected");
    }

    @Test
    void consistentLockOrderNeverDeadlocksAndIsFarFaster() throws Exception {
        var buggy = FulfillmentApp.run(pg.getPostgresDatabase(), "buggy", 8, 2, 4, 0);
        var fixed = FulfillmentApp.run(pg.getPostgresDatabase(), "fixed", 8, 2, 4, 0);
        assertThat(fixed.deadlocks()).isZero();
        assertThat(fixed.opsPerSec()).isGreaterThan(buggy.opsPerSec() * 10);
    }
}
