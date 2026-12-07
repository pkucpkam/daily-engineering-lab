package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MvccLabTest {

    private static EmbeddedPostgres pg;

    @BeforeAll
    static void startPg() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stopPg() throws Exception {
        if (pg != null) {
            pg.close();
        }
    }

    @Test
    void demonstratesTupleVersioningSnapshotSemanticsAndDdlBlocking() throws Exception {
        try (Connection setup = pg.getPostgresDatabase().getConnection()) {
            MvccSnapshotLab.setupAccount(setup);
        }

        try (Connection rr = pg.getPostgresDatabase().getConnection();
             Connection rc = pg.getPostgresDatabase().getConnection();
             Connection writer = pg.getPostgresDatabase().getConnection()) {

            rr.setAutoCommit(false);
            rr.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            assertThat(MvccSnapshotLab.readBalance(rr)).isEqualTo(1000);

            rc.setAutoCommit(false);
            rc.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            assertThat(MvccSnapshotLab.readBalance(rc)).isEqualTo(1000);

            writer.setAutoCommit(false);
            long writerXid = MvccSnapshotLab.currentXactId(writer);
            try (Statement st = writer.createStatement()) {
                st.executeUpdate("UPDATE mvcc_accounts SET balance = 1500 WHERE id = 1");
            }

            // Two physical tuple versions now live on heap page 0 while writer is uncommitted
            var versions = MvccSnapshotLab.inspectPageZero(rc);
            assertThat(versions).hasSize(2);
            assertThat(versions.get(0).tXmax()).isEqualTo(writerXid);
            assertThat(versions.get(0).tCtid()).isEqualTo("(0,2)");
            assertThat(versions.get(1).tXmin()).isEqualTo(writerXid);

            // Reader never blocks DML writer and neither sees uncommitted data
            assertThat(MvccSnapshotLab.readBalance(rc)).isEqualTo(1000);
            assertThat(MvccSnapshotLab.readBalance(rr)).isEqualTo(1000);

            writer.commit();

            // READ COMMITTED gets fresh snapshot per statement -> sees 1500; REPEATABLE READ keeps 1000!
            assertThat(MvccSnapshotLab.readBalance(rc)).isEqualTo(1500);
            assertThat(MvccSnapshotLab.readBalance(rr)).isEqualTo(1000);

            // Open reader (AccessShareLock) blocks DDL writer requesting AccessExclusiveLock
            try (Statement ddl = writer.createStatement()) {
                ddl.execute("SET LOCAL lock_timeout = '50ms'");
                assertThatThrownBy(() -> ddl.execute("ALTER TABLE mvcc_accounts ADD COLUMN tag TEXT"))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("lock timeout");
                writer.rollback();
            }

            rc.commit();
            rr.commit();
        }
    }
}
