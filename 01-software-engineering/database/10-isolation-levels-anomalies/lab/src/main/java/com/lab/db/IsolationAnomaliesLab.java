package com.lab.db;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Deterministically reproduces PostgreSQL isolation behavior across concurrent connections:
 * (1) Dirty Read immunity (even under READ_UNCOMMITTED),
 * (2) Non-Repeatable Read & Phantom Read under READ COMMITTED vs prevented under REPEATABLE READ,
 * (3) Read-Modify-Write Lost Update under READ COMMITTED vs SQLSTATE 40001 under REPEATABLE READ vs SELECT FOR UPDATE / atomic SQL.
 */
public final class IsolationAnomaliesLab {

    private IsolationAnomaliesLab() {
    }

    public record ReadPhenomenaResult(int firstRead, int secondRead, int firstCount, int secondCount) {
    }

    public record LostUpdateResult(int finalAmount, String tx2SqlState) {
    }

    public static void resetTable(DataSource ds) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS iso_contracts");
            st.execute("""
                    CREATE TABLE iso_contracts (
                        id INT PRIMARY KEY,
                        status TEXT NOT NULL,
                        amount INT NOT NULL,
                        version INT NOT NULL DEFAULT 1
                    )
                    """);
            st.execute("""
                    INSERT INTO iso_contracts VALUES
                    (1, 'PENDING', 1000, 1),
                    (2, 'PENDING', 1000, 1),
                    (3, 'PENDING', 1000, 1),
                    (4, 'APPROVED', 500, 1)
                    """);
        }
    }

    public static int testDirtyReadEvenUnderReadUncommitted(DataSource ds) throws SQLException {
        resetTable(ds);
        try (Connection writer = ds.getConnection(); Connection reader = ds.getConnection()) {
            writer.setAutoCommit(false);
            try (Statement w = writer.createStatement()) {
                w.executeUpdate("UPDATE iso_contracts SET amount = 9999 WHERE id = 1");
            }
            reader.setAutoCommit(false);
            reader.setTransactionIsolation(Connection.TRANSACTION_READ_UNCOMMITTED);
            int observed = queryInt(reader, "SELECT amount FROM iso_contracts WHERE id = 1");
            reader.commit();
            writer.rollback();
            return observed;
        }
    }

    public static ReadPhenomenaResult testNonRepeatableAndPhantom(DataSource ds, int isolationLevel) throws SQLException {
        resetTable(ds);
        try (Connection txA = ds.getConnection(); Connection txB = ds.getConnection()) {
            txA.setAutoCommit(false);
            txA.setTransactionIsolation(isolationLevel);
            int firstRead = queryInt(txA, "SELECT amount FROM iso_contracts WHERE id = 1");
            int firstCount = queryInt(txA, "SELECT COUNT(*) FROM iso_contracts WHERE status = 'PENDING'");

            txB.setAutoCommit(false);
            try (Statement b = txB.createStatement()) {
                b.executeUpdate("UPDATE iso_contracts SET amount = 2000 WHERE id = 1");
                b.executeUpdate("INSERT INTO iso_contracts VALUES (5, 'PENDING', 1000, 1)");
            }
            txB.commit();

            int secondRead = queryInt(txA, "SELECT amount FROM iso_contracts WHERE id = 1");
            int secondCount = queryInt(txA, "SELECT COUNT(*) FROM iso_contracts WHERE status = 'PENDING'");
            txA.commit();
            return new ReadPhenomenaResult(firstRead, secondRead, firstCount, secondCount);
        }
    }

    public static LostUpdateResult testReadModifyWrite(DataSource ds, int isolationLevel, boolean useForUpdate)
            throws Exception {
        resetTable(ds);
        CountDownLatch bothRead = new CountDownLatch(2);
        CountDownLatch tx1Committed = new CountDownLatch(1);
        AtomicReference<String> tx2SqlState = new AtomicReference<>("OK");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(() -> {
                try (Connection c1 = ds.getConnection()) {
                    c1.setAutoCommit(false);
                    c1.setTransactionIsolation(isolationLevel);
                    int val = readRowAmount(c1, useForUpdate);
                    bothRead.countDown();
                    bothRead.await(5, TimeUnit.SECONDS);
                    updateRowAmount(c1, val + 100);
                    c1.commit();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    tx1Committed.countDown();
                }
            });

            Future<?> f2 = pool.submit(() -> {
                try (Connection c2 = ds.getConnection()) {
                    c2.setAutoCommit(false);
                    c2.setTransactionIsolation(isolationLevel);
                    // Wait slightly if FOR UPDATE is enabled so f1 enters lock first, OR race deterministically:
                    int val;
                    if (useForUpdate) {
                        bothRead.countDown();
                        bothRead.await(5, TimeUnit.SECONDS);
                        // Now c2 executes SELECT ... FOR UPDATE, blocks until c1 commits, then reads 1100!
                        val = readRowAmount(c2, true);
                    } else {
                        val = readRowAmount(c2, false);
                        bothRead.countDown();
                        bothRead.await(5, TimeUnit.SECONDS);
                        tx1Committed.await(5, TimeUnit.SECONDS);
                    }
                    updateRowAmount(c2, val + 200);
                    c2.commit();
                } catch (SQLException e) {
                    tx2SqlState.set(e.getSQLState());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            f1.get(10, TimeUnit.SECONDS);
            f2.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        try (Connection verify = ds.getConnection()) {
            int finalBal = queryInt(verify, "SELECT amount FROM iso_contracts WHERE id = 1");
            return new LostUpdateResult(finalBal, tx2SqlState.get());
        }
    }

    public static int testAtomicSqlUpdateUnderReadCommitted(DataSource ds) throws Exception {
        resetTable(ds);
        CountDownLatch tx1Locked = new CountDownLatch(1);
        CountDownLatch tx2Started = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(() -> {
                try (Connection c1 = ds.getConnection(); Statement st = c1.createStatement()) {
                    c1.setAutoCommit(false);
                    st.executeUpdate("UPDATE iso_contracts SET amount = amount + 100 WHERE id = 1");
                    tx1Locked.countDown();
                    tx2Started.await(5, TimeUnit.SECONDS);
                    Thread.sleep(60);
                    c1.commit();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            Future<?> f2 = pool.submit(() -> {
                try (Connection c2 = ds.getConnection(); Statement st = c2.createStatement()) {
                    c2.setAutoCommit(false);
                    tx1Locked.await(5, TimeUnit.SECONDS);
                    tx2Started.countDown();
                    // Waits for c1's row lock, then EvalPlanQual re-reads 1100 and writes 1300!
                    st.executeUpdate("UPDATE iso_contracts SET amount = amount + 200 WHERE id = 1");
                    c2.commit();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            f1.get(10, TimeUnit.SECONDS);
            f2.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        try (Connection verify = ds.getConnection()) {
            return queryInt(verify, "SELECT amount FROM iso_contracts WHERE id = 1");
        }
    }

    private static int readRowAmount(Connection conn, boolean forUpdate) throws SQLException {
        String sql = "SELECT amount FROM iso_contracts WHERE id = 1" + (forUpdate ? " FOR UPDATE" : "");
        return queryInt(conn, sql);
    }

    private static void updateRowAmount(Connection conn, int newAmount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE iso_contracts SET amount = ? WHERE id = 1")) {
            ps.setInt(1, newAmount);
            ps.executeUpdate();
        }
    }

    private static int queryInt(Connection conn, String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
